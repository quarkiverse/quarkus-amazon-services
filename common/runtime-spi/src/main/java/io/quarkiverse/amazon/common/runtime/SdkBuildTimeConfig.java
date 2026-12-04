package io.quarkiverse.amazon.common.runtime;

import java.util.List;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.smallrye.config.WithName;

/**
 * AWS SDK specific configurations
 */
@ConfigGroup
public interface SdkBuildTimeConfig {

    /**
     * List of execution interceptors that will have access to read and modify the request and response objects as they are
     * processed by the AWS SDK.
     * <p>
     * The list should consists of class names which implements
     * {@code software.amazon.awssdk.core.interceptor.ExecutionInterceptor} interface.
     *
     * Classes will be attempted to be loaded via CDI first, and if no CDI beans are available, then the constructor with no
     * parameters will be invoked to instantiate each class.
     * <p>
     * Interceptors listed in {@code quarkus.aws.interceptors} apply to every service, before the service's own.
     *
     * @see software.amazon.awssdk.core.interceptor.ExecutionInterceptor
     */
    Optional<List<String>> interceptors(); // cannot be classes as can be runtime initialized (e.g. XRay interceptor)

    /**
     * OpenTelemetry AWS SDK instrumentation will be enabled if the OpenTelemetry extension is present and this value is true.
     * A service setting overrides {@code quarkus.aws.telemetry.enabled}.
     */
    @WithName("telemetry.enabled")
    @ConfigDocDefault("true when quarkus-opentelemetry is present, false otherwise")
    Optional<Boolean> telemetry();
}
