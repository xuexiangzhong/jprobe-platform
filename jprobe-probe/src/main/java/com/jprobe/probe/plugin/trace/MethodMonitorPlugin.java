package com.jprobe.probe.plugin.trace;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.capability.SecurityLevel;
import com.jprobe.core.instrumentation.MonitorService;
import com.jprobe.core.util.Compat;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

/**
 * method.monitor：start / stop / poll。
 */
public class MethodMonitorPlugin implements CapabilityPlugin {

    private final ObjectMapper objectMapper;

    public MethodMonitorPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.METHOD_MONITOR;
    }

    @Override
    public SecurityLevel securityLevel() {
        return SecurityLevel.L1_OBSERVE;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            MonitorService monitorService = MonitorService.getInstance();
            monitorService.bind(context.getInstrumentation());

            String action = PluginParams.text(request, "action", "start");
            if ("start".equals(action)) {
                return CapabilityResponses.ok(id(), monitorService.start(
                        PluginParams.text(request, "classPattern", PluginParams.text(request, "className", "*")),
                        PluginParams.text(request, "methodPattern", PluginParams.text(request, "methodName", "*"))
                ), objectMapper);
            }
            if ("stop".equals(action)) {
                String sessionId = PluginParams.text(request, "sessionId", "");
                if (Compat.isBlank(sessionId)) {
                    return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "sessionId is required");
                }
                return CapabilityResponses.ok(id(), monitorService.stop(sessionId), objectMapper);
            }
            if ("poll".equals(action)) {
                String sessionId = PluginParams.text(request, "sessionId", "");
                if (Compat.isBlank(sessionId)) {
                    return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "sessionId is required");
                }
                return CapabilityResponses.ok(id(), monitorService.poll(
                        sessionId,
                        PluginParams.bool(request, "reset", true)
                ), objectMapper);
            }
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "Unknown action: " + action);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
