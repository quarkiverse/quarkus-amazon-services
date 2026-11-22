package io.quarkiverse.amazon.common.deployment.devservices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import io.quarkiverse.amazon.common.deployment.spi.AwsStackContainer;
import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsStackExtensionProvider;
import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsStackProviderBuildItem;
import io.quarkiverse.amazon.common.runtime.AwsStackDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.DevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.FlociDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig.AwsStack;
import io.quarkus.deployment.IsDockerWorking;
import io.quarkus.deployment.builditem.DevServicesAdditionalConfigBuildItem;
import io.quarkus.deployment.builditem.DevServicesComposeProjectBuildItem;
import io.quarkus.deployment.builditem.DevServicesRegistryBuildItem;
import io.quarkus.deployment.builditem.DockerStatusBuildItem;
import io.quarkus.deployment.builditem.LaunchModeBuildItem;
import io.quarkus.deployment.builditem.Startable;
import io.quarkus.deployment.dev.devservices.DevServicesConfig;
import io.quarkus.runtime.LaunchMode;
import io.smallrye.config.SmallRyeConfigBuilder;

class DevServicesClientConfigReloadTest {
    private record Settings(Optional<Boolean> enabled, Map<String, String> containerProperties,
            Optional<AwsStack> provider) implements DevServicesBuildTimeConfig {
    }

    @Test
    void recalculatesClientPropertiesWithoutReprovisioningTheStack() {
        String prefix = "test.clients";
        var config = new SmallRyeConfigBuilder().withMapping(DevServicesConfig.class)
                .withMapping(GlobalDevServicesBuildTimeConfig.class).withMapping(FlociDevServicesBuildTimeConfig.class)
                .withDefaultValue("quarkus.aws.devservices.shared", "false").build();
        var devServices = config.getConfigMapping(DevServicesConfig.class);
        var registry = new DevServicesRegistryBuildItem(UUID.randomUUID(), devServices, LaunchMode.DEVELOPMENT, config);
        AtomicInteger starts = new AtomicInteger();
        AtomicInteger closes = new AtomicInteger();
        AtomicInteger preparations = new AtomicInteger();
        Startable stack = new Startable() {
            public void start() {
                starts.incrementAndGet();
            }

            public void close() {
                closes.incrementAndGet();
            }

            public String getConnectionInfo() {
                return "http://localhost:4566";
            }

            public String getContainerId() {
                return "client-config-reload";
            }
        };
        var processor = new FlociDevServicesProcessor() {
            @Override
            protected Startable createContainer(DevServicesComposeProjectBuildItem compose,
                    GlobalDevServicesBuildTimeConfig global, AwsStackDevServicesBuildTimeConfig settings,
                    boolean useSharedNetwork, LaunchModeBuildItem launchMode,
                    List<DevServicesAwsStackProviderBuildItem> requests) {
                return stack;
            }
        };
        var docker = new DockerStatusBuildItem(new IsDockerWorking() {
            @Override
            public boolean getAsBoolean() {
                return true;
            }
        });
        var launchMode = new LaunchModeBuildItem(LaunchMode.DEVELOPMENT, Optional.empty(), false, Optional.empty(), false);
        var settings = new Settings(Optional.of(true), Map.of(), Optional.of(AwsStack.FLOCI));
        try {
            for (String name : List.of("first", "second")) {
                var provider = new DevServicesAwsStackExtensionProvider() {
                    public void prepareAwsStackContainer(AwsStackContainer container) {
                        preparations.incrementAndGet();
                    }

                    public Function<AwsStackContainer, Map<String, String>> getClientConfig() {
                        return container -> Map.of(prefix + "." + name + ".endpoint-override",
                                container.getEndpoint().toString());
                    }
                };
                var requests = List.of(new DevServicesAwsStackProviderBuildItem("test", settings, provider));
                var additional = new ArrayList<DevServicesAdditionalConfigBuildItem>();
                var request = processor.startAwsStackDevService(docker, new DevServicesComposeProjectBuildItem(), launchMode,
                        List.of(), devServices, config.getConfigMapping(GlobalDevServicesBuildTimeConfig.class),
                        config.getConfigMapping(FlociDevServicesBuildTimeConfig.class), requests, additional::add);
                Map<String, String> actual = registry
                        .startAll(List.of(request), List.of(), additional, null).configs();
                assertEquals("http://localhost:4566", actual.get(prefix + "." + name + ".endpoint-override"));
                if (name.equals("second")) {
                    assertFalse(actual.containsKey(prefix + ".first.endpoint-override"));
                }
            }
            assertEquals(1, starts.get());
            assertEquals(1, preparations.get());
            assertEquals(0, closes.get());
        } finally {
            registry.closeOwnRunningServices();
        }
        assertEquals(1, closes.get());
    }
}
