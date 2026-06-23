package com.jprobe.probe.plugin.classkit;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.classkit.ClassMethodService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.core.util.Compat;
import com.jprobe.core.util.Maps;
import com.jprobe.probe.plugin.PluginParams;

import java.util.List;
import java.util.Map;

public class ClassMethodPlugin implements CapabilityPlugin {

    private final ClassMethodService classMethodService = new ClassMethodService();
    private final ObjectMapper objectMapper;

    public ClassMethodPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.CLASS_METHOD;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            String className = PluginParams.text(request, "className", "");
            if (Compat.isBlank(className)) {
                return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "className is required");
            }
            List<Map<String, Object>> methods = classMethodService.listMethods(context.getInstrumentation(), className);
            return CapabilityResponses.ok(id(), Maps.of("className", className, "methods", methods), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
