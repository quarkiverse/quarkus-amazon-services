package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionClientFactory;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.materials.AesKeyring;
import software.amazon.encryption.s3.materials.DefaultCryptoMaterialsManager;

class AsyncCustomMaterialsTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(EncryptionConfigurationTest.Materials.class, ClientFields.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.s3-encryption.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3-encryption.sync-client.type", "apache5");

    @Inject
    S3AsyncEncryptionClient encryption;

    @Inject
    @AmazonClient("tenant")
    S3AsyncEncryptionClient tenant;

    @Inject
    S3EncryptionClientFactory factory;

    @Test
    void cdiMaterialsWorkWithoutTheConfiguredSyncTransport() throws Exception {
        assertNull(field(factory, "syncTransport"));
        assertInstanceOf(AesKeyring.class, field(field(encryption, "_cryptoMaterialsManager"), "_keyring"));
        assertInstanceOf(DefaultCryptoMaterialsManager.class, field(tenant, "_cryptoMaterialsManager"));
    }
}
