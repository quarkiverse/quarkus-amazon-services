package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;

import jakarta.enterprise.inject.Produces;
import jakarta.enterprise.inject.spi.CDI;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.AmazonClient.AmazonClientLiteral;
import io.quarkiverse.amazon.common.AmazonClientBuilder;
import io.quarkiverse.amazon.s3.encryption.S3Encryption;
import io.quarkiverse.amazon.s3.runtime.S3Crt;
import io.quarkus.arc.ClientProxy;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.internal.crt.S3CrtAsyncClient;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;

class CrtEncryptionTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(EncryptionConfigurationTest.Materials.class, ClientFields.class,
                    CustomCrt.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3.\"archive\".endpoint-override", "http://localhost:9001")
            .overrideConfigKey("quarkus.s3-encryption.\"archive\".endpoint-override", "http://localhost:9002")
            .overrideConfigKey("quarkus.s3-encryption.\"multipart\".multipart-put-object", "true");

    @Inject
    @AmazonClient("archive")
    @S3Crt
    S3AsyncEncryptionClient crtEncryption;

    @Inject
    @AmazonClient("archive")
    @S3Encryption
    @S3Crt
    S3AsyncClient crtEncryptedApi;

    @Inject
    @AmazonClient("archive")
    S3AsyncEncryptionClient standardEncryption;

    @Inject
    @AmazonClient("archive")
    @S3Encryption
    S3AsyncClient standardEncryptedApi;

    @Inject
    @S3Encryption
    S3AsyncEncryptionClient defaultEncryption;

    @Inject
    @AmazonClient("archive")
    @S3Crt
    S3AsyncClient rawCrt;

    @Inject
    @S3Encryption
    @S3Crt
    @AmazonClient("multipart")
    S3AsyncClient multipart;

    @Test
    void sameNameKeepsStandardCrtAndEncryptedBeansSeparate() throws Exception {
        assertSame(crtEncryption, crtEncryptedApi);
        assertSame(standardEncryption, standardEncryptedApi);
        assertNotSame(standardEncryption, crtEncryption);
        assertEquals(2097152L, field(crtEncryption, "_bufferSize"));
        var wrapped = assertInstanceOf(S3CrtAsyncClient.class, field(crtEncryption, "_wrappedClient"));
        var plainCrt = assertInstanceOf(S3CrtAsyncClient.class, ClientProxy.unwrap(rawCrt));
        assertNotSame(plainCrt, wrapped);
        assertEquals(URI.create("http://localhost:9002"),
                wrapped.serviceClientConfiguration().endpointOverride().orElseThrow());
        assertEquals(URI.create("http://localhost:9001"),
                plainCrt.serviceClientConfiguration().endpointOverride().orElseThrow());
        assertFalse(field(standardEncryption, "_wrappedClient") instanceof S3CrtAsyncClient);
        assertFalse(field(defaultEncryption, "_wrappedClient") instanceof S3CrtAsyncClient);
    }

    @Test
    void enablesMultipartOnTheInternalCrtWithoutPublishingItAsRawS3() throws Exception {
        assertInstanceOf(S3AsyncEncryptionClient.class, multipart);
        assertInstanceOf(S3CrtAsyncClient.class, field(multipart, "_wrappedClient"));
        assertTrue(CDI.current().select(S3AsyncClient.class, new AmazonClientLiteral("multipart"), S3Crt.Literal.INSTANCE)
                .isUnsatisfied());
        assertTrue(CDI.current().select(S3AsyncClient.class, new AmazonClientLiteral("multipart")).isUnsatisfied());
    }

    @Singleton
    public static class CustomCrt {
        @Produces
        @Singleton
        @AmazonClient("archive")
        @S3Crt
        S3AsyncEncryptionClient client(@AmazonClientBuilder("archive") @S3Crt S3AsyncEncryptionClient.Builder builder) {
            return builder.setBufferSize(2097152L).build();
        }
    }
}
