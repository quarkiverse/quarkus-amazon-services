package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.devservices.kms.RequireKmsDevServicesBuildItem;
import io.quarkiverse.amazon.devservices.s3.RequireS3DevServicesBuildItem;
import io.quarkus.deployment.builditem.ServiceStartBuildItem;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.encryption.s3.S3EncryptionClient;

class NamedEndpointDevServicesTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(EncryptionConfigurationTest.Materials.class, ClientFields.class))
            .overrideConfigKey("smallrye.config.mapping.validate-unknown", "true")
            .overrideConfigKey("quarkus.s3.devservices.enabled", "false")
            .overrideConfigKey("quarkus.kms.devservices.enabled", "false")
            .overrideConfigKey("quarkus.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.aws.credentials.type", "anonymous")
            .overrideConfigKey("test.remote-s3-endpoint", "http://archive:1234")
            .overrideConfigKey("quarkus.s3-encryption.\"archive.eu\".endpoint-override", "${test.remote-s3-endpoint}")
            .overrideConfigKey("quarkus.s3-encryption.\"archive.eu\".kms-key-id", "alias/remote-key")
            // Simulate local connection defaults carried over when an S3 endpoint is supplied at runtime.
            .overrideConfigKey("quarkus.s3-encryption.\"archive.eu\".devservices.kms.endpoint-override",
                    "http://local-kms:4566")
            .overrideConfigKey("quarkus.s3-encryption.\"archive.eu\".devservices.kms.region", "us-east-1")
            .overrideConfigKey("quarkus.s3-encryption.\"archive.eu\".devservices.kms.access-key", "test")
            .overrideConfigKey("quarkus.s3-encryption.\"archive.eu\".devservices.kms.secret-key", "test")
            .overrideConfigKey("%test.quarkus.aws.global.endpoint-override", "http://global:1234")
            .addBuildChainCustomizer(chain -> chain.addBuildStep(context -> {
                assertTrue(context.consumeMulti(RequireS3DevServicesBuildItem.class).isEmpty());
                assertTrue(context.consumeMulti(RequireKmsDevServicesBuildItem.class).isEmpty());
                context.produce(new ServiceStartBuildItem("no-devservices-for-named-endpoints"));
            }).consumes(RequireS3DevServicesBuildItem.class).consumes(RequireKmsDevServicesBuildItem.class)
                    .produces(ServiceStartBuildItem.class).build());

    @Inject
    @AmazonClient("archive.eu")
    S3EncryptionClient archive;
    @Inject
    @AmazonClient("global")
    S3EncryptionClient global;

    @Test
    void doesNotRequestLocalServicesForExplicitNamedEndpoints() throws Exception {
        assertEquals(URI.create("http://archive:1234"), archive.serviceClientConfiguration().endpointOverride().orElseThrow());
        assertEquals(URI.create("http://global:1234"), global.serviceClientConfiguration().endpointOverride().orElseThrow());
        var kms = (KmsClient) field(field(field(archive, "_cryptoMaterialsManager"), "_keyring"), "_kmsClient");
        assertTrue(kms.serviceClientConfiguration().endpointOverride().isEmpty());
    }
}
