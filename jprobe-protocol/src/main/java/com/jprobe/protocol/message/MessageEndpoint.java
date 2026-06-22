package com.jprobe.protocol.message;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 消息来源/目标组件。
 */
public enum MessageEndpoint {
    @JsonProperty("console") CONSOLE,
    @JsonProperty("server") SERVER,
    @JsonProperty("agent") AGENT,
    @JsonProperty("probe") PROBE
}
