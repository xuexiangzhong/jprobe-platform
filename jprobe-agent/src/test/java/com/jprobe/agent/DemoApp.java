package com.jprobe.agent;

import com.jprobe.core.util.Compat;

/**
 * 本地手动验证用假业务进程（不会随 server/agent 自动启动）。
 * <p>
 * 仅在需要时手动运行，例如 IDEA 里 Run 本类，或：
 * {@code mvn -pl jprobe-agent exec:java -Dexec.mainClass=com.jprobe.agent.DemoApp -Dexec.classpathScope=test}
 */
public final class DemoApp {

    private DemoApp() {
    }

    public static void main(String[] args) throws InterruptedException {
        System.out.println("JProbe DemoApp started (manual only), pid=" + Compat.getPid());
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            @Override
            public void run() {
                System.out.println("JProbe DemoApp shutting down");
            }
        }, "demo-app-shutdown"));
        while (!Thread.currentThread().isInterrupted()) {
            Thread.sleep(60_000);
        }
    }
}
