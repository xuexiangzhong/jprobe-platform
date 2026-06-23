package com.jprobe.agent.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.agent.ipc.LocalChannelClient;
import com.jprobe.agent.registry.InstanceTracker;
import com.jprobe.agent.util.HostNetwork;
import com.jprobe.core.util.Maps;
import com.jprobe.protocol.agent.AgentRegistration;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.message.Envelope;
import com.jprobe.protocol.message.EnvelopeBuilder;
import com.jprobe.protocol.message.MessageEndpoint;
import com.jprobe.protocol.message.MessageType;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Host Agent WebSocket 客户端（Java 8 兼容，对标 Arthas Tunnel 通信层）。
 */
public class HostAgentWsClient {

    private static final Logger log = LoggerFactory.getLogger(HostAgentWsClient.class);
    private static final long HEARTBEAT_INTERVAL_MS = 30_000;

    private final String serverUrl;
    private final String agentId;
    private final InstanceTracker instanceTracker;
    private final ObjectMapper objectMapper;
    private final EnvelopeCodec codec;
    private final Map<String, LocalChannelClient> ipcClients = new ConcurrentHashMap<String, LocalChannelClient>();
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(new java.util.concurrent.ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "jprobe-host-agent-ws");
            t.setDaemon(true);
            return t;
        }
    });

    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final AtomicBoolean heartbeatScheduled = new AtomicBoolean(false);
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);
    private final Runnable scanCallback;
    private volatile WebSocketClient webSocket;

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
        connectWebSocket();
    }

    private void connectWebSocket() {
        if (shuttingDown.get()) {
            return;
        }
        try {
            WebSocketClient client = new WebSocketClient(URI.create(serverUrl)) {
                @Override
                public void onOpen(ServerHandshake handshakedata) {
                    connected.set(true);
                    publishInstances("register");
                    if (heartbeatScheduled.compareAndSet(false, true)) {
                        scheduler.scheduleAtFixedRate(new Runnable() {
                            @Override
                            public void run() {
                                onHeartbeatTick();
                            }
                        }, HEARTBEAT_INTERVAL_MS, HEARTBEAT_INTERVAL_MS, TimeUnit.MILLISECONDS);
                    }
                    log.info("Host Agent connected to server: {}", serverUrl);
                }

                @Override
                public void onMessage(String message) {
                    handleMessage(message);
                }

                @Override
                public void onClose(int code, String reason, boolean remote) {
                    connected.set(false);
                    if (shuttingDown.get()) {
                        log.info("Host Agent WebSocket closed: {} {}", code, reason);
                        return;
                    }
                    log.warn("Host Agent disconnected: {} {}", code, reason);
                    scheduleReconnect();
                }

                @Override
                public void onError(Exception ex) {
                    log.error("Host Agent WebSocket error", ex);
                    connected.set(false);
                }
            };
            client.setConnectionLostTimeout(60);
            client.connect();
            webSocket = client;
        } catch (Exception ex) {
            log.error("Failed to connect Host Agent to server: {}", serverUrl, ex);
            scheduleReconnect();
        }
    }

    public void registerIpcClient(String instanceId, int port) {
        ipcClients.put(instanceId, new LocalChannelClient(port, objectMapper));
    }

    public void unregisterIpcClient(String instanceId) {
        ipcClients.remove(instanceId);
    }

    private void scheduleReconnect() {
        if (shuttingDown.get()) {
            return;
        }
        scheduler.schedule(new Runnable() {
            @Override
            public void run() {
                connectWebSocket();
            }
        }, 5, TimeUnit.SECONDS);
    }

    public void stop() {
        if (!shuttingDown.compareAndSet(false, true)) {
            return;
        }
        connected.set(false);
        heartbeatScheduled.set(false);
        scheduler.shutdownNow();

        WebSocketClient ws = webSocket;
        webSocket = null;
        if (ws != null) {
            try {
                if (ws.isOpen()) {
                    ws.close(1000, "Host Agent shutting down");
                }
                ws.closeBlocking();
            } catch (Exception e) {
                log.debug("WebSocket graceful close: {}", e.getMessage());
            }
        }
        ipcClients.clear();
        log.info("Host Agent WebSocket client stopped");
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
        List<AgentRegistration.InstanceInfo> instances = new ArrayList<AgentRegistration.InstanceInfo>();
        for (InstanceTracker.ManagedInstance managed : instanceTracker.listAll()) {
            instances.add(instanceTracker.toRegistration(managed));
        }

        AgentRegistration registration = new AgentRegistration();
        registration.setAction(action);
        registration.setAgentId(agentId);

        AgentRegistration.HostInfo host = new AgentRegistration.HostInfo();
        host.setHostname(HostNetwork.getHostname());
        host.setIp(HostNetwork.getPrimaryIp());
        host.setOs(System.getProperty("os.name", "unknown"));
        host.setAgentVersion("1.0.0-SNAPSHOT");
        registration.setHost(host);
        registration.setInstances(instances);

        JsonNode payload = objectMapper.valueToTree(registration);
        send(EnvelopeBuilder.of(MessageType.REQUEST, MessageEndpoint.AGENT, MessageEndpoint.SERVER, payload));
    }

    private void send(Envelope envelope) {
        WebSocketClient ws = webSocket;
        if (ws != null && ws.isOpen()) {
            ws.send(codec.encode(envelope));
        }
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
        if (client == null && managed != null && managed.getIpcPort() != null) {
            client = new LocalChannelClient(managed.getIpcPort(), objectMapper);
            ipcClients.put(instanceId, client);
        }
        if (client == null) {
            send(EnvelopeBuilder.error(envelope, MessageEndpoint.AGENT,
                    objectMapper.valueToTree(Maps.of(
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
                    objectMapper.valueToTree(Maps.of(
                            "code", "CAPABILITY_FAILED",
                            "message", e.getMessage()
                    ))));
        }
    }
}
