package io.quarkiverse.amazon.s3.deployment;

import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.getNamedClientInjection;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.injectionPointAnnotationsBuilder;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.namedBuilder;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.namedClient;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.BooleanSupplier;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.spi.DeploymentException;

import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;
import org.jboss.jandex.ParameterizedType;
import org.jboss.jandex.Type;

import io.quarkiverse.amazon.common.deployment.AbstractAmazonServiceProcessor;
import io.quarkiverse.amazon.common.deployment.RequireAmazonClientInjectionBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonClientTransportBuilderBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientCreator;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.GlobalClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.SdkAutoCloseableDestroyer;
import io.quarkiverse.amazon.s3.runtime.S3BuildTimeConfig;
import io.quarkiverse.amazon.s3.runtime.S3Config;
import io.quarkiverse.amazon.s3.runtime.S3Crt;
import io.quarkiverse.amazon.s3.runtime.S3CrtClientFactory;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.arc.deployment.BeanRegistrationPhaseBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.processor.DotNames;
import io.quarkus.arc.processor.InjectionPointInfo;
import io.quarkus.bootstrap.classloading.QuarkusClassLoader;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3CrtAsyncClientBuilder;
import software.amazon.awssdk.services.s3.internal.crt.S3CrtAsyncClient;

public class S3CrtProcessor {

    public static final DotName S3CRT = DotName.createSimple(S3Crt.class);
    private static final DotName S3_ASYNC_CLIENT = DotName.createSimple(S3AsyncClient.class.getName());
    private static final DotName S3_CLIENT = DotName.createSimple(S3Client.class.getName());

    S3BuildTimeConfig buildTimeConfig;

    GlobalClientBuildTimeConfig globalBuildTimeConfig;

    // used only as a key to differentiate aws client
    protected String configName() {
        return "s3.crt-client";
    }

    protected DotName asyncClientName() {
        return DotName.createSimple(S3CrtAsyncClient.class.getName());
    }

    @BuildStep(onlyIf = IsAmazonCrtS3ClientPresent.class)
    AdditionalBeanBuildItem qualifiers() {
        return new AdditionalBeanBuildItem(S3Crt.class);
    }

    @BuildStep(onlyIf = IsAmazonCrtS3ClientPresent.class)
    void discover(BeanRegistrationPhaseBuildItem beanRegistrationPhase,
            BuildProducer<RequireAmazonClientInjectionBuildItem> requireClientInjectionProducer) {
        // Discover all clients injections in order to determine if s3 crt async client
        // is required
        for (InjectionPointInfo injectionPoint : beanRegistrationPhase.getInjectionPoints()) {

            if (null == injectionPoint.getRequiredQualifier(S3CRT)) {
                continue;
            }

            Type injectedType = getInjectedType(injectionPoint);

            if (S3_ASYNC_CLIENT.equals(injectedType.name())) {
                requireClientInjectionProducer.produce(new RequireAmazonClientInjectionBuildItem(
                        asyncClientName(), getNamedClientInjection(injectionPoint)));
            }

            if (S3_CLIENT.equals(injectedType.name())) {
                throw new DeploymentException("@S3Crt is only valid with S3AsyncClient instance.");
            }
        }

    }

    @BuildStep(onlyIf = IsAmazonCrtS3ClientPresent.class)
    void setupClient(List<RequireAmazonClientInjectionBuildItem> clientRequirements,
            BuildProducer<RequireAmazonClientTransportBuilderBuildItem> clientProducer) {
        Optional<DotName> asyncClassName = Optional.empty();

        for (RequireAmazonClientInjectionBuildItem clientRequirement : clientRequirements) {

            if (clientRequirement.getClassName().equals(asyncClientName())) {
                asyncClassName = Optional.of(clientRequirement.getClassName());
            }
        }

        if (asyncClassName.isPresent()) {
            var transport = AbstractAmazonServiceProcessor.resolveTransport(buildTimeConfig, globalBuildTimeConfig);
            clientProducer
                    .produce(new RequireAmazonClientTransportBuilderBuildItem(Optional.empty(), asyncClassName, configName(),
                            AbstractAmazonServiceProcessor.resolveSdk(buildTimeConfig, globalBuildTimeConfig).sdk(),
                            transport.syncClient(), transport.asyncClient()));
        }
    }

