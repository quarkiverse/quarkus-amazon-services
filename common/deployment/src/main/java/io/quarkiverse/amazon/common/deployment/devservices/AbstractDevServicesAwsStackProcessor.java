package io.quarkiverse.amazon.common.deployment.devservices;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.jboss.logging.Logger;
import org.testcontainers.containers.GenericContainer;

import io.quarkiverse.amazon.common.deployment.spi.AwsStackContainer;
import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsStackExtensionProvider;
import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsStackProviderBuildItem;
import io.quarkiverse.amazon.common.runtime.AwsStackDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.DevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.builditem.DevServicesAdditionalConfigBuildItem;
import io.quarkus.deployment.builditem.DevServicesComposeProjectBuildItem;
import io.quarkus.deployment.builditem.DevServicesResultBuildItem;
import io.quarkus.deployment.builditem.DevServicesSharedNetworkBuildItem;
import io.quarkus.deployment.builditem.DockerStatusBuildItem;
import io.quarkus.deployment.builditem.LaunchModeBuildItem;
import io.quarkus.deployment.builditem.Startable;
import io.quarkus.deployment.dev.devservices.DevServicesConfig;
import io.quarkus.devservices.common.ComposeLocator;
import io.quarkus.devservices.common.ContainerLocator;
import io.smallrye.common.os.OS;

/**
 * Abstract base processor for AWS stack dev services.
 * <p>
 * This processor is responsible for:
 * 1. Consuming all {@link DevServicesAwsStackProviderBuildItem} instances from service processors
 * 2. Managing a stack container lifecycle using the new Quarkus Dev Services API
 * 3. Publishing configuration for each requested service
 */
public abstract class AbstractDevServicesAwsStackProcessor {

    protected static final Logger log = Logger.getLogger(AbstractDevServicesAwsStackProcessor.class);

    /**
     * Returns the feature name for this stack (e.g., "amazon-ministack").
     */
    protected abstract String getFeatureName();

    /**
     * Returns the dev service label for this stack (e.g., "quarkus-dev-service-ministack").
     */
    protected abstract String getDevServiceLabel();

    /**
     * Returns the port used by this stack.
     */
    protected abstract int getStackPort();

    /**
     * Returns the container locator for this stack.
     */
    protected abstract ContainerLocator getContainerLocator();

    /**
     * Creates a Startable container for this stack.
     */
    protected abstract Startable createContainer(DevServicesComposeProjectBuildItem composeProjectBuildItem,
            GlobalDevServicesBuildTimeConfig globalConfig, AwsStackDevServicesBuildTimeConfig config, boolean useSharedNetwork,
            LaunchModeBuildItem launchMode, List<DevServicesAwsStackProviderBuildItem> requestedServices);

    /**
     * Creates an AwsStackContainer from an endpoint string.
     */
    protected abstract AwsStackContainer createAwsStackContainerFromEndpoint(String endpoint);

    public DevServicesResultBuildItem startAwsStackDevService(
            DockerStatusBuildItem dockerStatusBuildItem,
            DevServicesComposeProjectBuildItem compose,
            LaunchModeBuildItem launchMode,
            List<DevServicesSharedNetworkBuildItem> sharedNetwork,
            DevServicesConfig devServicesConfig,
            GlobalDevServicesBuildTimeConfig globalConfig,
            AwsStackDevServicesBuildTimeConfig config,
            List<DevServicesAwsStackProviderBuildItem> requestedServices,
            BuildProducer<DevServicesAdditionalConfigBuildItem> additionalConfig) {

        if (requestedServices.isEmpty()) {
            log.debug("No extension requested dev services for Amazon Services, skipping the startup of dev services.");
            return null;
        }

        if (devServiceDisabled(dockerStatusBuildItem, config, requestedServices)) {
            return null;
        }
        boolean shared = config.shared().orElse(globalConfig.shared());
        boolean useSharedNetwork = DevServicesSharedNetworkBuildItem.isSharedNetworkRequired(devServicesConfig, sharedNetwork);

        // Try to locate an existing shared container
        ContainerLocator containerLocator = getContainerLocator();
        return containerLocator.locateContainer(config.serviceName(), shared, launchMode.getLaunchMode())
                .or(() -> ComposeLocator.locateContainer(compose, List.of(config.resolvedImageName()), getStackPort(),
                        launchMode.getLaunchMode(), useSharedNetwork))
                .map(containerAddress -> {
                    // Found existing container - reuse it
                    var endpoint = ensureScheme(containerAddress.getUrl());
                    reuseStackContainer(endpoint, config, requestedServices);
                    Map<String, String> discoveredConfig = buildDiscoveredConfig(endpoint, requestedServices);
                    return DevServicesResultBuildItem.discovered()
                            .feature(getFeatureName())
                            .containerId(containerAddress.getId())
                            .config(discoveredConfig)
                            .build();
                })
                .orElseGet(() -> {
                    String endpointKey = "io.quarkiverse.amazon.devservices." + getFeatureName() + ".endpoint";
                    additionalConfig.produce(clientConfig(endpointKey, requestedServices));
                    return DevServicesResultBuildItem.owned()
                            .feature(getFeatureName())
                            .serviceName(config.serviceName())
                            .serviceConfig(buildServiceConfig(globalConfig, config, requestedServices))
                            .startable(() -> createContainer(compose, globalConfig, config, useSharedNetwork, launchMode,
                                    requestedServices))
                            // Cache only the connection; client properties must be recalculated on every augmentation.
                            .configProvider(s -> connectionConfig(endpointKey, s))
                            .postStartHook(s -> logStartedAndPrepareStackContainer(s, requestedServices))
                            .build();
                });
    }

