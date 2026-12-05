package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionClientFactory;
import io.quarkus.arc.lookup.LookupIfProperty;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.materials.Keyring;

class AsyncKmsOnlyTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(ClientFields.class, ConditionalMaterials.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.s3-encryption.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3-encryption.kms-key-id", "alias/test");

    @Inject
    S3AsyncEncryptionClient encryption;
    @Inject
    S3EncryptionClientFactory factory;

    @Test
    void asyncWrapperStillRequestsItsSynchronousKmsTransportWhenCdiMaterialsAreDisabled() throws Exception {
        assertTrue(encryption != null);
        var owned = (List<?>) field(factory, "owned");
        assertEquals(2, owned.size());
        assertTrue(owned.stream().anyMatch(KmsClient.class::isInstance));
    }

    @Singleton
    public static class ConditionalMaterials {
        @Produces
        @LookupIfProperty(name = "test.custom-keyring", stringValue = "true")
        Keyring keyring() {
            throw new AssertionError("The conditional keyring should be disabled");
        }
    }
}
