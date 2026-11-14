package io.quarkiverse.amazon.s3.runtime;

import java.lang.annotation.Annotation;
import java.util.concurrent.Executor;
import java.util.function.Function;
import java.util.stream.Stream;

import org.jboss.logging.Logger;

import io.quarkiverse.amazon.common.AmazonClientBuilder;
import io.quarkiverse.amazon.common.runtime.AmazonClientCommonRecorder;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.AsyncClientCompletion;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.ResolvedClientConfig;
import io.quarkiverse.amazon.common.runtime.ResolvedHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.VertxContextCapturingInterceptor;
import io.quarkus.arc.SyntheticCreationalContext;
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.runtime.annotations.Recorder;
import software.amazon.awssdk.core.client.config.SdkAdvancedAsyncClientOption;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3CrtAsyncClientBuilder;
import software.amazon.awssdk.services.s3.crt.S3CrtConnectionHealthConfiguration;
import software.amazon.awssdk.services.s3.crt.S3CrtHttpConfiguration;
import software.amazon.awssdk.services.s3.crt.S3CrtProxyConfiguration;
import software.amazon.awssdk.utils.Validate;

@Recorder
public class S3CrtRecorder {
    private static final Logger LOG = Logger.getLogger(S3CrtRecorder.class);

    final RuntimeValue<S3Config> config;
    final RuntimeValue<AmazonSdkConfig> globalConfig;

    public S3CrtRecorder(RuntimeValue<S3Config> config, RuntimeValue<AmazonSdkConfig> globalConfig) {
        this.config = config;
        this.globalConfig = globalConfig;
    }

    public RuntimeValue<S3CrtAsyncClientBuilder> getCrtAsyncClientBuilder(String awsServiceName, String clientName) {
        S3CrtAsyncClientBuilder builder = S3AsyncClient.crtBuilder();
        configureS3Client(builder, awsServiceName, clientName);

        return new RuntimeValue<>(builder);
    }

