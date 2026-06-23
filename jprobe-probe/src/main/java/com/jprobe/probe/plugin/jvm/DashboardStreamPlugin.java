package com.jprobe.probe.plugin.jvm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.core.capability.CapabilityContext;
import com.jprobe.core.capability.CapabilityPlugin;
import com.jprobe.core.capability.CapabilityResponses;
import com.jprobe.core.jvm.DashboardService;
import com.jprobe.protocol.capability.CapabilityIds;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.probe.plugin.PluginParams;

public class DashboardStreamPlugin implements CapabilityPlugin {

    private final DashboardService dashboardService = new DashboardService();
    private final ObjectMapper objectMapper;

    public DashboardStreamPlugin(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public String id() {
        return CapabilityIds.DASHBOARD_STREAM;
    }

    @Override
    public CapabilityResponse execute(CapabilityRequest request, CapabilityContext context) {
        try {
            int intervalMs = PluginParams.integer(request, "intervalMs", 1000);
            int count = PluginParams.integer(request, "count", 5);
            return CapabilityResponses.ok(id(),
                    dashboardService.collectStream(intervalMs, count),
                    objectMapper);
        } catch (Exception e) {
            return CapabilityResponses.error(id(), "CAPABILITY_FAILED", e.getMessage());
        }
    }
}
