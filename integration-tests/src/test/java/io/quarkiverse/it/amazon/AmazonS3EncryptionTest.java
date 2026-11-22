package io.quarkiverse.it.amazon;

import static io.restassured.RestAssured.when;
import static org.hamcrest.Matchers.is;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
public class AmazonS3EncryptionTest {
    @Test
    void syncRoundTripAndPlaintextIsolation() {
        when().get("/test/encryption/sync").then().statusCode(200).body(is("ok"));
    }

    @Test
    void asyncRoundTripAndPlaintextIsolation() {
        when().get("/test/encryption/async").then().statusCode(200).body(is("ok"));
    }
}
