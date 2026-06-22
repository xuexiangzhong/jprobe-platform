package com.jprobe.core.capability;

import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Capability 插件注册表。
 */
public class CapabilityRegistry {

    private final Map<String, CapabilityPlugin> plugins = new ConcurrentHashMap<>();

    public void register(CapabilityPlugin plugin) {
        plugins.put(plugin.id(), plugin);
    }

    public void registerAll(Collection<CapabilityPlugin> pluginList) {
        pluginList.forEach(this::register);
    }

    public Optional<CapabilityPlugin> find(String capabilityId) {
        return Optional.ofNullable(plugins.get(capabilityId));
    }

    public Collection<CapabilityPlugin> all() {
        return plugins.values();
    }
}
