package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Qualifier;
import jakarta.inject.Singleton;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionClientFactory;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;

class BorrowedClientsTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Clients.class, ClientFields.class, Isolated.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3-encryption.sync-client.type", "apache5")
            .overrideConfigKey("quarkus.s3-encryption.s3-client-name", "borrowed")
            .overrideConfigKey("quarkus.s3-encryption.s3-async-client-name", "borrowed")
            .overrideConfigKey("quarkus.s3-encryption.\"use-default-async\".s3-async-client-name", "<default>")
            .overrideConfigKey("quarkus.s3-encryption.kms-client-name", "borrowed")
            .overrideConfigKey("quarkus.s3-encryption.kms-key-id", "alias/test")
            .overrideConfigKey("quarkus.s3-encryption.endpoint-override", "http://ignored:1234")
            .overrideConfigKey("quarkus.aws.region", "us-west-2");

    @Inject
    S3EncryptionClient encryption;
    @Inject
    S3AsyncEncryptionClient asyncEncryption;
    @Inject
    S3EncryptionClientFactory factory;
    @Inject
    Clients clients;
    @Inject
    @Default
    S3AsyncClient defaultAsync;
    @Inject
    @AmazonClient("use-default-async")
    S3AsyncEncryptionClient usesDefaultAsync;

    @Test
    void usesExactCustomClientsWithoutOwningOrMutatingThem() throws Exception {
        assertSame(clients.sync, field(encryption, "_wrappedClient"));
        assertSame(clients.async, field(encryption, "_wrappedAsyncClient"));
        assertSame(clients.async, field(asyncEncryption, "_wrappedClient"));
        Object manager = field(encryption, "_cryptoMaterialsManager");
        Object keyring = field(manager, "_keyring");
        assertSame(clients.kms, field(keyring, "_kmsClient"));
        factory.close();
        assertEquals(0, clients.closed.get());
    }

    @Test
    void onlyBorrowsTheDefaultAsyncClientWhenRequested() throws Exception {
        assertSame(defaultAsync, field(usesDefaultAsync, "_wrappedClient"));
    }

    @Qualifier
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Isolated {
    }

    @Singleton
    public static class Clients {
        final AtomicInteger closed = new AtomicInteger();
        @Produces
        @Singleton
        @AmazonClient("borrowed")
        S3Client sync = stub(S3Client.class);
        @Produces
        @Singleton
        @AmazonClient("borrowed")
        S3AsyncClient async = stub(S3AsyncClient.class);
        @Produces
        @Singleton
        @Isolated
        S3AsyncClient isolated = stub(S3AsyncClient.class);
        @Produces
        @Singleton
        @AmazonClient("borrowed")
        KmsClient kms = stub(KmsClient.class);

        private <T> T stub(Class<T> type) {
            return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
                if (method.getName().equals("close")) {
                    closed.incrementAndGet();
                    return null;
                }
                throw new AssertionError("Borrowed client was unexpectedly invoked: " + method.getName());
            }));
        }
    }
}
