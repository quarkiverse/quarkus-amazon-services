package io.quarkiverse.amazon.common.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.common.MapBackedConfigSource;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.awscore.defaultsmode.DefaultsMode;
import software.amazon.awssdk.awscore.retry.AwsRetryStrategy;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.client.config.SdkAdvancedClientOption;
import software.amazon.awssdk.core.retry.RetryMode;
import software.amazon.awssdk.retries.api.BackoffStrategy;

class GlobalClientConfigTest {
    @ConfigMapping(prefix = "quarkus.test-service")
    interface ServiceConfig extends HasAmazonClientRuntimeConfig {
    }

    @Test
    void unconfiguredCredentialsKeepProviderReuseEnabled() throws Exception {
        var resolved = resolved(Map.of(), ClientUtil.DEFAULT_CLIENT_NAME);
        try (var provider = (DefaultCredentialsProvider) AmazonClientCommonRecorder.resolveCredentialsProvider(
                "test-service", resolved.aws())) {
            var reuse = DefaultCredentialsProvider.class.getDeclaredField("reuseLastProviderEnabled");
            reuse.setAccessible(true);
            assertEquals(true, reuse.get(provider));
        }
    }

    @Test
    void resolvesEveryPropertyThroughTheFourLayers() {
        var properties = new HashMap<String, String>();
        String[] prefixes = { "quarkus.test-service.\"eu\"", "quarkus.aws.\"eu\"", "quarkus.test-service", "quarkus.aws" };
        for (int i = 0; i < prefixes.length; i++) {
            String aws = prefixes[i] + (i % 2 == 0 ? ".aws" : "");
            properties.put(aws + ".region", "region-" + i);
            properties.put(aws + ".defaults-mode", "standard");
            properties.put(aws + ".dualstack-enabled", "false");
            properties.put(aws + ".fips-enabled", "false");
            properties.put(prefixes[i] + ".endpoint-override", "https://endpoint-" + i);
            properties.put(prefixes[i] + ".api-call-timeout", (i + 1) + "s");
            properties.put(prefixes[i] + ".api-call-attempt-timeout", (i + 1) + "ms");
            properties.put(prefixes[i] + ".advanced.use-quarkus-scheduled-executor-service", "false");
            properties.put(prefixes[i] + ".app-id", "app-" + i);
            properties.put(prefixes[i] + ".default-profile-name", "profile-" + i);
            properties.put(prefixes[i] + ".headers.\"X-Context\"", "context-" + i);
            properties.put(prefixes[i] + ".compression.enabled", "false");
            properties.put(prefixes[i] + ".compression.minimum-threshold-in-bytes", String.valueOf(i));
            properties.put(prefixes[i] + ".retry.mode", "standard");
            properties.put(prefixes[i] + ".retry.max-attempts", String.valueOf(i + 1));
            properties.put(prefixes[i] + ".retry.circuit-breaker-enabled", "false");
            properties.put(prefixes[i] + ".retry.backoff.type", "exponential-without-jitter");
            properties.put(prefixes[i] + ".retry.backoff.base-delay", (i + 1) + "ms");
            properties.put(prefixes[i] + ".retry.backoff.max-delay", (i + 1) + "s");
            properties.put(prefixes[i] + ".retry.throttling-backoff.type", "exponential-half-jitter");
            properties.put(prefixes[i] + ".retry.throttling-backoff.base-delay", (i + 1) + "ms");
            properties.put(prefixes[i] + ".retry.throttling-backoff.max-delay", (i + 1) + "s");
            properties.put(prefixes[i] + ".advanced.user-agent-prefix", "prefix-" + i);
            properties.put(prefixes[i] + ".advanced.user-agent-suffix", "suffix-" + i);
            properties.put(prefixes[i] + ".advanced.disable-host-prefix-injection", "false");
        }
        for (int i = 0; i < prefixes.length; i++) {
            var resolved = resolved(properties, "eu");
            assertEquals("region-" + i, resolved.aws().region().orElseThrow().id());
            assertEquals(DefaultsMode.STANDARD, resolved.aws().defaultsMode().orElseThrow());
            assertFalse(resolved.aws().dualstackEnabled().orElseThrow());
            assertFalse(resolved.aws().fipsEnabled().orElseThrow());
            assertEquals(URI.create("https://endpoint-" + i), resolved.sdk().endpointOverride().orElseThrow());
            assertEquals(Duration.ofSeconds(i + 1), resolved.sdk().apiCallTimeout().orElseThrow());
            assertEquals(Duration.ofMillis(i + 1), resolved.sdk().apiCallAttemptTimeout().orElseThrow());
            assertFalse(resolved.sdk().advanced().useQuarkusScheduledExecutorService().orElseThrow());
            var overrides = ClientOverrideConfiguration.builder();
            AmazonClientCommonRecorder.initSdkOverrides(overrides, resolved.sdk());
            var actual = overrides.build();
            assertEquals("app-" + i, actual.appId().orElseThrow());
            assertEquals("profile-" + i, actual.defaultProfileName().orElseThrow());
            assertEquals(java.util.List.of("context-" + i), actual.headers().get("X-Context"));
            assertFalse(actual.compressionConfiguration().orElseThrow().requestCompressionEnabled());
            assertEquals(i, actual.compressionConfiguration().orElseThrow().minimumCompressionThresholdInBytes());
            assertEquals(i + 1, actual.retryStrategy().orElseThrow().maxAttempts());
            assertEquals("prefix-" + i, actual.advancedOption(SdkAdvancedClientOption.USER_AGENT_PREFIX).orElseThrow());
            assertEquals("suffix-" + i, actual.advancedOption(SdkAdvancedClientOption.USER_AGENT_SUFFIX).orElseThrow());
            assertFalse(actual.advancedOption(SdkAdvancedClientOption.DISABLE_HOST_PREFIX_INJECTION).orElseThrow());
            assertEquals(RetryMode.STANDARD, resolved.sdk().retry().mode().orElseThrow());
            assertEquals(Duration.ofMillis(i + 1), resolved.sdk().retry().backoff().baseDelay().orElseThrow());
            assertEquals(Duration.ofSeconds(i + 1), resolved.sdk().retry().backoff().maxDelay().orElseThrow());
            assertEquals(Duration.ofMillis(i + 1), resolved.sdk().retry().throttlingBackoff().baseDelay().orElseThrow());
            assertEquals(Duration.ofSeconds(i + 1), resolved.sdk().retry().throttlingBackoff().maxDelay().orElseThrow());
            String prefix = prefixes[i];
            properties.keySet().removeIf(key -> key.startsWith(prefix + "."));
        }
        assertTrue(resolved(properties, "eu").aws().region().isEmpty());
    }

