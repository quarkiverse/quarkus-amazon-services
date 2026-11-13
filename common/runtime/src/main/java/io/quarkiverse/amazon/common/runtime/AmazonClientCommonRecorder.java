package io.quarkiverse.amazon.common.runtime;

import java.lang.reflect.InvocationTargetException;
import java.net.URI;
import java.time.Duration;
import java.util.Collections;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Function;

import jakarta.enterprise.inject.UnsatisfiedResolutionException;
import jakarta.enterprise.inject.spi.CDI;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import io.quarkus.arc.SyntheticCreationalContext;
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.runtime.annotations.Recorder;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.awscore.AwsClient;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.awscore.presigner.SdkPresigner;
import software.amazon.awssdk.awscore.retry.AwsRetryStrategy;
import software.amazon.awssdk.core.CompressionConfiguration;
import software.amazon.awssdk.core.client.builder.SdkClientBuilder;
import software.amazon.awssdk.core.client.config.ClientOverrideConfiguration;
import software.amazon.awssdk.core.client.config.SdkAdvancedClientOption;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;
import software.amazon.awssdk.retries.AdaptiveRetryStrategy;
import software.amazon.awssdk.retries.LegacyRetryStrategy;
import software.amazon.awssdk.retries.StandardRetryStrategy;
import software.amazon.awssdk.retries.api.BackoffStrategy;
import software.amazon.awssdk.retries.api.RetryStrategy;
import software.amazon.awssdk.utils.StringUtils;
import software.amazon.awssdk.utils.builder.SdkBuilder;

@Recorder
public class AmazonClientCommonRecorder {
    private static final Log LOG = LogFactory.getLog(AmazonClientCommonRecorder.class);
    private final RuntimeValue<AmazonSdkConfig> globalConfig;

    public AmazonClientCommonRecorder(RuntimeValue<AmazonSdkConfig> globalConfig) {
        this.globalConfig = globalConfig;
    }

    public RuntimeValue<AwsClientBuilder> configure(RuntimeValue<? extends AwsClientBuilder> clientBuilder,
            RuntimeValue<? extends HasAmazonClientRuntimeConfig> amazonClientConfigRuntime,
            HasSdkBuildTimeConfig sdkBuildTimeConfig,
            ScheduledExecutorService scheduledExecutorService, String awsServiceName, String clientName) {
        AwsClientBuilder builder = clientBuilder.getValue();

        AmazonClientConfig priorityResolvedConfig = ResolvedClientConfig.dedicated(amazonClientConfigRuntime.getValue(),
                globalConfig.getValue(), awsServiceName, clientName);
        String clientPrefix = amazonClientConfigRuntime.getValue().configPrefix(awsServiceName, clientName);
        initAwsClient(builder, clientPrefix, priorityResolvedConfig.aws());
        resolveEndpointOverride(clientPrefix, priorityResolvedConfig.sdk()).ifPresent(builder::endpointOverride);
        initSdkClient(builder, priorityResolvedConfig.sdk(), sdkBuildTimeConfig.sdk(), scheduledExecutorService);

        return new RuntimeValue<>(builder);
    }

    /** Applies AWS settings already resolved in priority order, see {@link ResolvedClientConfig}. */
    public static void initAwsClient(AwsClientBuilder builder, String clientPrefix, AwsConfig config) {
        config.region().ifPresent(builder::region);
        config.defaultsMode().ifPresent(builder::defaultsMode);
        config.dualstackEnabled().ifPresent(builder::dualstackEnabled);
        config.fipsEnabled().ifPresent(builder::fipsEnabled);
        builder.credentialsProvider(resolveCredentialsProvider(clientPrefix, config));
    }

    public static AwsCredentialsProvider resolveCredentialsProvider(String clientPrefix, AwsConfig config) {
        return config.credentials().map(c -> c.type().create(c, config.configPrefix("quarkus." + clientPrefix)))
                // Same defaults as an explicit DEFAULT provider (AwsCredentialsProviderType).
                .orElseGet(() -> DefaultCredentialsProvider.builder().asyncCredentialUpdateEnabled(false)
                        .reuseLastProviderEnabled(true).build());
    }

