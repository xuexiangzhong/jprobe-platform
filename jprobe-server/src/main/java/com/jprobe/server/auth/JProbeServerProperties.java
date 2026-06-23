package com.jprobe.server.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashSet;
import java.util.Set;

@ConfigurationProperties(prefix = "jprobe.server")
public class JProbeServerProperties {

    /** 为空则开发模式不校验 Token */
    private String apiToken = "";

    private boolean allowL1 = true;

    private boolean allowL2 = false;

    private Set<String> l2Capabilities = new HashSet<>(Set.of(
            "hotswap.compile",
            "hotswap.redefine",
            "hotswap.retransform",
            "ognl.eval"
    ));

    public String getApiToken() {
        return apiToken;
    }

    public void setApiToken(String apiToken) {
        this.apiToken = apiToken;
    }

    public boolean isAllowL1() {
        return allowL1;
    }

    public void setAllowL1(boolean allowL1) {
        this.allowL1 = allowL1;
    }

    public boolean isAllowL2() {
        return allowL2;
    }

    public void setAllowL2(boolean allowL2) {
        this.allowL2 = allowL2;
    }

    public Set<String> getL2Capabilities() {
        return l2Capabilities;
    }

    public void setL2Capabilities(Set<String> l2Capabilities) {
        this.l2Capabilities = l2Capabilities;
    }
}
