package com.jprobe.core.capability;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.capability.CapabilityResponse;

/**
 * Capability 响应构建工具。
 */
public final class CapabilityResponses {

    private CapabilityResponses() {
    }

    public static CapabilityResponse ok(String capabilityId, Object data, ObjectMapper mapper) {
        CapabilityResponse response = new CapabilityResponse();
        response.setCapabilityId(capabilityId);
        response.setStatus("ok");
        response.setData(mapper.valueToTree(data));
        return response;
    }

    public static CapabilityResponse error(String capabilityId, String code, String message) {
        CapabilityResponse response = new CapabilityResponse();
        response.setCapabilityId(capabilityId);
        response.setStatus("error");
        response.setErrorCode(code);
        response.setErrorMessage(message);
        return response;
    }

    public static CapabilityResponse ok(String capabilityId, JsonNode data) {
        CapabilityResponse response = new CapabilityResponse();
        response.setCapabilityId(capabilityId);
        response.setStatus("ok");
        response.setData(data);
        return response;
    }
}
