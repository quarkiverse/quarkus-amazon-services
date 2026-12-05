package io.quarkiverse.amazon.s3.encryption.deployment;

import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.devservices.kms.RequireKmsDevServicesBuildItem;
import io.quarkiverse.amazon.devservices.s3.RequireS3DevServicesBuildItem;
import io.quarkus.deployment.builditem.ServiceStartBuildItem;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.encryption.s3.S3EncryptionClient;

class DisabledEncryptionBackendTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withEmptyApplication()
            .overrideConfigKey("quarkus.aws.devservices.provider", "moto")
            .overrideConfigKey("quarkus.aws.devservices.floci.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.devservices.provider", "floci")
            .overrideConfigKey("quarkus.s3.devservices.enabled", "false")
            .overrideConfigKey("quarkus.kms.devservices.enabled", "false")
            .overrideConfigKey("quarkus.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3-encryption.kms-key-id",
                    "arn:aws:kms:us-east-1:000000000000:key/11111111-2222-3333-4444-555555555555")
            .addBuildChainCustomizer(chain -> chain.addBuildStep(context -> {
                assertTrue(context.consumeMulti(RequireS3DevServicesBuildItem.class).isEmpty());
                assertTrue(context.consumeMulti(RequireKmsDevServicesBuildItem.class).isEmpty());
                context.produce(new ServiceStartBuildItem("no-devservices-for-disabled-backend"));
            }).consumes(RequireS3DevServicesBuildItem.class).consumes(RequireKmsDevServicesBuildItem.class)
                    .produces(ServiceStartBuildItem.class).build());

    @Inject
    S3EncryptionClient encryption;

    @Test
    void acceptsAnArnWhenTheSelectedBackendIsDisabled() {
        assertTrue(encryption.serviceClientConfiguration().endpointOverride().isEmpty());
    }
}
