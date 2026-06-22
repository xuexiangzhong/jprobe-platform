package com.jprobe.core.capability;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 流式 Capability 事件。
 */
public class CapabilityEvent {

    private String eventType;
    private long sequence;
    private JsonNode data;

    public CapabilityEvent() {
    }

    public CapabilityEvent(String eventType, long sequence, JsonNode data) {
        this.eventType = eventType;
        this.sequence = sequence;
        this.data = data;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public long getSequence() {
        return sequence;
    }

    public void setSequence(long sequence) {
        this.sequence = sequence;
    }

    public JsonNode getData() {
        return data;
    }

    public void setData(JsonNode data) {
        this.data = data;
    }
}
