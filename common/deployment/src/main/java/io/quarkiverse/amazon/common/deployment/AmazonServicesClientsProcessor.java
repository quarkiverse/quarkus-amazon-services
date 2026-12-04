package io.quarkiverse.amazon.common.deployment;

import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import jakarta.enterprise.inject.spi.DeploymentException;

import org.jboss.jandex.DotName;
import org.jboss.jandex.Type;
import org.jboss.logging.Logger;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.AmazonClientBuilder;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientBuildTimeConfig.AsyncClientType;
import io.quarkiverse.amazon.common.runtime.AwsSdkTelemetryProducer;
import io.quarkiverse.amazon.common.runtime.SdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientBuildTimeConfig.SyncClientType;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientGlobalBuildTimeConfig;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.arc.deployment.UnremovableBeanBuildItem;
import io.quarkus.bootstrap.classloading.QuarkusClassLoader;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.Produce;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import io.quarkus.deployment.builditem.nativeimage.NativeImageProxyDefinitionBuildItem;
import io.quarkus.deployment.builditem.nativeimage.NativeImageResourceBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveClassBuildItem;
import io.quarkus.deployment.builditem.nativeimage.RuntimeInitializedClassBuildItem;
import io.quarkus.deployment.builditem.nativeimage.ServiceProviderBuildItem;
import io.quarkus.runtime.configuration.ConfigurationException;
import software.amazon.awssdk.http.SdkHttpService;
import software.amazon.awssdk.http.async.SdkAsyncHttpService;

public class AmazonServicesClientsProcessor {

    private static final Logger LOG = Logger.getLogger(AmazonServicesClientsProcessor.class);

    @BuildStep
    AdditionalBeanBuildItem additionalBeans() {
        return new AdditionalBeanBuildItem(AmazonClient.class, AmazonClientBuilder.class);
    }

    @BuildStep
    void globalInterceptors(BuildProducer<AmazonClientInterceptorsPathBuildItem> producer) {
        producer.produce(
                new AmazonClientInterceptorsPathBuildItem("software/amazon/awssdk/global/handlers/execution.interceptors"));
    }

    @BuildStep
    void setupInterceptors(List<AmazonClientInterceptorsPathBuildItem> interceptors,
            List<AmazonClientExtensionBuildItem> extensions,
            BuildProducer<NativeImageResourceBuildItem> resource,
            CombinedIndexBuildItem combinedIndexBuildItem,
            List<RequireAmazonClientTransportBuilderBuildItem> amazonClients,
            BuildProducer<ReflectiveClassBuildItem> reflectiveClasses,
            BuildProducer<UnremovableBeanBuildItem> unremovables) {

        interceptors.stream().map(AmazonClientInterceptorsPathBuildItem::getInterceptorsPath)
                .forEach(path -> resource.produce(new NativeImageResourceBuildItem(path)));

        //Discover all interceptor implementations
        List<String> knownInterceptorImpls = combinedIndexBuildItem.getIndex()
                .getKnownDirectImplementations(AmazonInterceptorDotNames.EXECUTION_INTERCEPTOR_NAME)
                .stream()
                .map(c -> c.name().toString()).collect(Collectors.toList());
        knownInterceptorImpls.addAll(AmazonInterceptorDotNames.SDK_INTERCEPTOR_LIST.stream().map(DotName::toString).toList());
        if (QuarkusClassLoader.isClassPresentAtRuntime(AmazonInterceptorDotNames.XRAY_TRACING_INTERCEPTOR_NAME.toString())) {
            knownInterceptorImpls
                    .addAll(AmazonInterceptorDotNames.XRAY_TRACING_INTERCEPTOR_LIST.stream().map(DotName::toString).toList());
        }

        //Validate configurations
        for (RequireAmazonClientTransportBuilderBuildItem client : amazonClients) {
            SdkBuildTimeConfig clientSdkConfig = client.getBuildTimeSdkConfig();
            if (clientSdkConfig != null) {
                clientSdkConfig.interceptors().orElse(Collections.emptyList()).forEach(interceptorClassName -> {
                    interceptorClassName = interceptorClassName.trim();
                    if (!knownInterceptorImpls.contains(interceptorClassName)) {
                        throw new ConfigurationException(
                                String.format(
                                        "quarkus.%s.interceptors or quarkus.aws.interceptors (%s) - must list only existing implementations of software.amazon.awssdk.core.interceptor.ExecutionInterceptor",
                                        configurationPrefix(client.getAwsClientName(), extensions),
                                        clientSdkConfig.interceptors().toString()));
                    }
                });
            }
        }

        reflectiveClasses.produce(ReflectiveClassBuildItem
                .builder(knownInterceptorImpls.toArray(new String[knownInterceptorImpls.size()])).build());

        List<DotName> interceptorDotNames = knownInterceptorImpls.stream().map(DotName::createSimple)
                .collect(Collectors.toList());
        unremovables.produce(new UnremovableBeanBuildItem(beanInfo -> {
            return beanInfo.getTypes().stream()
                    .map(Type::name)
                    .anyMatch(interceptorDotNames::contains);
        }));
    }

