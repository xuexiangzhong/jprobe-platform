package com.jprobe.agent;

/**
 * 演示用业务应用，用于验证探针接入。
 */
public final class DemoApp {

    private DemoApp() {
    }

    public static void main(String[] args) throws InterruptedException {
        System.out.println("JProbe DemoApp started, pid=" + ProcessHandle.current().pid());
        while (true) {
            Thread.sleep(60_000);
        }
    }
}
