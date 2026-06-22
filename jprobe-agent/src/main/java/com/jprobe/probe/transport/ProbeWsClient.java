package com.jprobe.probe.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.jprobe.protocol.agent.AgentRegistration;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.EnvelopeBuilder;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.protocol.message.MessageType;
import com.jprobe.probe.ProbeContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Probe 侧 WebSocket 客户端，直连 Server 注册并处理 Capability 请求。
 */
public class ProbeWsClient implements WebSocket.Listener {

    private static final Logger log = LoggerFactory.getLogger(ProbeWsClient.class);
    private static final long HEARTBEAT_INTERVAL_MS = 30_000;

    private final String serverUrl;
    private final String agentId;
    private final ProbeContext probeContext;
    private final EnvelopeCodec codec;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "jprobe-probe-heartbeat");
        t.setDaemon(true);
        return t;
    });

    private final AtomicBoolean connected = new AtomicBoolean(false);
    private WebSocket webSocket;
    private final StringBuilder messageBuffer = new StringBuilder();

    public ProbeWsClient(String serverUrl, String agentId, ProbeContext probeContext) {
        this.serverUrl = serverUrl;
        this.agentId = agentId;
        this.probeContext = probeContext;
        this.codec = new EnvelopeCodec(probeContext.getObjectMapper());
    }

    public void start() {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();

        client.newWebSocketBuilder()
                .buildAsync(URI.create(serverUrl), this)
                .thenAccept(ws -> {
                    this.webSocket = ws;
                    connected.set(true);
                    sendRegistration();
                    scheduler.scheduleAtFixedRate(this::sendPing, HEARTBEAT_INTERVAL_MS,
                            HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS);
                    log.info("Connected to JProbe server: {}", serverUrl);
                })
                .exceptionally(ex -> {
                    log.error("Failed to connect to JProbe server: {}", serverUrl, ex);
                    scheduleReconnect();
                    return null;
                });
    }

    private void scheduleReconnect() {
        scheduler.schedule(this::start, 5, TimeUnit.SECONDS);
    }

    private void sendRegistration() {
        AgentRegistration registration = new AgentRegistration();
        registration.setAction("register");
        registration.setAgentId(agentId);

        AgentRegistration.HostInfo host = new AgentRegistration.HostInfo();
        host.setHostname(getHostname());
        host.setIp("127.0.0.1");
        host.setOs(System.getProperty("os.name", "unknown"));
        host.setAgentVersion("1.0.0-SNAPSHOT");
        registration.setHost(host);

        AgentRegistration.InstanceInfo instance = new AgentRegistration.InstanceInfo();
        instance.setInstanceId(probeContext.getInstanceId());
        instance.setPid(ProcessHandle.current().pid());
        instance.setMainClass(getMainClass());
        instance.setJvmVersion(System.getProperty("java.version"));
        instance.setStartTime(ManagementFactoryHelper.getStartTime());
        instance.setProbeVersion("1.0.0-SNAPSHOT");
        instance.setStatus("attached");
        instance.setAppName(probeContext.getAppName());
        registration.setInstances(List.of(instance));

        JsonNode payload = probeContext.getObjectMapper().valueToTree(registration);
        Envelope envelope = EnvelopeBuilder.of(MessageType.REQUEST, MessageEndpoint.AGENT,
                MessageEndpoint.SERVER, payload);
        send(envelope);
    }

    private void sendPing() {
        if (!connected.get() || webSocket == null) {
            return;
        }
        Envelope ping = EnvelopeBuilder.of(MessageType.PING, MessageEndpoint.AGENT,
                MessageEndpoint.SERVER, null);
        send(ping);
    }

    private void send(Envelope envelope) {
        if (webSocket != null) {
            webSocket.sendText(codec.encode(envelope), true);
        }
    }

    @Override
    public void onOpen(WebSocket webSocket) {
        webSocket.request(1);
        WebSocket.Listener.super.onOpen(webSocket);
    }

    @Override
    public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
        messageBuffer.append(data);
        if (last) {
            handleMessage(messageBuffer.toString());
            messageBuffer.setLength(0);
        }
        webSocket.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
        connected.set(false);
        log.warn("Disconnected from server: {} {}", statusCode, reason);
        scheduleReconnect();
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        log.error("WebSocket error", error);
        connected.set(false);
    }

    private void handleMessage(String json) {
        Envelope envelope = codec.decode(json);
        if (envelope.getType() == MessageType.PING) {
            send(EnvelopeBuilder.pong(envelope));
            return;
        }
        if (envelope.getType() == MessageType.PONG) {
            return;
        }
        if (envelope.getType() != MessageType.REQUEST) {
            return;
        }
        CapabilityRequest request = probeContext.getObjectMapper()
                .convertValue(envelope.getPayload(), CapabilityRequest.class);
        if (request.getCapabilityId() == null && envelope.getPayload().has("capabilityId")) {
            request.setCapabilityId(envelope.getPayload().get("capabilityId").asText());
        }

        CapabilityResponse response = probeContext.getExecutor().execute(request);
        JsonNode responsePayload = probeContext.getObjectMapper().valueToTree(response);
        Envelope responseEnvelope = EnvelopeBuilder.response(envelope, MessageEndpoint.PROBE, responsePayload);
        send(responseEnvelope);
    }

    private static String getHostname() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "localhost";
        }
    }

    private static String getMainClass() {
        return System.getProperty("sun.java.command", "unknown");
    }

    /**
     * 避免直接依赖 java.lang.management 在静态上下文的类加载问题。
     */
    private static final class ManagementFactoryHelper {
        static long getStartTime() {
            return java.lang.management.ManagementFactory.getRuntimeMXBean().getStartTime();
        }
    }
}