    @BuildStep
    void runtimeInitialize(BuildProducer<RuntimeInitializedClassBuildItem> producer) {
        // FullJitterBackoffStrategy uses j.u.Ramdom, so needs to be runtime-initialized
        producer.produce(
                new RuntimeInitializedClassBuildItem("software.amazon.awssdk.core.retry.backoff.FullJitterBackoffStrategy"));
        // CachedSupplier uses j.u.Ramdom, so needs to be runtime-initialized
        producer.produce(
                new RuntimeInitializedClassBuildItem("software.amazon.awssdk.utils.cache.CachedSupplier"));
    }

    @BuildStep
    void setupTelemetry(List<RequireAmazonTelemetryBuildItem> items,
            List<AmazonClientExtensionBuildItem> extensions,
            Capabilities capabilities,
            BuildProducer<AdditionalBeanBuildItem> additionalBuildItem) {
        if (items.isEmpty())
            return;

        if (!capabilities.isPresent(Capability.OPENTELEMETRY_TRACER)) {
            throw new DeploymentException(
                    "Telemetry enabled for " + String.join(", ", items.stream()
                            .map(item -> "quarkus." + configurationPrefix(item.getConfigName(), extensions)
                                    + ".telemetry.enabled")
                            .distinct().toList())
                            + " but 'io.quarkus:quarkus-opentelemetry' dependency is missing on the classpath");
        }

        additionalBuildItem.produce(AdditionalBeanBuildItem.unremovableOf(AwsSdkTelemetryProducer.class));
    }

    private static String configurationPrefix(String service, List<AmazonClientExtensionBuildItem> extensions) {
        return extensions.stream().filter(extension -> extension.getConfigName().equals(service))
                .map(AmazonClientExtensionBuildItem::getConfigPrefix).findFirst().orElse(service);
    }

