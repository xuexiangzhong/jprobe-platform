package com.jprobe.probe.plugin.logger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.capability.SecurityLevel;
import com.jprobe.core.logger.LoggerService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

public class LoggerSetLevelPlugin implements CapabilityPlugin {

    private final LoggerService loggerService = new LoggerService();
    private final ObjectMapper objectMapper;

    public LoggerSetLevelPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.LOGGER_SET_LEVEL;
    }

    @Override
    public SecurityLevel securityLevel() {
        return SecurityLevel.L1_OBSERVE;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            String loggerName = PluginParams.text(request, "loggerName", "");
            String level = PluginParams.text(request, "level", "");
            return CapabilityResponses.ok(id(), loggerService.setLevel(loggerName, level), objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
