package com.jprobe.server.stream;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.server.orchestrator.CapabilityOrchestrator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 轮询 Probe watch 事件并推送到 Console WSS。
 */
@Service
public class StreamRelayService {

    private static final Logger log = LoggerFactory.getLogger(StreamRelayService.class);

    private final CapabilityOrchestrator orchestrator;
    private final StreamSessionManager sessionManager;
    private final ObjectMapper objectMapper;
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(2, r -> {
        Thread t = new Thread(r, "jprobe-stream-relay");
        t.setDaemon(true);
        return t;
    });

    private final Map<String, ScheduledFuture<?>> relays = new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> lastSequence = new ConcurrentHashMap<>();

    public StreamRelayService(CapabilityOrchestrator orchestrator,
                              StreamSessionManager sessionManager,
                              ObjectMapper objectMapper) {
        this.orchestrator = orchestrator;
        this.sessionManager = sessionManager;
        this.objectMapper = objectMapper;
    }

    public void startWatchRelay(String instanceId, String watchSessionId, String consoleSessionId) {
        stopWatchRelay(watchSessionId);
        sessionManager.linkWatch(watchSessionId, consoleSessionId);
        AtomicLong since = lastSequence.computeIfAbsent(watchSessionId, key -> new AtomicLong(0));

        ScheduledFuture<?> future = scheduler.scheduleAtFixedRate(() -> pollAndPush(
                instanceId, watchSessionId, consoleSessionId, since), 0, 300, TimeUnit.MILLISECONDS);
        relays.put(watchSessionId, future);
        log.info("Watch relay started: watchSessionId={}, instanceId={}", watchSessionId, instanceId);
    }

    public void stopWatchRelay(String watchSessionId) {
        ScheduledFuture<?> future = relays.remove(watchSessionId);
        if (future != null) {
            future.cancel(false);
        }
        lastSequence.remove(watchSessionId);
        sessionManager.unlinkWatch(watchSessionId);
    }

    private void pollAndPush(String instanceId, String watchSessionId, String consoleSessionId, AtomicLong since) {
        try {
            CapabilityRequest request = new CapabilityRequest();
            request.setCapabilityId("method.watch");
            request.setTimeoutMs(10_000);
            ObjectNode params = objectMapper.createObjectNode();
            params.put("action", "poll");
            params.put("sessionId", watchSessionId);
            params.put("sinceSequence", since.get());
            request.setParams(params);

            CapabilityResponse response = orchestrator.invoke(instanceId, request, "stream-relay");
            if (!"ok".equals(response.getStatus()) || response.getData() == null) {
                return;
            }

            JsonNode data = objectMapper.valueToTree(response.getData());
            JsonNode events = data.get("events");
            if (events != null && events.isArray()) {
                for (JsonNode event : events) {
                    if (event.has("sequence")) {
                        since.set(Math.max(since.get(), event.get("sequence").asLong()));
                    }
                    sessionManager.sendWatchEvent(consoleSessionId, watchSessionId, event);
                }
            }
            if (data.has("active") && !data.get("active").asBoolean()) {
                sessionManager.sendMessage(consoleSessionId, Map.of(
                        "type", "watch.complete",
                        "watchSessionId", watchSessionId
                ));
                stopWatchRelay(watchSessionId);
            }
        } catch (Exception e) {
            log.debug("Watch relay poll failed for {}: {}", watchSessionId, e.getMessage());
        }
    }
}
