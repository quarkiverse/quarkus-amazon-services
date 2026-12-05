package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import javax.crypto.spec.SecretKeySpec;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClientBuilder;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;
import software.amazon.encryption.s3.materials.AesKeyring;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class RemoteS3LocalKmsTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(ClientFields.class))
            .overrideConfigKey("quarkus.aws.devservices.provider", "floci")
            .overrideConfigKey("quarkus.s3.devservices.enabled", "false")
            .overrideConfigKey("quarkus.kms.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.aws.region", "eu-west-1")
            .overrideConfigKey("quarkus.s3-encryption.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3-encryption.endpoint-override", "https://s3.eu-west-1.amazonaws.com")
            .overrideConfigKey("quarkus.s3-encryption.devservices.key-aliases", "alias/local-key")
            .overrideConfigKey("quarkus.s3-encryption.remote.kms-endpoint-override", "https://kms.eu-west-1.amazonaws.com");

    @Inject
    S3EncryptionClient encryption;

    @Inject
    @AmazonClientBuilder("remote")
    S3AsyncEncryptionClient.Builder remote;

    @Test
    void localConnectionCannotContaminateTheRemoteS3Client() throws Exception {
        var kms = (KmsClient) field(field(field(encryption, "_cryptoMaterialsManager"), "_keyring"), "_kmsClient");
        var s3 = (S3Client) field(encryption, "_wrappedClient");
        assertEquals(Region.EU_WEST_1, s3.serviceClientConfiguration().region());
        assertInstanceOf(AnonymousCredentialsProvider.class, s3.serviceClientConfiguration().credentialsProvider());
        assertEquals("floci", kms.serviceClientConfiguration().credentialsProvider().resolveIdentity().join().accessKeyId());
        assertEquals(Region.US_EAST_1, kms.serviceClientConfiguration().region());
    }

    @Test
    void aBuilderWithoutLocalKmsDoesNotInheritAnEmulatorAlias() throws Exception {
        var custom = remote.aesKey(new SecretKeySpec(new byte[32], "AES")).build();
        assertInstanceOf(AesKeyring.class, field(field(custom, "_cryptoMaterialsManager"), "_keyring"));
    }
}
