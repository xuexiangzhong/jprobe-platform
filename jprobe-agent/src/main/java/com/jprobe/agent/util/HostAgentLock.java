package com.jprobe.agent.util;

import com.jprobe.core.util.Compat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 本机只允许一个 Host Agent 实例（避免 Ctrl+C 残留多个 agent 互相 Attach）。
 */
public final class HostAgentLock implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(HostAgentLock.class);
    private static final Path LOCK_FILE = Paths.get(System.getProperty("java.io.tmpdir"), "jprobe-host-agent.lock");

    private final RandomAccessFile lockFile;
    private final FileChannel channel;
    private final FileLock lock;

    private HostAgentLock(RandomAccessFile lockFile, FileChannel channel, FileLock lock) {
        this.lockFile = lockFile;
        this.channel = channel;
        this.lock = lock;
    }

    public static HostAgentLock acquire(boolean replaceRunning) throws IOException {
        Files.createDirectories(LOCK_FILE.getParent());
        RandomAccessFile raf = new RandomAccessFile(LOCK_FILE.toFile(), "rw");
        FileChannel ch = raf.getChannel();
        FileLock fileLock = ch.tryLock();
        if (fileLock == null) {
            raf.close();
            String holderPid = readLockPid();
            if (Compat.isNotBlank(holderPid) && isHostAgentAlive(holderPid)) {
                if (replaceRunning) {
                    log.warn("Stopping previous Host Agent pid={}", holderPid);
                    stopHostAgentProcess(holderPid);
                    sleepQuietly(1500);
                    return acquire(false);
                }
                throw new IllegalStateException(
                        "已有 Host Agent 在运行 (pid=" + holderPid + ")。"
                                + "请先结束: kill " + holderPid
                                + "，或使用 --replace 替换旧实例。");
            }
            Files.deleteIfExists(LOCK_FILE);
            return acquire(false);
        }
        writeLockPid(raf, String.valueOf(Compat.getPid()));
        log.info("Host Agent single-instance lock acquired, pid={}", Compat.getPid());
        return new HostAgentLock(raf, ch, fileLock);
    }

    @Override
    public void close() {
        try {
            if (lock != null && lock.isValid()) {
                lock.release();
            }
        } catch (IOException e) {
            log.debug("Failed to release lock: {}", e.getMessage());
        }
        try {
            if (channel != null) {
                channel.close();
            }
        } catch (IOException ignored) {
        }
        try {
            if (lockFile != null) {
                lockFile.close();
            }
        } catch (IOException ignored) {
        }
        try {
            Files.deleteIfExists(LOCK_FILE);
        } catch (IOException ignored) {
        }
    }

    private static String readLockPid() {
        try {
            if (!Files.isRegularFile(LOCK_FILE)) {
                return null;
            }
            byte[] bytes = Files.readAllBytes(LOCK_FILE);
            String content = new String(bytes, StandardCharsets.UTF_8).trim();
            int space = content.indexOf(' ');
            return space > 0 ? content.substring(0, space) : content;
        } catch (IOException e) {
            return null;
        }
    }

    private static void writeLockPid(RandomAccessFile raf, String pid) throws IOException {
        raf.setLength(0);
        raf.write((pid + " jprobe-host-agent\n").getBytes(StandardCharsets.UTF_8));
        raf.getFD().sync();
    }

    static boolean isHostAgentAlive(String pid) {
        if (Compat.isBlank(pid)) {
            return false;
        }
        try {
            for (com.sun.tools.attach.VirtualMachineDescriptor descriptor
                    : com.sun.tools.attach.VirtualMachine.list()) {
                if (!pid.equals(descriptor.id())) {
                    continue;
                }
                String name = descriptor.displayName();
                return name != null && name.toLowerCase().contains("jprobe-agent");
            }
        } catch (Exception e) {
            log.debug("Unable to inspect lock holder pid {}: {}", pid, e.getMessage());
        }
        return false;
    }

    private static void stopHostAgentProcess(String pid) {
        String os = System.getProperty("os.name", "").toLowerCase();
        try {
            if (os.contains("win")) {
                new ProcessBuilder("taskkill", "/PID", pid, "/F").start().waitFor();
            } else {
                new ProcessBuilder("kill", pid).start().waitFor();
            }
        } catch (Exception e) {
            throw new IllegalStateException("Unable to stop Host Agent pid " + pid + ": " + e.getMessage(), e);
        }
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