    @BuildStep
    @Produce(AmazonHttpClientsCheckedBuildItem.class)
    void setup(
            List<RequireAmazonClientTransportBuilderBuildItem> amazonClients,
            SyncHttpClientGlobalBuildTimeConfig syncGlobalConfig,
            BuildProducer<ReflectiveClassBuildItem> reflectiveClasses,
            BuildProducer<NativeImageProxyDefinitionBuildItem> proxyDefinition,
            BuildProducer<ServiceProviderBuildItem> serviceProvider) {

        reflectiveClasses
                .produce(ReflectiveClassBuildItem.builder("com.sun.xml.internal.stream.XMLInputFactoryImpl",
                        "com.sun.xml.internal.stream.XMLOutputFactoryImpl").methods().build());

        boolean syncTransportNeeded = amazonClients.stream().anyMatch(item -> item.getSyncClassName().isPresent());
        boolean asyncTransportNeeded = amazonClients.stream().anyMatch(item -> item.getAsyncClassName().isPresent());
        final Predicate<RequireAmazonClientTransportBuilderBuildItem> isSyncApache = client -> client
                .getBuildTimeSyncConfig().type() == SyncClientType.APACHE;
        final Predicate<RequireAmazonClientTransportBuilderBuildItem> isSyncApache5 = client -> client
                .getBuildTimeSyncConfig().type() == SyncClientType.APACHE5;
        final Predicate<RequireAmazonClientTransportBuilderBuildItem> isSyncCrt = client -> client
                .getBuildTimeSyncConfig().type() == SyncClientType.AWS_CRT;
        final Predicate<RequireAmazonClientTransportBuilderBuildItem> isAsyncNetty = client -> client
                .getBuildTimeAsyncConfig().type() == AsyncClientType.NETTY;

        // Register what's needed depending on the clients in the classpath and the configuration.
        // We use the configuration to guide us but if we don't have any clients configured,
        // we still register what's needed depending on what is in the classpath.
        boolean isSyncApacheInClasspath = new AmazonHttpClients.IsAmazonApacheHttpServicePresent().getAsBoolean();
        boolean isSyncApache5InClasspath = new AmazonHttpClients.IsAmazonApache5HttpServicePresent().getAsBoolean();
        boolean isSyncUrlConnectionInClasspath = new AmazonHttpClients.IsAmazonUrlConnectionHttpServicePresent().getAsBoolean();
        boolean isAsyncNettyInClasspath = new AmazonHttpClients.IsAmazonNettyHttpServicePresent().getAsBoolean();
        boolean isAwsCrtInClasspath = new AmazonHttpClients.IsAmazonAwsCrtHttpServicePresent().getAsBoolean();

        // Check that the clients required by the configuration are available
        if (syncTransportNeeded) {
            List<String> apacheClientNames = amazonClients.stream().filter(isSyncApache)
                    .map(RequireAmazonClientTransportBuilderBuildItem::getAwsClientName).toList();
            if (!apacheClientNames.isEmpty()) {
                if (isSyncApacheInClasspath) {
                    warnApacheDeprecated(syncGlobalConfig, String.format(
                            "The Apache HTTP client is configured for %s. Set quarkus.<client>.sync-client.type=apache5 and replace the software.amazon.awssdk:apache-client dependency with software.amazon.awssdk:apache5-client.",
                            String.join(", ", apacheClientNames)));
                    registerSyncApacheClient(proxyDefinition, serviceProvider);
                } else {
                    throw missingDependencyException("apache-client");
                }
            } else if (amazonClients.stream().filter(isSyncApache5).findAny().isPresent()) {
                if (isSyncApache5InClasspath) {
                    registerSyncApache5Client(proxyDefinition, serviceProvider);
                } else {
                    throw missingDependencyException("apache5-client");
                }
            } else if (amazonClients.stream().filter(isSyncCrt).findAny().isPresent()) {
                if (isAwsCrtInClasspath) {
                    registerSyncAwsCrtClient(serviceProvider);
                } else {
                    throw missingDependencyException("aws-crt-client");
                }
            } else {
                if (isSyncUrlConnectionInClasspath) {
                    registerSyncUrlConnectionClient(serviceProvider);
                } else {
                    throw missingDependencyException("url-connection-client");
                }
            }
        } else {
            // even if we don't register any clients via configuration, we still register the clients
            // but this time only based on the classpath.
            if (isSyncApacheInClasspath) {
                warnApacheDeprecated(syncGlobalConfig,
                        "The Apache HTTP client is registered because software.amazon.awssdk:apache-client is on the classpath. Replace it with software.amazon.awssdk:apache5-client.");
                registerSyncApacheClient(proxyDefinition, serviceProvider);
            } else if (isSyncApache5InClasspath) {
                registerSyncApache5Client(proxyDefinition, serviceProvider);
            } else if (isSyncUrlConnectionInClasspath) {
                registerSyncUrlConnectionClient(serviceProvider);
            }
        }

        if (asyncTransportNeeded) {
            if (amazonClients.stream().filter(isAsyncNetty).findAny().isPresent()) {
                if (isAsyncNettyInClasspath) {
                    registerAsyncNettyClient(serviceProvider);
                } else {
                    throw missingDependencyException("netty-nio-client");
                }
            } else {
                if (isAwsCrtInClasspath) {
                    registerAsyncAwsCrtClient(serviceProvider);
                } else {
                    throw missingDependencyException("aws-crt-client");
                }
            }
        } else {
            // even if we don't register any clients via configuration, we still register the clients
            // but this time only based on the classpath.
            if (isAsyncNettyInClasspath) {
                registerAsyncNettyClient(serviceProvider);
            } else if (isAwsCrtInClasspath) {
                registerAsyncAwsCrtClient(serviceProvider);
            }
        }
    }

