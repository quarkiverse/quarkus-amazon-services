package io.quarkiverse.amazon.s3.encryption.deployment;

import org.jboss.jandex.DotName;

import io.quarkiverse.amazon.common.deployment.AbstractAmazonServiceProcessor;
import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientInjectionRouteBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.GlobalClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasSdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasTransportBuildTimeConfig;
import io.quarkiverse.amazon.s3.encryption.S3Encryption;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionBuildTimeConfig;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionConfig;
import io.quarkiverse.amazon.s3.runtime.S3ClientFactory;
import io.quarkus.arc.deployment.AdditionalBeanBuildItem;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;

public class S3EncryptionProcessor extends AbstractAmazonServiceProcessor {
    S3EncryptionBuildTimeConfig buildConfig;
    GlobalClientBuildTimeConfig global;

    @Override
    protected String amazonServiceClientName() {
        return "amazon-s3-encryption";
    }

    @Override
    protected String configName() {
        return "s3-encryption";
    }

    @Override
    protected DotName syncClientName() {
        return DotName.createSimple(S3EncryptionClient.class);
    }

    @Override
    protected Class<?> syncClientBuilderClass() {
        return S3EncryptionClient.Builder.class;
    }

    @Override
    protected DotName asyncClientName() {
        return DotName.createSimple(S3AsyncEncryptionClient.class);
    }

    @Override
    protected Class<?> asyncClientBuilderClass() {
        return S3AsyncEncryptionClient.Builder.class;
    }

    @Override
    protected String builtinInterceptorsPath() {
        return "software/amazon/awssdk/services/s3/execution.interceptors";
    }

    @Override
    protected HasTransportBuildTimeConfig transportBuildTimeConfig() {
        return buildConfig;
    }

    @Override
    protected HasSdkBuildTimeConfig sdkBuildTimeConfig() {
        return buildConfig;
    }

    @Override
    protected GlobalClientBuildTimeConfig globalBuildTimeConfig() {
        return global;
    }

    @Override
    protected boolean customClientCreation() {
        return true;
    }

    @BuildStep
    void bindings(BuildProducer<AmazonClientInjectionRouteBuildItem> bindings) {
        bindings.produce(new AmazonClientInjectionRouteBuildItem(DotName.createSimple(S3Client.class),
                DotName.createSimple(S3Encryption.class), syncClientName(), null));
        bindings.produce(new AmazonClientInjectionRouteBuildItem(DotName.createSimple(S3AsyncClient.class),
                DotName.createSimple(S3Encryption.class), asyncClientName(), null));
        bindings.produce(new AmazonClientInjectionRouteBuildItem(DotName.createSimple(S3EncryptionClient.Builder.class),
                null, syncClientName(), null));
        bindings.produce(new AmazonClientInjectionRouteBuildItem(DotName.createSimple(S3AsyncEncryptionClient.Builder.class),
                null, asyncClientName(), null));
    }

    @BuildStep
    AdditionalBeanBuildItem registerEncryptionQualifier() {
        return new AdditionalBeanBuildItem(S3Encryption.class);
    }

    @BuildStep
    void setup(ServiceRegistrar registrar, BuildProducer<AmazonClientExtensionBuildItem> extensions) {
        registrar.forService(AmazonClientFactory.class, configName())
                .atPhase(Phase.DATA)
                .require(S3EncryptionConfig.class)
                .require(AmazonSdkConfig.class)
                .onStart((ctx, config, aws) -> new S3ClientFactory(config, aws));
        setupExtension(extensions);
    }
}
