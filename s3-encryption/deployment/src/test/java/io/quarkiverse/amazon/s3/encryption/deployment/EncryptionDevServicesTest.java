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
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class EncryptionDevServicesTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(ClientFields.class))
            .overrideConfigKey("quarkus.aws.devservices.provider", "floci")
            // Those endpoints disable the standalone providers, not the contributed encryption request.
            .overrideConfigKey("quarkus.s3.endpoint-override", "http://localhost:12345")
            .overrideConfigKey("quarkus.kms.endpoint-override", "http://localhost:12346")
            .overrideConfigKey("quarkus.s3-encryption.archive.kms-key-id", "alias/explicit-test")
            .overrideConfigKey("quarkus.s3-encryption.archive.buffer-size", "32M")
            .overrideConfigKey("quarkus.s3-encryption.\"cold\".kms-key-id", "alias/quoted-test")
            .overrideConfigKey("quarkus.s3-encryption.\"cold\".buffer-size", "16M")
            .overrideConfigKey("quarkus.s3-encryption.\"cold\".s3-client-name", "unused-by-async")
            .overrideConfigKey("quarkus.s3-encryption.devservices.buckets", "encryption-config-test");

    @Inject
    @AmazonClient("archive")
    S3EncryptionClient encryption;

    @Inject
    @AmazonClient("cold")
    S3AsyncEncryptionClient quoted;

    @Test
    void provisionsBothServicesAndAppliesTheirConnectionDetailsExplicitly() throws Exception {
        assertEquals(32L * 1024 * 1024, field(encryption, "_bufferSize"));
        assertEquals(16L * 1024 * 1024, field(quoted, "_bufferSize"));
        var sync = (S3Client) field(encryption, "_wrappedClient");
        var async = (S3AsyncClient) field(encryption, "_wrappedAsyncClient");
        var kms = (KmsClient) field(field(field(encryption, "_cryptoMaterialsManager"), "_keyring"), "_kmsClient");
        assertEquals(sync.serviceClientConfiguration().endpointOverride(),
                async.serviceClientConfiguration().endpointOverride());
        assertEquals(sync.serviceClientConfiguration().endpointOverride(), kms.serviceClientConfiguration().endpointOverride());
        assertTrue(sync.serviceClientConfiguration().endpointOverride().isPresent());
        assertEquals(sync.serviceClientConfiguration().region(), kms.serviceClientConfiguration().region());
        assertEquals("floci", kms.serviceClientConfiguration().credentialsProvider().resolveIdentity().join().accessKeyId());
        assertTrue(sync.listBuckets().buckets().stream().anyMatch(bucket -> bucket.name().equals("encryption-config-test")));
        assertTrue(kms.describeKey(r -> r.keyId("alias/explicit-test")).keyMetadata().enabled());
        assertTrue(kms.describeKey(r -> r.keyId("alias/quoted-test")).keyMetadata().enabled());
    }
}
