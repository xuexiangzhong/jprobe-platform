package com.jprobe.probe.plugin.thread;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.jvm.ThreadService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;

import java.util.Map;

/**
 * thread.list 能力插件。
 */
public class ThreadListPlugin implements CapabilityPlugin {

    private final ThreadService threadService = new ThreadService();
    private final ObjectMapper objectMapper;

    public ThreadListPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.THREAD_LIST;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            boolean includeStack = false;
            int maxDepth = 8;
            if (request.getParams() != null) {
                if (request.getParams().has("includeStackTrace")) {
                    includeStack = request.getParams().get("includeStackTrace").asBoolean(false);
                }
                if (request.getParams().has("maxStackDepth")) {
                    maxDepth = request.getParams().get("maxStackDepth").asInt(8);
                }
            }
            return CapabilityResponses.ok(id(),
                    Map.of("threads", threadService.listThreads(includeStack, maxDepth)),
                    objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
