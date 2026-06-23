package com.jprobe.probe.plugin.profiler;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.profiler.ProfilerService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

public class ProfilerStartPlugin implements CapabilityPlugin {

    private final ProfilerService profilerService = ProfilerService.getInstance();
    private final ObjectMapper objectMapper;

    public ProfilerStartPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.PROFILER_START;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            String event = PluginParams.text(request, "event", "cpu");
            String interval = PluginParams.text(request, "interval", "10ms");
            return CapabilityResponses.ok(id(), profilerService.start(event, interval), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
