package io.quarkiverse.amazon.s3.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.core.client.config.SdkAdvancedClientOption;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class S3CommonSdkConfigTest {
    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.aws.credentials.type", "static")
            .overrideConfigKey("quarkus.aws.credentials.static-provider.access-key-id", "test-key")
            .overrideConfigKey("quarkus.aws.credentials.static-provider.secret-access-key", "test-secret")
            .overrideConfigKey("quarkus.aws.defaults-mode", "standard")
            .overrideConfigKey("quarkus.aws.dualstack-enabled", "true")
            .overrideConfigKey("quarkus.aws.fips-enabled", "true")
            .overrideConfigKey("quarkus.aws.app-id", "global-app")
            .overrideConfigKey("quarkus.aws.compression.enabled", "true")
            .overrideConfigKey("quarkus.aws.retry.mode", "standard")
            .overrideConfigKey("quarkus.aws.retry.max-attempts", "4")
            .overrideConfigKey("quarkus.aws.\"eu\".region", "eu-west-1")
            .overrideConfigKey("quarkus.aws.\"eu\".app-id", "named-app")
            .overrideConfigKey("quarkus.s3.\"eu\".compression.enabled", "false")
            .overrideConfigKey("quarkus.s3.\"eu\".advanced.disable-host-prefix-injection", "false");

    @Inject
    @AmazonClient("eu")
    S3Client sync;
    @Inject
    @AmazonClient("eu")
    S3AsyncClient async;
    @Inject
    @AmazonClient("eu")
    S3Presigner presigner;

    @Test
    void configuredSdkOverridesReachTheBuiltClients() {
        for (var actual : java.util.List.of(sync.serviceClientConfiguration(), async.serviceClientConfiguration())) {
            var overrides = actual.overrideConfiguration();
            assertEquals("named-app", overrides.appId().orElseThrow());
            assertFalse(overrides.compressionConfiguration().orElseThrow().requestCompressionEnabled());
            assertEquals(4, overrides.retryStrategy().orElseThrow().maxAttempts());
            assertFalse(overrides.advancedOption(SdkAdvancedClientOption.DISABLE_HOST_PREFIX_INJECTION).orElseThrow());
        }
    }

    @Test
    void commonEndpointFlagsReachClientsAndPresigners() {
        var host = sync.utilities().getUrl(request -> request.bucket("bucket").key("key")).getHost();
        assertTrue(host.contains("s3.dualstack.eu-west-1"), host);
        var signed = presigner.presignGetObject(request -> request.signatureDuration(Duration.ofMinutes(1))
                .getObjectRequest(object -> object.bucket("bucket").key("key"))).url();
        assertTrue(signed.getHost().contains("s3-fips.dualstack.eu-west-1"), signed.toString());
    }
}
