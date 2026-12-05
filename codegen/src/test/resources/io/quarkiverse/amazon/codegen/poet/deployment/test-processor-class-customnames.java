package io.quarkiverse.amazon.myecr.deployment;

import io.quarkiverse.amazon.common.deployment.AbstractAmazonServiceProcessor;
import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.GlobalClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasSdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasTransportBuildTimeConfig;
import io.quarkiverse.amazon.myecr.runtime.MyEcrBuildTimeConfig;
import io.quarkiverse.amazon.myecr.runtime.MyEcrClientFactory;
import io.quarkiverse.amazon.myecr.runtime.MyEcrConfig;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import org.jboss.jandex.DotName;
import software.amazon.awssdk.annotations.Generated;
import software.amazon.awssdk.services.ecr.EcrAsyncClient;
import software.amazon.awssdk.services.ecr.EcrAsyncClientBuilder;
import software.amazon.awssdk.services.ecr.EcrClient;
import software.amazon.awssdk.services.ecr.EcrClientBuilder;

@Generated("io.quarkiverse.amazon:codegen")
public class MyEcrProcessor extends AbstractAmazonServiceProcessor {
    private static final String AMAZON_CLIENT_NAME = "amazon-sdk-my-ecr";

    MyEcrBuildTimeConfig buildTimeConfig;

    GlobalClientBuildTimeConfig globalBuildTimeConfig;

    @Override
    protected String amazonServiceClientName() {
        return AMAZON_CLIENT_NAME;
    }

    @Override
    protected String configName() {
        return "my-ecr";
    }

    @Override
    protected DotName syncClientName() {
        return DotName.createSimple(EcrClient.class.getName());
    }

    @Override
    protected Class<?> syncClientBuilderClass() {
        return EcrClientBuilder.class;
    }

    @Override
    protected DotName asyncClientName() {
        return DotName.createSimple(EcrAsyncClient.class.getName());
    }

    @Override
    protected Class<?> asyncClientBuilderClass() {
        return EcrAsyncClientBuilder.class;
    }

    @Override
    protected String builtinInterceptorsPath() {
        return "software/amazon/awssdk/services/ecr/execution.interceptors";
    }

    @Override
    protected HasTransportBuildTimeConfig transportBuildTimeConfig() {
        return buildTimeConfig;
    }

    @Override
    protected HasSdkBuildTimeConfig sdkBuildTimeConfig() {
        return buildTimeConfig;
    }

    @Override
    protected GlobalClientBuildTimeConfig globalBuildTimeConfig() {
        return globalBuildTimeConfig;
    }

    @BuildStep
    void setup(ServiceRegistrar registrar, BuildProducer<AmazonClientExtensionBuildItem> amazonExtensions) {
        registrar.forService(AmazonClientFactory.class, configName()).atPhase(Phase.DATA).require(MyEcrConfig.class)
                .require(AmazonSdkConfig.class)
                .onStart((ctx, config, globalConfig) -> new MyEcrClientFactory(config, globalConfig));
        setupExtension(amazonExtensions);
    }
}
