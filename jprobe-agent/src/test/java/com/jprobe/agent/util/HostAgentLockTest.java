package com.jprobe.agent.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;

class HostAgentLockTest {

    @Test
    void currentProcessIsNotForeignHostAgent() {
        assertFalse(HostAgentLock.isHostAgentAlive(String.valueOf(Integer.MAX_VALUE)));
    }
}
