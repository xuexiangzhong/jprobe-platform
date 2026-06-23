package com.jprobe.probe.plugin.trace;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.capability.SecurityLevel;
import com.jprobe.core.instrumentation.WatchService;
import com.jprobe.core.util.Compat;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

/**
 * method.watch：start / stop / poll。
 */
public class MethodWatchPlugin implements CapabilityPlugin {

    private final ObjectMapper objectMapper;

    public MethodWatchPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.METHOD_WATCH;
    }

    @Override
    public SecurityLevel securityLevel() {
        return SecurityLevel.L1_OBSERVE;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            WatchService watchService = WatchService.getInstance();
            watchService.bind(context.getInstrumentation());

            String action = PluginParams.text(request, "action", "start");
            if ("start".equals(action)) {
                return CapabilityResponses.ok(id(), watchService.start(
                        PluginParams.text(request, "classPattern", PluginParams.text(request, "className", "*")),
                        PluginParams.text(request, "methodPattern", PluginParams.text(request, "methodName", "*")),
                        PluginParams.bool(request, "includeParams", true),
                        PluginParams.bool(request, "includeReturn", true),
                        PluginParams.bool(request, "includeCost", true),
                        PluginParams.longValue(request, "minCostMs", 0)
                ), objectMapper);
            }
            if ("stop".equals(action)) {
                String sessionId = PluginParams.text(request, "sessionId", "");
                if (Compat.isBlank(sessionId)) {
                    return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "sessionId is required");
                }
                return CapabilityResponses.ok(id(), watchService.stop(sessionId), objectMapper);
            }
            if ("poll".equals(action)) {
                String sessionId = PluginParams.text(request, "sessionId", "");
                if (Compat.isBlank(sessionId)) {
                    return CapabilityResponses.error(id(), "CAPABILITY_FAILED", "sessionId is required");
                }
                return CapabilityResponses.ok(id(), watchService.poll(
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
