package com.jprobe.core.jvm;

import com.jprobe.core.util.Compat;

import java.lang.management.LockInfo;
import java.lang.management.ManagementFactory;
import java.lang.management.MonitorInfo;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 线程诊断服务（列表、死锁、单栈、CPU Top）。
 */
public class ThreadService {

    private final ThreadMXBean threadMxBean = ManagementFactory.getThreadMXBean();

    public List<Map<String, Object>> listThreads(boolean includeStackTrace, int maxStackDepth,
                                                  String stateFilter) {
        long[] threadIds = threadMxBean.getAllThreadIds();
        int depth = includeStackTrace ? maxStackDepth : 0;
        ThreadInfo[] infos = threadMxBean.getThreadInfo(threadIds, depth);
        List<Map<String, Object>> threads = new ArrayList<>();

        for (ThreadInfo info : infos) {
            if (info == null) {
                continue;
            }
            if (stateFilter != null && Compat.isNotBlank(stateFilter)
                    && !info.getThreadState().name().equalsIgnoreCase(stateFilter.trim())) {
                continue;
            }
            threads.add(toThreadMap(info, includeStackTrace));
        }
        return threads;
    }

    public Map<String, Object> detectDeadlocks() {
        long[] ids = mergeDeadlockedIds();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("deadlocked", ids.length > 0);
        result.put("count", ids.length);

        if (ids.length == 0) {
            result.put("threads", Collections.<Map<String, Object>>emptyList());
            return result;
        }

        ThreadInfo[] infos = threadMxBean.getThreadInfo(ids, true, true);
        List<Map<String, Object>> threads = new ArrayList<>();
        for (ThreadInfo info : infos) {
            if (info != null) {
                threads.add(toThreadDetail(info));
            }
        }
        result.put("threads", threads);
        return result;
    }

    public Map<String, Object> getThreadStack(long threadId, int maxDepth) {
        ThreadInfo info = threadMxBean.getThreadInfo(threadId, Math.max(maxDepth, 1));
        if (info == null) {
            throw new IllegalArgumentException("Thread not found: " + threadId);
        }
        return toThreadDetail(info);
    }

    /**
     * 获取指定线程或当前线程的完整栈（对标 Arthas stack）。
     */
    public Map<String, Object> currentStack(long threadId, int maxDepth) {
        long targetId = threadId > 0 ? threadId : Thread.currentThread().getId();
        return getThreadStack(targetId, maxDepth);
    }

    public List<Map<String, Object>> topThreads(int limit) {
        return topThreads(limit, 8, true);
    }

    /**
     * Dashboard 轻量 Top 线程：仅对 Top N 取浅栈（depth=1），避免全量线程栈采集。
     */
    public List<Map<String, Object>> topThreadsLight(int limit) {
        return topThreads(limit, 1, false);
    }

    private List<Map<String, Object>> topThreads(int limit, int stackDepth, boolean includeStack) {
        ensureThreadCpuTimeEnabled();
        int topN = Math.min(Math.max(limit, 1), 100);
        long[] ids = threadMxBean.getAllThreadIds();
        List<long[]> ranked = new ArrayList<>();

        for (long id : ids) {
            long cpuTime = threadMxBean.getThreadCpuTime(id);
            if (cpuTime >= 0) {
                ranked.add(new long[]{id, cpuTime});
            }
        }

        ranked.sort(Comparator.comparingLong((long[] pair) -> pair[1]).reversed());

        List<Map<String, Object>> result = new ArrayList<>();
        int count = Math.min(topN, ranked.size());
        for (int i = 0; i < count; i++) {
            long id = ranked.get(i)[0];
            long cpuTime = ranked.get(i)[1];
            ThreadInfo info = threadMxBean.getThreadInfo(id, stackDepth);
            if (info == null) {
                continue;
            }
            Map<String, Object> row = toThreadMap(info, includeStack);
            row.put("cpuTimeNs", cpuTime);
            result.add(row);
        }
        return result;
    }

    private long[] mergeDeadlockedIds() {
        long[] monitor = threadMxBean.findMonitorDeadlockedThreads();
        long[] deadlocked = threadMxBean.findDeadlockedThreads();
        if (monitor == null && deadlocked == null) {
            return new long[0];
        }
        if (monitor == null) {
            return deadlocked;
        }
        if (deadlocked == null) {
            return monitor;
        }
        long[] merged = Arrays.copyOf(deadlocked, deadlocked.length + monitor.length);
        System.arraycopy(monitor, 0, merged, deadlocked.length, monitor.length);
        return merged;
    }

    private void ensureThreadCpuTimeEnabled() {
        if (threadMxBean.isThreadCpuTimeSupported() && !threadMxBean.isThreadCpuTimeEnabled()) {
            threadMxBean.setThreadCpuTimeEnabled(true);
        }
    }

    private Map<String, Object> toThreadMap(ThreadInfo info, boolean includeStack) {
        Map<String, Object> thread = new LinkedHashMap<>();
        thread.put("id", info.getThreadId());
        thread.put("name", info.getThreadName());
        thread.put("state", info.getThreadState().name());
        thread.put("blockedCount", info.getBlockedCount());
        thread.put("waitedCount", info.getWaitedCount());
        thread.put("lockName", info.getLockName());
        thread.put("lockOwnerId", info.getLockOwnerId());
        thread.put("lockOwnerName", info.getLockOwnerName());
        if (includeStack) {
            thread.put("stackTrace", formatStackTrace(info.getStackTrace()));
        }
        return thread;
    }

    private Map<String, Object> toThreadDetail(ThreadInfo info) {
        Map<String, Object> thread = toThreadMap(info, true);
        thread.put("blockedTimeMs", info.getBlockedTime());
        thread.put("waitedTimeMs", info.getWaitedTime());
        thread.put("inNative", info.isInNative());
        thread.put("suspended", info.isSuspended());
        thread.put("lockedMonitors", formatMonitors(info.getLockedMonitors()));
        thread.put("lockedSynchronizers", formatLockInfos(info.getLockedSynchronizers()));
        LockInfo lockInfo = info.getLockInfo();
        if (lockInfo != null) {
            thread.put("waitingLock", formatLockInfo(lockInfo));
        }
        return thread;
    }

    private List<Map<String, Object>> formatMonitors(MonitorInfo[] monitors) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (monitors == null) {
            return list;
        }
        for (MonitorInfo monitor : monitors) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("className", monitor.getClassName());
            item.put("identityHashCode", Integer.toHexString(monitor.getIdentityHashCode()));
            item.put("lockedStackDepth", monitor.getLockedStackDepth());
            item.put("lockedStackFrame", String.valueOf(monitor.getLockedStackFrame()));
            list.add(item);
        }
        return list;
    }

    private List<Map<String, Object>> formatLockInfos(LockInfo[] locks) {
        List<Map<String, Object>> list = new ArrayList<>();
        if (locks == null) {
            return list;
        }
        for (LockInfo lock : locks) {
            list.add(formatLockInfo(lock));
        }
        return list;
    }

    private Map<String, Object> formatLockInfo(LockInfo lock) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("className", lock.getClassName());
        item.put("identityHashCode", Integer.toHexString(lock.getIdentityHashCode()));
        return item;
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
