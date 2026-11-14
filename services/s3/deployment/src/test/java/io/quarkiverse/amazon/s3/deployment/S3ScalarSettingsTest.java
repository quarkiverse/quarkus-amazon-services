package io.quarkiverse.amazon.s3.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.s3.runtime.S3Config;
import io.quarkiverse.amazon.s3.runtime.S3CrtRecorder;
import io.quarkiverse.amazon.s3.runtime.S3Recorder;
import io.quarkus.runtime.RuntimeValue;
import io.smallrye.config.SmallRyeConfig;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.common.MapBackedConfigSource;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.awscore.client.config.AwsClientOption;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.client.config.SdkAdvancedAsyncClientOption;
import software.amazon.awssdk.core.client.config.SdkClientConfiguration;
import software.amazon.awssdk.core.client.config.SdkClientOption;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.S3CrtAsyncClientBuilder;
import software.amazon.awssdk.services.s3.crt.S3CrtHttpConfiguration;
import software.amazon.awssdk.services.s3.crt.S3CrtRetryConfiguration;
import software.amazon.awssdk.services.s3.endpoints.S3ClientContextParams;
import software.amazon.awssdk.services.s3.internal.client.S3AsyncClientDecorator;
import software.amazon.awssdk.services.s3.multipart.MultipartConfiguration;
import software.amazon.awssdk.utils.AttributeMap;

class S3ScalarSettingsTest {
    @Test
    void standardSyncAndAsyncBuildersApplyInheritedAndNamedSettings() throws Exception {
        Map<String, String> properties = new HashMap<>(Map.of(
                "quarkus.s3.expect-continue-enabled", "true",
                "quarkus.s3.expect-continue-threshold-in-bytes", "2M",
                "quarkus.s3.disable-multi-region-access-points", "true",
                "quarkus.s3.disable-s3-express-session-auth", "true",
                "quarkus.s3.cross-region-access-enabled", "true",
                "quarkus.s3.request-checksum-calculation", "when-required",
                "quarkus.s3.response-checksum-validation", "when-required",
                "quarkus.s3.sigv4a-signing-region-set", "us-*,eu-west-1"));
        properties.put("quarkus.s3.\"archive\".expect-continue-enabled", "false");
        properties.put("quarkus.s3.\"archive\".disable-s3-express-session-auth", "false");
        properties.put("quarkus.s3.\"archive\".cross-region-access-enabled", "false");
        S3Recorder recorder = recorder(properties);
        for (Object builder : new Object[] { recorder.getSyncBuilder("archive").getValue(),
                recorder.getAsyncBuilder("archive").getValue() }) {
            SdkClientConfiguration sdk = sdkConfiguration(builder);
            S3Configuration service = (S3Configuration) sdk.option(SdkClientOption.SERVICE_CONFIGURATION);
            assertFalse(service.expectContinueEnabled());
            assertEquals(2097152L, service.expectContinueThresholdInBytes());
            assertFalse(service.useArnRegionEnabled());
            assertEquals(RequestChecksumCalculation.WHEN_REQUIRED, sdk.option(SdkClientOption.REQUEST_CHECKSUM_CALCULATION));
            assertEquals(ResponseChecksumValidation.WHEN_REQUIRED, sdk.option(SdkClientOption.RESPONSE_CHECKSUM_VALIDATION));
            assertEquals(Set.of("us-*", "eu-west-1"), sdk.option(AwsClientOption.AWS_SIGV4A_SIGNING_REGION_SET));
            AttributeMap context = context(builder);
            assertEquals(true, context.get(S3ClientContextParams.DISABLE_MULTI_REGION_ACCESS_POINTS));
            assertEquals(false, context.get(S3ClientContextParams.DISABLE_S3_EXPRESS_SESSION_AUTH));
            assertEquals(false, context.get(S3ClientContextParams.CROSS_REGION_ACCESS_ENABLED));
        }
        assertTrue(((S3Configuration) sdkConfiguration(recorder.getSyncClientBuilder())
                .option(SdkClientOption.SERVICE_CONFIGURATION)).expectContinueEnabled());
        try (S3Client built = ((S3ClientBuilder) recorder.getSyncBuilder("archive").getValue())
                .region(Region.US_EAST_1).credentialsProvider(AnonymousCredentialsProvider.create())
                .httpClientBuilder(UrlConnectionHttpClient.builder()).build()) {
            assertEquals(RequestChecksumCalculation.WHEN_REQUIRED,
                    built.serviceClientConfiguration().requestChecksumCalculation());
            assertEquals(ResponseChecksumValidation.WHEN_REQUIRED,
                    built.serviceClientConfiguration().responseChecksumValidation());
        }
    }

