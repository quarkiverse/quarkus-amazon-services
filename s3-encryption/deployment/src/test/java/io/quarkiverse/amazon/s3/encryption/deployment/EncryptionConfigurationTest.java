package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.net.URI;

import javax.crypto.spec.SecretKeySpec;

import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.AmazonClient.AmazonClientLiteral;
import io.quarkiverse.amazon.s3.encryption.S3Encryption;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;
import software.amazon.encryption.s3.materials.AesKeyring;
import software.amazon.encryption.s3.materials.CryptographicMaterialsManager;
import software.amazon.encryption.s3.materials.DefaultCryptoMaterialsManager;
import software.amazon.encryption.s3.materials.Keyring;
import software.amazon.encryption.s3.materials.KmsKeyring;

class EncryptionConfigurationTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Materials.class, ClientFields.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3.aws.region", "eu-west-1")
            .overrideConfigKey("quarkus.s3.endpoint-override", "http://localhost:1111")
            .overrideConfigKey("quarkus.s3-encryption.endpoint-override", "http://localhost:2222")
            .overrideConfigKey("quarkus.s3-encryption.aws.region", "us-west-2")
            .overrideConfigKey("quarkus.s3-encryption.path-style-access", "true")
            .overrideConfigKey("quarkus.s3-encryption.buffer-size", "1M")
            .overrideConfigKey("quarkus.aws.\"tenant\".region", "eu-central-1")
            .overrideConfigKey("quarkus.s3-encryption.\"kms\".kms-key-id", "alias/configured");

    @Inject
    S3EncryptionClient encryption;
    @Inject
    S3AsyncEncryptionClient asyncEncryption;
    @Inject
    @S3Encryption
    S3Client encryptedInterface;
    @Inject
    @S3Encryption
    S3AsyncClient asyncEncryptedInterface;
    @Inject
    S3Client plain;
    @Inject
    S3AsyncClient asyncPlain;
    @Inject
    @AmazonClient("tenant")
    S3EncryptionClient tenant;
    @Inject
    @AmazonClient("tenant")
    S3Client tenantPlain;
    @Inject
    @AmazonClient("tenant")
    S3AsyncClient tenantAsyncPlain;
    @Inject
    @AmazonClient("tenant")
    S3AsyncEncryptionClient tenantAsync;
    @Inject
    @AmazonClient("kms")
    S3EncryptionClient kms;

    @Test
    void isolatesClientsAndAppliesConfigurationToBothWrappedClients() throws Exception {
        assertSame(encryption, encryptedInterface);
        assertSame(asyncEncryption, asyncEncryptedInterface);
        assertNotSame(plain, encryption);
        assertNotSame(asyncPlain, asyncEncryption);
        assertEquals(URI.create("http://localhost:1111"), plain.serviceClientConfiguration().endpointOverride().orElseThrow());
        assertEquals(Region.EU_WEST_1, plain.serviceClientConfiguration().region());
        assertEquals(URI.create("http://localhost:2222"),
                encryption.serviceClientConfiguration().endpointOverride().orElseThrow());
        assertEquals(Region.US_WEST_2, encryption.serviceClientConfiguration().region());
        var wrapped = (S3AsyncClient) field(encryption, "_wrappedAsyncClient");
        assertEquals(URI.create("http://localhost:2222"),
                wrapped.serviceClientConfiguration().endpointOverride().orElseThrow());
        assertEquals(Region.US_WEST_2, wrapped.serviceClientConfiguration().region());
        assertEquals(1048576L, field(encryption, "_bufferSize"));
        assertEquals(Region.EU_CENTRAL_1, tenant.serviceClientConfiguration().region());
        assertSame(field(tenant, "_cryptoMaterialsManager"), field(tenantAsync, "_cryptoMaterialsManager"));
        assertSame(tenantPlain, CDI.current().select(S3Client.class, new AmazonClientLiteral("tenant")).get());
        assertSame(tenantAsyncPlain, CDI.current().select(S3AsyncClient.class, new AmazonClientLiteral("tenant")).get());
    }

    @Test
    void namedKmsKeyOverridesTheDefaultCdiKeyring() throws Exception {
        assertInstanceOf(AesKeyring.class, field(field(encryption, "_cryptoMaterialsManager"), "_keyring"));
        assertInstanceOf(KmsKeyring.class, field(field(kms, "_cryptoMaterialsManager"), "_keyring"));
    }

    @Singleton
    public static class Materials {
        @Produces
        @Singleton
        @AmazonClient("tenant")
        CryptographicMaterialsManager tenant() {
            return DefaultCryptoMaterialsManager.builder().keyring(keyring()).build();
        }

        @Produces
        @Singleton
        Keyring keyring() {
            return AesKeyring.builder().wrappingKey(new SecretKeySpec(new byte[32], "AES")).build();
        }
    }
}
