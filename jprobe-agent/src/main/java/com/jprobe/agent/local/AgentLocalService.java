package com.jprobe.agent.local;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.jprobe.agent.AgentStartupOptions;
import com.jprobe.agent.HostAgent;
import com.jprobe.agent.executor.AgentCommandExecutor;
import com.jprobe.agent.registry.InstanceTracker;
import com.jprobe.protocol.agent.AgentRegistration;
import com.jprobe.protocol.capability.CapabilityResponse;
import com.jprobe.protocol.command.InteractionCommand;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 本地诊断服务：不依赖 Server 即可完成 JVM 发现、Attach 与能力调用。
 */
public class AgentLocalService {

    private final HostAgent hostAgent;
    private final InstanceTracker instanceTracker;
    private final AgentCommandExecutor commandExecutor;
    private final ObjectMapper objectMapper;

    public AgentLocalService(HostAgent hostAgent) {
        this.hostAgent = hostAgent;
        this.instanceTracker = hostAgent.getInstanceTracker();
        this.commandExecutor = hostAgent.getCommandExecutor();
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    public void scan() {
        hostAgent.scanOnce();
    }

    public List<Map<String, Object>> listInstances() {
        List<Map<String, Object>> views = new ArrayList<Map<String, Object>>();
        for (InstanceTracker.ManagedInstance instance : instanceTracker.listAll()) {
            AgentRegistration.InstanceInfo info = instanceTracker.toRegistration(instance);
            Map<String, Object> view = new LinkedHashMap<String, Object>();
            view.put("instanceId", info.getInstanceId());
            view.put("pid", info.getPid());
            view.put("appName", info.getAppName());
            view.put("mainClass", info.getMainClass());
            view.put("jvmVersion", info.getJvmVersion());
            view.put("status", info.getStatus());
            view.put("statusMessage", info.getStatusMessage());
            views.add(view);
        }
        return views;
    }

    public CapabilityResponse invoke(String instanceId, InteractionCommand command, JsonNode params, long timeoutMs) {
        scan();
        return commandExecutor.invoke(instanceId, command, params, timeoutMs);
    }

    public String toJson(Object value) throws Exception {
        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(value);
    }

    /**
     * 一次性本地命令：扫描 → 执行 → 输出 JSON → 退出。
     */
    public static int runOnce(AgentStartupOptions options, String[] localArgs) throws Exception {
        LocalAgentCli cli = LocalAgentCli.parse(localArgs);
        HostAgent hostAgent = new HostAgent(options);
        try {
            hostAgent.startLocalOnly();
            AgentLocalService service = new AgentLocalService(hostAgent);
            service.scan();

            switch (cli.getCommand()) {
                case LOCAL_LIST:
                    System.out.println(service.toJson(toMap(
                            "instances", service.listInstances(),
                            "total", service.listInstances().size())));
                    return 0;
                case LOCAL_INVOKE:
                    CapabilityResponse response = service.invoke(
                            cli.getInstanceId(),
                            cli.getDiagnosticCommand(),
                            cli.getParams(),
                            cli.getTimeoutMs());
                    System.out.println(service.toJson(response));
                    return "ok".equals(response.getStatus()) ? 0 : 1;
                default:
                    System.err.println("Unsupported local command: " + cli.getCommand());
                    return 1;
            }
        } finally {
            hostAgent.stop();
        }
    }

    private static Map<String, Object> toMap(Object... keysAndValues) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            map.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return map;
    }
}
