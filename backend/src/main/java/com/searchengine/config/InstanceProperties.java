package com.searchengine.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties identifying the current search engine instance.
 *
 * @param instanceId unique identifier for this node (e.g., engine-1, engine-2)
 */
@ConfigurationProperties(prefix = "app")
public record InstanceProperties(String instanceId) {

    public InstanceProperties {
        if (instanceId == null || instanceId.isBlank()) {
            instanceId = "engine-local";
        }
    }
}