    public static Optional<URI> resolveEndpointOverride(String clientPrefix, SdkConfig config) {
        config.endpointOverride().ifPresent(
                endpoint -> validEndpointOverride(config.endpointOverrideConfigPrefix("quarkus." + clientPrefix), endpoint));
        return config.endpointOverride();
    }

    public static void initSdkClient(SdkClientBuilder builder, SdkConfig config, SdkBuildTimeConfig buildConfig,
            ScheduledExecutorService scheduledExecutorService) {

        final ClientOverrideConfiguration.Builder overrides = ClientOverrideConfiguration.builder();

        if (config.advanced().useQuarkusScheduledExecutorService().orElse(true)) {
            // use quarkus executor service
            overrides.scheduledExecutorService(scheduledExecutorService);
        }

        initSdkOverrides(overrides, config);

        buildConfig.interceptors().orElse(Collections.emptyList()).stream()
                .map(String::trim)
                .map(AmazonClientCommonRecorder::createInterceptor)
                .filter(Objects::nonNull)
                .forEach(overrides::addExecutionInterceptor);
        builder.overrideConfiguration(overrides.build());
    }

    static void initSdkOverrides(ClientOverrideConfiguration.Builder overrides, SdkConfig config) {
        config.apiCallTimeout().ifPresent(overrides::apiCallTimeout);
        config.apiCallAttemptTimeout().ifPresent(overrides::apiCallAttemptTimeout);
        overrides.headers(config.headers());
        config.appId().ifPresent(overrides::appId);
        config.defaultProfileName().ifPresent(overrides::defaultProfileName);
        config.advanced().userAgentPrefix()
                .ifPresent(value -> overrides.putAdvancedOption(SdkAdvancedClientOption.USER_AGENT_PREFIX, value));
        config.advanced().userAgentSuffix()
                .ifPresent(value -> overrides.putAdvancedOption(SdkAdvancedClientOption.USER_AGENT_SUFFIX, value));
        config.advanced().disableHostPrefixInjection()
                .ifPresent(value -> overrides.putAdvancedOption(SdkAdvancedClientOption.DISABLE_HOST_PREFIX_INJECTION, value));
        if (config.compression().enabled().isPresent() || config.compression().minimumThresholdInBytes().isPresent()) {
            config.compression().minimumThresholdInBytes().ifPresent(threshold -> {
                if (threshold < 0 || threshold > 10485760) {
                    throw new RuntimeConfigurationError(
                            "compression.minimum-threshold-in-bytes must be between 0 and 10485760");
                }
            });
            var compression = CompressionConfiguration.builder();
            config.compression().enabled().ifPresent(compression::requestCompressionEnabled);
            config.compression().minimumThresholdInBytes().ifPresent(compression::minimumCompressionThresholdInBytes);
            overrides.compressionConfiguration(compression.build());
        }
        configureRetry(overrides, config.retry());
    }

