package com.jprobe.agent.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JvmVersionSupportTest {

    @Test
    void parseMajor_java8() {
        assertEquals(8, JvmVersionSupport.parseMajor("1.8.0_392"));
    }

    @Test
    void parseMajor_java17() {
        assertEquals(17, JvmVersionSupport.parseMajor("17.0.9"));
    }

    @Test
    void probeCompatibleFrom8To21() {
        assertTrue(JvmVersionSupport.isProbeCompatible("1.8.0_392"));
        assertTrue(JvmVersionSupport.isProbeCompatible("11.0.21"));
        assertTrue(JvmVersionSupport.isProbeCompatible("17.0.9"));
        assertTrue(JvmVersionSupport.isProbeCompatible("21.0.2"));
        assertFalse(JvmVersionSupport.isProbeCompatible("1.7.0_80"));
        assertFalse(JvmVersionSupport.isProbeCompatible("22.0.1"));
    }
}
