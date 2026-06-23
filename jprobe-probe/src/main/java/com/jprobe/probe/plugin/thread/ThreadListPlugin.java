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

import java.util.List;
import java.util.Map;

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
            boolean includeStack = PluginParams.bool(request, "includeStackTrace", false);
            int maxDepth = PluginParams.integer(request, "maxStackDepth", 8);
            String state = PluginParams.text(request, "state", "");
            List<Map<String, Object>> threads = threadService.listThreads(includeStack, maxDepth, state);
            return CapabilityResponses.ok(id(), Maps.of("threads", threads, "count", threads.size()), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
