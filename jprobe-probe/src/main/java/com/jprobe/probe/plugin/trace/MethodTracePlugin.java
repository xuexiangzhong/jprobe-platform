package com.jprobe.probe.plugin.trace;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.capability.SecurityLevel;
import com.jprobe.core.instrumentation.TraceService;
import com.jprobe.core.util.Compat;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

/**
 * method.trace：start / stop / poll。
 */
public class MethodTracePlugin implements CapabilityPlugin {

    private final ObjectMapper objectMapper;

    public MethodTracePlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.METHOD_TRACE;
    }

    @Override
    public SecurityLevel securityLevel() {
        return SecurityLevel.L1_OBSERVE;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            TraceService traceService = TraceService.getInstance();
            traceService.bind(context.getInstrumentation());

            String action = PluginParams.text(request, "action", "start");
            if ("start".equals(action)) {
                return CapabilityResponses.ok(id(), traceService.start(
                        PluginParams.text(request, "classPattern", PluginParams.text(request, "className", "")),
                        PluginParams.text(request, "methodPattern", PluginParams.text(request, "methodName", "*")),
                        PluginParams.integer(request, "maxDepth", 8)
                ), objectMapper);
            }
            if ("stop".equals(action)) {
                String sessionId = PluginParams.text(request, "sessionId", "");
                if (Compat.isBlank(sessionId)) {
                    return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "sessionId is required");
                }
                return CapabilityResponses.ok(id(), traceService.stop(sessionId), objectMapper);
            }
            if ("poll".equals(action)) {
                String sessionId = PluginParams.text(request, "sessionId", "");
                if (Compat.isBlank(sessionId)) {
                    return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "sessionId is required");
                }
                return CapabilityResponses.ok(id(), traceService.poll(
                        sessionId,
                        PluginParams.longValue(request, "sinceSequence", 0)
                ), objectMapper);
            }
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "Unknown action: " + action);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
