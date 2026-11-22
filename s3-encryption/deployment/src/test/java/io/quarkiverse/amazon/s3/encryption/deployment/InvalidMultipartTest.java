package io.quarkiverse.amazon.s3.encryption.deployment;

import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;

class InvalidMultipartTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withEmptyApplication()
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.\"orders\".multipart-put-object", "true")
            .overrideConfigKey("quarkus.s3-encryption.async-client.type", "aws-crt")
            .assertException(error -> {
                while (error.getCause() != null) {
                    error = error.getCause();
                }
                assertTrue(error.getMessage().contains("quarkus.s3-encryption.\"orders\".multipart-put-object"));
                assertTrue(error.getMessage().contains("requires @S3Crt"));
            });

    @Inject
    @AmazonClient("orders")
    S3AsyncEncryptionClient encryption;

    @Test
    void rejectsMultipartOverAnHttpCrtTransport() {
    }
}
