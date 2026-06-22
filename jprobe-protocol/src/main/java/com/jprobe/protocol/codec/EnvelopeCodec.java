package com.jprobe.protocol.codec;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.jprobe.protocol.message.Envelope;

/**
 * Envelope JSON 编解码器。
 */
public class EnvelopeCodec {

    private final ObjectMapper objectMapper;

    public EnvelopeCodec() {
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    public EnvelopeCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String encode(Envelope envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (Exception e) {
            throw new ProtocolCodecException("Failed to encode envelope", e);
        }
    }

    public Envelope decode(String json) {
        try {
            return objectMapper.readValue(json, Envelope.class);
        } catch (Exception e) {
            throw new ProtocolCodecException("Failed to decode envelope", e);
        }
    }

    public ObjectMapper getObjectMapper() {
        return objectMapper;
    }
}
