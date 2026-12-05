package io.quarkiverse.amazon.s3.encryption.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.net.URI;

import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;

class SdkCompatibilityTest {
    @Test
    void buildsAgainstManagedSdkWithoutImplicitClients() {
        var key = new SecretKeySpec(new byte[32], "AES");
        var endpoint = URI.create("http://localhost:12345");
        try (var sync = S3Client.builder().region(Region.US_EAST_1)
                .credentialsProvider(AnonymousCredentialsProvider.create()).endpointOverride(endpoint).build();
                var async = S3AsyncClient.builder().region(Region.US_EAST_1)
                        .credentialsProvider(AnonymousCredentialsProvider.create()).endpointOverride(endpoint).build()) {
            // Separate underlying clients: encryption close() owns and closes both S3 clients.
            try (var encryption = S3EncryptionClient.builderV4().wrappedClient(sync).wrappedAsyncClient(async)
                    .aesKey(key).build()) {
                assertEquals(endpoint, encryption.serviceClientConfiguration().endpointOverride().orElseThrow());
            }
        }
        try (var async = S3AsyncClient.builder().region(Region.US_EAST_1)
                .credentialsProvider(AnonymousCredentialsProvider.create()).endpointOverride(endpoint).build();
                var encryption = S3AsyncEncryptionClient.builderV4().wrappedClient(async).aesKey(key).build()) {
            assertEquals(endpoint, encryption.serviceClientConfiguration().endpointOverride().orElseThrow());
        }
    }
}
