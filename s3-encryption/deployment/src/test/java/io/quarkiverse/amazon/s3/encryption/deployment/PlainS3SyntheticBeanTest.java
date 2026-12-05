package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.enterprise.inject.spi.CDI;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;

import org.jboss.jandex.AnnotationInstance;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.AmazonClient.AmazonClientLiteral;
import io.quarkiverse.amazon.s3.encryption.S3Encryption;
import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3EncryptionClient;

class PlainS3SyntheticBeanTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(MockS3.class, MockCreator.class, ClientFields.class, NamedConsumer.class,
                    EncryptionConfigurationTest.Materials.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.aws.credentials.type", "anonymous")
            .overrideConfigKey("quarkus.s3-encryption.s3-client-name", "<default>")
            .overrideConfigKey("quarkus.s3-encryption.archive.s3-client-name", "archive")
            .addBuildChainCustomizer(chain -> chain.addBuildStep(context -> {
                context.produce(SyntheticBeanBuildItem.configure(S3Client.class)
                        .forceApplicationClass()
                        .scope(Singleton.class)
                        .creator(MockCreator.class)
                        .done());
                context.produce(SyntheticBeanBuildItem.configure(S3Client.class)
                        .forceApplicationClass()
                        .scope(Singleton.class)
                        .unremovable()
                        .alternative(true)
                        .priority(100)
                        .addQualifier(AnnotationInstance.builder(AmazonClient.class).value("archive").build())
                        .creator(MockCreator.class)
                        .done());
            }).produces(SyntheticBeanBuildItem.class).build());

    @Inject
    S3Client plain;

    @Inject
    @S3Encryption
    S3Client encrypted;

    @Inject
    NamedConsumer named;

    @Test
    void keepsOrdinaryCdiResolutionForPlainAndBorrowedS3() throws Exception {
        assertInstanceOf(MockS3.class, plain);
        assertInstanceOf(S3EncryptionClient.class, encrypted);
        assertSame(plain, field(encrypted, "_wrappedClient"));
    }

    @Test
    void namedInjectionsAndBorrowingSeeTheSamePlainBeanAsPublicLookup() throws Exception {
        var plainArchive = CDI.current().select(S3Client.class, new AmazonClientLiteral("archive")).get();
        assertInstanceOf(MockS3.class, plainArchive);
        assertSame(plainArchive, named.plain);
        assertSame(plainArchive, field(named.encrypted, "_wrappedClient"));
        assertInstanceOf(S3EncryptionClient.class, named.encryptedOnly);
        assertTrue(CDI.current().select(S3Client.class, new AmazonClientLiteral("encryption-only")).isUnsatisfied());
    }

    @Singleton
    public static class NamedConsumer {
        @Inject
        @AmazonClient("archive")
        S3Client plain;

        @Inject
        @AmazonClient("archive")
        @S3Encryption
        S3Client encrypted;

        @Inject
        @AmazonClient("encryption-only")
        @S3Encryption
        S3Client encryptedOnly;
    }

    public static class MockCreator implements BeanCreator<S3Client> {
        @Override
        public S3Client create(SyntheticCreationalContext<S3Client> context) {
            return new MockS3();
        }
    }

    public static class MockS3 implements S3Client {
        @Override
        public String serviceName() {
            return "mock";
        }

        @Override
        public void close() {
        }
    }
}
