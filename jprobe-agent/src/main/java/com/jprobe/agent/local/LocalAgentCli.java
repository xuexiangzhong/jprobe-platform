package com.jprobe.agent.local;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jprobe.protocol.command.InteractionCommand;

/**
 * Agent 本地 CLI 参数解析（{@link InteractionCommand#LOCAL_LIST} / {@link InteractionCommand#LOCAL_INVOKE}）。
 */
public final class LocalAgentCli {

    private final InteractionCommand command;
    private final String instanceId;
    private final InteractionCommand diagnosticCommand;
    private final JsonNode params;
    private final long timeoutMs;

    private LocalAgentCli(InteractionCommand command, String instanceId,
                          InteractionCommand diagnosticCommand, JsonNode params, long timeoutMs) {
        this.command = command;
        this.instanceId = instanceId;
        this.diagnosticCommand = diagnosticCommand;
        this.params = params;
        this.timeoutMs = timeoutMs;
    }

    public InteractionCommand getCommand() {
        return command;
    }

    public String getInstanceId() {
        return instanceId;
    }

    public InteractionCommand getDiagnosticCommand() {
        return diagnosticCommand;
    }

    public JsonNode getParams() {
        return params;
    }

    public long getTimeoutMs() {
        return timeoutMs;
    }

    public static LocalAgentCli parse(String[] args) {
        if (args.length == 0 || "--help".equals(args[0]) || "-h".equals(args[0])) {
            printUsage();
            System.exit(0);
        }

        InteractionCommand command = InteractionCommand.ofCode(args[0])
                .orElseThrow(() -> new IllegalArgumentException("Unknown local command: " + args[0]));

        if (command == InteractionCommand.LOCAL_LIST) {
            return new LocalAgentCli(command, null, null, null, 30_000L);
        }

        if (command == InteractionCommand.LOCAL_INVOKE) {
            String instanceId = null;
            InteractionCommand diagnostic = InteractionCommand.JVM_INFO;
            String paramsJson = "{}";
            long timeoutMs = 30_000L;

            for (int i = 1; i < args.length; i++) {
                String arg = args[i];
                if ("--instance".equals(arg) || "-i".equals(arg)) {
                    instanceId = requireValue(args, ++i, arg);
                } else if ("--capability".equals(arg) || "-c".equals(arg)) {
                    String cap = requireValue(args, ++i, arg);
                    diagnostic = InteractionCommand.diagnostic(cap)
                            .orElseThrow(() -> new IllegalArgumentException("Unknown capability: " + cap));
                } else if ("--params".equals(arg) || "-P".equals(arg)) {
                    paramsJson = requireValue(args, ++i, arg);
                } else if ("--timeout".equals(arg) || "-t".equals(arg)) {
                    timeoutMs = Long.parseLong(requireValue(args, ++i, arg));
                } else {
                    throw new IllegalArgumentException("Unknown option: " + arg);
                }
            }

            if (instanceId == null || instanceId.trim().isEmpty()) {
                throw new IllegalArgumentException("--instance is required for local.invoke");
            }

            JsonNode params;
            try {
                params = new ObjectMapper().readTree(paramsJson);
            } catch (Exception e) {
                throw new IllegalArgumentException("Invalid --params JSON: " + paramsJson);
            }
            return new LocalAgentCli(command, instanceId, diagnostic, params, timeoutMs);
        }

        throw new IllegalArgumentException("Unsupported local command: " + command.getCode());
    }

    private static String requireValue(String[] args, int index, String flag) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + flag);
        }
        return args[index];
    }

    public static void printUsage() {
        System.out.println("JProbe Agent — 本地单机排查（无需 Server）\n");
        System.out.println("Usage:");
        System.out.println("  java -jar jprobe-agent.jar local " + InteractionCommand.LOCAL_LIST.getCode());
        System.out.println("  java -jar jprobe-agent.jar local " + InteractionCommand.LOCAL_INVOKE.getCode()
                + " -i <instanceId> -c <capability> [-P '{}'] [-t 30000]\n");
        System.out.println("Examples:");
        System.out.println("  java -jar jprobe-agent.jar local local.list");
        System.out.println("  java -jar jprobe-agent.jar local local.invoke -i inst-host-1234 -c jvm.info");
        System.out.println("\n常用 capability 见 InteractionCommand 枚举（jprobe-protocol 模块）。");
    }
}