    private static void warnApacheDeprecated(SyncHttpClientGlobalBuildTimeConfig syncGlobalConfig, String detail) {
        if (!syncGlobalConfig.apacheDeprecationWarning()) {
            return;
        }
        LOG.warn("The AWS SDK has deprecated the Apache HTTP client in favor of the Apache 5.x HTTP client. " + detail
                + " Set quarkus.aws.sync-client.apache-deprecation-warning=false to disable this warning.");
    }

    private static void registerSyncApacheClient(BuildProducer<NativeImageProxyDefinitionBuildItem> proxyDefinition,
            BuildProducer<ServiceProviderBuildItem> serviceProvider) {
        proxyDefinition
                .produce(new NativeImageProxyDefinitionBuildItem("org.apache.http.conn.HttpClientConnectionManager",
                        "org.apache.http.pool.ConnPoolControl",
                        "software.amazon.awssdk.http.apache.internal.conn.Wrapped"));

        serviceProvider.produce(
                new ServiceProviderBuildItem(SdkHttpService.class.getName(), AmazonHttpClients.APACHE_HTTP_SERVICE));
    }

    private static void registerSyncApache5Client(BuildProducer<NativeImageProxyDefinitionBuildItem> proxyDefinition,
            BuildProducer<ServiceProviderBuildItem> serviceProvider) {
        serviceProvider.produce(
                new ServiceProviderBuildItem(SdkHttpService.class.getName(), AmazonHttpClients.APACHE5_HTTP_SERVICE));
    }

    private static void registerSyncAwsCrtClient(BuildProducer<ServiceProviderBuildItem> serviceProvider) {
        serviceProvider.produce(
                new ServiceProviderBuildItem(SdkHttpService.class.getName(),
                        AmazonHttpClients.AWS_CRT_HTTP_SERVICE));
    }

    private static void registerSyncUrlConnectionClient(BuildProducer<ServiceProviderBuildItem> serviceProvider) {
        serviceProvider.produce(
                new ServiceProviderBuildItem(SdkHttpService.class.getName(), AmazonHttpClients.URL_CONNECTION_HTTP_SERVICE));
    }

    private static void registerAsyncNettyClient(BuildProducer<ServiceProviderBuildItem> serviceProvider) {
        serviceProvider.produce(
                new ServiceProviderBuildItem(SdkAsyncHttpService.class.getName(),
                        AmazonHttpClients.NETTY_HTTP_SERVICE));
    }

    private static void registerAsyncAwsCrtClient(BuildProducer<ServiceProviderBuildItem> serviceProvider) {
        serviceProvider.produce(
                new ServiceProviderBuildItem(SdkAsyncHttpService.class.getName(),
                        AmazonHttpClients.AWS_CRT_HTTP_SERVICE));
    }

    private DeploymentException missingDependencyException(String dependencyName) {
        return new DeploymentException("Missing 'software.amazon.awssdk:" + dependencyName + "' dependency on the classpath");
    }
}
