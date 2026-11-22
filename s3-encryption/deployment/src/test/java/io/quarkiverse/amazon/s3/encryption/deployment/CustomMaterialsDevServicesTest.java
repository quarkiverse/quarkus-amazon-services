package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import jakarta.inject.Inject;

import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionClientFactory;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.encryption.s3.S3EncryptionClient;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class CustomMaterialsDevServicesTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(EncryptionConfigurationTest.Materials.class, ClientFields.class))
            .overrideConfigKey("quarkus.aws.devservices.provider", "floci")
            .overrideConfigKey("quarkus.s3.devservices.enabled", "false")
            .overrideConfigKey("quarkus.kms.devservices.enabled", "false");

    @Inject
    S3EncryptionClient encryption;
    @Inject
    S3EncryptionClientFactory factory;

    @Test
    void suppliesS3WithoutCreatingKmsMaterials() throws Exception {
        assertTrue(encryption.serviceClientConfiguration().endpointOverride().isPresent());
        assertTrue(ConfigProvider.getConfig()
                .getOptionalValue("quarkus.s3-encryption.devservices.kms.endpoint-override", String.class)
                .isEmpty());
        assertFalse(((List<?>) field(factory, "owned")).stream().anyMatch(KmsClient.class::isInstance));
    }
}
