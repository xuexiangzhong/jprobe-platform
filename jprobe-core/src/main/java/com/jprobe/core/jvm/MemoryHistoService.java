package com.jprobe.core.jvm;

import com.jprobe.core.util.Maps;

import javax.management.MBeanServer;
import javax.management.ObjectName;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 类实例直方图（HotSpot DiagnosticCommand gcClassHistogram，对标 jmap -histo）。
 */
public class MemoryHistoService {

    private static final Pattern LINE = Pattern.compile(
            "^\\s*(\\d+):\\s+(\\d+)\\s+(\\d+)\\s+(.+)$");

    public Map<String, Object> collectHistogram(int limit) {
        int topN = Math.min(Math.max(limit, 1), 500);
        try {
            MBeanServer server = ManagementFactory.getPlatformMBeanServer();
            ObjectName name = new ObjectName("com.sun.management:type=DiagnosticCommand");
            if (!server.isRegistered(name)) {
                return unsupported("DiagnosticCommand MBean not available");
            }
            String[] output = (String[]) server.invoke(
                    name,
                    "gcClassHistogram",
                    new Object[]{new String[]{"-all"}},
                    new String[]{String[].class.getName()});
            return parseHistogram(String.join("\n", output), topN);
        } catch (Exception e) {
            return unsupported(e.getMessage());
        }
    }

    private Map<String, Object> parseHistogram(String text, int limit) {
        List<Map<String, Object>> entries = new ArrayList<>();
        for (String line : text.split("\n")) {
            Matcher m = LINE.matcher(line.trim());
            if (!m.matches()) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("rank", Integer.parseInt(m.group(1)));
            row.put("instances", Long.parseLong(m.group(2)));
            row.put("bytes", Long.parseLong(m.group(3)));
            row.put("className", m.group(4).trim());
            entries.add(row);
            if (entries.size() >= limit) {
                break;
            }
        }
        return Maps.of(
                "entries", entries,
                "count", entries.size(),
                "supported", true
        );
    }

    private Map<String, Object> unsupported(String reason) {
        return Maps.of(
                "entries", Collections.<Map<String, Object>>emptyList(),
                "count", 0,
                "supported", false,
                "message", reason == null ? "unsupported" : reason
        );
    }
}