    private void configureS3Client(S3CrtAsyncClientBuilder builder, String awsServiceName, String clientName) {
        S3Config.S3ClientConfig defaults = config.getValue().s3ConfigFor(ClientUtil.DEFAULT_CLIENT_NAME);
        S3Config.S3ClientConfig client = config.getValue().s3ConfigFor(clientName);
        builder
                .accelerate(client.accelerateMode().or(defaults::accelerateMode).orElse(false))
                // Retain the legacy use-arn-region-enabled fallback only when cross-region access is unset.
                .crossRegionAccessEnabled(client.crossRegionAccessEnabled().or(defaults::crossRegionAccessEnabled)
                        .or(client::useArnRegionEnabled).or(defaults::useArnRegionEnabled).orElse(false))
                .forcePathStyle(client.pathStyleAccess().or(defaults::pathStyleAccess).orElse(false));
        client.disableS3ExpressSessionAuth().or(defaults::disableS3ExpressSessionAuth)
                .ifPresent(builder::disableS3ExpressSessionAuth);
        var requestChecksum = client.requestChecksumCalculation().or(defaults::requestChecksumCalculation);
        var responseChecksum = client.responseChecksumValidation().or(defaults::responseChecksumValidation);
        if (requestChecksum.isPresent() || responseChecksum.isPresent()) {
            // The SDK rejects the legacy checksum boolean together with either checksum policy.
            requestChecksum.ifPresent(builder::requestChecksumCalculation);
            responseChecksum.ifPresent(builder::responseChecksumValidation);
        } else {
            builder.checksumValidationEnabled(client.checksumValidation().or(defaults::checksumValidation).orElse(true));
        }

        S3CrtConfig crt = client.crtClient();
        S3CrtConfig crtDefaults = defaults.crtClient();
        String crtPrefix = config.getValue().configPrefix("quarkus.s3", clientName) + ".crt-client.";
        crt.initialReadBufferSizeInBytes().or(crtDefaults::initialReadBufferSizeInBytes)
                .ifPresent(value -> builder.initialReadBufferSizeInBytes(
                        Validate.isPositive(value, crtPrefix + "initial-read-buffer-size-in-bytes")));
        crt.maxConcurrency().or(crtDefaults::maxConcurrency)
                .ifPresent(value -> builder.maxConcurrency(Validate.isPositive(value, crtPrefix + "max-concurrency")));
        crt.minimumPartSizeInBytes().or(crtDefaults::minimumPartSizeInBytes).ifPresent(value -> builder
                .minimumPartSizeInBytes(Validate.isPositive(value, crtPrefix + "minimum-part-size-in-bytes")));
        crt.targetThroughputInGbps().or(crtDefaults::targetThroughputInGbps).ifPresent(value -> builder
                .targetThroughputInGbps(Validate.isPositive(value, crtPrefix + "target-throughput-in-gbps")));
        crt.maxNativeMemoryLimitInBytes().or(crtDefaults::maxNativeMemoryLimitInBytes)
                .ifPresent(value -> builder.maxNativeMemoryLimitInBytes(
                        Validate.isPositive(value, crtPrefix + "max-native-memory-limit-in-bytes")));
        crt.thresholdInBytes().or(crtDefaults::thresholdInBytes).ifPresent(value -> builder
                .thresholdInBytes(Validate.isPositive(value.asLongValue(), crtPrefix + "threshold-in-bytes")));
        crt.retryConfiguration().numRetries().or(crtDefaults.retryConfiguration()::numRetries).ifPresent(value -> builder
                .retryConfiguration(retry -> retry.numRetries(
                        Validate.isNotNegative(value, crtPrefix + "retry-configuration.num-retries"))));
        crt.advanced().crtMemoryBufferDisabled().or(crtDefaults.advanced()::crtMemoryBufferDisabled)
                .ifPresent(value -> builder.advancedOption(SdkAdvancedAsyncClientOption.CRT_MEMORY_BUFFER_DISABLED, value));
        configureHttp(builder, crt.httpConfiguration(), crtDefaults.httpConfiguration(), crtPrefix + "http-configuration.");

        var resolved = ResolvedClientConfig.dedicated(config.getValue(), globalConfig.getValue(), awsServiceName, clientName);
        String prefix = config.getValue().configPrefix("s3", clientName);
        resolved.aws().region().ifPresent(builder::region);
        builder.credentialsProvider(AmazonClientCommonRecorder.resolveCredentialsProvider(prefix, resolved.aws()));
        AmazonClientCommonRecorder.resolveEndpointOverride(prefix, resolved.sdk()).ifPresent(builder::endpointOverride);
    }

