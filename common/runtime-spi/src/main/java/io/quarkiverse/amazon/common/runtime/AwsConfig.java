package io.quarkiverse.amazon.common.runtime;

import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigGroup;
import software.amazon.awssdk.awscore.defaultsmode.DefaultsMode;
import software.amazon.awssdk.regions.Region;

@ConfigGroup
public interface AwsConfig {

    /** Prefix of this AWS configuration group, used in credentials diagnostics. */
    default String configPrefix(String clientPrefix) {
        return clientPrefix + ".aws";
    }

    // @formatter:off
    /**
     * An Amazon Web Services region that hosts the given service.
     *
     * It overrides region provider chain with static value of
     * region with which the service client should communicate.
     *
     * If not set, region is retrieved via the default providers chain in the following order:
     *
     * * `aws.region` system property
     * * `region` property from the profile file
     * * Instance profile file
     *
     * See `software.amazon.awssdk.regions.Region` for available regions.
     *
     * @asciidoclet
     */
    // @formatter:on
    Optional<Region> region();

    /**
     * SDK defaults mode.
     * <p>
     * If absent, the SDK resolves it from {@code AWS_DEFAULTS_MODE}, then the profile's {@code defaults_mode}, then
     * {@code legacy}.
     */
    Optional<DefaultsMode> defaultsMode();

    /**
     * Use dualstack endpoints when supported by the service.
     * <p>
     * If absent, the SDK resolves it from {@code AWS_USE_DUALSTACK_ENDPOINT}, then the profile's
     * {@code use_dualstack_endpoint}, then {@code false}.
     */
    Optional<Boolean> dualstackEnabled();

    /**
     * Use FIPS endpoints when supported by the service.
     * <p>
     * If absent, the SDK resolves it from {@code AWS_USE_FIPS_ENDPOINT}, then the profile's {@code use_fips_endpoint}, then
     * {@code false}.
     */
    Optional<Boolean> fipsEnabled();

    /**
     * Defines credentials provider used
     */
    Optional<AwsCredentialsProviderConfig> credentials();

}