    @BuildStep(onlyIf = IsAmazonCrtS3ClientPresent.class)
    void createS3CrtAsyncClient(List<RequireAmazonClientTransportBuilderBuildItem> amazonClients,
            List<RequireAmazonClientInjectionBuildItem> requirements,
            ServiceRegistrar registrar,
            BuildProducer<SyntheticBeanBuildItem> syntheticBeans,
            Capabilities capabilities) {
        String configName = configName();
        boolean vertxPresent = capabilities.isPresent(Capability.VERTX);
        Optional<RequireAmazonClientTransportBuilderBuildItem> matchingClientBuildItem = amazonClients.stream()
                .filter(c -> c.getAwsClientName().equals(configName))
                .findAny();

        matchingClientBuildItem.ifPresent(client -> {
            if (!client.getAsyncClassName().isPresent()) {
                return;
            }

            for (String clientName : requirements.stream().filter(r -> r.getClassName().equals(asyncClientName()))
                    .map(RequireAmazonClientInjectionBuildItem::getName).distinct().toList()) {
                var asyncClientBuilder = registrar.forService(S3CrtAsyncClientBuilder.class, clientName)
                        .atPhase(Phase.DATA)
                        .require(S3Config.class)
                        .require(AmazonSdkConfig.class)
                        .require(ScheduledExecutorService.class);
                // Two services rather than a captured flag: without Vert.x, its classes must stay unreachable
                if (vertxPresent) {
                    asyncClientBuilder.onStart((ctx, config, globalConfig, executor) -> {
                        S3CrtClientFactory factory = new S3CrtClientFactory(config, globalConfig);
                        S3CrtAsyncClientBuilder builder = factory.setExecutor(
                                factory.getCrtAsyncClientBuilder(configName, clientName), executor);
                        factory.propagateVertxContext(builder);
                        return builder;
                    });
                } else {
                    asyncClientBuilder.onStart((ctx, config, globalConfig, executor) -> {
                        S3CrtClientFactory factory = new S3CrtClientFactory(config, globalConfig);
                        return factory.setExecutor(factory.getCrtAsyncClientBuilder(configName, clientName), executor);
                    });
                }

                syntheticBeans.produce(namedBuilder(SyntheticBeanBuildItem.configure(S3CrtAsyncClientBuilder.class), clientName)
                        .unremovable()
                        .setRuntimeInit()
                        .reserve(true)
                        .priority(0)
                        .scope(ApplicationScoped.class)
                        .serviceValue(S3CrtAsyncClientBuilder.class, clientName)
                        .done());

                syntheticBeans.produce(namedClient(SyntheticBeanBuildItem.configure(S3AsyncClient.class), clientName)
                        .unremovable()
                        .scope(ApplicationScoped.class)
                        .reserve(true)
                        // Keep legacy programmatic lookups working; injection uses the exact route qualifier.
                        .priority(ClientUtil.isDefaultClient(clientName) ? -1 : -2)
                        .addQualifier(S3ClientRoutingProcessor.route(clientName, true))
                        .addQualifier(S3Crt.class)
                        .creator(AmazonClientCreator.class)
                        .param(AmazonClientCreator.BUILDER_CLASS, S3CrtAsyncClientBuilder.class)
                        .param(AmazonClientCreator.CLIENT_NAME, clientName)
                        .destroyer(SdkAutoCloseableDestroyer.class)
                        .addInjectionPoint(ClassType.create(S3CrtAsyncClientBuilder.class),
                                injectionPointAnnotationsBuilder(clientName))
                        .done());
            }
        });
    }

    private Type getInjectedType(InjectionPointInfo injectionPoint) {
        Type requiredType = injectionPoint.getRequiredType();
        Type injectedType = requiredType;

        if (DotNames.INSTANCE.equals(requiredType.name()) && requiredType instanceof ParameterizedType) {
            injectedType = requiredType.asParameterizedType().arguments().get(0);
        }

        return injectedType;
    }

    public static final String AWS_S3_CRT = "software.amazon.awssdk.crt.s3.S3Client";

    public static class IsAmazonCrtS3ClientPresent implements BooleanSupplier {
        @Override
        public boolean getAsBoolean() {
            return QuarkusClassLoader.isClassPresentAtRuntime(AWS_S3_CRT);
        }
    }
}
