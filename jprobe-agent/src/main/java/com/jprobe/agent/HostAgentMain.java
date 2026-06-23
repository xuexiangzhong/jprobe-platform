package com.jprobe.agent;

import com.jprobe.agent.local.AgentLocalService;
import com.jprobe.agent.util.HostAgentLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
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
            if (args.length > 0 && "local".equals(args[0])) {
                AgentStartupOptions options = AgentStartupOptions.fromSystemProperties()
                        .merge(AgentStartupOptions.parseCommandLine(filterLocalGlobalArgs(args)));
                options.enableStandalone();
                int exitCode = AgentLocalService.runOnce(options, Arrays.copyOfRange(args, 1, args.length));
                System.exit(exitCode);
                return;
            }

            AgentStartupOptions cliOptions = AgentStartupOptions.parseCommandLine(args);
            if (cliOptions.isHelp()) {
                AgentStartupOptions.printUsage();
                return;
            }

            AgentStartupOptions options = AgentStartupOptions.fromSystemProperties().merge(cliOptions);
            if (!options.isServerEnabled() && !options.isStandalone()) {
                System.err.println("Error: 请指定 --server <host:port> 或 --standalone 单机模式");
                AgentStartupOptions.printUsage();
                System.exit(1);
                return;
            }

            lock = HostAgentLock.acquire(options.isReplaceRunning());
            hostAgent = new HostAgent(options);
            if (options.isStandalone()) {
                hostAgent.startStandalone();
            } else {
                hostAgent.start();
            }
            awaitShutdown(hostAgent);
        } catch (IllegalArgumentException e) {
            System.err.println("Error: " + e.getMessage());
            AgentStartupOptions.printUsage();
            System.exit(1);
        } catch (IllegalStateException e) {
            System.err.println("Error: " + e.getMessage());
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

    /** local 子命令模式下跳过后续全局参数解析。 */
    private static String[] filterLocalGlobalArgs(String[] args) {
        return new String[0];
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
