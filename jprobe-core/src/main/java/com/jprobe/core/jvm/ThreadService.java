package com.jprobe.core.jvm;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 线程诊断服务。
 */
public class ThreadService {

    private final ThreadMXBean threadMxBean = ManagementFactory.getThreadMXBean();

    public List<Map<String, Object>> listThreads() {
        return listThreads(false, 8);
    }

    public List<Map<String, Object>> listThreads(boolean includeStackTrace, int maxStackDepth) {
        long[] threadIds = threadMxBean.getAllThreadIds();
        ThreadInfo[] infos = threadMxBean.getThreadInfo(threadIds, includeStackTrace ? maxStackDepth : 0);
        List<Map<String, Object>> threads = new ArrayList<>();

        for (ThreadInfo info : infos) {
            if (info == null) {
                continue;
            }
            Map<String, Object> thread = new LinkedHashMap<>();
            thread.put("id", info.getThreadId());
            thread.put("name", info.getThreadName());
            thread.put("state", info.getThreadState().name());
            thread.put("blockedCount", info.getBlockedCount());
            thread.put("waitedCount", info.getWaitedCount());
            if (includeStackTrace) {
                thread.put("stackTrace", formatStackTrace(info.getStackTrace()));
            }
            threads.add(thread);
        }
        return threads;
    }

    private List<String> formatStackTrace(StackTraceElement[] stackTrace) {
        List<String> lines = new ArrayList<>();
        if (stackTrace == null) {
            return lines;
        }
        for (StackTraceElement element : stackTrace) {
            lines.add(element.toString());
        }
        return lines;
    }
}
