package com.jprobe.probe.plugin.dump;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.dump.HeapDumpService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

public class HeapDumpPlugin implements CapabilityPlugin {

    private final HeapDumpService heapDumpService = HeapDumpService.getInstance();
    private final ObjectMapper objectMapper;

    public HeapDumpPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.DUMP_HEAP;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            boolean live = PluginParams.bool(request, "live", true);
            return CapabilityResponses.ok(id(), heapDumpService.createDump(live), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
