package com.jprobe.protocol.message;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * WebSocket 消息类型。
 */
public enum MessageType {
    @JsonProperty("request") REQUEST,
    @JsonProperty("response") RESPONSE,
    @JsonProperty("event") EVENT,
    @JsonProperty("error") ERROR,
    @JsonProperty("ack") ACK,
    @JsonProperty("ping") PING,
    @JsonProperty("pong") PONG,
    @JsonProperty("file_chunk") FILE_CHUNK
}
