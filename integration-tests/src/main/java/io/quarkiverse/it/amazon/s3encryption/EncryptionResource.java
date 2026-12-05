package io.quarkiverse.it.amazon.s3encryption;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;

import software.amazon.awssdk.core.async.AsyncRequestBody;
import software.amazon.awssdk.core.async.AsyncResponseTransformer;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;

@Path("/encryption")
public class EncryptionResource {
    private static final String BUCKET = "encryption-smoke";
    private static final byte[] CONTENT = "encrypted and standard S3 remain independent".getBytes(StandardCharsets.UTF_8);

    @Inject
    S3EncryptionClient encryption;
    @Inject
    S3AsyncEncryptionClient asyncEncryption;
    @Inject
    S3Client plain;
    @Inject
    S3AsyncClient asyncPlain;

    @GET
    @Path("/sync")
    public String sync() {
        String key = UUID.randomUUID().toString();
        String clearKey = key + "-clear";
        try {
            encryption.putObject(r -> r.bucket(BUCKET).key(key), RequestBody.fromBytes(CONTENT));
            check(Arrays.equals(CONTENT, encryption.getObjectAsBytes(r -> r.bucket(BUCKET).key(key)).asByteArray()));
            check(!Arrays.equals(CONTENT, plain.getObjectAsBytes(r -> r.bucket(BUCKET).key(key)).asByteArray()));
            plain.putObject(r -> r.bucket(BUCKET).key(clearKey), RequestBody.fromBytes(CONTENT));
            check(Arrays.equals(CONTENT, plain.getObjectAsBytes(r -> r.bucket(BUCKET).key(clearKey)).asByteArray()));
            return "ok";
        } finally {
            plain.deleteObject(r -> r.bucket(BUCKET).key(key));
            plain.deleteObject(r -> r.bucket(BUCKET).key(clearKey));
        }
    }

    @GET
    @Path("/async")
    public String async() {
        String key = UUID.randomUUID().toString();
        String clearKey = key + "-clear";
        try {
            asyncEncryption.putObject(r -> r.bucket(BUCKET).key(key), AsyncRequestBody.fromBytes(CONTENT)).join();
            var decrypted = asyncEncryption.getObject(r -> r.bucket(BUCKET).key(key), AsyncResponseTransformer.toBytes())
                    .join();
            check(Arrays.equals(CONTENT, decrypted.asByteArray()));
            var ciphertext = asyncPlain.getObject(r -> r.bucket(BUCKET).key(key), AsyncResponseTransformer.toBytes()).join();
            check(!Arrays.equals(CONTENT, ciphertext.asByteArray()));
            asyncPlain.putObject(r -> r.bucket(BUCKET).key(clearKey), AsyncRequestBody.fromBytes(CONTENT)).join();
            var cleartext = asyncPlain.getObject(r -> r.bucket(BUCKET).key(clearKey), AsyncResponseTransformer.toBytes())
                    .join();
            check(Arrays.equals(CONTENT, cleartext.asByteArray()));
            return "ok";
        } finally {
            asyncPlain.deleteObject(r -> r.bucket(BUCKET).key(key)).join();
            asyncPlain.deleteObject(r -> r.bucket(BUCKET).key(clearKey)).join();
        }
    }

    private static void check(boolean condition) {
        if (!condition) {
            throw new IllegalStateException("S3 encryption smoke check failed");
        }
    }
}
