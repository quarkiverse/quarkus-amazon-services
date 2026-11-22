package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.crypto.spec.SecretKeySpec;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;
import software.amazon.encryption.s3.materials.AesKeyring;
import software.amazon.encryption.s3.materials.Keyring;
import software.amazon.encryption.s3.materials.KmsKeyring;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class MixedMaterialsDevServicesTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Materials.class, ClientFields.class))
            .overrideConfigKey("quarkus.aws.devservices.provider", "floci")
            .overrideConfigKey("quarkus.s3.devservices.enabled", "false")
            .overrideConfigKey("quarkus.kms.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.kms-key-id", "alias/default-key");

    @Inject
    S3EncryptionClient defaults;
    @Inject
    @AmazonClient("local-materials")
    S3AsyncEncryptionClient custom;

    @Test
    void namedCustomMaterialsDoNotInheritTheDefaultKmsRequirement() throws Exception {
        assertInstanceOf(KmsKeyring.class, field(field(defaults, "_cryptoMaterialsManager"), "_keyring"));
        assertInstanceOf(AesKeyring.class, field(field(custom, "_cryptoMaterialsManager"), "_keyring"));
        assertTrue(ConfigProvider.getConfig().getOptionalValue(
                "quarkus.s3-encryption.\"local-materials\".devservices.kms.endpoint-override", String.class).isEmpty());
    }

    @Singleton
    public static class Materials {
        @Produces
        @Singleton
        @AmazonClient("local-materials")
        Keyring keyring() {
            return AesKeyring.builder().wrappingKey(new SecretKeySpec(new byte[32], "AES")).build();
        }
    }
}