    private static void configureRetry(ClientOverrideConfiguration.Builder overrides, RetryConfig config) {
        config.maxAttempts().ifPresent(attempts -> {
            if (attempts < 1) {
                throw new RuntimeConfigurationError("retry.max-attempts must be at least 1");
            }
        });
        var backoff = backoff(config.backoff(), Duration.ofMillis(100));
        var throttlingBackoff = backoff(config.throttlingBackoff(), Duration.ofSeconds(1));
        if (config.maxAttempts().isEmpty() && config.circuitBreakerEnabled().isEmpty()
                && backoff.isEmpty() && throttlingBackoff.isEmpty()) {
            config.mode().ifPresent(overrides::retryStrategy);
            return;
        }
        java.util.function.Consumer<RetryStrategy.Builder<?, ?>> configure = strategy -> {
            if (!(strategy instanceof StandardRetryStrategy.Builder || strategy instanceof LegacyRetryStrategy.Builder
                    || strategy instanceof AdaptiveRetryStrategy.Builder)) {
                throw new RuntimeConfigurationError(
                        "retry tuning is not supported by legacy adaptive mode; use retry.mode=adaptive-v2 instead");
            }
            config.maxAttempts().ifPresent(strategy::maxAttempts);
            backoff.ifPresent(strategy::backoffStrategy);
            throttlingBackoff.ifPresent(strategy::throttlingBackoffStrategy);
            config.circuitBreakerEnabled().ifPresent(enabled -> {
                if (strategy instanceof StandardRetryStrategy.Builder standard) {
                    standard.circuitBreakerEnabled(enabled);
                } else if (strategy instanceof LegacyRetryStrategy.Builder legacy) {
                    legacy.circuitBreakerEnabled(enabled);
                } else {
                    throw new RuntimeConfigurationError(
                            "retry.circuit-breaker-enabled is only supported by standard and legacy retry modes");
                }
            });
        };
        if (config.mode().isPresent()) {
            // The SDK's mode and configurator setters replace each other; combine explicit mode and tuning once.
            var strategy = AwsRetryStrategy.forRetryMode(config.mode().get()).toBuilder();
            configure.accept(strategy);
            overrides.retryStrategy(strategy.build());
        } else {
            overrides.retryStrategy(configure);
        }
    }

    private static Optional<BackoffStrategy> backoff(RetryConfig.Backoff config, Duration defaultBase) {
        if (config.type().isEmpty() && config.baseDelay().isEmpty() && config.maxDelay().isEmpty()) {
            return Optional.empty();
        }
        Duration base = config.baseDelay().orElse(defaultBase);
        Duration max = config.maxDelay().orElse(Duration.ofSeconds(20));
        RetryConfig.Type type = config.type().orElse(RetryConfig.Type.EXPONENTIAL);
        boolean exponential = switch (type) {
            case EXPONENTIAL, EXPONENTIAL_HALF_JITTER, EXPONENTIAL_WITHOUT_JITTER -> true;
            default -> false;
        };
        if (type == RetryConfig.Type.IMMEDIATE && (config.baseDelay().isPresent() || config.maxDelay().isPresent())) {
            throw new RuntimeConfigurationError("immediate retry backoff does not accept base-delay or max-delay");
        }
        if (!exponential && config.maxDelay().isPresent()) {
            throw new RuntimeConfigurationError("retry backoff max-delay is only supported by exponential backoffs");
        }
        if (base.isNegative() || max.isNegative() || (exponential && max.compareTo(base) < 0)) {
            throw new RuntimeConfigurationError(
                    "retry backoff delays must be nonnegative and max-delay must be at least base-delay");
        }
        boolean jittered = type == RetryConfig.Type.FIXED || type == RetryConfig.Type.EXPONENTIAL
                || type == RetryConfig.Type.EXPONENTIAL_HALF_JITTER;
        if ((jittered && base.compareTo(Duration.ofMillis(1)) < 0)
                || (exponential && max.compareTo(Duration.ofMillis(1)) < 0)) {
            throw new RuntimeConfigurationError(
                    "retry jittered base-delay and exponential max-delay must be at least 1ms");
        }
        return Optional.of(switch (type) {
            case IMMEDIATE -> BackoffStrategy.retryImmediately();
            case FIXED -> BackoffStrategy.fixedDelay(base);
            case FIXED_WITHOUT_JITTER -> BackoffStrategy.fixedDelayWithoutJitter(base);
            case EXPONENTIAL -> BackoffStrategy.exponentialDelay(base, max);
            case EXPONENTIAL_HALF_JITTER -> BackoffStrategy.exponentialDelayHalfJitter(base, max);
            case EXPONENTIAL_WITHOUT_JITTER -> BackoffStrategy.exponentialDelayWithoutJitter(base, max);
        });
    }

