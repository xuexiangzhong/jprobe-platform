package com.jprobe.probe.plugin.thread;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.jvm.ThreadService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.core.util.Compat;
import com.jprobe.core.util.Maps;
import com.jprobe.probe.plugin.PluginParams;

import java.util.Map;

public class ThreadStackPlugin implements CapabilityPlugin {

    private final ThreadService threadService = new ThreadService();
    private final ObjectMapper objectMapper;

    public ThreadStackPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.THREAD_STACK;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            long threadId = PluginParams.longValue(request, "threadId", -1);
            if (threadId < 0) {
                return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "threadId is required");
            }
            int maxDepth = PluginParams.integer(request, "maxStackDepth", 32);
            Map<String, Object> thread = threadService.getThreadStack(threadId, maxDepth);
            return CapabilityResponses.ok(id(), Maps.of("thread", thread), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
