package io.quarkiverse.amazon.common.runtime;

import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.smallrye.config.WithName;

@ConfigGroup
public interface AsyncHttpClientBuildTimeConfig {

    /**
     * Type of the async HTTP client implementation. A service setting overrides {@code quarkus.aws.async-client.type}.
     */
    @WithName("type")
    @ConfigDocDefault("netty")
    Optional<AsyncClientType> configuredType();

    /** The configured type, or the default one. */
    default AsyncClientType type() {
        return configuredType().orElse(AsyncClientType.NETTY);
    }

    public enum AsyncClientType {
        NETTY,
        AWS_CRT
    }
}
