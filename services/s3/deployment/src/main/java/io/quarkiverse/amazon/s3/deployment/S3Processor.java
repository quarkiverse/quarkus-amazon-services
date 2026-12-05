package io.quarkiverse.amazon.s3.deployment;

import org.jboss.jandex.DotName;

import io.quarkiverse.amazon.common.deployment.AbstractAmazonServiceProcessor;
import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientInjectionRouteBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.GlobalClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasSdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasTransportBuildTimeConfig;
import io.quarkiverse.amazon.s3.runtime.S3BuildTimeConfig;
import io.quarkiverse.amazon.s3.runtime.S3ClientFactory;
import io.quarkiverse.amazon.s3.runtime.S3Config;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3AsyncClientBuilder;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

public class S3Processor extends AbstractAmazonServiceProcessor {

    private static final String AMAZON_CLIENT_NAME = "amazon-sdk-s3";

    S3BuildTimeConfig buildTimeConfig;

    GlobalClientBuildTimeConfig globalBuildTimeConfig;

    @Override
    protected String amazonServiceClientName() {
        return AMAZON_CLIENT_NAME;
    }

    @Override
    protected String configName() {
        return "s3";
    }

    @Override
    protected DotName syncClientName() {
        return DotName.createSimple(S3Client.class.getName());
    }

    @Override
    protected Class<?> syncClientBuilderClass() {
        return S3ClientBuilder.class;
    }

    @Override
    protected DotName asyncClientName() {
        return DotName.createSimple(S3AsyncClient.class.getName());
    }

    @Override
    protected Class<?> asyncClientBuilderClass() {
        return S3AsyncClientBuilder.class;
    }

    @Override
    protected DotName presignerClientName() {
        return DotName.createSimple(S3Presigner.class.getName());
    }

    @Override
    protected Class<?> presignerBuilderClass() {
        return S3Presigner.Builder.class;
    }

    @Override
    protected String builtinInterceptorsPath() {
        return "software/amazon/awssdk/services/s3/execution.interceptors";
    }

    @Override
    protected HasTransportBuildTimeConfig transportBuildTimeConfig() {
        return buildTimeConfig;
    }

    @Override
    protected GlobalClientBuildTimeConfig globalBuildTimeConfig() {
        return globalBuildTimeConfig;
    }

    @Override
    protected HasSdkBuildTimeConfig sdkBuildTimeConfig() {
        return buildTimeConfig;
    }

    @BuildStep
    void bindings(BuildProducer<AmazonClientInjectionRouteBuildItem> bindings) {
        bindings.produce(new AmazonClientInjectionRouteBuildItem(syncClientName(), null, syncClientName(),
                name -> S3ClientRoutingProcessor.route(name, false)));
        bindings.produce(new AmazonClientInjectionRouteBuildItem(asyncClientName(), null, asyncClientName(),
                name -> S3ClientRoutingProcessor.route(name, false)));
    }

    @BuildStep
    void setup(ServiceRegistrar registrar, BuildProducer<AmazonClientExtensionBuildItem> amazonExtensions) {
        registrar.forService(AmazonClientFactory.class, configName())
                .atPhase(Phase.DATA)
                .require(S3Config.class)
                .require(AmazonSdkConfig.class)
                .onStart((ctx, config, globalConfig) -> new S3ClientFactory(config, globalConfig));
        setupExtension(amazonExtensions);
    }
}
