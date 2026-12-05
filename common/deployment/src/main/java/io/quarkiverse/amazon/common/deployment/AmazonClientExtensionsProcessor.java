package io.quarkiverse.amazon.common.deployment;

import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.getNamedClientInjection;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.injectionPointAnnotationsBuilder;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.namedBuilder;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.namedClient;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.telemetryBuilder;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.untracedBuilder;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ScheduledExecutorService;
import java.util.stream.Collectors;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Singleton;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;
import org.jboss.jandex.ParameterizedType;
import org.jboss.jandex.Type;

import io.quarkiverse.amazon.common.runtime.AmazonClientAsyncTransport;
import io.quarkiverse.amazon.common.runtime.AmazonClientBuilderConfigurator;
import io.quarkiverse.amazon.common.runtime.AmazonClientConfigurator;
import io.quarkiverse.amazon.common.runtime.AmazonClientCreator;
import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonClientSyncTransport;
import io.quarkiverse.amazon.common.runtime.AmazonClientTelemetryBuilderCreator;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.SdkAutoCloseableDestroyer;
import io.quarkus.arc.deployment.BeanRegistrationPhaseBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem.ExtendedBeanConfigurator;
import io.quarkus.arc.processor.DotNames;
import io.quarkus.arc.processor.InjectionPointInfo;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.Consume;
import io.quarkus.deployment.builditem.ExtensionSslNativeSupportBuildItem;
import io.quarkus.deployment.builditem.FeatureBuildItem;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.awscore.presigner.SdkPresigner;

public class AmazonClientExtensionsProcessor {

    @BuildStep
    void setup(
            List<AmazonClientExtensionBuildItem> amazonExtensions,
            BuildProducer<ExtensionSslNativeSupportBuildItem> extensionSslNativeSupport,
            BuildProducer<FeatureBuildItem> feature,
            BuildProducer<AmazonClientInterceptorsPathBuildItem> interceptors) {

        amazonExtensions.forEach(extension -> setupExtension(extension, extensionSslNativeSupport, feature, interceptors));
    }

    protected void setupExtension(
            AmazonClientExtensionBuildItem extension,
            BuildProducer<ExtensionSslNativeSupportBuildItem> extensionSslNativeSupport,
            BuildProducer<FeatureBuildItem> feature,
            BuildProducer<AmazonClientInterceptorsPathBuildItem> interceptors) {

        feature.produce(new FeatureBuildItem(extension.getAmazonServiceClientName()));
        extensionSslNativeSupport.produce(new ExtensionSslNativeSupportBuildItem(extension.getAmazonServiceClientName()));
        interceptors.produce(new AmazonClientInterceptorsPathBuildItem(extension.getBuiltinInterceptorsPath()));
    }

    @BuildStep
    void discoverClientInjectionPoints(
            List<AmazonClientExtensionBuildItem> amazonExtensions,
            BeanRegistrationPhaseBuildItem beanRegistrationPhase,
            BuildProducer<RequireAmazonClientInjectionBuildItem> requireClientInjectionProducer) {

        amazonExtensions.forEach(extension -> discoverClientInjectionPointsInternal(extension, beanRegistrationPhase,
                requireClientInjectionProducer));
    }

    protected void discoverClientInjectionPointsInternal(
            AmazonClientExtensionBuildItem extension,
            BeanRegistrationPhaseBuildItem beanRegistrationPhase,
            BuildProducer<RequireAmazonClientInjectionBuildItem> requireClientInjectionProducer) {

        // Discover all clients injections
        for (InjectionPointInfo injectionPoint : beanRegistrationPhase.getInjectionPoints()) {

            Type injectedType = getInjectedType(injectionPoint);

            if (extension.getSyncClientName().equals(injectedType.name())) {
                requireClientInjectionProducer
                        .produce(new RequireAmazonClientInjectionBuildItem(extension.getSyncClientName(),
                                getNamedClientInjection(injectionPoint)));
            }
            if (extension.getAsyncClientName().equals(injectedType.name())) {
                requireClientInjectionProducer
                        .produce(new RequireAmazonClientInjectionBuildItem(extension.getAsyncClientName(),
                                getNamedClientInjection(injectionPoint)));
            }
            if (extension.getPresignerClientName() != null && extension.getPresignerClientName().equals(injectedType.name())) {
                requireClientInjectionProducer
                        .produce(new RequireAmazonClientInjectionBuildItem(extension.getPresignerClientName(),
                                getNamedClientInjection(injectionPoint)));
            }
        }
    }