    @Test
    void standardMultiRegionAlternativesAreSupportedButCannotBeMixed() throws Exception {
        S3Recorder recorder = recorder(Map.of("quarkus.s3.multi-region-enabled", "false"));
        S3Configuration service = (S3Configuration) sdkConfiguration(recorder.getSyncClientBuilder())
                .option(SdkClientOption.SERVICE_CONFIGURATION);
        assertFalse(service.multiRegionEnabled());
        assertThrows(IllegalArgumentException.class, () -> recorder(Map.of(
                "quarkus.s3.multi-region-enabled", "false",
                "quarkus.s3.disable-multi-region-access-points", "true")).getSyncClientBuilder());
    }

    @Test
    void expectContinueThresholdAcceptsZero() throws Exception {
        S3Recorder recorder = recorder(Map.of("quarkus.s3.expect-continue-threshold-in-bytes", "0"));
        for (Object builder : new Object[] { recorder.getSyncClientBuilder(), recorder.getAsyncClientBuilder() }) {
            S3Configuration service = (S3Configuration) sdkConfiguration(builder)
                    .option(SdkClientOption.SERVICE_CONFIGURATION);
            assertEquals(0L, service.expectContinueThresholdInBytes());
        }
        assertThrows(IllegalArgumentException.class,
                () -> recorder(Map.of("quarkus.s3.expect-continue-threshold-in-bytes", "-1")).getSyncClientBuilder());
    }

    @Test
    void presignerReceivesServiceConfigurationAndExpressAuthFlag() throws Exception {
        Object builder = recorder(Map.of(
                "quarkus.s3.multi-region-enabled", "false",
                "quarkus.s3.expect-continue-enabled", "false",
                "quarkus.s3.disable-s3-express-session-auth", "true",
                "quarkus.s3.\"archive\".disable-s3-express-session-auth", "false"))
                .createPresignerBuilder("archive").getValue();
        assertEquals(false, field(builder, "disableS3ExpressSessionAuth"));
        S3Configuration service = (S3Configuration) field(builder, "serviceConfiguration");
        assertFalse(service.multiRegionEnabled());
        assertFalse(service.expectContinueEnabled());
    }

    @Test
    void absentLegacyDualstackDoesNotOverrideCommonConfiguration() throws Exception {
        S3Recorder recorder = recorder(Map.of());
        assertNull(sdkConfiguration(recorder.getSyncClientBuilder()).option(AwsClientOption.DUALSTACK_ENDPOINT_ENABLED));
        assertNull(sdkConfiguration(recorder.getAsyncClientBuilder()).option(AwsClientOption.DUALSTACK_ENDPOINT_ENABLED));
        assertNull(field(recorder.createPresignerBuilder().getValue(), "dualstackEnabled"));
        assertEquals(false, sdkConfiguration(recorder(Map.of("quarkus.s3.dualstack", "false"))
                .getSyncClientBuilder()).option(AwsClientOption.DUALSTACK_ENDPOINT_ENABLED));
    }

    @Test
    void multipartBufferAndParallelismInheritAndCanBeOverridden() throws Exception {
        S3Recorder recorder = recorder(Map.of(
                "quarkus.s3.multipart.enabled", "true",
                "quarkus.s3.multipart.api-call-buffer-size-in-bytes", "32M",
                "quarkus.s3.multipart.parallel-configuration.max-in-flight-parts", "7",
                "quarkus.s3.\"archive\".multipart.parallel-configuration.max-in-flight-parts", "3"));
        MultipartConfiguration multipart = context(recorder.getAsyncBuilder("archive").getValue())
                .get(S3AsyncClientDecorator.MULTIPART_CONFIGURATION_KEY);
        assertEquals(33554432L, multipart.apiCallBufferSizeInBytes());
        assertEquals(3, multipart.parallelConfiguration().maxInFlightParts());
        MultipartConfiguration inherited = context(recorder.getAsyncBuilder("inherited").getValue())
                .get(S3AsyncClientDecorator.MULTIPART_CONFIGURATION_KEY);
        assertEquals(7, inherited.parallelConfiguration().maxInFlightParts());
    }

