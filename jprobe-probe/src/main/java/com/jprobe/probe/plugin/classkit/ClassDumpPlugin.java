package com.jprobe.probe.plugin.classkit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.capability.SecurityLevel;
import com.jprobe.core.classkit.ClassDumpService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

public class ClassDumpPlugin implements CapabilityPlugin {

    private final ClassDumpService classDumpService = new ClassDumpService();
    private final ObjectMapper objectMapper;

    public ClassDumpPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.CLASS_DUMP;
    }

    @Override
    public SecurityLevel securityLevel() {
        return SecurityLevel.L1_OBSERVE;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            String className = PluginParams.text(request, "className", "");
            return CapabilityResponses.ok(id(),
                    classDumpService.dumpClass(context.getInstrumentation(), className),
                    objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
