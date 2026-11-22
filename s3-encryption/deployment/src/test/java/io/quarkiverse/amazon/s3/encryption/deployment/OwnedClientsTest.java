package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.ClientFields.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionClientFactory;
import software.amazon.awssdk.utils.SdkAutoCloseable;

class OwnedClientsTest {
    @Test
    @SuppressWarnings("unchecked")
    void closesEveryOwnedClientOnceEvenIfOneCloseFails() throws Exception {
        var factory = new S3EncryptionClientFactory(null, null, null, null, null, List.of());
        var closed = new ArrayList<Integer>();
        var owned = (List<SdkAutoCloseable>) field(factory, "owned");
        owned.add(() -> closed.add(1));
        owned.add(() -> {
            closed.add(2);
            throw new IllegalStateException("close failed");
        });
        owned.add(() -> closed.add(3));
        assertThrows(IllegalStateException.class, factory::close);
        factory.close();
        assertEquals(List.of(3, 2, 1), closed);
    }
}
