package io.quarkiverse.amazon.fake.deployment;

import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientName;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.APACHE5;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.NETTY;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;
import software.amazon.awssdk.services.fake.FakeClient;

/**
 * Shared quarkus.aws build-time settings apply to dedicated services: the transport type is a fallback and the shared
 * interceptors come before the service's own.
 */
class GlobalBuildTimeSettingsTest {
    public static class GlobalInterceptor implements ExecutionInterceptor {
    }

    public static class ServiceInterceptor implements ExecutionInterceptor {
    }

    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .setForcedDependencies(SdkHttpClients.of(APACHE5, NETTY))
            .withApplicationRoot(jar -> jar.addClasses(SdkHttpClients.class, FakeClientInspector.class,
                    GlobalInterceptor.class, ServiceInterceptor.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.fake-service.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.aws.sync-client.type", "apache5")
            .overrideConfigKey("quarkus.aws.interceptors", GlobalInterceptor.class.getName())
            .overrideConfigKey("quarkus.fake-service.interceptors", ServiceInterceptor.class.getName());

    @Inject
    FakeClient client;

    @Test
    void appliesSharedTransportTypeAndInterceptors() {
        assertEquals("Apache5", httpClientName(client));
        assertEquals(List.of(GlobalInterceptor.class, ServiceInterceptor.class),
                client.serviceClientConfiguration().overrideConfiguration().executionInterceptors().stream()
                        .<Class<?>> map(Object::getClass)
                        .filter(type -> type.getEnclosingClass() == GlobalBuildTimeSettingsTest.class).toList());
    }
}
