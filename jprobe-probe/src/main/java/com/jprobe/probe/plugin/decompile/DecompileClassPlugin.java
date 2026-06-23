package com.jprobe.probe.plugin.decompile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.decompile.DecompileService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.core.util.Compat;
import com.jprobe.core.util.Maps;
import com.jprobe.probe.plugin.PluginParams;

public class DecompileClassPlugin implements CapabilityPlugin {

    private final DecompileService decompileService = new DecompileService();
    private final ObjectMapper objectMapper;

    public DecompileClassPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.DECOMPILE_CLASS;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            String className = PluginParams.text(request, "className", "");
            if (Compat.isBlank(className)) {
                return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "className is required");
            }
            return CapabilityResponses.ok(id(),
                    decompileService.decompile(context.getInstrumentation(), className), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
