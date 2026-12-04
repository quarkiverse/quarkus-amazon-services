package io.quarkiverse.amazon.common.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.ConfigValidationException;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.WithDefault;
import io.smallrye.config.common.MapBackedConfigSource;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.ContainerCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.HttpCredentialsProvider;
import software.amazon.awssdk.auth.credentials.InstanceProfileCredentialsProvider;
import software.amazon.awssdk.auth.credentials.ProcessCredentialsProvider;

class AwsCredentialsProviderScalarConfigTest {
    private static final String ROOT = "quarkus.test.aws";

    @ConfigMapping(prefix = "quarkus.test")
    interface ServiceConfig extends HasAmazonClientRuntimeConfig {
    }

    @Test
    void basicCredentialsRetainAccountId() {
        var config = config(Map.of("type", "static", "static-provider.access-key-id", "key",
                "static-provider.secret-access-key", "secret", "static-provider.account-id", "123456789012"));
        var provider = config.type().create(config, ROOT);
        var credentials = assertInstanceOf(AwsBasicCredentials.class, provider.resolveCredentials());
        assertEquals("key", credentials.accessKeyId());
        assertEquals("secret", credentials.secretAccessKey());
        assertEquals("123456789012", credentials.accountId().orElseThrow());
    }

    @Test
    void sessionCredentialsRetainAccountIdAndExpiration() {
        var properties = new HashMap<>(Map.of("type", "static", "static-provider.access-key-id", "key",
                "static-provider.secret-access-key", "secret", "static-provider.account-id", "123456789012",
                "static-provider.session-token", "token", "static-provider.expiration-time", "2030-01-01T00:00:00Z"));
        var config = config(properties);
        var credentials = assertInstanceOf(AwsSessionCredentials.class,
                config.type().create(config, ROOT).resolveCredentials());
        assertEquals("123456789012", credentials.accountId().orElseThrow());
        assertEquals("token", credentials.sessionToken());
        assertEquals(Instant.parse("2030-01-01T00:00:00Z"), credentials.expirationTime().orElseThrow());

        properties.remove("static-provider.expiration-time");
        var withoutExpiration = config(properties);
        assertTrue(withoutExpiration.type().create(withoutExpiration, ROOT).resolveCredentials().expirationTime().isEmpty());
    }

    @Test
    void invalidOrInapplicableExpirationFailsRatherThanBeingDropped() {
        var properties = new HashMap<>(Map.of("type", "static", "static-provider.access-key-id", "key",
                "static-provider.secret-access-key", "secret", "static-provider.expiration-time", "2030-01-01T00:00:00Z"));
        var config = config(properties);
        var error = assertThrows(RuntimeConfigurationError.class, () -> config.type().create(config, ROOT));
        assertEquals(ROOT
                + ".credentials.static-provider.expiration-time requires credentials.static-provider.session-token.",
                error.getMessage());

        properties.put("static-provider.session-token", "token");
        properties.put("static-provider.expiration-time", "not-an-instant");
        var malformed = assertThrows(ConfigValidationException.class, () -> config(properties));
        assertTrue(malformed.getMessage().contains(ROOT + ".credentials.static-provider.expiration-time"));
    }

    @Test
    void defaultProviderReceivesItsProfileAndRefreshSettings() throws Exception {
        var config = config(Map.of("default-provider.profile-name", "chain-profile",
                "default-provider.async-credential-update-enabled", "true",
                "default-provider.reuse-last-provider-enabled", "false"));
        try (var provider = (DefaultCredentialsProvider) config.type().create(config, ROOT)) {
            assertEquals("chain-profile", field(provider, "profileName"));
            assertEquals(true, field(provider, "asyncCredentialUpdateEnabled"));
            assertEquals(false, field(provider, "reuseLastProviderEnabled"));
        }
    }

    @Test
    void containerProviderReceivesMetadataSettingsWithoutFetchingCredentials() throws Exception {
        var config = config(Map.of("type", "container", "container-provider.async-credential-update-enabled", "true",
                "container-provider.async-thread-name", "test-container-refresh",
                "container-provider.endpoint", "http://127.0.0.1:8123"));
        try (var provider = (ContainerCredentialsProvider) config.type().create(config, ROOT)) {
            assertEquals(true, field(provider, "asyncCredentialUpdateEnabled"));
            assertEquals("test-container-refresh", field(provider, "asyncThreadName"));
            assertEquals("http://127.0.0.1:8123", field(provider, "endpoint"));
        }
    }

