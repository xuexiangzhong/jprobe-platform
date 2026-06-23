package com.jprobe.probe.plugin.jvm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.jvm.MemoryHistoService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

public class MemoryHistoPlugin implements CapabilityPlugin {

    private final MemoryHistoService histoService = new MemoryHistoService();
    private final ObjectMapper objectMapper;

    public MemoryHistoPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.MEMORY_HISTO;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            int limit = PluginParams.integer(request, "limit", 50);
            return CapabilityResponses.ok(id(), histoService.collectHistogram(limit), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
