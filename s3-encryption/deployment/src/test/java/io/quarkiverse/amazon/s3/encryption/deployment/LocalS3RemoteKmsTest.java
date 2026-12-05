package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3EncryptionClient;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class LocalS3RemoteKmsTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(ClientFields.class))
            .overrideConfigKey("quarkus.aws.devservices.provider", "floci")
            .overrideConfigKey("quarkus.s3.devservices.enabled", "false")
            .overrideConfigKey("quarkus.kms.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.aws.region", "eu-west-1")
            .overrideConfigKey("quarkus.s3-encryption.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3-encryption.kms-key-id",
                    "arn:aws:kms:eu-west-1:000000000000:key/11111111-2222-3333-4444-555555555555")
            .overrideConfigKey("quarkus.s3-encryption.kms-endpoint-override", "https://kms.eu-west-1.amazonaws.com");

    @Inject
    S3EncryptionClient encryption;

    @Test
    void localConnectionCannotContaminateTheRemoteKmsClient() throws Exception {
        var kms = (KmsClient) field(field(field(encryption, "_cryptoMaterialsManager"), "_keyring"), "_kmsClient");
        var s3 = (S3Client) field(encryption, "_wrappedClient");
        assertEquals(Region.EU_WEST_1, kms.serviceClientConfiguration().region());
        assertInstanceOf(AnonymousCredentialsProvider.class, kms.serviceClientConfiguration().credentialsProvider());
        assertEquals("floci", s3.serviceClientConfiguration().credentialsProvider().resolveIdentity().join().accessKeyId());
        assertEquals(Region.US_EAST_1, s3.serviceClientConfiguration().region());
    }
}