    private Type getInjectedType(InjectionPointInfo injectionPoint) {
        Type requiredType = injectionPoint.getRequiredType();
        Type injectedType = requiredType;

        if (DotNames.INSTANCE.equals(requiredType.name()) && requiredType instanceof ParameterizedType) {
            injectedType = requiredType.asParameterizedType().arguments().get(0);
        }

        return injectedType;
    }

    @BuildStep
    void discover(
            List<AmazonClientExtensionBuildItem> amazonExtensions,
            List<RequireAmazonClientInjectionBuildItem> amazonClientInjectionPoints,
            BuildProducer<RequireAmazonClientBuildItem> requireClientProducer) {

        amazonExtensions.forEach(extension -> discoverClient(extension, amazonClientInjectionPoints, requireClientProducer));
    }

    protected void discoverClient(
            AmazonClientExtensionBuildItem extension,
            List<RequireAmazonClientInjectionBuildItem> amazonClientInjectionPoints,
            BuildProducer<RequireAmazonClientBuildItem> requireClientProducer) {
        Optional<DotName> syncClassName = Optional.empty();
        Optional<DotName> asyncClassName = Optional.empty();

        for (RequireAmazonClientInjectionBuildItem requireInjectionPoint : amazonClientInjectionPoints) {
            if (extension.getSyncClientName().equals(requireInjectionPoint.getClassName())) {
                syncClassName = Optional.of(extension.getSyncClientName());
            }
            if (extension.getAsyncClientName().equals(requireInjectionPoint.getClassName())) {
                asyncClassName = Optional.of(extension.getAsyncClientName());
            }
        }

        if (syncClassName.isPresent() || asyncClassName.isPresent()) {
            requireClientProducer.produce(new RequireAmazonClientBuildItem(syncClassName, asyncClassName));
        }
    }

    @BuildStep
    void discoverTelemetry(
            List<AmazonClientExtensionBuildItem> amazonExtensions,
            BuildProducer<RequireAmazonTelemetryBuildItem> telemetryProducer,
            Capabilities capabilities) {

        amazonExtensions.forEach(extension -> discoverTelemetry(extension, telemetryProducer, capabilities));
    }

    protected void discoverTelemetry(
            AmazonClientExtensionBuildItem extension,
            BuildProducer<RequireAmazonTelemetryBuildItem> telemetryProducer,
            Capabilities capabilities) {
        if (extension.getHasSdkBuildTimeConfig().sdk().telemetry()
                .orElse(capabilities.isPresent(Capability.OPENTELEMETRY_TRACER))) {
            telemetryProducer.produce(new RequireAmazonTelemetryBuildItem(extension.getConfigName()));
        }
    }

    @BuildStep
    void setupClient(
            List<AmazonClientExtensionBuildItem> amazonExtensions,
            List<RequireAmazonClientBuildItem> clientRequirements,
            BuildProducer<RequireAmazonClientTransportBuilderBuildItem> clientProducer) {

        amazonExtensions.forEach(extension -> setupClient(extension, clientRequirements, clientProducer));
    }