    @Test
    void invalidMetadataEndpointsFailWithoutDisclosingTheirValueOrCause() {
        for (String type : new String[] { "container", "instance-profile" }) {
            String property = type + "-provider.endpoint";
            for (String endpoint : new String[] { "http://127.0.0.1/%unsafe-secret", "unsafe-secret/metadata",
                    "//127.0.0.1/unsafe-secret", "http:///unsafe-secret", "ftp://127.0.0.1/unsafe-secret",
                    "http://user:unsafe-secret@192.0.2.1", "http://127.0.0.1?token=unsafe-secret",
                    "http://127.0.0.1#unsafe-secret", "http://[unsafe-secret" }) {
                var config = config(Map.of("type", type, property, endpoint));
                var error = assertThrows(RuntimeConfigurationError.class, () -> config.type().create(config, ROOT));
                assertEquals(ROOT + ".credentials." + property
                        + " must be an absolute HTTP(S) URI with a host and without user-info, query or fragment.",
                        error.getMessage());
                assertFalse(error.toString().contains("unsafe-secret"));
                assertNull(error.getCause());
                assertEquals(0, error.getSuppressed().length);
            }
        }
    }

    @Test
    void validMetadataEndpointBasePathsArePassedUnchangedToTheSdk() throws Exception {
        for (String type : new String[] { "container", "instance-profile" }) {
            for (String endpoint : new String[] { "http://127.0.0.1:8123/metadata/base",
                    "https://127.0.0.1/metadata/base%20path", "HTTP://localhost/base", "http://[::1]/base" }) {
                var config = config(Map.of("type", type, type + "-provider.endpoint", endpoint));
                try (var provider = (HttpCredentialsProvider) config.type().create(config, ROOT)) {
                    assertEquals(endpoint, field(provider, "endpoint"));
                }
            }
        }
    }

    @Test
    void instanceProviderReceivesMetadataSettingsAndAllowsZeroStaleTime() throws Exception {
        var properties = new HashMap<>(Map.of("type", "instance-profile",
                "instance-profile-provider.async-credential-update-enabled", "true",
                "instance-profile-provider.async-thread-name", "test-instance-refresh",
                "instance-profile-provider.endpoint", "http://127.0.0.1:8124",
                "instance-profile-provider.profile-name", "metadata-profile", "instance-profile-provider.stale-time", "2s"));
        var config = config(properties);
        try (var provider = (InstanceProfileCredentialsProvider) config.type().create(config, ROOT)) {
            assertEquals(true, field(provider, "asyncCredentialUpdateEnabled"));
            assertEquals("test-instance-refresh", field(provider, "asyncThreadName"));
            assertEquals("http://127.0.0.1:8124", field(provider, "endpoint"));
            assertEquals("metadata-profile", field(provider, "profileName"));
            assertEquals(Duration.ofSeconds(2), field(provider, "staleTime"));
        }
        properties.put("instance-profile-provider.stale-time", "0s");
        var zero = config(properties);
        try (var provider = (InstanceProfileCredentialsProvider) zero.type().create(zero, ROOT)) {
            assertEquals(Duration.ZERO, field(provider, "staleTime"));
        }
        properties.put("instance-profile-provider.stale-time", "-1s");
        var negative = config(properties);
        var error = assertThrows(RuntimeConfigurationError.class, () -> negative.type().create(negative, ROOT));
        assertEquals(ROOT + ".credentials.instance-profile-provider.stale-time must not be negative.", error.getMessage());
    }

    @Test
    void processProviderReceivesItsAccountIdWithoutExecutingTheCommand() throws Exception {
        var config = config(Map.of("type", "process", "process-provider.command", "not-executed",
                "process-provider.static-account-id", "123456789012"));
        try (var provider = (ProcessCredentialsProvider) config.type().create(config, ROOT)) {
            assertEquals("123456789012", field(provider, "staticAccountId"));
            assertEquals(false, field(provider, "asyncCredentialUpdateEnabled"));
            assertEquals(Duration.ofSeconds(15), field(provider, "credentialRefreshThreshold"));
            assertEquals(1024L * 1024, field(provider, "processOutputLimit"));
        }
    }

