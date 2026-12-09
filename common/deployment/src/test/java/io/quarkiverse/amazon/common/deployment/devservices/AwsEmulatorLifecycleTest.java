package io.quarkiverse.amazon.common.deployment.devservices;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.eclipse.microprofile.config.spi.ConfigProviderResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsStackProviderBuildItem;
import io.quarkiverse.amazon.common.runtime.AwsEmulatorDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.DevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig.AwsStack;
import io.quarkus.deployment.IsDockerWorking;
import io.quarkus.deployment.builditem.DevServicesAdditionalConfigBuildItem;
import io.quarkus.deployment.builditem.DevServicesCustomizerBuildItem;
import io.quarkus.deployment.builditem.DevServicesRegistryBuildItem;
import io.quarkus.deployment.builditem.DockerStatusBuildItem;
import io.quarkus.deployment.builditem.LaunchModeBuildItem;
import io.quarkus.deployment.dev.devservices.DevServicesConfig;
import io.quarkus.devservices.common.ConfigureUtil;
import io.quarkus.devservices.common.StartableContainer;
import io.quarkus.runtime.LaunchMode;
import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class AwsEmulatorLifecycleTest {
    private static final LaunchModeBuildItem DEV_MODE = new LaunchModeBuildItem(
            LaunchMode.DEVELOPMENT, Optional.empty(), false, Optional.empty(), false);

    @Test
    void recomputesClientDefaultsOnReuseAndReplacesConnectionFilesOnRestart() throws IOException {
        var config = configBuilder()
                .withDefaultValue("quarkus.renamed.async-client.tls-trust-managers-provider.type", "system-property").build();
        var registry = new DevServicesRegistryBuildItem(UUID.randomUUID(), config.getConfigMapping(DevServicesConfig.class),
                LaunchMode.DEVELOPMENT, config);
        var thread = Thread.currentThread();
        var originalLoader = thread.getContextClassLoader();
        var applicationLoader = new ClassLoader(originalLoader) {
        };
        var resolver = ConfigProviderResolver.instance();
        resolver.registerConfig(config, applicationLoader);
        Path replaced;
        try {
            thread.setContextClassLoader(applicationLoader);
            var first = start(registry, config, "first", Map.of());
            var reused = start(registry, config, "renamed", Map.of());
            assertEquals(first, reused);
            Files.delete(first.trustStore().resolveSibling("emulator_credentials"));
            assertEquals(first, start(registry, config, "renamed", Map.of()));
            Files.delete(first.trustStore().resolveSibling("emulator_credentials"));
            Files.delete(first.trustStore());
            Files.delete(first.trustStore().getParent());
            assertEquals(first, start(registry, config, "renamed", Map.of()));
            assertTrue(Files.isRegularFile(first.trustStore()));
            var restarted = start(registry, config, "renamed", Map.of("RELOAD_TEST", "changed"));
            replaced = restarted.trustStore();
            assertNotEquals(first.trustStore(), replaced);
            assertNotEquals(first.accessKey(), restarted.accessKey());
            assertFalse(Files.exists(first.trustStore().getParent()));
        } finally {
            thread.setContextClassLoader(originalLoader);
            resolver.releaseConfig(config);
            registry.closeOwnRunningServices();
        }
        assertFalse(Files.exists(replaced.getParent()));
    }

    @Test
    void discoversSharedContainerAndKeepsItRunningWhenTheConsumerCloses() {
        var ownerConfig = configBuilder().build();
        var emulatorConfig = ownerConfig.getConfigMapping(AwsEmulatorDevServicesBuildTimeConfig.class);
        var config = configBuilder()
                .withDefaultValue("quarkus.aws.devservices.aws-emulator.service-name", emulatorConfig.serviceName())
                .withDefaultValue("quarkus.aws.devservices.aws-emulator.port", "9298")
                .build();
        var registry = new DevServicesRegistryBuildItem(UUID.randomUUID(), config.getConfigMapping(DevServicesConfig.class),
                LaunchMode.DEVELOPMENT, config);
        try (var owner = new AwsEmulatorContainer(emulatorConfig, Map.of(), ownerConfig, true)) {
            owner.start();
            ClientConnection consumer;
            try {
                consumer = start(registry, config, "consumer", Map.of());
                assertEquals(owner.getConnectionInfo(), consumer.endpoint());
                assertEquals(owner.stack().getAccessKey(), consumer.accessKey());
                assertNotEquals(owner.stack().directory(), consumer.trustStore().getParent());
                assertEquals(consumer, start(registry, config, "consumer-reload", Map.of()));
            } finally {
                registry.closeOwnRunningServices();
            }
            assertFalse(Files.exists(consumer.trustStore().getParent()));
            assertTrue(owner.getContainer().isRunning());
            assertTrue(Files.exists(owner.stack().directory()));
        }
    }

    private static SmallRyeConfigBuilder configBuilder() {
        return new SmallRyeConfigBuilder().withMapping(DevServicesConfig.class)
                .withMapping(GlobalDevServicesBuildTimeConfig.class).withMapping(AwsEmulatorDevServicesBuildTimeConfig.class)
                .withDefaultValue("quarkus.aws.devservices.provider", "aws-emulator")
                .withDefaultValue("quarkus.aws.devservices.aws-emulator.service-name", "aws-emulator-" + UUID.randomUUID());
    }

    private static ClientConnection start(DevServicesRegistryBuildItem registry, SmallRyeConfig config,
            String client, Map<String, String> containerProperties) {
        var docker = new DockerStatusBuildItem(new IsDockerWorking() {
            @Override
            public boolean getAsBoolean() {
                return true;
            }
        });
        String prefix = "quarkus." + client;
        var request = new DevServicesAwsStackProviderBuildItem("s3", new Settings(containerProperties), (ignored, stack) -> {
        }, stack -> {
            var properties = stack.clientProperties(prefix, prefix + ".aws");
            stack.addTransportProperties(properties, prefix);
            return properties;
        });
        var additional = new ArrayList<DevServicesAdditionalConfigBuildItem>();
        var service = new AwsEmulatorDevServicesProcessor().start(docker, DEV_MODE,
                config.getConfigMapping(GlobalDevServicesBuildTimeConfig.class),
                config.getConfigMapping(AwsEmulatorDevServicesBuildTimeConfig.class), List.of(request), additional::add);
        var labels = new DevServicesCustomizerBuildItem((ignored, startable) -> {
            if (startable instanceof StartableContainer<?> container) {
                ConfigureUtil.configureLabels(container.getContainer(), LaunchMode.DEVELOPMENT);
            }
            return startable;
        });
        var values = registry.startAll(List.of(service), List.of(labels), additional, null).configs();
        String tls = prefix + ".sync-client.tls-trust-managers-provider";
        assertEquals("file-store", values.get(tls + ".type"));
        assertEquals("PKCS12", values.get(tls + ".file-store.type"));
        if (client.equals("renamed")) {
            assertFalse(values.containsKey(prefix + ".async-client.tls-trust-managers-provider.type"));
        }
        return new ClientConnection(values.get(prefix + ".endpoint-override"),
                values.get(prefix + ".aws.credentials.static-provider.access-key-id"),
                Path.of(values.get(tls + ".file-store.path")));
    }

    private record ClientConnection(String endpoint, String accessKey, Path trustStore) {
    }

    private record Settings(Map<String, String> containerProperties) implements DevServicesBuildTimeConfig {
        @Override
        public Optional<Boolean> enabled() {
            return Optional.empty();
        }

        @Override
        public Optional<AwsStack> provider() {
            return Optional.empty();
        }
    }
}