    protected void setupClient(
            AmazonClientExtensionBuildItem extension,
            List<RequireAmazonClientBuildItem> clientRequirements,
            BuildProducer<RequireAmazonClientTransportBuilderBuildItem> clientProducer) {

        Optional<DotName> syncClassName = Optional.empty();
        Optional<DotName> asyncClassName = Optional.empty();

        for (RequireAmazonClientBuildItem clientRequirement : clientRequirements) {

            if (clientRequirement.getSyncClassName().filter(extension.getSyncClientName()::equals).isPresent()) {
                syncClassName = Optional.of(extension.getSyncClientName());
            }
            if (clientRequirement.getAsyncClassName().filter(extension.getAsyncClientName()::equals).isPresent()) {
                asyncClassName = Optional.of(extension.getAsyncClientName());
            }
        }
        if (syncClassName.isPresent() || asyncClassName.isPresent()) {
            clientProducer.produce(
                    new RequireAmazonClientTransportBuilderBuildItem(syncClassName, asyncClassName, extension.getConfigName(),
                            extension.getHasSdkBuildTimeConfig().sdk(), extension.getBuildSyncConfig(),
                            extension.getBuildAsyncConfig()));
        }
    }

    @BuildStep
    @Consume(AmazonHttpClientsCheckedBuildItem.class)
    void createClientBuilders(
            List<AmazonClientExtensionBuildItem> amazonExtensions,
            ServiceRegistrar registrar,
            List<RequireAmazonClientInjectionBuildItem> amazonClientInjections,
            List<RequireAmazonTelemetryBuildItem> amazonRequireTelemtryClients,
            List<AmazonClientSyncTransportBuildItem> syncTransports,
            List<AmazonClientAsyncTransportBuildItem> asyncTransports,
            BuildProducer<AmazonClientBuilderBuildItem> clientBuilders,
            BuildProducer<SyntheticBeanBuildItem> syntheticBeans,
            BuildProducer<AmazonClientSyncResultBuildItem> clientSync,
            BuildProducer<AmazonClientAsyncResultBuildItem> clientAsync,
            Capabilities capabilities) {
        boolean vertxPresent = capabilities.isPresent(Capability.VERTX);
        amazonExtensions.forEach(extension -> createClientBuilders(
                extension,
                registrar,
                amazonClientInjections,
                amazonRequireTelemtryClients,
                syncTransports,
                asyncTransports,
                clientBuilders,
                syntheticBeans,
                clientSync,
                clientAsync,
                vertxPresent));
    }

