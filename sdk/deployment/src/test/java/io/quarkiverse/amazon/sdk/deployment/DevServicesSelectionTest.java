package io.quarkiverse.amazon.sdk.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.DevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig.AwsStack;
import io.quarkiverse.amazon.sdk.runtime.AmazonSdkBuildTimeConfig;
import io.quarkiverse.amazon.sdk.runtime.AmazonSdkDevServicesRuntimeConfig;
import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.common.MapBackedConfigSource;

/**
 * Verifies per-name provider selection and inheritance, request grouping, endpoint opt-out, and preservation of explicit client
 * settings.
 * Historical counterpart: {@code io.quarkiverse.amazon.fake.deployment.devservices.DevServicesSelectionTest}.
 */
class DevServicesSelectionTest {
    private static SmallRyeConfig config(Map<String, String> values) {
        return new SmallRyeConfigBuilder().withSources(new MapBackedConfigSource("test", values) {
        }).withValidateUnknown(false)
                .withMapping(AmazonSdkBuildTimeConfig.class).withMapping(GlobalDevServicesBuildTimeConfig.class).build();
    }

    private static DevServicesBuildTimeConfig settings(SmallRyeConfig config) {
        var devservices = config.getConfigMapping(GlobalDevServicesBuildTimeConfig.class);
        return new AmazonSdkDevServicesProcessor.StackSettings(devservices.enabled(), devservices.containerProperties(),
                Optional.empty());
    }

    @ParameterizedTest
    @ValueSource(strings = { "quarkus.aws", "quarkus.aws.remote", "quarkus.aws.\"remote\"" })
    void anyEffectiveEndpointOptsOut(String prefix) {
        SmallRyeConfig config = config(Map.of(prefix + ".endpoint-override", "https://external.example"));
        var settings = settings(config);
        assertNull(AmazonSdkDevServicesProcessor.provider("ecr", List.of("remote"), settings, config));
    }

    @Test
    void sharesOneStackConfigurationAcrossServicesAndNames() {
        SmallRyeConfig config = config(Map.of(
                "quarkus.aws.devservices.enabled", "false",
                "quarkus.aws.devservices.provider", "moto",
                "quarkus.aws.devservices.container-properties.COMMON", "global"));
        var settings = settings(config);
        assertEquals(false, settings.enabled().orElseThrow());
        assertEquals(AwsStack.MOTO, config.getConfigMapping(GlobalDevServicesBuildTimeConfig.class).provider());
        assertEquals("global", settings.containerProperties().get("COMMON"));
        assertNull(AmazonSdkDevServicesProcessor.provider("ecr", List.of(ClientUtil.DEFAULT_CLIENT_NAME), settings, config));
        assertNull(AmazonSdkDevServicesProcessor.provider("sesv2", List.of("local"), settings, config));
    }

    @Test
    void selectsStacksPerNameAndPublishesOnlyTheirClientDefaults() {
        SmallRyeConfig config = config(Map.of("quarkus.aws.devservices.provider", "floci",
                "quarkus.aws.\"other\".devservices.provider", "moto",
                "quarkus.aws.\"remote\".devservices.provider", "localstack",
                "quarkus.aws.\"remote\".endpoint-override", "https://external.example"));
        var requests = AmazonSdkDevServicesProcessor.providers("sesv2",
                List.of(ClientUtil.DEFAULT_CLIENT_NAME, "local", "other", "remote"),
                config.getConfigMapping(AmazonSdkBuildTimeConfig.class),
                config.getConfigMapping(GlobalDevServicesBuildTimeConfig.class), config);
        assertEquals(2, requests.size());
        var byStack = requests.stream().collect(java.util.stream.Collectors.toMap(
                request -> request.getConfig().provider().orElseThrow(),
                request -> request.getDevProvider().getClientConfig().apply(StubAwsStackProcessor.STACK)));
        assertEquals(java.util.Set.of(endpoint(ClientUtil.DEFAULT_CLIENT_NAME), endpoint("local")),
                byStack.get(AwsStack.FLOCI).keySet().stream().filter(key -> key.endsWith(".endpoint-override"))
                        .collect(java.util.stream.Collectors.toSet()));
        assertEquals(java.util.Set.of(endpoint("other")),
                byStack.get(AwsStack.MOTO).keySet().stream().filter(key -> key.endsWith(".endpoint-override"))
                        .collect(java.util.stream.Collectors.toSet()));
    }

    @ParameterizedTest
    @ValueSource(strings = { "quarkus.aws.local", "quarkus.aws.\"local\"", "quarkus.aws.\"local.eu\"" })
    void namedStackOverridesGlobalProvider(String prefix) {
        SmallRyeConfig config = config(Map.of("quarkus.aws.devservices.provider", "moto",
                prefix + ".devservices.provider", "floci"));
        var requests = AmazonSdkDevServicesProcessor.providers("sesv2",
                List.of(prefix.contains("local.eu") ? "local.eu" : "local"),
                config.getConfigMapping(AmazonSdkBuildTimeConfig.class),
                config.getConfigMapping(GlobalDevServicesBuildTimeConfig.class), config);
        assertEquals(AwsStack.FLOCI, requests.getFirst().getConfig().provider().orElseThrow());
    }

    @Test
    void namedClientsInheritGlobalProvider() {
        SmallRyeConfig config = config(Map.of("quarkus.aws.devservices.provider", "moto"));
        var requests = AmazonSdkDevServicesProcessor.providers("sesv2", List.of("local", "other"),
                config.getConfigMapping(AmazonSdkBuildTimeConfig.class),
                config.getConfigMapping(GlobalDevServicesBuildTimeConfig.class), config);
        assertEquals(1, requests.size());
        assertEquals(AwsStack.MOTO, requests.getFirst().getConfig().provider().orElseThrow());
    }

    @Test
    void sameNameUsesTheSameStackDefaultsRegardlessOfService() {
        SmallRyeConfig config = config(Map.of());
        var settings = settings(config);
        var ecr = AmazonSdkDevServicesProcessor.provider("ecr", List.of("local"), settings, config);
        var ses = AmazonSdkDevServicesProcessor.provider("sesv2", List.of("local"), settings, config);
        assertEquals(ecr.getDevProvider().getClientConfig().apply(StubAwsStackProcessor.STACK),
                ses.getDevProvider().getClientConfig().apply(StubAwsStackProcessor.STACK));
    }

    private static String endpoint(String name) {
        return AmazonSdkDevServicesRuntimeConfig.clientPrefix(name) + ".endpoint-override";
    }

    @Test
    void doesNotRequestUnusedSdkServices() {
        SmallRyeConfig config = config(Map.of());
        var settings = settings(config);
        assertNull(AmazonSdkDevServicesProcessor.provider("ecr", List.of(), settings, config));
    }
}
