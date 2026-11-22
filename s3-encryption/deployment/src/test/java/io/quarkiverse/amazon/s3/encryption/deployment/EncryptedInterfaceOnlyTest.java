package io.quarkiverse.amazon.s3.encryption.deployment;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.s3.encryption.S3Encryption;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;

class EncryptedInterfaceOnlyTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(EncryptionConfigurationTest.Materials.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3.sync-client.type", "apache5")
            .overrideConfigKey("quarkus.s3-encryption.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.s3-encryption.aws.credentials.type", "anonymous");

    @Inject
    @S3Encryption
    S3Client sync;
    @Inject
    @S3Encryption
    S3AsyncClient async;

    @Test
    void encryptedInterfacesDoNotRequestUnrelatedStandardClientsOrTransports() {
        assertInstanceOf(S3EncryptionClient.class, sync);
        assertInstanceOf(S3AsyncEncryptionClient.class, async);
    }
}
