package io.quarkiverse.amazon.s3.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.s3.runtime.S3Config;
import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.config.SmallRyeConfig;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

class S3GlobalConfigTest {
    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.aws.credentials.type", "static")
            .overrideConfigKey("quarkus.aws.credentials.static-provider.access-key-id", "global-key")
            .overrideConfigKey("quarkus.aws.credentials.static-provider.secret-access-key", "global-secret")
            .overrideConfigKey("quarkus.aws.endpoint-override", "http://localhost:9090")
            .overrideConfigKey("quarkus.s3.api-call-timeout", "3s")
            .overrideConfigKey("quarkus.s3.aws.region", "eu-west-1")
            .overrideConfigKey("quarkus.aws.\"eu\".region", "eu-central-1")
            .overrideConfigKey("quarkus.aws.\"eu\".credentials.type", "static")
            .overrideConfigKey("quarkus.aws.\"eu\".credentials.static-provider.access-key-id", "eu-key")
            .overrideConfigKey("quarkus.aws.\"eu\".credentials.static-provider.secret-access-key", "eu-secret");

    @Inject
    S3Client defaults;
    @Inject
    @AmazonClient("eu")
    S3Client named;
    @Inject
    @AmazonClient("eu")
    S3AsyncClient async;
    @Inject
    @AmazonClient("eu")
    S3Presigner presigner;

    @Test
    void commonConfigurationReachesSyncAndAsyncClientsWithoutTheGenericExtension() {
        var config = org.eclipse.microprofile.config.ConfigProvider.getConfig().unwrap(SmallRyeConfig.class);
        assertTrue(config.getConfigMapping(S3Config.class).clients()
                .get(ClientUtil.DEFAULT_CLIENT_NAME).aws().credentials().isEmpty(),
                () -> config.getConfigValue("quarkus.s3.aws.credentials.type").toString());
        assertEquals("eu-west-1", defaults.serviceClientConfiguration().region().id());
        assertEquals("global-key",
                defaults.serviceClientConfiguration().credentialsProvider().resolveIdentity().join().accessKeyId());
        assertEquals("eu-central-1", named.serviceClientConfiguration().region().id());
        assertEquals("eu-central-1", async.serviceClientConfiguration().region().id());
        assertEquals("eu-key", named.serviceClientConfiguration().credentialsProvider().resolveIdentity().join().accessKeyId());
        assertEquals("eu-key", async.serviceClientConfiguration().credentialsProvider().resolveIdentity().join().accessKeyId());
        assertEquals(Duration.ofSeconds(3),
                named.serviceClientConfiguration().overrideConfiguration().apiCallTimeout().orElseThrow());
        assertEquals("http://localhost:9090", named.serviceClientConfiguration().endpointOverride().orElseThrow().toString());
    }

    @Test
    void presignerUsesTheSameNamedContext() {
        var url = presigner.presignGetObject(r -> r.signatureDuration(Duration.ofMinutes(1))
                .getObjectRequest(o -> o.bucket("bucket").key("key"))).url().toString();
        assertTrue(url.contains("eu-key%2F"));
        assertTrue(url.contains("%2Feu-central-1%2Fs3%2F"));
    }
}