    protected void createClientBuilders(
            AmazonClientExtensionBuildItem extension,
            ServiceRegistrar registrar,
            List<RequireAmazonClientInjectionBuildItem> amazonClientInjections,
            List<RequireAmazonTelemetryBuildItem> amazonRequireTelemtryClients,
            List<AmazonClientSyncTransportBuildItem> amazonClientSyncTransports,
            List<AmazonClientAsyncTransportBuildItem> amazonClientAsyncTransports,
            BuildProducer<AmazonClientBuilderBuildItem> clientBuilders,
            BuildProducer<SyntheticBeanBuildItem> syntheticBeans,
            BuildProducer<AmazonClientSyncResultBuildItem> clientSync,
            BuildProducer<AmazonClientAsyncResultBuildItem> clientAsync,
            boolean vertxPresent) {

        String configName = extension.getConfigName();
        DotName syncClientName = extension.getSyncClientName();
        Class<?> syncClientBuilderClass = extension.getSyncClientBuilderClass();
        DotName asyncClientName = extension.getAsyncClientName();
        Class<?> asyncClientBuilderClass = extension.getAsyncClientBuilderClass();
        DotName presignerClientName = extension.getPresignerClientName();
        Class<?> presignerBuilderClass = extension.getPresignerBuilderClass();
        // captured by the services below, hence immutable
        List<String> interceptors = List.copyOf(extension.getHasSdkBuildTimeConfig().sdk().interceptors().orElse(List.of()));

        boolean hasSyncTransport = amazonClientSyncTransports.stream()
                .anyMatch(c -> configName.equals(c.getAwsClientName()));
        boolean hasAsyncTransport = amazonClientAsyncTransports.stream()
                .anyMatch(c -> configName.equals(c.getAwsClientName()));

        boolean addOpenTelemetry = amazonRequireTelemtryClients
                .stream()
                .anyMatch(c -> configName.equals(c.getConfigName()));

        if (!hasSyncTransport && !hasAsyncTransport && presignerBuilderClass == null) {
            return;
        }

        // requiring named clients can originate from multiple sources and we may have duplicates
        Collection<String> syncClientNames = amazonClientInjections.stream()
                .filter(c -> syncClientName.equals(c.getClassName()))
                .map(c -> c.getName())
                .distinct()
                .collect(Collectors.toSet());

        Collection<String> asyncClientNames = amazonClientInjections.stream()
                .filter(c -> asyncClientName.equals(c.getClassName()))
                .map(c -> c.getName())
                .distinct()
                .collect(Collectors.toSet());

        Collection<String> presignerClientNames = amazonClientInjections.stream()
                .filter(c -> presignerClientName != null && presignerClientName.equals(c.getClassName()))
                .map(c -> c.getName())
                .distinct()
                .collect(Collectors.toSet());

        if (hasSyncTransport && !syncClientNames.isEmpty()) {
            for (String clientName : syncClientNames) {
                registrar.forService(builderType(syncClientBuilderClass), clientName)
                        .atPhase(Phase.DATA)
                        .require(AmazonClientFactory.class, configName)
                        .require(AmazonSdkConfig.class)
                        .require(AmazonClientSyncTransport.class, configName)
                        .require(ScheduledExecutorService.class)
                        .onStart((ctx, factory, globalConfig, transport, executor) -> AmazonClientConfigurator.configure(
                                AmazonClientBuilderConfigurator.createSyncBuilder(factory.getSyncBuilder(clientName),
                                        transport.builder()),
                                factory.getAmazonClientsConfig(), globalConfig, interceptors, executor, configName,
                                clientName));

                clientBuilders.produce(new AmazonClientBuilderBuildItem(syncClientBuilderClass, clientName, addOpenTelemetry));

                syntheticBeans.produce(clientBean(syncClientName, syncClientBuilderClass, clientName).done());

                clientSync.produce(new AmazonClientSyncResultBuildItem(configName, clientName));
            }
        }
        if (hasAsyncTransport && !asyncClientNames.isEmpty()) {
            for (String clientName : asyncClientNames) {
                var asyncBuilder = registrar.forService(builderType(asyncClientBuilderClass), clientName)
                        .atPhase(Phase.DATA)
                        .require(AmazonClientFactory.class, configName)
                        .require(AmazonSdkConfig.class)
                        .require(AmazonClientAsyncTransport.class, configName)
                        .require(ScheduledExecutorService.class);
                // Two services rather than a captured flag: without Vert.x, its classes must stay unreachable
                if (vertxPresent) {
                    asyncBuilder.onStart((ctx, factory, globalConfig, transport, executor) -> {
                        AwsClientBuilder builder = AmazonClientBuilderConfigurator.createAsyncBuilder(
                                factory.getAsyncBuilder(clientName), transport.builder(), executor,
                                factory.getAsyncClientConfig());
                        AmazonClientBuilderConfigurator.propagateVertxContext(builder, factory.getAsyncClientConfig());
                        return AmazonClientConfigurator.configure(builder, factory.getAmazonClientsConfig(), globalConfig,
                                interceptors, executor, configName, clientName);
                    });
                } else {
                    asyncBuilder.onStart((ctx, factory, globalConfig, transport, executor) -> AmazonClientConfigurator
                            .configure(
                                    AmazonClientBuilderConfigurator.createAsyncBuilder(factory.getAsyncBuilder(clientName),
                                            transport.builder(), executor, factory.getAsyncClientConfig()),
                                    factory.getAmazonClientsConfig(), globalConfig, interceptors, executor, configName,
                                    clientName));
                }

                clientBuilders.produce(new AmazonClientBuilderBuildItem(asyncClientBuilderClass, clientName, addOpenTelemetry));

                var asyncBean = clientBean(asyncClientName, asyncClientBuilderClass, clientName);
                if (configName.equals("s3")) {
                    asyncBean.addQualifier(AnnotationInstance.builder(DotName.createSimple(
                            "io.quarkiverse.amazon.s3.runtime.S3ClientRoute"))
                            .add("value", clientName).add("crt", false).build());
                }
                syntheticBeans.produce(asyncBean.done());

                clientAsync.produce(new AmazonClientAsyncResultBuildItem(configName, clientName));
            }
        }
        if (presignerBuilderClass != null && !presignerClientNames.isEmpty()) {
            for (String clientName : presignerClientNames) {
                registrar.forService(presignerBuilderType(presignerBuilderClass), clientName)
                        .atPhase(Phase.DATA)
                        .require(AmazonClientFactory.class, configName)
                        .require(AmazonSdkConfig.class)
                        .onStart((ctx, factory, globalConfig) -> AmazonClientConfigurator.configurePresigner(
                                factory.createPresignerBuilder(clientName), factory.getAmazonClientsConfig(), globalConfig,
                                configName, clientName));

                syntheticBeans.produce(
                        namedBuilder(SyntheticBeanBuildItem.configure(presignerBuilderClass), clientName)
                                .unremovable()
                                .reserve(true)
                                .priority(0)
                                .setRuntimeInit()
                                .scope(ApplicationScoped.class)
                                .serviceValue(presignerBuilderClass, clientName)
                                .done());
                syntheticBeans.produce(clientBean(presignerClientName, presignerBuilderClass, clientName).done());
            }
        }
    }