    /** Connection metadata cached with an owned service, independently of per-augmentation client defaults. */
    protected Map<String, String> connectionConfig(String endpointKey, Startable stack) {
        return Map.of(endpointKey, stack.getConnectionInfo());
    }

    /**
     * Prepends {@code http://} to an endpoint string if it does not already
     * have a scheme. {@link io.quarkus.devservices.common.ContainerAddress#getUrl()}
     * returns a bare {@code host:port} string, which {@link java.net.URI#create(String)}
     * misinterprets — treating the host as the URI scheme.
     * <p>
     *
     * @param endpoint the endpoint string, possibly without a scheme
     * @return the endpoint with an {@code http://} scheme, or unchanged if
     *         it already has one, or {@code null} if the input is {@code null}
     */
    static String ensureScheme(String endpoint) {
        if (endpoint == null) {
            return null;
        }
        if (endpoint.startsWith("http://") || endpoint.startsWith("https://")) {
            return endpoint;
        }
        return "http://" + endpoint;
    }

    /**
     * Lets the stack call the application back through {@code host.docker.internal} (e.g. SNS HTTP subscriptions).
     * Docker Desktop resolves this name, plain Docker on Linux does not.
     * Linux only, so the mapping never overrides a desktop engine (e.g. Rancher Desktop) that resolves it its own way.
     */
    protected static void configureHostAccess(GenericContainer<?> container) {
        if (OS.current() == OS.LINUX) {
            container.withExtraHost("host.docker.internal", "host-gateway");
        }
    }

    private void logStartedAndPrepareStackContainer(Startable s,
            List<DevServicesAwsStackProviderBuildItem> requestedServices) {
        String prettyRequestServicesName = String.join(", ",
                requestedServices.stream().map(requestedService -> requestedService.getServiceName()).toArray(String[]::new));
        logStarted(getFeatureName(), prettyRequestServicesName, s.getConnectionInfo());
        AwsStackContainer awsStackContainer = createAwsStackContainerFromEndpoint(s.getConnectionInfo());
        requestedServices.forEach(requestedService -> requestedService.getDevProvider()
                .prepareAwsStackContainer(awsStackContainer));
    }

    private void reuseStackContainer(String endpointOverride, AwsStackDevServicesBuildTimeConfig config,
            List<DevServicesAwsStackProviderBuildItem> requestedServices) {
        AwsStackContainer awsStackContainer = createAwsStackContainerFromEndpoint(endpointOverride);
        requestedServices.forEach(requestedService -> requestedService.getDevProvider()
                .reuseAwsStackContainer(awsStackContainer));
    }

    private static void logStarted(String featureName, String prettyRequestServicesName, String endpointOverride) {
        log.infof(
                "Dev Services (%s) for Amazon Services started for services: %s. Other Quarkus applications in dev mode will find the "
                        + "stack automatically. You can connect to the stack at %s.",
                featureName, prettyRequestServicesName,
                endpointOverride);
    }

    private boolean devServiceDisabled(DockerStatusBuildItem dockerStatusBuildItem,
            AwsStackDevServicesBuildTimeConfig config,
            List<DevServicesAwsStackProviderBuildItem> requestedServices) {

        if (!config.enabled().orElse(true)) {
            // explicitly disabled
            log.debug("Not starting dev services for Amazon Services, as it has been disabled in the config.");
            return true;
        }

        if (!dockerStatusBuildItem.isContainerRuntimeAvailable()) {
            log.warn(
                    "Docker isn't working, dev services for Amazon Services is not available. Please configure the endpoint-override properties.");
            return true;
        }

        return false;
    }

    private Map<String, String> buildDiscoveredConfig(String endpoint,
            List<DevServicesAwsStackProviderBuildItem> requestedServices) {
        Map<String, String> config = new HashMap<>();
        AwsStackContainer awsStackContainer = createAwsStackContainerFromEndpoint(endpoint);

        for (DevServicesAwsStackProviderBuildItem requestedService : requestedServices) {
            DevServicesAwsStackExtensionProvider provider = requestedService.getDevProvider();
            config.putAll(provider.getClientConfig().apply(awsStackContainer));
        }

        return config;
    }

    DevServicesAdditionalConfigBuildItem clientConfig(String endpointKey,
            List<DevServicesAwsStackProviderBuildItem> requestedServices) {
        return new DevServicesAdditionalConfigBuildItem(config -> {
            String endpoint = config.get(endpointKey);
            return endpoint == null ? Map.of() : buildDiscoveredConfig(endpoint, requestedServices);
        });
    }

    static ServiceConfig buildServiceConfig(GlobalDevServicesBuildTimeConfig globalConfig,
            AwsStackDevServicesBuildTimeConfig config,
            List<DevServicesAwsStackProviderBuildItem> requestedServices) {
        return new ServiceConfig(globalConfig, config, requestedServices.stream()
                .collect(Collectors.groupingBy(DevServicesAwsStackProviderBuildItem::getServiceName,
                        Collectors.mapping(DevServicesAwsStackProviderBuildItem::getConfig, Collectors.toSet()))));
    }

    public record ServiceConfig(GlobalDevServicesBuildTimeConfig globalConfig,
            AwsStackDevServicesBuildTimeConfig stackConfig,
            Map<String, Set<DevServicesBuildTimeConfig>> serviceConfigs) {
    }
}
