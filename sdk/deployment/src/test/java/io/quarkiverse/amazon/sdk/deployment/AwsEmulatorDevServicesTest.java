package io.quarkiverse.amazon.sdk.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import javax.net.ssl.SSLHandshakeException;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.sesv2.SesV2AsyncClient;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.ListEmailIdentitiesRequest;

@EnabledIfSystemProperty(named = "test.aws.devservices.container", matches = "true")
class AwsEmulatorDevServicesTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClass(AwsEmulatorDevServicesTest.class))
            .overrideConfigKey("quarkus.aws.devservices.provider", "floci")
            .overrideConfigKey("quarkus.aws.\"emulator\".devservices.provider", "aws-emulator");

    @Inject
    SesV2Client floci;
    @Inject
    @AmazonClient("emulator")
    SesV2Client sync;
    @Inject
    @AmazonClient("emulator")
    SesV2AsyncClient async;

    @Test
    void signsSyncAndAsyncRequestsUsingTheSharedTransportWithAnHttpClient() {
        var endpoint = sync.serviceClientConfiguration().endpointOverride().orElseThrow();
        assertEquals("https", endpoint.getScheme());
        assertEquals("127.0.0.1", endpoint.getHost());
        assertEquals(endpoint, async.serviceClientConfiguration().endpointOverride().orElseThrow());
        assertNotEquals(endpoint, floci.serviceClientConfiguration().endpointOverride().orElseThrow());

        String identity = "emulator@example.com";
        var list = ListEmailIdentitiesRequest.builder().build();
        sync.createEmailIdentity(request -> request.emailIdentity(identity));
        assertTrue(async.listEmailIdentities(list).join().emailIdentities().stream()
                .anyMatch(email -> identity.equals(email.identityName())));
        assertTrue(floci.listEmailIdentities(list).emailIdentities().stream()
                .noneMatch(email -> identity.equals(email.identityName())));
        try (var client = HttpClient.newHttpClient()) {
            var health = HttpRequest.newBuilder(endpoint.resolve("/__admin/health")).GET().build();
            assertThrows(SSLHandshakeException.class, () -> client.send(health, HttpResponse.BodyHandlers.discarding()));
        }
    }
}
