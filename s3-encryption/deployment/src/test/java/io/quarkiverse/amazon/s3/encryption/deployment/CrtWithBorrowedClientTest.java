package io.quarkiverse.amazon.s3.encryption.deployment;

import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.s3.encryption.S3Encryption;
import io.quarkiverse.amazon.s3.runtime.S3Crt;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.s3.S3AsyncClient;

class CrtWithBorrowedClientTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withEmptyApplication()
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.s3-async-client-name", "<default>")
            .assertException(error -> {
                while (error.getCause() != null) {
                    error = error.getCause();
                }
                assertTrue(error.getMessage().contains(
                        "@S3Crt cannot be combined with quarkus.s3-encryption.\"archive\".s3-async-client-name"),
                        error::toString);
            });

    @Inject
    @AmazonClient("archive")
    @S3Encryption
    @S3Crt
    S3AsyncClient invalid;

    @Test
    void rejectsAnInheritedAsyncClientNameWhenCrtIsSelectedByAnnotation() {
    }
}
