package io.quarkiverse.amazon.s3.deployment;

import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class AwsEmulatorCrtTrustAllTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(AwsEmulatorCrtTrustAllTest.class))
            .overrideConfigKey("quarkus.s3.devservices.provider", "aws-emulator")
            .overrideConfigKey("quarkus.s3.devservices.buckets", "emulator-seeded")
            .overrideConfigKey("quarkus.s3.sync-client.type", "aws-crt")
            .overrideConfigKey("quarkus.s3.sync-client.tls-trust-managers-provider.type", "trust-all")
            .overrideConfigKey("quarkus.s3.async-client.type", "aws-crt")
            .overrideConfigKey("quarkus.s3.async-client.tls-trust-managers-provider.type", "trust-all");

    @Inject
    S3Client sync;
    @Inject
    S3AsyncClient async;

    @Test
    void connectsToTheSelfSignedEmulator() {
        assertTrue(sync.listBuckets().buckets().stream().anyMatch(bucket -> bucket.name().equals("emulator-seeded")));
        assertTrue(async.listBuckets().join().buckets().stream()
                .anyMatch(bucket -> bucket.name().equals("emulator-seeded")));
    }
}
