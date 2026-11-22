package io.quarkiverse.amazon.s3.encryption.deployment;

import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Typed;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3EncryptionClient;

class UnsafeTypedS3EncryptionProducerTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(Producer.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .assertException(error -> {
                while (error.getCause() != null) {
                    error = error.getCause();
                }
                assertTrue(error.getMessage().contains("Remove " + S3Client.class.getName() + " from @Typed"));
            });

    @Test
    void rejectsExposingAnUnqualifiedEncryptionClientAsPlainS3() {
    }

    @Singleton
    public static class Producer {
        @Produces
        @Typed({ S3Client.class, S3EncryptionClient.class })
        S3EncryptionClient client(S3EncryptionClient.Builder builder) {
            return builder.build();
        }
    }
}
