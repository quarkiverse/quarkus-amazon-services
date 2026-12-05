package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.util.List;

import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionClientFactory;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3EncryptionClient;

class KmsConfigurationTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(ClientFields.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.aws.region", "eu-west-1")
            .overrideConfigKey("quarkus.s3-encryption.aws.credentials.type", "static")
            .overrideConfigKey("quarkus.s3-encryption.aws.credentials.static-provider.access-key-id", "test-access")
            .overrideConfigKey("quarkus.s3-encryption.aws.credentials.static-provider.secret-access-key", "test-secret")
            .overrideConfigKey("quarkus.s3-encryption.endpoint-override", "http://localhost:1111")
            .overrideConfigKey("quarkus.s3-encryption.kms-endpoint-override", "http://localhost:2222")
            .overrideConfigKey("quarkus.s3-encryption.kms-key-id", "alias/test");

    @Inject
    S3EncryptionClient encryption;
    @Inject
    S3EncryptionClientFactory factory;
    @Inject
    Instance<S3EncryptionClient.Builder> builders;

    @Test
    void ownsAllInternalClientsAndConfiguresKmsSeparately() throws Exception {
        var sync = (S3Client) field(encryption, "_wrappedClient");
        var async = (S3AsyncClient) field(encryption, "_wrappedAsyncClient");
        var kms = (KmsClient) field(field(field(encryption, "_cryptoMaterialsManager"), "_keyring"), "_kmsClient");
        var owned = (List<?>) field(factory, "owned");
        assertEquals(3, owned.size());
        assertTrue(owned.containsAll(List.of(sync, async, kms)));
        assertEquals(URI.create("http://localhost:2222"), kms.serviceClientConfiguration().endpointOverride().orElseThrow());
        assertEquals(URI.create("http://localhost:1111"), async.serviceClientConfiguration().endpointOverride().orElseThrow());
        assertEquals(Region.EU_WEST_1, kms.serviceClientConfiguration().region());
        assertEquals("test-access",
                kms.serviceClientConfiguration().credentialsProvider().resolveIdentity().join().accessKeyId());
        var customized = builders.get().setBufferSize(2097152L).build();
        assertNotSame(sync, field(customized, "_wrappedClient"));
        assertEquals(2097152L, field(customized, "_bufferSize"));
    }
}
