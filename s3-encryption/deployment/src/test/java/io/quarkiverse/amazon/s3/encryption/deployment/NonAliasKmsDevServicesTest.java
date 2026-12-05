package io.quarkiverse.amazon.s3.encryption.deployment;

import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.encryption.s3.S3EncryptionClient;

class NonAliasKmsDevServicesTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withEmptyApplication()
            .overrideConfigKey("quarkus.aws.devservices.provider", "floci")
            .overrideConfigKey("quarkus.s3-encryption.archive.kms-key-id",
                    "arn:aws:kms:us-east-1:000000000000:key/11111111-2222-3333-4444-555555555555")
            .assertException(error -> {
                while (error.getCause() != null) {
                    error = error.getCause();
                }
                assertTrue(error.getMessage().contains("kms-key-id: KMS Dev Services can provision only alias/... keys"),
                        error::toString);
                assertTrue(error.getMessage().contains("quarkus.s3-encryption.archive.kms-endpoint-override"),
                        error::toString);
            });

    @Inject
    @AmazonClient("archive")
    S3EncryptionClient encryption;

    @Test
    void rejectsAnUnprovisionableKeyBeforeStartingKms() {
    }
}
