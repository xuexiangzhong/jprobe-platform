package com.jprobe.agent.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.agent.ipc.LocalChannelClient;
import com.jprobe.agent.registry.InstanceTracker;
import com.jprobe.protocol.agent.AgentRegistration;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.EnvelopeBuilder;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.protocol.message.MessageType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Host Agent WebSocket 客户端：注册本机全部实例，转发 Capability 到 Probe IPC。
 */
public class HostAgentWsClient implements WebSocket.Listener {

    private static final Logger log = LoggerFactory.getLogger(HostAgentWsClient.class);
    private static final long HEARTBEAT_INTERVAL_MS = 30_000;

    private final String serverUrl;
    private final String agentId;
    private final InstanceTracker instanceTracker;
    private final ObjectMapper objectMapper;
    private final EnvelopeCodec codec;
    private final Map<String, LocalChannelClient> ipcClients = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "jprobe-host-agent-ws");
        t.setDaemon(true);
        return t;
    });

    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final Runnable scanCallback;
    private WebSocket webSocket;
    private final StringBuilder messageBuffer = new StringBuilder();

    public HostAgentWsClient(String serverUrl, String agentId, InstanceTracker instanceTracker,
                             ObjectMapper objectMapper, Runnable scanCallback) {
        this.serverUrl = serverUrl;
        this.agentId = agentId;
        this.instanceTracker = instanceTracker;
        this.objectMapper = objectMapper;
        this.codec = new EnvelopeCodec(objectMapper);
        this.scanCallback = scanCallback;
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
                    publishInstances("register");
                    scheduler.scheduleAtFixedRate(this::onHeartbeatTick, HEARTBEAT_INTERVAL_MS,
                            HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS);
                    log.info("Host Agent connected to server: {}", serverUrl);
                })
                .exceptionally(ex -> {
                    log.error("Failed to connect Host Agent to server: {}", serverUrl, ex);
                    scheduleReconnect();
                    return null;
                });
    }

    public void registerIpcClient(String instanceId, int port) {
        ipcClients.put(instanceId, new LocalChannelClient(port, objectMapper));
    }

    private void scheduleReconnect() {
        scheduler.schedule(this::start, 5, TimeUnit.SECONDS);
    }

    public void publishInstances(String action) {
        if (!connected.get()) {
            return;
        }
        doPublishInstances(action);
    }

    private void onHeartbeatTick() {
        if (!connected.get()) {
            return;
        }
        if (scanCallback != null) {
            scanCallback.run();
        }
        doPublishInstances("heartbeat");
        send(EnvelopeBuilder.of(MessageType.PING, MessageEndpoint.AGENT, MessageEndpoint.SERVER, null));
    }

    private void doPublishInstances(String action) {
        List<AgentRegistration.InstanceInfo> instances = instanceTracker.listAll().stream()
                .map(instanceTracker::toRegistration)
                .collect(Collectors.toList());

        AgentRegistration registration = new AgentRegistration();
        registration.setAction(action);
        registration.setAgentId(agentId);

        AgentRegistration.HostInfo host = new AgentRegistration.HostInfo();
        host.setHostname(getHostname());
        host.setIp("127.0.0.1");
        host.setOs(System.getProperty("os.name", "unknown"));
        host.setAgentVersion("1.0.0-SNAPSHOT");
        registration.setHost(host);
        registration.setInstances(instances);

        JsonNode payload = objectMapper.valueToTree(registration);
        send(EnvelopeBuilder.of(MessageType.REQUEST, MessageEndpoint.AGENT, MessageEndpoint.SERVER, payload));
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
        log.warn("Host Agent disconnected: {} {}", statusCode, reason);
        scheduleReconnect();
        return null;
    }

    @Override
    public void onError(WebSocket webSocket, Throwable error) {
        log.error("Host Agent WebSocket error", error);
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

        String instanceId = envelope.getRoute() != null ? envelope.getRoute().getInstanceId() : null;
        if (instanceId == null) {
            log.warn("Capability request missing instanceId");
            return;
        }

        LocalChannelClient client = ipcClients.get(instanceId);
        InstanceTracker.ManagedInstance managed = instanceTracker.get(instanceId);
        if (client == null && managed != null && managed.ipcPort() != null) {
            client = new LocalChannelClient(managed.ipcPort(), objectMapper);
            ipcClients.put(instanceId, client);
        }
        if (client == null) {
            send(EnvelopeBuilder.error(envelope, MessageEndpoint.AGENT,
                    objectMapper.valueToTree(Map.of(
                            "code", "INSTANCE_NOT_ATTACHED",
                            "message", "Instance not attached: " + instanceId
                    ))));
            return;
        }

        try {
            long timeoutMs = 30_000;
            if (envelope.getPayload() != null && envelope.getPayload().has("timeoutMs")) {
                timeoutMs = envelope.getPayload().get("timeoutMs").asLong(30_000);
            }
            send(client.invoke(envelope, timeoutMs));
        } catch (Exception e) {
            send(EnvelopeBuilder.error(envelope, MessageEndpoint.AGENT,
                    objectMapper.valueToTree(Map.of(
                            "code", "CAPABILITY_FAILED",
                            "message", e.getMessage()
                    ))));
        }
    }

    private static String getHostname() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "localhost";
        }
    }
}
