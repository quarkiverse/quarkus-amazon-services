package io.quarkiverse.amazon.fake.deployment;

import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.AWS_CRT;
import static org.junit.jupiter.api.Assertions.fail;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.runtime.RuntimeConfigurationError;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.fake.FakeClient;

class CrtBrokenHealthConfigTest {
    @Inject
    FakeClient client;

    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .setForcedDependencies(SdkHttpClients.of(AWS_CRT))
            .withApplicationRoot(jar -> jar.addClass(SdkHttpClients.class))
            .setExpectedException(RuntimeConfigurationError.class)
            .overrideConfigKey("quarkus.fake-service.devservices.enabled", "false")
            .overrideConfigKey("quarkus.fake-service.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.fake-service.sync-client.type", "aws-crt")
            .overrideConfigKey("quarkus.fake-service.sync-client.crt.connection-health-configuration.minimum-throughput-in-bps",
                    "128");

    @Test
    void incompleteHealthConfigurationIsRejected() {
        fail("Startup must reject a throughput threshold without its timeout");
    }
}