    @Test
    void headersOverrideCaseInsensitivelyWithoutDroppingOtherHeaders() {
        var resolved = resolved(Map.of("quarkus.aws.headers.\"X-Context\"", "global",
                "quarkus.aws.headers.\"X-Other\"", "retained",
                "quarkus.test-service.\"eu\".headers.\"x-context\"", "named"), "eu");
        assertEquals(2, resolved.sdk().headers().size());
        assertEquals(java.util.List.of("named"), resolved.sdk().headers().get("X-Context"));
        assertEquals(java.util.List.of("retained"), resolved.sdk().headers().get("X-Other"));
    }

    @Test
    void absentSdkSettingsLeaveRetryAndCompressionToTheSdk() {
        var overrides = ClientOverrideConfiguration.builder();
        AmazonClientCommonRecorder.initSdkOverrides(overrides, resolved(Map.of(), "eu").sdk());
        assertTrue(overrides.build().retryStrategy().isEmpty());
        assertTrue(overrides.build().compressionConfiguration().isEmpty());
        assertEquals(null, overrides.retryStrategyConfigurator());
    }

    @Test
    void invalidRetryAndCompressionFailRatherThanFallingBack() {
        for (var properties : java.util.List.of(
                Map.of("quarkus.aws.retry.mode", "standard", "quarkus.aws.retry.max-attempts", "0"),
                Map.of("quarkus.aws.retry.mode", "adaptive-v2", "quarkus.aws.retry.circuit-breaker-enabled", "false"),
                Map.of("quarkus.aws.retry.backoff.base-delay", "2s", "quarkus.aws.retry.backoff.max-delay", "1s"),
                Map.of("quarkus.aws.retry.backoff.type", "immediate", "quarkus.aws.retry.backoff.base-delay", "1s"),
                Map.of("quarkus.aws.retry.backoff.type", "fixed", "quarkus.aws.retry.backoff.max-delay", "1s"),
                Map.of("quarkus.aws.compression.minimum-threshold-in-bytes", "-1"))) {
            assertThrows(RuntimeException.class, () -> AmazonClientCommonRecorder.initSdkOverrides(
                    ClientOverrideConfiguration.builder(), resolved(properties, "eu").sdk()));
        }
    }

