package com.jprobe.server;

import com.jprobe.server.auth.JProbeServerProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * JProbe 控制面入口。
 */
@SpringBootApplication
@EnableConfigurationProperties(JProbeServerProperties.class)
@EnableScheduling
public class JProbeServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(JProbeServerApplication.class, args);
    }
}
