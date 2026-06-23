package com.jprobe.agent.transport;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.agent.executor.AgentCommandExecutor;
import com.jprobe.agent.registry.InstanceTracker;
import com.jprobe.agent.util.HostNetwork;
import com.jprobe.protocol.agent.AgentRegistration;
import com.jprobe.protocol.codec.EnvelopeCodec;
import com.jprobe.protocol.command.InteractionCommand;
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Host Agent WebSocket 客户端。
 * <p>
 * Agent 上行：{@link InteractionCommand#AGENT_REGISTER} / {@link InteractionCommand#AGENT_HEARTBEAT}<br>
 * Server 下行：诊断指令（{@link InteractionCommand} capabilityId），由 {@link AgentCommandExecutor} 执行。
 */
public class HostAgentWsClient {

    private static final Logger log = LoggerFactory.getLogger(HostAgentWsClient.class);
    private static final long DEFAULT_HEARTBEAT_INTERVAL_MS = 30_000;

    private final String serverUrl;
    private final String agentId;
    private final InstanceTracker instanceTracker;
    private final AgentCommandExecutor commandExecutor;
    private final ObjectMapper objectMapper;
    private final EnvelopeCodec codec;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(new java.util.concurrent.ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "jprobe-host-agent-ws");
            t.setDaemon(true);
            return t;
        }
    });
    private final ExecutorService commandExecutorPool = Executors.newCachedThreadPool(new java.util.concurrent.ThreadFactory() {
        @Override
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "jprobe-agent-command");
            t.setDaemon(true);
            return t;
        }
    });

    private final AtomicBoolean connected = new AtomicBoolean(false);
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);
    private final Runnable scanCallback;
    private volatile WebSocketClient webSocket;
    private volatile long heartbeatIntervalMs = DEFAULT_HEARTBEAT_INTERVAL_MS;
    private volatile ScheduledFuture<?> heartbeatFuture;

    public HostAgentWsClient(String serverUrl, String agentId, InstanceTracker instanceTracker,
                             AgentCommandExecutor commandExecutor, ObjectMapper objectMapper,
                             Runnable scanCallback) {
        this.serverUrl = serverUrl;
        this.agentId = agentId;
        this.instanceTracker = instanceTracker;
        this.commandExecutor = commandExecutor;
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
                    publishInstances(InteractionCommand.AGENT_REGISTER);
                    scheduleHeartbeat();
                    log.info("Host Agent connected to server: {}", serverUrl);
                }

                @Override
                public void onMessage(String message) {
                    handleMessage(message);
                }

                @Override
                public void onClose(int code, String reason, boolean remote) {
                    connected.set(false);
                    cancelHeartbeat();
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
        cancelHeartbeat();
        scheduler.shutdownNow();
        commandExecutorPool.shutdownNow();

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
        log.info("Host Agent WebSocket client stopped");
    }

    public void publishInstances(InteractionCommand action) {
        if (!connected.get() || !action.isAgentUplink()) {
            return;
        }
        doPublishInstances(action);
    }

    private void scheduleHeartbeat() {
        cancelHeartbeat();
        long intervalMs = heartbeatIntervalMs > 0 ? heartbeatIntervalMs : DEFAULT_HEARTBEAT_INTERVAL_MS;
        heartbeatFuture = scheduler.scheduleAtFixedRate(new Runnable() {
            @Override
            public void run() {
                onHeartbeatTick();
            }
        }, intervalMs, intervalMs, TimeUnit.MILLISECONDS);
    }

    private void cancelHeartbeat() {
        ScheduledFuture<?> future = heartbeatFuture;
        heartbeatFuture = null;
        if (future != null) {
            future.cancel(false);
        }
    }

    private void onHeartbeatTick() {
        if (!connected.get()) {
            return;
        }
        if (scanCallback != null) {
            scanCallback.run();
        }
        doPublishInstances(InteractionCommand.AGENT_HEARTBEAT);
        send(EnvelopeBuilder.of(MessageType.PING, MessageEndpoint.AGENT, MessageEndpoint.SERVER, null));
    }

    private void doPublishInstances(InteractionCommand action) {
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
        switch (envelope.getType()) {
            case RESPONSE:
                handleServerResponse(envelope);
                break;
            case PING:
                send(EnvelopeBuilder.pong(envelope));
                break;
            case PONG:
                break;
            case REQUEST:
                handleServerCommand(envelope);
                break;
            default:
                log.debug("Ignored message type: {}", envelope.getType());
        }
    }

    private void handleServerResponse(Envelope envelope) {
        JsonNode payload = envelope.getPayload();
        if (payload == null || !payload.has("heartbeatIntervalMs")) {
            return;
        }
        long intervalMs = payload.get("heartbeatIntervalMs").asLong(DEFAULT_HEARTBEAT_INTERVAL_MS);
        if (intervalMs <= 0 || intervalMs == heartbeatIntervalMs) {
            return;
        }
        heartbeatIntervalMs = intervalMs;
        if (connected.get()) {
            scheduleHeartbeat();
            log.info("Heartbeat interval updated from server: {} ms", intervalMs);
        }
    }

    private void handleServerCommand(final Envelope envelope) {
        commandExecutorPool.submit(new Runnable() {
            @Override
            public void run() {
                send(commandExecutor.executeServerEnvelope(envelope));
            }
        });
    }
}
