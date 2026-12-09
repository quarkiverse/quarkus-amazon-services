package io.quarkiverse.amazon.common.runtime;

import java.util.Map;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigDocFilename;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

/**
 * Global AWS DevServices configuration for selecting the dev services stack.
 * Allows switching between Floci, LocalStack, MiniStack, Moto and AWS Emulator.
 */
@ConfigMapping(prefix = "quarkus.aws.devservices")
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
@ConfigDocFilename("quarkus-amazon-devservices.adoc")
public interface GlobalDevServicesBuildTimeConfig {

    /**
     * The dev services stack provider to use.
     * Supported values: "floci" (default), "localstack", "ministack", "moto", "aws-emulator"
     * <p>
     * This is a global setting that can be overridden per-service using the service-specific
     * devservices.provider configuration.
     * </p>
     */
    @WithDefault(value = "floci")
    AwsStack provider();

    /**
     * Whether Dev Services start a local AWS stack for Amazon clients. A service setting overrides it.
     */
    @ConfigDocDefault("true")
    Optional<Boolean> enabled();

    /**
     * Generic properties passed to every stack container. A stack's or a service's container properties override them.
     */
    Map<String, String> containerProperties();

    /**
     * Indicates if stack containers are shared by Dev Services. Defaults to {@code true}; stack-specific configuration
     * can override this value with {@code quarkus.aws.devservices.<stack>.shared}.
     */
    @WithDefault("true")
    boolean shared();

    enum AwsStack {
        FLOCI,
        LOCALSTACK,
        MINISTACK,
        MOTO,
        AWS_EMULATOR,
    }
}
