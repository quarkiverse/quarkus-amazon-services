package io.quarkiverse.amazon.s3.encryption.deployment;

import java.util.List;
import java.util.Map;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.devservices.kms.RequireKmsDevServicesBuildItem;
import io.quarkiverse.amazon.devservices.s3.RequireS3DevServicesBuildItem;
import io.quarkus.builder.BuildContext;
import io.quarkus.deployment.builditem.ServiceStartBuildItem;
import io.quarkus.maven.dependency.Dependency;
import io.quarkus.test.ProdModeTestBuildStep;
import io.quarkus.test.QuarkusProdModeTest;
import software.amazon.awssdk.core.util.VersionInfo;
import software.amazon.encryption.s3.S3EncryptionClient;

class EncryptionProductionConfigTest {
    @RegisterExtension
    static final QuarkusProdModeTest app = new QuarkusProdModeTest()
            .withApplicationRoot(jar -> jar.addClass(Consumer.class))
            .setForcedDependencies(
                    List.of(Dependency.of("software.amazon.awssdk", "netty-nio-client", VersionInfo.SDK_VERSION)))
            .overrideConfigKey("quarkus.s3-encryption.kms-key-id", "${ENCRYPTION_TEST_DEPLOYMENT_KEY_ARN}")
            .addBuildChainCustomizerEntries(new QuarkusProdModeTest.BuildChainCustomizerEntry(
                    NoDevServicesRequests.class, List.of(ServiceStartBuildItem.class),
                    List.of(RequireS3DevServicesBuildItem.class, RequireKmsDevServicesBuildItem.class)))
            .setRun(false);

    @Test
    void runtimeKeyIsNotRequiredDuringProductionAugmentation() {
    }

    @Singleton
    public static class Consumer {
        @Inject
        S3EncryptionClient encryption;
    }

    public static class NoDevServicesRequests extends ProdModeTestBuildStep {
        public NoDevServicesRequests(Map<String, Object> context) {
            super(context);
        }

        @Override
        public void execute(BuildContext context) {
            if (!context.consumeMulti(RequireS3DevServicesBuildItem.class).isEmpty()
                    || !context.consumeMulti(RequireKmsDevServicesBuildItem.class).isEmpty()) {
                throw new IllegalStateException("Production augmentation cannot request encryption Dev Services");
            }
            context.produce(new ServiceStartBuildItem("no-encryption-devservices-in-prod"));
        }
    }
}