    @ParameterizedTest
    @EnumSource(RetryConfig.Type.class)
    void allBuiltInBackoffsProduceAnEffectiveRetryStrategy(RetryConfig.Type type) throws Exception {
        var overrides = ClientOverrideConfiguration.builder();
        AmazonClientCommonRecorder.initSdkOverrides(overrides, resolved(Map.of(
                "quarkus.aws.retry.mode", "standard", "quarkus.aws.retry.backoff.type", type.name()), "eu").sdk());
        assertTrue(overrides.build().retryStrategy().isPresent());
        assertFalse(effectiveBackoff(overrides).computeDelay(2).isNegative());
    }

    @ParameterizedTest
    @EnumSource(value = RetryConfig.Type.class, names = { "FIXED", "EXPONENTIAL", "EXPONENTIAL_HALF_JITTER" })
    void jitteredBackoffsRejectSubMillisecondDelaysBeforeRetries(RetryConfig.Type type) throws Exception {
        var properties = new HashMap<>(Map.of("quarkus.aws.retry.mode", "standard",
                "quarkus.aws.retry.backoff.type", type.name(), "quarkus.aws.retry.backoff.base-delay", "PT0.0001S"));
        assertThrows(RuntimeConfigurationError.class, () -> AmazonClientCommonRecorder.initSdkOverrides(
                ClientOverrideConfiguration.builder(), resolved(properties, "eu").sdk()));
        properties.put("quarkus.aws.retry.backoff.base-delay", "1ms");
        var overrides = ClientOverrideConfiguration.builder();
        AmazonClientCommonRecorder.initSdkOverrides(overrides, resolved(properties, "eu").sdk());
        assertFalse(effectiveBackoff(overrides).computeDelay(2).isNegative());
    }

    @Test
    void exponentialMaximumRequiresAtLeastAMillisecond() {
        assertThrows(RuntimeConfigurationError.class, () -> AmazonClientCommonRecorder.initSdkOverrides(
                ClientOverrideConfiguration.builder(), resolved(Map.of(
                        "quarkus.aws.retry.backoff.type", "exponential-without-jitter",
                        "quarkus.aws.retry.backoff.base-delay", "PT0.0001S",
                        "quarkus.aws.retry.backoff.max-delay", "PT0.0002S"), "eu").sdk()));
    }

    @Test
    void legacyAdaptiveSupportsModeOnlyAndRejectsTuningWithAnActionableError() {
        var overrides = ClientOverrideConfiguration.builder();
        AmazonClientCommonRecorder.initSdkOverrides(overrides,
                resolved(Map.of("quarkus.aws.retry.mode", "adaptive"), "eu").sdk());
        assertEquals(RetryMode.ADAPTIVE, overrides.retryMode());
        var explicit = assertThrows(RuntimeConfigurationError.class, () -> AmazonClientCommonRecorder.initSdkOverrides(
                ClientOverrideConfiguration.builder(), resolved(Map.of("quarkus.aws.retry.mode", "adaptive",
                        "quarkus.aws.retry.max-attempts", "5"), "eu").sdk()));
        assertTrue(explicit.getMessage().contains("adaptive-v2"));
        var implicit = ClientOverrideConfiguration.builder();
        AmazonClientCommonRecorder.initSdkOverrides(implicit,
                resolved(Map.of("quarkus.aws.retry.max-attempts", "5"), "eu").sdk());
        var selectedBySdk = assertThrows(RuntimeConfigurationError.class, () -> implicit.retryStrategyConfigurator()
                .accept(AwsRetryStrategy.forRetryMode(RetryMode.ADAPTIVE).toBuilder()));
        assertTrue(selectedBySdk.getMessage().contains("adaptive-v2"));
    }

