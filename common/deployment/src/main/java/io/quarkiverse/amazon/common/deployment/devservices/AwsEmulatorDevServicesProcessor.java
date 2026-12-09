package io.quarkiverse.amazon.common.deployment.devservices;

import static io.quarkiverse.amazon.common.deployment.devservices.AbstractDevServicesAwsStackProcessor.clientProperties;
import static io.quarkiverse.amazon.common.deployment.devservices.AbstractDevServicesAwsStackProcessor.serviceConfigs;

import java.net.URI;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.config.ConfigProvider;
import org.jboss.logging.Logger;
import org.testcontainers.DockerClientFactory;

import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.exception.NotFoundException;

import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsStackProviderBuildItem;
import io.quarkiverse.amazon.common.runtime.AwsEmulatorDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig.AwsStack;
import io.quarkus.deployment.IsDevServicesSupportedByLaunchMode;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.BuildSteps;
import io.quarkus.deployment.builditem.DevServicesAdditionalConfigBuildItem;
import io.quarkus.deployment.builditem.DevServicesResultBuildItem;
import io.quarkus.deployment.builditem.DockerStatusBuildItem;
import io.quarkus.deployment.builditem.LaunchModeBuildItem;
import io.quarkus.deployment.builditem.Startable;
import io.quarkus.deployment.dev.devservices.DevServicesConfig;
import io.quarkus.devservices.common.ContainerAddress;
import io.quarkus.devservices.common.ContainerLocator;
import io.quarkus.runtime.LaunchMode;

@BuildSteps(onlyIf = { IsDevServicesSupportedByLaunchMode.class, DevServicesConfig.Enabled.class })
public class AwsEmulatorDevServicesProcessor {
    private static final Logger LOG = Logger.getLogger(AwsEmulatorDevServicesProcessor.class);
    static final String LABEL = "quarkus-dev-service-aws-emulator";
    static final String ENDPOINT_KEY = "io.quarkiverse.amazon.devservices.aws-emulator.endpoint";
    private static final String DIRECTORY_KEY = "io.quarkiverse.amazon.devservices.aws-emulator.connection-directory";
    private static final String CONTAINER_ID_KEY = "io.quarkiverse.amazon.devservices.aws-emulator.container-id";
    private static final String STARTED_AT_KEY = "io.quarkiverse.amazon.devservices.aws-emulator.started-at";

    @BuildStep
    DevServicesResultBuildItem start(DockerStatusBuildItem docker, LaunchModeBuildItem launchMode,
            GlobalDevServicesBuildTimeConfig globalConfig,
            AwsEmulatorDevServicesBuildTimeConfig config, List<DevServicesAwsStackProviderBuildItem> requests,
            BuildProducer<DevServicesAdditionalConfigBuildItem> additionalConfig) {
        var services = requests.stream()
                .filter(request -> request.getConfig().provider().orElse(globalConfig.provider()) == AwsStack.AWS_EMULATOR)
                .toList();
        if (services.isEmpty() || !config.enabled().orElse(true)) {
            return null;
        }
        if (!docker.isContainerRuntimeAvailable()) {
            LOG.warn(
                    "AWS Emulator Dev Services requires a container runtime. Configure an endpoint override to connect manually.");
            return null;
        }

        var environment = new HashMap<>(globalConfig.containerProperties());
        environment.putAll(config.containerProperties());
        services.forEach(request -> environment.putAll(request.getConfig().containerProperties()));
        var applicationConfig = ConfigProvider.getConfig();
        boolean shared = launchMode.getLaunchMode() == LaunchMode.DEVELOPMENT && config.shared().orElse(globalConfig.shared());
        var existing = new ContainerLocator(LABEL, AwsEmulatorContainer.CONTAINER_PORT)
                .locateContainer(config.serviceName(), shared, launchMode.getLaunchMode())
                .flatMap(SharedContainer::inspect);

        additionalConfig.produce(new DevServicesAdditionalConfigBuildItem(properties -> {
            String endpoint = properties.get(ENDPOINT_KEY);
            return endpoint == null ? Map.of()
                    : clientProperties(AwsEmulatorContainer.reload(URI.create(endpoint), Path.of(properties.get(DIRECTORY_KEY)),
                            properties.get(CONTAINER_ID_KEY), properties.get(STARTED_AT_KEY), applicationConfig), services);
        }));
        return DevServicesResultBuildItem.<Connection> owned()
                .feature("amazon-aws-emulator")
                .serviceName(config.serviceName())
                .serviceConfig(List.of(config, shared, Map.copyOf(environment), serviceConfigs(services),
                        existing.map(SharedContainer::identity).orElse(List.of())))
                // Quarkus owns the local connection files even when another application owns the container.
                .startable(() -> existing.<Connection> map(container -> new AwsEmulatorContainer.Attached(
                        container.info(), container.address().getPort(), applicationConfig))
                        .orElseGet(() -> new AwsEmulatorContainer(config, environment, applicationConfig, shared)))
                .configProvider(container -> Map.of(ENDPOINT_KEY, container.getConnectionInfo(),
                        DIRECTORY_KEY, container.stack().directory().toString(),
                        CONTAINER_ID_KEY, container.getContainerId(),
                        STARTED_AT_KEY, container.stack().startedAt()))
                .postStartHook(container -> {
                    var stack = container.stack();
                    services.forEach(service -> service.getDevProvider().prepareAwsStackContainer(stack));
                    LOG.infof("AWS Emulator Dev Services %s at %s",
                            existing.isPresent() ? "joined a shared container" : "started", stack.getEndpoint());
                })
                .build();
    }

    interface Connection extends Startable {
        AwsEmulatorContainer.Stack stack();
    }

    private record SharedContainer(ContainerAddress address, InspectContainerResponse info) {
        static Optional<SharedContainer> inspect(ContainerAddress address) {
            try {
                var info = DockerClientFactory.lazyClient().inspectContainerCmd(address.getId()).exec();
                return Boolean.TRUE.equals(info.getState().getRunning()) ? Optional.of(new SharedContainer(address, info))
                        : Optional.empty();
            } catch (NotFoundException e) {
                return Optional.empty();
            }
        }

        List<Object> identity() {
            return List.of(address.getId(), address.getPort(), info.getState().getStartedAt());
        }
    }
}