    private void configureHttp(S3CrtAsyncClientBuilder builder, S3CrtConfig.HttpConfig client,
            S3CrtConfig.HttpConfig defaults, String prefix) {
        S3CrtHttpConfiguration.Builder http = S3CrtHttpConfiguration.builder();
        client.connectionTimeout().or(defaults::connectionTimeout).ifPresent(value -> http
                .connectionTimeout(Validate.isPositive(value, prefix + "connection-timeout")));
        client.trustAllCertificatesEnabled().or(defaults::trustAllCertificatesEnabled)
                .ifPresent(http::trustAllCertificatesEnabled);

        S3CrtConfig.ProxyConfig proxy = client.proxy();
        S3CrtConfig.ProxyConfig proxyDefaults = defaults.proxy();
        if (Stream.of(proxy, proxyDefaults).anyMatch(value -> value.host().isPresent() || value.port().isPresent()
                || value.scheme().isPresent() || value.username().isPresent() || value.password().isPresent()
                || value.nonProxyHosts().isPresent()
                || value.useSystemPropertyValues().isPresent() || value.useEnvironmentVariableValues().isPresent())) {
            S3CrtProxyConfiguration.Builder proxyBuilder = S3CrtProxyConfiguration.builder();
            proxy.host().or(proxyDefaults::host).ifPresent(proxyBuilder::host);
            proxy.port().or(proxyDefaults::port).ifPresent(value -> {
                Validate.isTrue(value > 0 && value <= 65535, prefix + "proxy.port must be between 1 and 65535");
                proxyBuilder.port(value);
            });
            proxy.scheme().or(proxyDefaults::scheme).ifPresent(value -> {
                Validate.isTrue("http".equals(value) || "https".equals(value), prefix + "proxy.scheme must be http or https");
                proxyBuilder.scheme(value);
            });
            proxy.username().or(proxyDefaults::username).ifPresent(proxyBuilder::username);
            proxy.password().or(proxyDefaults::password).ifPresent(proxyBuilder::password);
            proxy.nonProxyHosts().or(proxyDefaults::nonProxyHosts)
                    .ifPresent(hosts -> hosts.forEach(proxyBuilder::addNonProxyHost));
            proxy.useSystemPropertyValues().or(proxyDefaults::useSystemPropertyValues)
                    .ifPresent(proxyBuilder::useSystemPropertyValues);
            proxy.useEnvironmentVariableValues().or(proxyDefaults::useEnvironmentVariableValues)
                    .ifPresent(proxyBuilder::useEnvironmentVariableValues);
            http.proxyConfiguration(proxyBuilder.build());
        }

        S3CrtConfig.ConnectionHealthConfig health = client.connectionHealth();
        S3CrtConfig.ConnectionHealthConfig healthDefaults = defaults.connectionHealth();
        var throughput = health.minimumThroughputInBps().or(healthDefaults::minimumThroughputInBps);
        var timeout = health.minimumThroughputTimeout().or(healthDefaults::minimumThroughputTimeout);
        if (throughput.isPresent() || timeout.isPresent()) {
            Validate.isTrue(throughput.isPresent() && timeout.isPresent(), prefix
                    + "connection-health.minimum-throughput-in-bps and " + prefix
                    + "connection-health.minimum-throughput-timeout must both be configured");
            Validate.isTrue(timeout.get().getSeconds() >= 2,
                    prefix + "connection-health.minimum-throughput-timeout must be at least two seconds");
            http.connectionHealthConfiguration(S3CrtConnectionHealthConfiguration.builder()
                    .minimumThroughputInBps(Validate.isNotNegative(throughput.get(), prefix
                            + "connection-health.minimum-throughput-in-bps"))
                    .minimumThroughputTimeout(timeout.get())
                    .build());
        }
        S3CrtHttpConfiguration configured = http.build();
        if (configured.connectionTimeout() != null || configured.trustAllCertificatesEnabled() != null
                || configured.proxyConfiguration() != null || configured.healthConfiguration() != null) {
            builder.httpConfiguration(configured);
        }
    }

    private AsyncHttpClientConfig asyncClient() {
        return ResolvedHttpClientConfig.async(config.getValue().asyncClient(), globalConfig.getValue().asyncClient());
    }

    public RuntimeValue<S3CrtAsyncClientBuilder> setExecutor(RuntimeValue<S3CrtAsyncClientBuilder> builder,
            Executor executor) {
        S3CrtAsyncClientBuilder sdkBuilder = builder.getValue();
        sdkBuilder.futureCompletionExecutor(
                AsyncClientCompletion.futureCompletionExecutor(asyncClient(), executor));
        return new RuntimeValue<>(sdkBuilder);
    }

    /**
     * Only recorded when the Vert.x extension is present, so that native applications without it do not reference its
     * classes.
     */
    public void propagateVertxContext(RuntimeValue<S3CrtAsyncClientBuilder> builder) {
        if (!asyncClient().advanced().vertxContextPropagation()) {
            return;
        }
        if (builder.getValue() instanceof S3CrtContextAwareBuilder contextAwareBuilder) {
            contextAwareBuilder.addContextInterceptor(new VertxContextCapturingInterceptor(true));
        } else {
            // The build-time transformation was skipped, see S3CrtContextPropagationProcessor
            LOG.warn("Vert.x context propagation is not supported by the S3 CRT client of this AWS SDK version");
        }
    }

    public Function<SyntheticCreationalContext<S3AsyncClient>, S3AsyncClient> getS3CrtAsyncClient(String clientName) {
        return new Function<SyntheticCreationalContext<S3AsyncClient>, S3AsyncClient>() {
            @Override
            public S3AsyncClient apply(SyntheticCreationalContext<S3AsyncClient> context) {
                return context.getInjectedReference(S3CrtAsyncClientBuilder.class,
                        ClientUtil.isDefaultClient(clientName) ? new Annotation[0]
                                : new Annotation[] { new AmazonClientBuilder.AmazonClientBuilderLiteral(clientName) })
                        .build();
            }
        };
    }
}
