package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;

import javax.crypto.spec.SecretKeySpec;

import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.Typed;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.AmazonClient.AmazonClientLiteral;
import io.quarkiverse.amazon.common.AmazonClientBuilder;
import io.quarkiverse.amazon.devservices.kms.RequireKmsDevServicesBuildItem;
import io.quarkiverse.amazon.s3.encryption.S3Encryption;
import io.quarkus.deployment.builditem.ServiceStartBuildItem;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;

class BuilderCustomizationTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(CustomClients.class, ClientFields.class))
            .overrideConfigKey("quarkus.s3.devservices.enabled", "false")
            .overrideConfigKey("quarkus.kms.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.endpoint-override", "http://localhost:12344")
            .overrideConfigKey("quarkus.s3-encryption.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.s3-encryption.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3-encryption.\"builder-only\".endpoint-override", "http://localhost:12345")
            .addBuildChainCustomizer(chain -> chain.addBuildStep(context -> {
                assertTrue(context.consumeMulti(RequireKmsDevServicesBuildItem.class).isEmpty());
                context.produce(new ServiceStartBuildItem("no-kms-for-custom-builders"));
            }).consumes(RequireKmsDevServicesBuildItem.class).produces(ServiceStartBuildItem.class).build());

    @Inject
    S3EncryptionClient sync;
    @Inject
    @S3Encryption
    S3EncryptionClient qualifiedSync;
    @Inject
    S3Client standard;
    @Inject
    @S3Encryption
    S3Client syncAlias;
    @Inject
    @AmazonClient("custom")
    S3AsyncEncryptionClient async;
    @Inject
    @AmazonClient("custom")
    @S3Encryption
    S3AsyncClient asyncAlias;

    @Inject
    @S3Encryption
    S3AsyncEncryptionClient qualifiedAsync;
    @Inject
    @S3Encryption
    S3AsyncClient qualifiedAsyncAlias;

    @Inject
    @AmazonClientBuilder("builder-only")
    S3AsyncEncryptionClient.Builder builderOnly;

    @Test
    void nativeBuildersRemainCustomizableForDefaultAndNamedClients() throws Exception {
        assertSame(sync, syncAlias);
        assertSame(sync, qualifiedSync);
        assertNotSame(sync, standard);
        assertSame(async, asyncAlias);
        assertSame(qualifiedAsync, qualifiedAsyncAlias);
        assertSame(async, CDI.current().select(S3AsyncEncryptionClient.class, new AmazonClientLiteral("custom")).get());
        assertTrue(CDI.current().select(S3AsyncClient.class, new AmazonClientLiteral("custom")).isUnsatisfied());
        assertEquals(2097152L, field(sync, "_bufferSize"));
        assertEquals(2097152L, field(async, "_bufferSize"));
        assertEquals(2097152L, field(qualifiedAsync, "_bufferSize"));
    }

    @Test
    void discoversABuilderEvenWhenNoClientOfThatNameIsInjected() {
        var client = builderOnly.aesKey(new SecretKeySpec(new byte[32], "AES")).build();
        assertEquals(URI.create("http://localhost:12345"),
                client.serviceClientConfiguration().endpointOverride().orElseThrow());
    }

    @Singleton
    public static class CustomClients {
        @Produces
        @Singleton
        @Typed(S3EncryptionClient.class)
        S3EncryptionClient sync(S3EncryptionClient.Builder builder) {
            return builder.aesKey(new SecretKeySpec(new byte[32], "AES")).setBufferSize(2097152L).build();
        }

        @Produces
        @Typed
        S3EncryptionClient hidden() {
            throw new AssertionError("An empty @Typed must not expose the client type");
        }

        @Produces
        @Singleton
        @S3Encryption
        @Typed(S3AsyncEncryptionClient.class)
        S3AsyncEncryptionClient qualifiedAsync(S3AsyncEncryptionClient.Builder builder) {
            return builder.aesKey(new SecretKeySpec(new byte[32], "AES")).setBufferSize(2097152L).build();
        }

        @Produces
        @Singleton
        @AmazonClient("custom")
        S3AsyncEncryptionClient async(@AmazonClientBuilder("custom") S3AsyncEncryptionClient.Builder builder) {
            return builder.aesKey(new SecretKeySpec(new byte[32], "AES")).setBufferSize(2097152L).build();
        }
    }
}
