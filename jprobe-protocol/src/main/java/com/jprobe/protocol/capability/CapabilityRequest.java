package com.jprobe.protocol.capability;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Capability 调用请求载荷。
 */
public class CapabilityRequest {

    private String capabilityId;
    private InvokeMode mode;
    private JsonNode params;
    private long timeoutMs;

    public String getCapabilityId() {
        return capabilityId;
    }

    public void setCapabilityId(String capabilityId) {
        this.capabilityId = capabilityId;
    }

    public InvokeMode getMode() {
        return mode;
    }

    public void setMode(InvokeMode mode) {
        this.mode = mode;
    }

    public JsonNode getParams() {
        return params;
    }

    public void setParams(JsonNode params) {
        this.params = params;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    public void setTimeoutMs(long timeoutMs) {
        this.timeoutMs = timeoutMs;
    }
}
