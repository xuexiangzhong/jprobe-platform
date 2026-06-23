package com.jprobe.core.jvm;

import com.jprobe.core.util.Compat;
import com.jprobe.core.util.Maps;

import java.lang.management.ManagementFactory;
import java.lang.management.RuntimeMXBean;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/**
 * 环境变量与 JVM 启动参数。
 */
public class EnvService {

    public Map<String, Object> listSysProps(String keyPattern) {
        Properties props = System.getProperties();
        Map<String, String> result = new TreeMap<>();
        for (String key : props.stringPropertyNames()) {
            if (matches(key, keyPattern)) {
                result.put(key, props.getProperty(key));
            }
        }
        return Maps.of("properties", result, "count", result.size());
    }

    public Map<String, Object> listSysEnv(String keyPattern) {
        Map<String, String> env = System.getenv();
        Map<String, String> result = new TreeMap<>();
        env.forEach((k, v) -> {
            if (matches(k, keyPattern)) {
                result.put(k, v);
            }
        });
        return Maps.of("env", result, "count", result.size());
    }

    public Map<String, Object> listVmOptions() {
        RuntimeMXBean runtime = ManagementFactory.getRuntimeMXBean();
        return Maps.of(
                "options", runtime.getInputArguments(),
                "count", runtime.getInputArguments().size()
        );
    }

    private boolean matches(String key, String pattern) {
        if (Compat.isBlank(pattern)) {
            return true;
        }
        if (pattern.contains("*")) {
            return key.matches(pattern.replace(".", "\\.").replace("*", ".*"));
        }
        return key.contains(pattern);
    }
}
