package io.quarkiverse.amazon.common.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.net.URI;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.runtime.RuntimeValue;
import io.smallrye.config.ConfigValidationException;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.common.MapBackedConfigSource;
import software.amazon.awssdk.http.ProtocolNegotiation;
import software.amazon.awssdk.http.ProxyAuthScheme;
import software.amazon.awssdk.http.urlconnection.ProxyConfiguration;

class HttpTransportConfigTest {
    @Test
    void urlProxyCanConfigureDiscoveryWithoutAnEndpoint() throws Exception {
        SyncHttpClientConfig config = mapping(SyncHttpClientConfig.class, Map.of(
                "test.url-connection.proxy.enabled", "true",
                "test.url-connection.proxy.scheme", "https",
                "test.url-connection.proxy.use-system-property-values", "false",
                "test.url-connection.proxy.use-environment-variable-values", "false"));
        Object builder = new AmazonClientUrlConnectionTransportRecorder()
                .configureSync("test", new RuntimeValue<>(config)).getValue();
        Field field = builder.getClass().getDeclaredField("proxyConfiguration");
        field.setAccessible(true);
        ProxyConfiguration proxy = (ProxyConfiguration) field.get(builder);
        assertNotNull(proxy);
        assertEquals("https", proxy.scheme());
        assertTrue(config.crt().maxConcurrency().isEmpty());
        assertTrue(config.crt().connectionMaxIdleTime().isEmpty());
    }

    @Test
    void transportEnumsMapWithoutRequiringCrtClassesInTheSpi() {
        for (String value : new String[] { "tls-1-3", "system-default" }) {
            CrtHttpClientConfig config = mapping(CrtHttpClientConfig.class, Map.of("test.min-tls-version", value));
            assertEquals(value.replace('-', '_').toUpperCase(), config.minTlsVersion().orElseThrow().name());
        }
        for (ProtocolNegotiation negotiation : ProtocolNegotiation.values()) {
            AsyncHttpClientConfig config = mapping(AsyncHttpClientConfig.class,
                    Map.of("test.protocol-negotiation", negotiation.name()));
            assertEquals(negotiation, config.protocolNegotiation().orElseThrow());
        }
        for (ProxyAuthScheme scheme : ProxyAuthScheme.values()) {
            AsyncHttpClientConfig config = mapping(AsyncHttpClientConfig.class,
                    Map.of("test.proxy.proxy-auth-scheme", scheme.name()));
            assertEquals(scheme, config.proxy().proxyAuthScheme().orElseThrow());
        }
        assertThrows(ConfigValidationException.class,
                () -> mapping(CrtHttpClientConfig.class, Map.of("test.min-tls-version", "TLS_1_2")));
    }

    @Test
    void proxyValidationDoesNotExposeCredentials() {
        var recorder = new AmazonClientUrlConnectionTransportRecorder();
        RuntimeConfigurationError error = assertThrows(RuntimeConfigurationError.class,
                () -> recorder.validateProxyEndpoint("test", URI.create("http://user:secret@localhost"), "sync"));
        assertTrue(error.getMessage().contains("user info is not supported"));
        assertFalse(error.getMessage().contains("secret"));
    }

    private <T> T mapping(Class<T> type, Map<String, String> properties) {
        return new SmallRyeConfigBuilder().withMapping(type, "test")
                .withSources(new MapBackedConfigSource("test", properties) {
                }).build().getConfigMapping(type, "test");
    }
}
