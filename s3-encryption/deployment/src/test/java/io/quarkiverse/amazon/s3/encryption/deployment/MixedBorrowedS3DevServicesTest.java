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
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class MixedBorrowedS3DevServicesTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(ClientFields.class))
            .overrideConfigKey("quarkus.aws.devservices.provider", "floci")
            .overrideConfigKey("quarkus.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3.endpoint-override", "http://localhost:12345")
            .overrideConfigKey("quarkus.kms.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.archive.s3-client-name", "storage")
            .overrideConfigKey("quarkus.s3-encryption.archive.kms-key-id", "alias/archive");

    @Inject
    @AmazonClient("archive")
    S3EncryptionClient sync;

    @Inject
    @AmazonClient("archive")
    S3AsyncEncryptionClient async;

    @Test
    void onlyTheAsyncWrapperUsesTheImplicitLocalKey() throws Exception {
        var s3 = (S3AsyncClient) field(async, "_wrappedClient");
        var kms = kmsClient(async);
        var s3Endpoint = s3.serviceClientConfiguration().endpointOverride();
        assertTrue(s3Endpoint.isPresent());
        assertEquals(s3Endpoint, kms.serviceClientConfiguration().endpointOverride());
        assertTrue(kms.describeKey(request -> request.keyId("alias/archive")).keyMetadata().enabled());
        assertTrue(kmsClient(sync).serviceClientConfiguration().endpointOverride().isEmpty());
    }

    private static KmsClient kmsClient(Object encryption) throws Exception {
        return (KmsClient) field(field(field(encryption, "_cryptoMaterialsManager"), "_keyring"), "_kmsClient");
    }
}