    private static void validEndpointOverride(String configPrefix, URI endpointOverride) {
        if (StringUtils.isBlank(endpointOverride.getScheme())) {
            throw new RuntimeConfigurationError(
                    String.format("%s.endpoint-override (%s) - scheme must be specified",
                            configPrefix,
                            endpointOverride.toString()));
        }
    }

    public RuntimeValue<SdkPresigner.Builder> configurePresigner(
            RuntimeValue<? extends SdkPresigner.Builder> clientBuilder,
            RuntimeValue<? extends HasAmazonClientRuntimeConfig> amazonClientConfigRuntime,
            String awsServiceName, String clientName) {
        SdkPresigner.Builder builder = clientBuilder.getValue();

        AmazonClientConfig priorityResolvedConfig = ResolvedClientConfig.dedicated(amazonClientConfigRuntime.getValue(),
                globalConfig.getValue(), awsServiceName, clientName);
        String clientPrefix = amazonClientConfigRuntime.getValue().configPrefix(awsServiceName, clientName);
        AwsConfig aws = priorityResolvedConfig.aws();
        aws.region().ifPresent(builder::region);
        aws.dualstackEnabled().ifPresent(builder::dualstackEnabled);
        aws.fipsEnabled().ifPresent(builder::fipsEnabled);
        builder.credentialsProvider(resolveCredentialsProvider(clientPrefix, aws));
        resolveEndpointOverride(clientPrefix, priorityResolvedConfig.sdk()).ifPresent(builder::endpointOverride);

        return new RuntimeValue<>(builder);
    }

    private static ExecutionInterceptor createInterceptor(String interceptorClassName) {
        try {
            @SuppressWarnings("unchecked")
            Class<ExecutionInterceptor> classObj = (Class<ExecutionInterceptor>) Thread.currentThread().getContextClassLoader()
                    .loadClass(interceptorClassName);
            try {
                return CDI.current().select(classObj).get();
            } catch (UnsatisfiedResolutionException e) {
                // silent fail
            }
            return classObj.getConstructor().newInstance();
        } catch (ClassNotFoundException | InstantiationException | IllegalAccessException | IllegalArgumentException
                | InvocationTargetException | NoSuchMethodException | SecurityException e) {
            LOG.error("Unable to create interceptor " + interceptorClassName, e);
            return null;
        }
    }

    public Function<SyntheticCreationalContext<AwsClient>, AwsClient> build(Class<?> clazz, String clientName) {
        return new Function<SyntheticCreationalContext<AwsClient>, AwsClient>() {

            @Override
            public AwsClient apply(SyntheticCreationalContext<AwsClient> context) {
                SdkBuilder builder;
                if (ClientUtil.isDefaultClient(clientName))
                    builder = (SdkBuilder) context.getInjectedReference(clazz);
                else
                    builder = (SdkBuilder) context.getInjectedReference(clazz,
                            new io.quarkiverse.amazon.common.AmazonClientBuilder.AmazonClientBuilderLiteral(clientName));

                return (AwsClient) builder.build();
            }
        };
    }

    public Function<SyntheticCreationalContext<SdkPresigner>, SdkPresigner> buildPresigner(Class<?> clazz, String clientName) {
        return new Function<SyntheticCreationalContext<SdkPresigner>, SdkPresigner>() {

            @Override
            public SdkPresigner apply(SyntheticCreationalContext<SdkPresigner> context) {
                SdkPresigner.Builder builder;
                if (ClientUtil.isDefaultClient(clientName))
                    builder = (SdkPresigner.Builder) context.getInjectedReference(clazz);
                else
                    builder = (SdkPresigner.Builder) context.getInjectedReference(clazz,
                            new io.quarkiverse.amazon.common.AmazonClientBuilder.AmazonClientBuilderLiteral(clientName));

                return (SdkPresigner) builder.build();
            }
        };
    }
}
