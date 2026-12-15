package io.quarkiverse.amazon.common.runtime;

import java.util.Map;
import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigDocFilename;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

@ConfigMapping(prefix = "quarkus.aws.devservices.aws-emulator")
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
@ConfigDocFilename("quarkus-amazon-devservices-aws-emulator.adoc")
public interface AwsEmulatorDevServicesBuildTimeConfig {

    /**
     * Whether Dev Services can start AWS Emulator when selected by a client.
     */
    @ConfigDocDefault("true")
    Optional<Boolean> enabled();

    /**
     * Whether applications can discover and share the container in dev mode. Defaults to the global Dev Services sharing
     * setting.
     */
    Optional<Boolean> shared();

    /**
     * The value of the {@code quarkus-dev-service-aws-emulator} label used to find the shared container.
     */
    @WithDefault("aws-emulator")
    String serviceName();

    /**
     * Container image override. By default, Dev Services builds the image locally from AWS's Linux package.
     * A prebuilt image must accept the AWS Emulator command options and have a writable {@code /home/emulator}.
     */
    Optional<String> imageName();

    /**
     * AWS Emulator version to download when building the container image locally. Use a
     * {@code MAJOR.MINOR.PATCH} release from AWS, such as {@code 1.0.1222}. This setting applies when
     * {@code image-name} is unset.
     */
    @WithDefault("1.0.1237")
    String buildVersion();

    /**
     * Fixed loopback host port to publish when starting a container. If omitted, the container engine picks a free
     * host port. When joining a shared container, Dev Services uses its published port.
     */
    Optional<Integer> port();

    /**
     * Environment variables passed to the emulator container.
     * Set {@code EMULATOR_TELEMETRY=on} to enable AWS Emulator telemetry.
     */
    @ConfigDocMapKey("environment-variable-name")
    Map<String, String> containerProperties();
}
