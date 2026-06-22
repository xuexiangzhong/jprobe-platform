package com.jprobe.protocol.capability;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Capability 调用模式。
 */
public enum InvokeMode {
    @JsonProperty("sync") SYNC,
    @JsonProperty("stream") STREAM
}