    @Test
    void dedicatedCrtBuilderAppliesItsOwnHttpRetryAndAdvancedSettings() throws Exception {
        Map<String, String> properties = new HashMap<>();
        properties.put("quarkus.s3.disable-s3-express-session-auth", "true");
        properties.put("quarkus.s3.request-checksum-calculation", "when-required");
        properties.put("quarkus.s3.response-checksum-validation", "when-required");
        properties.put("quarkus.s3.crt-client.threshold-in-bytes", "16M");
        properties.put("quarkus.s3.crt-client.retry-configuration.num-retries", "2");
        properties.put("quarkus.s3.crt-client.advanced.crt-memory-buffer-disabled", "true");
        String http = "quarkus.s3.crt-client.http-configuration.";
        properties.put(http + "connection-timeout", "3s");
        properties.put(http + "trust-all-certificates-enabled", "true");
        properties.put(http + "proxy.host", "proxy.example.test");
        properties.put(http + "proxy.port", "8443");
        properties.put(http + "proxy.scheme", "https");
        properties.put(http + "proxy.username", "test-user");
        properties.put(http + "proxy.password", "test-password");
        properties.put(http + "proxy.use-system-property-values", "false");
        properties.put(http + "proxy.use-environment-variable-values", "false");
        properties.put(http + "connection-health.minimum-throughput-in-bps", "1024");
        properties.put(http + "connection-health.minimum-throughput-timeout", "5s");
        properties.put("quarkus.s3.\"archive\".crt-client.http-configuration.trust-all-certificates-enabled", "false");
        properties.put("quarkus.s3.\"archive\".crt-client.retry-configuration.num-retries", "0");
        Object builder = crtBuilder(properties, "archive");
        assertEquals(16777216L, field(builder, "thresholdInBytes"));
        assertEquals(true, field(builder, "disableS3ExpressSessionAuth"));
        assertEquals(RequestChecksumCalculation.WHEN_REQUIRED, field(builder, "requestChecksumCalculation"));
        assertEquals(ResponseChecksumValidation.WHEN_REQUIRED, field(builder, "responseChecksumValidation"));
        assertNull(field(builder, "checksumValidationEnabled"));
        assertEquals(0, ((S3CrtRetryConfiguration) field(builder, "retryConfiguration")).numRetries());
        assertEquals(true, ((AttributeMap.Builder) field(builder, "advancedOptions")).build()
                .get(SdkAdvancedAsyncClientOption.CRT_MEMORY_BUFFER_DISABLED));
        S3CrtHttpConfiguration configured = (S3CrtHttpConfiguration) field(builder, "httpConfiguration");
        assertEquals(Duration.ofSeconds(3), configured.connectionTimeout());
        assertEquals(false, configured.trustAllCertificatesEnabled());
        var proxy = configured.proxyConfiguration();
        assertEquals("proxy.example.test", proxy.host());
        assertEquals(8443, proxy.port());
        assertEquals("https", proxy.scheme());
        assertEquals("test-user", proxy.username());
        assertEquals("test-password", proxy.password());
        assertEquals(false, field(proxy, "useSystemPropertyValues"));
        assertFalse(proxy.isUseEnvironmentVariableValues());
        assertEquals(1024L, configured.healthConfiguration().minimumThroughputInBps());
        assertEquals(Duration.ofSeconds(5), configured.healthConfiguration().minimumThroughputTimeout());
    }

