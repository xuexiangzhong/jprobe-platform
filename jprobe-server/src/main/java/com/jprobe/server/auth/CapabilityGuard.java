package com.jprobe.server.auth;

import org.springframework.stereotype.Service;

import java.util.Set;

@Service
public class CapabilityGuard {

    private static final Set<String> L1_CAPABILITIES = Set.of(
            "method.watch",
            "method.trace",
            "method.monitor",
            "profiler.start",
            "profiler.stop",
            "dump.heap",
            "dump.heap.download",
            "dump.heap.chunk",
            "logger.setLevel",
            "class.dump",
            "stack.current",
            "timetunnel.record",
            "timetunnel.replay",
            "timetunnel.search"
    );

    private final JProbeServerProperties properties;

    public CapabilityGuard(JProbeServerProperties properties) {
        this.properties = properties;
    }

    public void checkAllowed(String capabilityId) {
        if (isL2(capabilityId)) {
            if (!properties.isAllowL2()) {
                throw new CapabilityDeniedException(
                        "Capability " + capabilityId + " is L2 and disabled by server policy");
            }
            return;
        }
        if (isL1(capabilityId) && !properties.isAllowL1()) {
            throw new CapabilityDeniedException(
                    "Capability " + capabilityId + " is L1 and disabled by server policy");
        }
    }

    private boolean isL1(String capabilityId) {
        return L1_CAPABILITIES.contains(capabilityId);
    }

    private boolean isL2(String capabilityId) {
        return properties.getL2Capabilities().contains(capabilityId);
    }

    public static class CapabilityDeniedException extends RuntimeException {
        public CapabilityDeniedException(String message) {
            super(message);
        }
    }
}