    /** A lazily created client or presigner bean, built from its builder bean. */
    private static ExtendedBeanConfigurator clientBean(DotName clientClassName, Class<?> builderClass, String clientName) {
        return namedClient(SyntheticBeanBuildItem.configure(clientClassName), clientName)
                .unremovable()
                .reserve(true)
                .priority(0)
                .scope(ApplicationScoped.class)
                .creator(AmazonClientCreator.class)
                .param(AmazonClientCreator.BUILDER_CLASS, builderClass)
                .param(AmazonClientCreator.CLIENT_NAME, clientName)
                .addInjectionPoint(ClassType.create(builderClass), injectionPointAnnotationsBuilder(clientName))
                .destroyer(SdkAutoCloseableDestroyer.class);
    }

    // Services are keyed by the builder interface of the client, the bean type of the builder
    @SuppressWarnings("unchecked")
    private static Class<AwsClientBuilder> builderType(Class<?> builderClass) {
        return (Class<AwsClientBuilder>) builderClass;
    }

    @SuppressWarnings("unchecked")
    private static Class<SdkPresigner.Builder> presignerBuilderType(Class<?> builderClass) {
        return (Class<SdkPresigner.Builder>) builderClass;
    }

    @BuildStep
    void produceSyntheticBeans(
            List<AmazonClientBuilderBuildItem> clientBuilders,
            List<AmazonClientBuilderOverrideBuildItem> clientBuilderOverride,
            BuildProducer<SyntheticBeanBuildItem> syntheticBeans) {

        for (AmazonClientBuilderBuildItem clientBuilder : clientBuilders) {
            boolean overridden = clientBuilderOverride.stream()
                    .anyMatch(o -> o.getBuilderClass().equals(clientBuilder.getBuilderClass()) &&
                            o.getClientName().equals(clientBuilder.getClientName()));

            if (clientBuilder.hasOpenTelemetry()) {
                // The configured builder stays internal: the exposed builder bean adds telemetry to it
                syntheticBeans.produce(SyntheticBeanBuildItem.configure(clientBuilder.getBuilderClass())
                        .addQualifier(untracedBuilder(clientBuilder.getClientName()))
                        .unremovable()
                        .setRuntimeInit()
                        .scope(Singleton.class)
                        .serviceValue(clientBuilder.getBuilderClass(), clientBuilder.getClientName())
                        .done());
                if (!overridden) {
                    syntheticBeans.produce(telemetryBuilder(clientBuilder, AmazonClientTelemetryBuilderCreator.class).done());
                }
            } else if (!overridden) {
                syntheticBeans.produce(namedBuilder(SyntheticBeanBuildItem.configure(clientBuilder.getBuilderClass()),
                        clientBuilder.getClientName())
                        .unremovable()
                        .reserve(true)
                        .priority(0)
                        .setRuntimeInit()
                        .scope(ApplicationScoped.class)
                        .serviceValue(clientBuilder.getBuilderClass(), clientBuilder.getClientName())
                        .done());
            }
        }
    }
}
