package io.quarkiverse.amazon.sdk.deployment;

import java.lang.constant.ClassDesc;
import java.util.List;

import jakarta.enterprise.context.Dependent;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.DotName;

import io.quarkiverse.amazon.common.deployment.AbstractAmazonServiceProcessor;
import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientRequirementBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.GlobalClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasSdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasTransportBuildTimeConfig;
import io.quarkiverse.amazon.sdk.runtime.AmazonSdkClientFactory;
import io.quarkiverse.amazon.sdk.runtime.AmazonSdkDevServicesRuntimeConfig;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.runtime.BeanContainer;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.gizmo2.creator.BlockCreator;
import io.quarkus.gizmo2.desc.InterfaceMethodDesc;
import io.quarkus.gizmo2.desc.MethodDesc;
import io.smallrye.common.annotation.Identifier;

final class GenericServiceProcessor extends AbstractAmazonServiceProcessor {
    private final AmazonSdkServiceBuildItem service;
    private final GlobalClientBuildTimeConfig globalBuildTimeConfig;
    private final Class<?> syncBuilder;
    private final Class<?> asyncBuilder;

    GenericServiceProcessor(AmazonSdkServiceBuildItem service, GlobalClientBuildTimeConfig globalBuildTimeConfig) {
        this.service = service;
        // Generic clients use the shared quarkus.aws build-time settings as their own.
        this.globalBuildTimeConfig = globalBuildTimeConfig;
        // The shared extension SPI still requires Class<?> for CDI builder types.
        this.syncBuilder = loadBuilder(service.syncBuilder);
        this.asyncBuilder = loadBuilder(service.asyncBuilder);
    }

    private static Class<?> loadBuilder(DotName builder) {
        try {
            return Class.forName(builder.toString(), false, Thread.currentThread().getContextClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Cannot load AWS SDK builder " + builder, e);
        }
    }

    void setup(ServiceRegistrar registrar, BuildProducer<AmazonClientExtensionBuildItem> extensions) {
        Class<?> syncBuilder = this.syncBuilder;
        Class<?> asyncBuilder = this.asyncBuilder;
        registrar.forService(AmazonClientFactory.class, configName())
                .atPhase(Phase.DATA)
                .require(AmazonSdkConfig.class)
                .require(AmazonSdkDevServicesRuntimeConfig.class)
                .require(BeanContainer.class)
                .onStart((ctx, config, local, container) -> new AmazonSdkClientFactory(config, local, container, syncBuilder,
                        asyncBuilder));
        setupExtension(extensions);
    }

    /**
     * Generates, for the requested client types only, a dependent bean calling the static builder() factory of the
     * client, so that AmazonSdkClientFactory creates builders without reflection.
     */
    void builders(List<AmazonClientRequirementBuildItem> requirements, BuildProducer<SyntheticBeanBuildItem> beans) {
        builder(service.syncClient, syncBuilder, requirements, beans);
        builder(service.asyncClient, asyncBuilder, requirements, beans);
    }

    private static void builder(DotName client, Class<?> builder, List<AmazonClientRequirementBuildItem> requirements,
            BuildProducer<SyntheticBeanBuildItem> beans) {
        if (requirements.stream().noneMatch(requirement -> client.equals(requirement.getClassName()))) {
            return;
        }
        MethodDesc factory = InterfaceMethodDesc.of(ClassDesc.of(client.toString()), "builder",
                ClassDesc.of(builder.getName()));
        beans.produce(SyntheticBeanBuildItem.configure(builder)
                .addQualifier(AnnotationInstance.builder(Identifier.class).value(AmazonSdkClientFactory.NEW_BUILDER).build())
                .unremovable()
                .scope(Dependent.class)
                .creator(generation -> {
                    BlockCreator create = generation.createMethod();
                    create.return_(create.invokeStatic(factory));
                })
                .done());
    }

    @Override
    protected String amazonServiceClientName() {
        return "amazon-sdk-" + service.service;
    }

    @Override
    protected String configName() {
        return "aws.services." + service.service;
    }

    @Override
    protected DotName syncClientName() {
        return service.syncClient;
    }

    @Override
    protected Class<?> syncClientBuilderClass() {
        return syncBuilder;
    }

    @Override
    protected DotName asyncClientName() {
        return service.asyncClient;
    }

    @Override
    protected Class<?> asyncClientBuilderClass() {
        return asyncBuilder;
    }

    @Override
    protected String builtinInterceptorsPath() {
        return "software/amazon/awssdk/services/" + service.service + "/execution.interceptors";
    }

    @Override
    protected HasTransportBuildTimeConfig transportBuildTimeConfig() {
        return globalBuildTimeConfig;
    }

    @Override
    protected HasSdkBuildTimeConfig sdkBuildTimeConfig() {
        return globalBuildTimeConfig;
    }

    @Override
    protected GlobalClientBuildTimeConfig globalBuildTimeConfig() {
        return globalBuildTimeConfig;
    }
}
