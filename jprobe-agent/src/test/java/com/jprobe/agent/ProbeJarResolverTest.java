package com.jprobe.agent;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProbeJarResolverTest {

    @Test
    void rejectHostAgentJarForAttach() {
        Path agentJar = Paths.get("target/jprobe-agent-1.0.0-SNAPSHOT.jar");
        if (!agentJar.toFile().isFile()) {
            return;
        }
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> ProbeJarResolver.validateProbeJar(agentJar.toAbsolutePath()));
        assertTrue(ex.getMessage().contains("Host Agent") || ex.getMessage().contains("Agent-Class"));
    }
}
