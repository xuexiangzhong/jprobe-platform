package com.jprobe.protocol.command;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InteractionCommandTest {

    @Test
    void resolvesAgentUplinkByCode() {
        assertEquals(InteractionCommand.AGENT_REGISTER,
                InteractionCommand.agentAction("register").get());
        assertEquals(InteractionCommand.AGENT_HEARTBEAT,
                InteractionCommand.agentAction("heartbeat").get());
    }

    @Test
    void resolvesDiagnosticByCapabilityId() {
        assertEquals(InteractionCommand.JVM_INFO,
                InteractionCommand.diagnostic("jvm.info").get());
        assertTrue(InteractionCommand.JVM_INFO.isDiagnostic());
    }

    @Test
    void agentActionRejectsDiagnosticCode() {
        assertFalse(InteractionCommand.agentAction("jvm.info").isPresent());
    }

    @Test
    void listsDiagnosticsByChannel() {
        assertFalse(InteractionCommands.diagnostics().isEmpty());
        assertTrue(InteractionCommands.diagnostics().stream().allMatch(InteractionCommand::isDiagnostic));
    }
}
