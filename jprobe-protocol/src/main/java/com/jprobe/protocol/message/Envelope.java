package com.jprobe.protocol.message;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 统一 WebSocket 消息信封。
 *
 * @see <a href="file:../../../../../../../../docs/architecture/protocol.md">protocol.md</a>
 */
public class Envelope {

    private String version;
    private MessageType type;
    private String id;
    private String correlationId;
    private long timestamp;
    private MessageEndpoint source;
    private MessageEndpoint target;
    private RouteInfo route;
    private JsonNode payload;

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public MessageType getType() {
        return type;
    }

    public void setType(MessageType type) {
        this.type = type;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(String correlationId) {
        this.correlationId = correlationId;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public MessageEndpoint getSource() {
        return source;
    }

    public void setSource(MessageEndpoint source) {
        this.source = source;
    }

    public MessageEndpoint getTarget() {
        return target;
    }

    public void setTarget(MessageEndpoint target) {
        this.target = target;
    }

    public RouteInfo getRoute() {
        return route;
    }

    public void setRoute(RouteInfo route) {
        this.route = route;
    }

    public JsonNode getPayload() {
        return payload;
    }

    public void setPayload(JsonNode payload) {
        this.payload = payload;
    }
}