    @Test
    void crtNonProxyHostsInheritOrReplaceTheDefaultList() throws Exception {
        Map<String, String> properties = Map.of(
                "quarkus.s3.crt-client.http-configuration.proxy.non-proxy-hosts", "localhost,*.internal",
                "quarkus.s3.\"inherited\".crt-client.http-configuration.connection-timeout", "2s",
                "quarkus.s3.\"archive\".crt-client.http-configuration.proxy.non-proxy-hosts", "archive.internal");
        S3CrtHttpConfiguration inherited = (S3CrtHttpConfiguration) field(crtBuilder(properties, "inherited"),
                "httpConfiguration");
        assertEquals(Set.of("localhost", "*.internal"), inherited.proxyConfiguration().nonProxyHosts());
        S3CrtHttpConfiguration archive = (S3CrtHttpConfiguration) field(crtBuilder(properties, "archive"),
                "httpConfiguration");
        assertEquals(Set.of("archive.internal"), archive.proxyConfiguration().nonProxyHosts());
    }

    @Test
    void crtHealthAcceptsZeroThroughputAndTwoSecondsOnTheNativeClient() throws Exception {
        String prefix = "quarkus.s3.crt-client.http-configuration.connection-health.";
        S3CrtAsyncClientBuilder builder = (S3CrtAsyncClientBuilder) crtBuilder(Map.of(
                prefix + "minimum-throughput-in-bps", "0",
                prefix + "minimum-throughput-timeout", "2s"), ClientUtil.DEFAULT_CLIENT_NAME);
        S3CrtHttpConfiguration http = (S3CrtHttpConfiguration) field(builder, "httpConfiguration");
        assertEquals(0L, http.healthConfiguration().minimumThroughputInBps());
        assertEquals(Duration.ofSeconds(2), http.healthConfiguration().minimumThroughputTimeout());
        try (S3AsyncClient client = builder.region(Region.US_EAST_1)
                .credentialsProvider(AnonymousCredentialsProvider.create()).maxConcurrency(1).build()) {
            assertEquals("s3", client.serviceName());
        }
    }

    @Test
    void crtCrossRegionSettingWinsOverLegacyArnFallback() throws Exception {
        assertEquals(true, field(crtBuilder(Map.of("quarkus.s3.use-arn-region-enabled", "true"), "archive"),
                "crossRegionAccessEnabled"));
        assertEquals(false, field(crtBuilder(Map.of(
                "quarkus.s3.use-arn-region-enabled", "true",
                "quarkus.s3.cross-region-access-enabled", "false"), "archive"), "crossRegionAccessEnabled"));
        assertEquals(false, field(crtBuilder(Map.of(
                "quarkus.s3.cross-region-access-enabled", "true",
                "quarkus.s3.\"archive\".cross-region-access-enabled", "false"), "archive"), "crossRegionAccessEnabled"));
        assertNull(field(crtBuilder(Map.of(), ClientUtil.DEFAULT_CLIENT_NAME), "httpConfiguration"));
        var http = (S3CrtHttpConfiguration) field(crtBuilder(Map.of(
                "quarkus.s3.crt-client.http-configuration.connection-timeout", "3s"), ClientUtil.DEFAULT_CLIENT_NAME),
                "httpConfiguration");
        assertFalse(Boolean.TRUE.equals(http.trustAllCertificatesEnabled()));
        assertNull(http.proxyConfiguration());
        assertNull(http.healthConfiguration());
    }

    @Test
    void crtNewChecksumPolicyDoesNotMixWithTheLegacyBoolean() throws Exception {
        Object legacy = crtBuilder(Map.of("quarkus.s3.checksum-validation", "false"), ClientUtil.DEFAULT_CLIENT_NAME);
        assertEquals(false, field(legacy, "checksumValidationEnabled"));
        Object policy = crtBuilder(Map.of("quarkus.s3.checksum-validation", "false",
                "quarkus.s3.request-checksum-calculation", "when-required"), ClientUtil.DEFAULT_CLIENT_NAME);
        assertNull(field(policy, "checksumValidationEnabled"));
        assertEquals(RequestChecksumCalculation.WHEN_REQUIRED, field(policy, "requestChecksumCalculation"));
        assertNull(field(policy, "responseChecksumValidation"));
    }

