package com.jprobe.probe.plugin.thread;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.jvm.ThreadService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

public class StackCurrentPlugin implements CapabilityPlugin {

    private final ThreadService threadService = new ThreadService();
    private final ObjectMapper objectMapper;

    public StackCurrentPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.STACK_CURRENT;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            long threadId = PluginParams.longValue(request, "threadId", 0);
            int maxDepth = PluginParams.integer(request, "maxDepth", 256);
            return CapabilityResponses.ok(id(),
                    threadService.currentStack(threadId, maxDepth),
                    objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
