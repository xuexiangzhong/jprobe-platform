package com.jprobe.protocol.message;

import com.fasterxml.jackson.databind.JsonNode;
import com.jprobe.protocol.ProtocolVersion;

import java.util.UUID;

/**
 * Envelope 构建工具。
 */
public final class EnvelopeBuilder {

    private EnvelopeBuilder() {
    }

    public static Envelope of(MessageType type, MessageEndpoint source, MessageEndpoint target, JsonNode payload) {
        Envelope envelope = new Envelope();
        envelope.setVersion(ProtocolVersion.CURRENT);
        envelope.setType(type);
        envelope.setId(UUID.randomUUID().toString());
        envelope.setTimestamp(System.currentTimeMillis());
        envelope.setSource(source);
        envelope.setTarget(target);
        envelope.setPayload(payload);
        return envelope;
    }

    public static Envelope response(Envelope request, MessageEndpoint source, JsonNode payload) {
        Envelope envelope = of(MessageType.RESPONSE, source, request.getSource(), payload);
        envelope.setCorrelationId(request.getId());
        envelope.setRoute(request.getRoute());
        return envelope;
    }

    public static Envelope error(Envelope request, MessageEndpoint source, JsonNode payload) {
        Envelope envelope = of(MessageType.ERROR, source, request.getSource(), payload);
        envelope.setCorrelationId(request.getId());
        envelope.setRoute(request.getRoute());
        return envelope;
    }

    public static Envelope pong(Envelope ping) {
        Envelope envelope = of(MessageType.PONG, ping.getTarget(), ping.getSource(), null);
        envelope.setCorrelationId(ping.getId());
        return envelope;
    }
}