    @Test
    void rejectsNonPositiveSizesCountsAndDurations() {
        for (String property : new String[] { "multipart.api-call-buffer-size-in-bytes",
                "multipart.parallel-configuration.max-in-flight-parts", "crt-client.threshold-in-bytes",
                "crt-client.max-concurrency", "crt-client.http-configuration.connection-timeout" }) {
            String key = "quarkus.s3." + property;
            for (String value : new String[] { "0", "-1" }) {
                Map<String, String> properties = Map.of(key, value, "quarkus.s3.multipart.enabled", "true");
                IllegalArgumentException failure = assertThrows(IllegalArgumentException.class, () -> {
                    if (property.startsWith("crt-client.")) {
                        crtBuilder(properties, ClientUtil.DEFAULT_CLIENT_NAME);
                    } else {
                        recorder(properties).getAsyncClientBuilder();
                    }
                });
                assertTrue(failure.getMessage().contains(key), failure::getMessage);
            }
        }
        for (String property : new String[] { "crt-client.retry-configuration.num-retries",
                "crt-client.http-configuration.proxy.port" }) {
            String key = "quarkus.s3." + property;
            assertThrows(IllegalArgumentException.class,
                    () -> crtBuilder(Map.of(key, "-1"), ClientUtil.DEFAULT_CLIENT_NAME));
        }
    }

    @Test
    void crtProxyAndConnectionHealthRejectInvalidConfiguration() {
        String prefix = "quarkus.s3.crt-client.http-configuration.";
        for (String port : new String[] { "0", "65536" }) {
            assertThrows(IllegalArgumentException.class,
                    () -> crtBuilder(Map.of(prefix + "proxy.port", port), ClientUtil.DEFAULT_CLIENT_NAME));
        }
        assertThrows(IllegalArgumentException.class,
                () -> crtBuilder(Map.of(prefix + "proxy.scheme", "socks5"), ClientUtil.DEFAULT_CLIENT_NAME));
        for (Map<String, String> properties : List.of(
                Map.of(prefix + "connection-health.minimum-throughput-in-bps", "1024"),
                Map.of(prefix + "connection-health.minimum-throughput-timeout", "5s"),
                Map.of(prefix + "connection-health.minimum-throughput-in-bps", "-1",
                        prefix + "connection-health.minimum-throughput-timeout", "5s"),
                Map.of(prefix + "connection-health.minimum-throughput-in-bps", "1024",
                        prefix + "connection-health.minimum-throughput-timeout", "0s"),
                Map.of(prefix + "connection-health.minimum-throughput-in-bps", "0",
                        prefix + "connection-health.minimum-throughput-timeout", "-1s"),
                Map.of(prefix + "connection-health.minimum-throughput-in-bps", "0",
                        prefix + "connection-health.minimum-throughput-timeout", "1s"),
                Map.of(prefix + "connection-health.minimum-throughput-in-bps", "0",
                        prefix + "connection-health.minimum-throughput-timeout", "1999ms"))) {
            assertThrows(IllegalArgumentException.class,
                    () -> crtBuilder(properties, ClientUtil.DEFAULT_CLIENT_NAME));
        }
    }

    private S3Recorder recorder(Map<String, String> properties) {
        SmallRyeConfig config = config(properties);
        return new S3Recorder(new RuntimeValue<>(config.getConfigMapping(S3Config.class)),
                new RuntimeValue<>(config.getConfigMapping(AmazonSdkConfig.class)));
    }

    private Object crtBuilder(Map<String, String> properties, String name) {
        SmallRyeConfig config = config(properties);
        return new S3CrtRecorder(new RuntimeValue<>(config.getConfigMapping(S3Config.class)),
                new RuntimeValue<>(config.getConfigMapping(AmazonSdkConfig.class))).getCrtAsyncClientBuilder("s3", name)
                .getValue();
    }

    private SmallRyeConfig config(Map<String, String> properties) {
        return new SmallRyeConfigBuilder().addDefaultInterceptors().withMapping(S3Config.class)
                .withMapping(AmazonSdkConfig.class).withSources(new MapBackedConfigSource("test", properties) {
                }).build();
    }

    private SdkClientConfiguration sdkConfiguration(Object builder) throws Exception {
        return ((SdkClientConfiguration.Builder) field(builder, "clientConfiguration")).build();
    }

    private AttributeMap context(Object builder) throws Exception {
        return ((AttributeMap.Builder) field(builder, "clientContextParams")).build();
    }

    private Object field(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException ignored) {
            }
        }
        throw new NoSuchFieldException(name);
    }
}
