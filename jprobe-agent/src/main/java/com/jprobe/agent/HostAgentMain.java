package com.jprobe.agent;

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
        try {
            AgentStartupOptions cliOptions = AgentStartupOptions.parseCommandLine(args);
            if (cliOptions.isHelp()) {
                AgentStartupOptions.printUsage();
                return;
            }

            AgentStartupOptions options = AgentStartupOptions.fromSystemProperties()
                    .merge(cliOptions);
            if (!options.isConfigured()) {
                System.err.println("Error: 请指定控制面地址，例如 --server 127.0.0.1:8080");
                AgentStartupOptions.printUsage();
                System.exit(1);
                return;
            }

            HostAgent hostAgent = new HostAgent(options);
            hostAgent.start();
            awaitShutdown(hostAgent);
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            AgentStartupOptions.printUsage();
            System.exit(1);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("JProbe Host Agent interrupted");
        } catch (Exception e) {
            log.error("JProbe Host Agent failed to start", e);
            System.exit(1);
        }
    }

    private static void awaitShutdown(HostAgent hostAgent) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            hostAgent.stop();
            log.info("JProbe Host Agent shutting down");
            latch.countDown();
        }, "jprobe-host-agent-shutdown"));
        log.info("JProbe Host Agent is running, press Ctrl+C to stop");
        latch.await();
    }
}
