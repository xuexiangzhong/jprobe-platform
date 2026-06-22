package com.jprobe.core.capability;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;

/**
 * Capability 调度执行器。
 */
public class CapabilityExecutor {

    private final CapabilityRegistry registry;
    private final CapabilityContext context;
    private final ObjectMapper objectMapper;

    public CapabilityExecutor(CapabilityRegistry registry, CapabilityContext context, ObjectMapper objectMapper) {
        this.registry = registry;
        this.context = context;
        this.objectMapper = objectMapper;
    }

    public CapabilityResponse execute(CapabilityRequest request) {
        return registry.find(request.getCapabilityId())
                .map(plugin -> plugin.execute(request, context))
                .orElseGet(() -> errorResponse(request.getCapabilityId(), "CAPABILITY_NOT_FOUND",
                        "Unknown capability: " + request.getCapabilityId()));
    }

    public CapabilityResponse execute(String capabilityId, JsonNode params) {
        CapabilityRequest request = new CapabilityRequest();
        request.setCapabilityId(capabilityId);
        request.setParams(params);
        request.setTimeoutMs(30_000);
        return execute(request);
    }

    private CapabilityResponse errorResponse(String capabilityId, String code, String message) {
        CapabilityResponse response = new CapabilityResponse();
        response.setCapabilityId(capabilityId);
        response.setStatus("error");
        response.setErrorCode(code);
        response.setErrorMessage(message);
        return response;
    }

    public ObjectMapper getObjectMapper() {
        return objectMapper;
    }
}
