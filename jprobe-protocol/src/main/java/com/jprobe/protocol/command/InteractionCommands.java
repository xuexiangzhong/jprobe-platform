package com.jprobe.protocol.command;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

/**
 * {@link InteractionCommand} 查询与文档辅助。
 */
public final class InteractionCommands {

    private InteractionCommands() {
    }

    public static List<InteractionCommand> byChannel(InteractionChannel channel) {
        return Arrays.stream(InteractionCommand.values())
                .filter(c -> c.getChannel() == channel)
                .collect(Collectors.toList());
    }

    public static List<InteractionCommand> diagnostics() {
        return byChannel(InteractionChannel.DIAGNOSTIC).stream()
                .filter(InteractionCommand::isDiagnostic)
                .collect(Collectors.toList());
    }

    public static List<InteractionCommand> agentUplink() {
        return Arrays.asList(InteractionCommand.AGENT_REGISTER, InteractionCommand.AGENT_HEARTBEAT);
    }

    public static List<InteractionCommand> consoleWebSocket() {
        return byChannel(InteractionChannel.CONSOLE_WS);
    }

    public static List<InteractionCommand> restApis() {
        return byChannel(InteractionChannel.REST);
    }
}
