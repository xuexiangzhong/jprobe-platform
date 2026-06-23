package com.jprobe.agent.registry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlatformJvmFilterTest {

    @Test
    void skipSpringBootServerJarLauncher() {
        assertTrue(PlatformJvmFilter.shouldSkipCommand(
                "org.springframework.boot.loader.JarLauncher "
                        + "/Users/flysword/work/java/jprobe-platform/jprobe-server/target/jprobe-server-1.0.0-SNAPSHOT.jar"));
    }

    @Test
    void skipHostAgentJar() {
        assertTrue(PlatformJvmFilter.shouldSkipCommand(
                "java -jar /opt/jprobe/jprobe-agent-1.0.0-SNAPSHOT.jar --server 127.0.0.1:9092"));
    }

    @Test
    void allowBusinessApp() {
        assertFalse(PlatformJvmFilter.shouldSkip(
                "com.shebao.zhaopin.zjob.ServiceApplication",
                "com.shebao.zhaopin.zjob.ServiceApplication"));
    }
}
