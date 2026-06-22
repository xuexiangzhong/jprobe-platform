package com.jprobe.core.capability;

import com.jprobe.protocol.capability.CapabilityRequest;
import com.jprobe.protocol.capability.CapabilityResponse;

import java.util.stream.Stream;

/**
 * Capability 插件 SPI。
 * 每个 Arthas 能力域实现一个或多个插件，注册到 {@link CapabilityRegistry}。
 */
public interface CapabilityPlugin {

    /**
     * 能力 ID，如 {@code thread.list}。
     */
    String id();

    /**
     * 一次性执行（sync 模式）。
     */
    CapabilityResponse execute(CapabilityRequest request, CapabilityContext context);

    /**
     * 流式执行（stream 模式），默认不支持。
     */
    default Stream<CapabilityEvent> stream(CapabilityRequest request, CapabilityContext context) {
        throw new UnsupportedOperationException("Streaming not supported: " + id());
    }

    default boolean supportsStreaming() {
        return false;
    }

    default SecurityLevel securityLevel() {
        return SecurityLevel.L0_READ_ONLY;
    }
}