    @Test
    void absentSettingsKeepExistingProviderDefaults() throws Exception {
        var config = config(Map.of());
        assertEquals(AwsCredentialsProviderType.DEFAULT, config.type());
        assertTrue(config.configuredType().isEmpty());
        assertTrue(config.defaultProvider().asyncCredentialUpdateEnabled().isEmpty());
        assertTrue(config.containerProvider().asyncCredentialUpdateEnabled().isEmpty());
        assertTrue(config.instanceProfileProvider().staleTime().isEmpty());
        try (var provider = (DefaultCredentialsProvider) config.type().create(config, ROOT)) {
            assertEquals(false, field(provider, "asyncCredentialUpdateEnabled"));
            assertEquals(true, field(provider, "reuseLastProviderEnabled"));
            assertNull(field(provider, "profileName"));
        }
        try (var actual = (ContainerCredentialsProvider) AwsCredentialsProviderType.CONTAINER.create(config, ROOT);
                var expected = ContainerCredentialsProvider.builder().build()) {
            for (String name : new String[] { "asyncCredentialUpdateEnabled", "asyncThreadName", "endpoint" }) {
                assertEquals(field(expected, name), field(actual, name), name);
            }
        }
        try (var actual = (InstanceProfileCredentialsProvider) AwsCredentialsProviderType.INSTANCE_PROFILE.create(config, ROOT);
                var expected = InstanceProfileCredentialsProvider.builder().build()) {
            for (String name : new String[] { "asyncCredentialUpdateEnabled", "asyncThreadName", "endpoint", "staleTime",
                    "profileName" }) {
                assertEquals(field(expected, name), field(actual, name), name);
            }
        }
    }

    @Test
    void credentialsStayAbsentUnlessConfiguredAndNewMetadataDoesNotMergeAcrossLayers() {
        var empty = new SmallRyeConfigBuilder().withMapping(AwsConfig.class, ROOT).build().getConfigMapping(AwsConfig.class,
                ROOT);
        assertTrue(empty.credentials().isEmpty());
        for (var group : AwsCredentialsProviderConfig.class.getDeclaredClasses()) {
            for (var method : group.getDeclaredMethods()) {
                assertNull(method.getAnnotation(WithDefault.class), method.toString());
            }
        }

        var properties = Map.of("quarkus.aws.credentials.type", "static",
                "quarkus.aws.credentials.static-provider.access-key-id", "global-key",
                "quarkus.aws.credentials.static-provider.secret-access-key", "global-secret",
                "quarkus.aws.credentials.static-provider.session-token", "global-token",
                "quarkus.aws.credentials.static-provider.account-id", "123456789012",
                "quarkus.aws.credentials.static-provider.expiration-time", "2030-01-01T00:00:00Z",
                "quarkus.test.\"local\".aws.credentials.type", "static",
                "quarkus.test.\"local\".aws.credentials.static-provider.access-key-id", "local-key",
                "quarkus.test.\"local\".aws.credentials.static-provider.secret-access-key", "local-secret");
        var mappings = new SmallRyeConfigBuilder().addDefaultInterceptors().withMapping(ServiceConfig.class)
                .withMapping(AmazonSdkConfig.class).withSources(new MapBackedConfigSource("test", properties) {
                }).build();
        var local = ResolvedClientConfig.dedicated(mappings.getConfigMapping(ServiceConfig.class),
                mappings.getConfigMapping(AmazonSdkConfig.class), "test", "local").aws().credentials().orElseThrow();
        assertTrue(local.staticProvider().accountId().isEmpty());
        assertTrue(local.staticProvider().sessionToken().isEmpty());
        assertTrue(local.staticProvider().expirationTime().isEmpty());
        assertInstanceOf(AwsBasicCredentials.class, local.type().create(local, ROOT).resolveCredentials());
    }

    private AwsCredentialsProviderConfig config(Map<String, String> properties) {
        var prefixed = new HashMap<String, String>();
        properties.forEach((key, value) -> prefixed.put(ROOT + ".credentials." + key, value));
        return new SmallRyeConfigBuilder().withMapping(AwsCredentialsProviderConfig.class, ROOT + ".credentials")
                .withSources(new MapBackedConfigSource("test", prefixed) {
                }).build().getConfigMapping(AwsCredentialsProviderConfig.class, ROOT + ".credentials");
    }

    private Object field(Object provider, String name) throws ReflectiveOperationException {
        var field = provider.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(provider);
    }
}
