package io.quarkiverse.amazon.common.runtime;

import java.time.Duration;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.configuration.DurationConverter;
import io.smallrye.config.WithConverter;
import software.amazon.awssdk.core.retry.RetryMode;

@ConfigGroup
public interface RetryConfig {
    /**
     * Retry mode. Legacy adaptive supports mode selection only, not tuning.
     * <p>
     * If absent, the SDK resolves it from {@code AWS_RETRY_MODE}, then the profile's {@code retry_mode}, then
     * {@code defaults-mode} (standard for every mode except legacy), then {@code legacy}.
     */
    Optional<RetryMode> mode();

    /**
     * Maximum attempts, including the initial request; must be at least one.
     * <p>
     * If absent, the SDK resolves it from {@code AWS_MAX_ATTEMPTS}, then the profile's {@code max_attempts}, then 3 (standard
     * and adaptive) or 4 (legacy).
     */
    Optional<Integer> maxAttempts();

    /** Circuit breaker for standard and legacy modes; not supported by adaptive modes. */
    @ConfigDocDefault("true")
    Optional<Boolean> circuitBreakerEnabled();

    /** Backoff for non-throttling failures. */
    Backoff backoff();

    /** Backoff for throttling failures. */
    Backoff throttlingBackoff();

    @ConfigGroup
    interface Backoff {
        /** Built-in backoff type; exponential full jitter when a delay is configured without a type. */
        Optional<Type> type();

        /**
         * Base delay; defaults to 100ms (normal) or 1s (throttling) when configured. Jittered backoffs require at least 1ms.
         */
        @WithConverter(DurationConverter.class)
        Optional<Duration> baseDelay();

        /** Maximum exponential delay; defaults to 20s when configured and must be at least 1ms. */
        @WithConverter(DurationConverter.class)
        Optional<Duration> maxDelay();
    }

    enum Type {
        IMMEDIATE,
        FIXED,
        FIXED_WITHOUT_JITTER,
        EXPONENTIAL,
        EXPONENTIAL_HALF_JITTER,
        EXPONENTIAL_WITHOUT_JITTER
    }
}
