package io.quarkiverse.amazon.common.runtime;

import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.smallrye.config.WithName;

@ConfigGroup
public interface SyncHttpClientBuildTimeConfig {

    /**
     * Type of the sync HTTP client implementation. A service setting overrides {@code quarkus.aws.sync-client.type}.
     */
    @WithName("type")
    @ConfigDocDefault("url")
    Optional<SyncClientType> configuredType();

    /** The configured type, or the default one. */
    default SyncClientType type() {
        return configuredType().orElse(SyncClientType.URL);
    }

    public enum SyncClientType {
        URL,
        APACHE,
        APACHE5,
        AWS_CRT
    }
}
