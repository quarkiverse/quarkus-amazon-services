package io.quarkiverse.amazon.sdk.deployment;

import java.util.List;

import org.jboss.jandex.DotName;

import io.quarkiverse.amazon.common.deployment.AbstractAmazonServiceProcessor;
import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonClientInjectionBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientRecorder;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.GlobalClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasSdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasTransportBuildTimeConfig;
import io.quarkiverse.amazon.sdk.runtime.AmazonSdkRecorder;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.builditem.nativeimage.ReflectiveMethodBuildItem;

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
        String syncClient = service.syncClient.toString();
        String asyncClient = service.asyncClient.toString();
        registrar.forService(AmazonClientRecorder.class, configName())
                .atPhase(Phase.DATA)
                .require(AmazonSdkConfig.class)
                .onStart((ctx, config) -> new AmazonSdkRecorder(config, syncClient, asyncClient));
        setupExtension(extensions);
    }

    /** AmazonSdkRecorder calls the static builder() factory of the requested client types reflectively. */
    void reflection(List<RequireAmazonClientInjectionBuildItem> injections,
            BuildProducer<ReflectiveMethodBuildItem> reflectiveMethods) {
        for (DotName client : List.of(service.syncClient, service.asyncClient)) {
            if (injections.stream().anyMatch(injection -> client.equals(injection.getClassName()))) {
                reflectiveMethods.produce(new ReflectiveMethodBuildItem("Generic AWS SDK client builder factory",
                        client.toString(), "builder", new String[0]));
            }
        }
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
