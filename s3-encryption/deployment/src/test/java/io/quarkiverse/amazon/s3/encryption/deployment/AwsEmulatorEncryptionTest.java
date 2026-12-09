package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3EncryptionClient;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class AwsEmulatorEncryptionTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(ClientFields.class))
            .overrideConfigKey("quarkus.aws.devservices.provider", "aws-emulator")
            .overrideConfigKey("quarkus.s3-encryption.archive.kms-key-id", "alias/emulator-encryption")
            .overrideConfigKey("quarkus.s3-encryption.devservices.buckets", "emulator-encryption");

    @Inject
    @AmazonClient("archive")
    S3EncryptionClient encryption;

    @Test
    void connectsAndProvisionsBothInternalClients() throws Exception {
        var s3 = (S3Client) field(encryption, "_wrappedClient");
        var kms = (KmsClient) field(field(field(encryption, "_cryptoMaterialsManager"), "_keyring"), "_kmsClient");
        assertEquals(s3.serviceClientConfiguration().endpointOverride(), kms.serviceClientConfiguration().endpointOverride());
        assertTrue(s3.listBuckets().buckets().stream().anyMatch(bucket -> bucket.name().equals("emulator-encryption")));
        assertTrue(kms.describeKey(request -> request.keyId("alias/emulator-encryption")).keyMetadata().enabled());
    }
}