    private BackoffStrategy effectiveBackoff(ClientOverrideConfiguration.Builder overrides) throws Exception {
        var strategy = overrides.build().retryStrategy().orElseThrow();
        var field = strategy.getClass().getSuperclass().getDeclaredField("backoffStrategy");
        field.setAccessible(true);
        return (BackoffStrategy) field.get(strategy);
    }

    @Test
    void fixedBackoffDoesNotApplyTheDefaultExponentialMaximum() {
        var overrides = ClientOverrideConfiguration.builder();
        AmazonClientCommonRecorder.initSdkOverrides(overrides, resolved(Map.of(
                "quarkus.aws.retry.mode", "standard", "quarkus.aws.retry.backoff.type", "fixed-without-jitter",
                "quarkus.aws.retry.backoff.base-delay", "30s"), "eu").sdk());
        assertTrue(overrides.build().retryStrategy().isPresent());
    }

    @Test
    void selectsCredentialsAsAGroupAndReportsTheirActualSource() {
        var properties = new HashMap<>(Map.of(
                "quarkus.aws.credentials.type", "static",
                "quarkus.aws.credentials.static-provider.access-key-id", "global-key",
                "quarkus.aws.credentials.static-provider.secret-access-key", "global-secret",
                "quarkus.aws.\"eu\".credentials.type", "static",
                "quarkus.aws.\"eu\".credentials.static-provider.access-key-id", "partial-key"));
        var resolved = resolved(properties, "eu");
        assertTrue(resolved.aws().credentials().orElseThrow().staticProvider().secretAccessKey().isEmpty());
        var error = assertThrows(RuntimeConfigurationError.class,
                () -> AmazonClientCommonRecorder.resolveCredentialsProvider("test-service.\"eu\"", resolved.aws()));
        assertTrue(error.getMessage().startsWith("quarkus.aws.\"eu\".credentials."));
        properties.put("quarkus.test-service.\"eu\".aws.credentials.type", "anonymous");
        assertEquals(AwsCredentialsProviderType.ANONYMOUS, resolved(properties, "eu").aws().credentials().orElseThrow().type());
    }

    @Test
    void invalidSelectedEndpointFailsWithoutFallback() {
        var resolved = resolved(Map.of("quarkus.aws.\"eu\".endpoint-override", "localhost",
                "quarkus.test-service.endpoint-override", "https://valid"), "eu");
        var error = assertThrows(RuntimeConfigurationError.class,
                () -> AmazonClientCommonRecorder.resolveEndpointOverride("test-service.\"eu\"", resolved.sdk()));
        assertEquals("quarkus.aws.\"eu\".endpoint-override (localhost) - scheme must be specified", error.getMessage());
    }

    @Test
    void defaultsIgnoreNamedGlobalSettingsAndInheritPropertiesIndividually() {
        var properties = Map.of("quarkus.aws.region", "eu-west-1", "quarkus.aws.\"eu\".region", "eu-west-3",
                "quarkus.test-service.api-call-timeout", "3s", "quarkus.aws.api-call-attempt-timeout", "1s");
        var defaults = resolved(properties, ClientUtil.DEFAULT_CLIENT_NAME);
        assertEquals("eu-west-1", defaults.aws().region().orElseThrow().id());
        var named = resolved(properties, "eu");
        assertEquals("eu-west-3", named.aws().region().orElseThrow().id());
        assertEquals(Duration.ofSeconds(3), named.sdk().apiCallTimeout().orElseThrow());
        assertEquals(Duration.ofSeconds(1), named.sdk().apiCallAttemptTimeout().orElseThrow());
    }

    private AmazonClientConfig resolved(Map<String, String> properties, String name) {
        var config = new SmallRyeConfigBuilder().addDefaultInterceptors().withMapping(ServiceConfig.class)
                .withMapping(AmazonSdkConfig.class).withSources(new MapBackedConfigSource("test", properties) {
                }).build();
        return ResolvedClientConfig.dedicated(config.getConfigMapping(ServiceConfig.class),
                config.getConfigMapping(AmazonSdkConfig.class), "test-service", name);
    }
}
