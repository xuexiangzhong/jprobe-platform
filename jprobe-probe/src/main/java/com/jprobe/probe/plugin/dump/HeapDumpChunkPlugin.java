package com.jprobe.probe.plugin.dump;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.dump.HeapDumpService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.core.util.Compat;
import com.jprobe.core.util.Maps;
import com.jprobe.probe.plugin.PluginParams;

public class HeapDumpChunkPlugin implements CapabilityPlugin {

    private final HeapDumpService heapDumpService = HeapDumpService.getInstance();
    private final ObjectMapper objectMapper;

    public HeapDumpChunkPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.DUMP_HEAP_CHUNK;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            String dumpId = PluginParams.text(request, "dumpId", "");
            if (Compat.isBlank(dumpId)) {
                return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "dumpId is required");
            }
            long offset = PluginParams.longValue(request, "offset", 0);
            int length = PluginParams.integer(request, "length", 512 * 1024);
            return CapabilityResponses.ok(id(), heapDumpService.readChunk(dumpId, offset, length), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
