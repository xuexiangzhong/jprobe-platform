package com.jprobe.agent;

import com.jprobe.agent.util.HostAgentLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CountDownLatch;

/**
 * 宿主机 Agent 入口，支持 {@code java -jar} 启动并发现本机全部 Java 应用。
 */
public final class HostAgentMain {

    private static final Logger log = LoggerFactory.getLogger(HostAgentMain.class);

    private HostAgentMain() {
    }

    public static void main(String[] args) {
        HostAgentLock lock = null;
        HostAgent hostAgent = null;
        try {
            AgentStartupOptions cliOptions = AgentStartupOptions.parseCommandLine(args);
            if (cliOptions.isHelp()) {
                AgentStartupOptions.printUsage();
                return;
            }

            AgentStartupOptions options = AgentStartupOptions.fromSystemProperties()
                    .merge(cliOptions);
            if (!options.isConfigured()) {
                System.err.println("Error: 请指定控制面地址，例如 --server 127.0.0.1:9092");
                AgentStartupOptions.printUsage();
                System.exit(1);
                return;
            }

            lock = HostAgentLock.acquire(options.isReplaceRunning());
            hostAgent = new HostAgent(options);
            hostAgent.start();
            awaitShutdown(hostAgent);
        } catch (IllegalArgumentException | IllegalStateException e) {
            System.err.println("Error: " + e.getMessage());
            AgentStartupOptions.printUsage();
            System.exit(1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("JProbe Host Agent interrupted");
        } catch (Exception e) {
            log.error("JProbe Host Agent failed to start", e);
            System.exit(1);
        } finally {
            if (hostAgent != null) {
                hostAgent.stop();
            }
            if (lock != null) {
                lock.close();
            }
        }
    }

    private static void awaitShutdown(final HostAgent hostAgent) throws InterruptedException {
        final CountDownLatch latch = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                hostAgent.stop();
                latch.countDown();
            }
        }, "jprobe-host-agent-shutdown"));
        log.info("JProbe Host Agent is running (pid={}), press Ctrl+C to stop",
                com.jprobe.core.util.Compat.getPid());
        latch.await();
    }
}
