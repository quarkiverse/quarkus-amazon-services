package io.quarkiverse.amazon.s3.deployment;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class AwsEmulatorProvisioningTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(AwsEmulatorProvisioningTest.class))
            .overrideConfigKey("quarkus.s3.devservices.provider", "aws-emulator")
            .overrideConfigKey("quarkus.s3.devservices.buckets", "emulator-seeded");

    @Inject
    S3Client s3;
    @Inject
    S3Presigner presigner;

    @Test
    void provisionsBucketAndSignsRequestsWithTheManagedConnection() {
        assertTrue(s3.listBuckets().buckets().stream().anyMatch(bucket -> bucket.name().equals("emulator-seeded")));
        var presigned = presigner.presignGetObject(request -> request
                .signatureDuration(Duration.ofMinutes(1))
                .getObjectRequest(get -> get.bucket("emulator-seeded").key("sample")));
        assertTrue(presigned.url().getPath().contains("/emulator-seeded/sample"));
        var key = s3.serviceClientConfiguration().credentialsProvider().resolveIdentity().join().accessKeyId();
        assertTrue(presigned.url().getQuery().contains("X-Amz-Credential=" + key + "%2F"));
    }
}
