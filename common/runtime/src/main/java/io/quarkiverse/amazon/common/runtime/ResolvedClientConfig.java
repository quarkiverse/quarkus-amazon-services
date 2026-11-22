package io.quarkiverse.amazon.common.runtime;

import java.net.URI;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;

import software.amazon.awssdk.awscore.defaultsmode.DefaultsMode;
import software.amazon.awssdk.core.retry.RetryMode;
import software.amazon.awssdk.regions.Region;

public final class ResolvedClientConfig implements AmazonClientConfig {
    private record Layer(AmazonClientConfig config, String prefix) {
    }

    private final Layer[] layers;

    private ResolvedClientConfig(Layer... layers) {
        this.layers = layers;
    }

    public static AmazonClientConfig generic(AmazonSdkConfig global, String name) {
        return generic(global, name, null, null);
    }

    public static AmazonClientConfig generic(AmazonSdkConfig global, String name, GenericClientConfig local,
            String localPrefix) {
        var named = global.clients().get(name);
        var shared = global.shared();
        if (local != null && ((named != null && named.sdk().endpointOverride().isPresent())
                || shared.sdk().endpointOverride().isPresent())) {
            local = null;
        }
        return new ResolvedClientConfig(new Layer(named, "quarkus.aws.\"" + name + '"'), new Layer(shared, "quarkus.aws"),
                new Layer(local, localPrefix));
    }

    public static AmazonClientConfig dedicated(HasAmazonClientRuntimeConfig service, AmazonSdkConfig global,
            String extension, String name) {
        if (service.configPrefix(extension, ClientUtil.DEFAULT_CLIENT_NAME).equals("aws")) {
            return service.clients().get(name);
        }
        return new ResolvedClientConfig(
                new Layer(service.clients().get(name), "quarkus." + service.configPrefix(extension, name)),
                namedGlobal(global, name),
                new Layer(service.defaultsFor(name), "quarkus." + extension), new Layer(global.shared(), "quarkus.aws"));
    }

    private static Layer namedGlobal(AmazonSdkConfig global, String name) {
        return new Layer(ClientUtil.isDefaultClient(name) ? null : global.clients().get(name), "quarkus.aws.\"" + name + '"');
    }

    public static AmazonClientConfig bootstrap(AmazonClientConfig service, AmazonSdkConfig global, String extension) {
        return new ResolvedClientConfig(new Layer(service, "quarkus." + extension), new Layer(global.shared(), "quarkus.aws"));
    }

    private <T> Optional<T> first(Function<AmazonClientConfig, Optional<T>> value) {
        return Arrays.stream(layers).filter(layer -> layer.config() != null).map(layer -> value.apply(layer.config()))
                .flatMap(Optional::stream).findFirst();
    }

    private String sourcePrefix(Function<AmazonClientConfig, ? extends Optional<?>> value) {
        return Arrays.stream(layers).filter(layer -> layer.config() != null && value.apply(layer.config()).isPresent())
                .map(layer -> layer.prefix()).findFirst().orElse("quarkus.aws");
    }

    @Override
    public AwsConfig aws() {
        return new AwsConfig() {
            @Override
            public String configPrefix(String clientPrefix) {
                return Arrays.stream(layers)
                        .filter(layer -> layer.config() != null && layer.config().aws().credentials().isPresent())
                        .map(layer -> layer.config() instanceof GenericClientConfig ? layer.prefix()
                                : layer.config().aws().configPrefix(layer.prefix()))
                        .findFirst().orElse("quarkus.aws");
            }

            @Override
            public Optional<Region> region() {
                return first(c -> c.aws().region());
            }

            @Override
            public Optional<DefaultsMode> defaultsMode() {
                return first(c -> c.aws().defaultsMode());
            }

            @Override
            public Optional<Boolean> dualstackEnabled() {
                return first(c -> c.aws().dualstackEnabled());
            }

            @Override
            public Optional<Boolean> fipsEnabled() {
                return first(c -> c.aws().fipsEnabled());
            }

            @Override
            public Optional<AwsCredentialsProviderConfig> credentials() {
                // Credentials are inherited as a group, never mixed between identities.
                return first(c -> c.aws().credentials());
            }
        };
    }

    @Override
    public SdkConfig sdk() {
        return new SdkConfig() {
            @Override
            public String endpointOverrideConfigPrefix(String clientPrefix) {
                return sourcePrefix(c -> c.sdk().endpointOverride());
            }

            @Override
            public Optional<URI> endpointOverride() {
                return first(c -> c.sdk().endpointOverride());
            }

            @Override
            public Optional<Duration> apiCallTimeout() {
                return first(c -> c.sdk().apiCallTimeout());
            }

            @Override
            public Optional<Duration> apiCallAttemptTimeout() {
                return first(c -> c.sdk().apiCallAttemptTimeout());
            }

            @Override
            public Map<String, List<String>> headers() {
                var headers = new TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER);
                for (int i = layers.length - 1; i >= 0; i--) {
                    if (layers[i].config() != null) {
                        headers.putAll(layers[i].config().sdk().headers());
                    }
                }
                return Map.copyOf(headers);
            }

            @Override
            public Optional<String> appId() {
                return first(c -> c.sdk().appId());
            }

            @Override
            public Optional<String> defaultProfileName() {
                return first(c -> c.sdk().defaultProfileName());
            }

            @Override
            public Compression compression() {
                return new Compression() {
                    @Override
                    public Optional<Boolean> enabled() {
                        return first(c -> c.sdk().compression().enabled());
                    }

                    @Override
                    public Optional<Integer> minimumThresholdInBytes() {
                        return first(c -> c.sdk().compression().minimumThresholdInBytes());
                    }
                };
            }

            @Override
            public RetryConfig retry() {
                return new RetryConfig() {
                    @Override
                    public Optional<RetryMode> mode() {
                        return first(c -> c.sdk().retry().mode());
                    }

                    @Override
                    public Optional<Integer> maxAttempts() {
                        return first(c -> c.sdk().retry().maxAttempts());
                    }

                    @Override
                    public Optional<Boolean> circuitBreakerEnabled() {
                        return first(c -> c.sdk().retry().circuitBreakerEnabled());
                    }

                    @Override
                    public Backoff backoff() {
                        return resolvedBackoff(c -> c.sdk().retry().backoff());
                    }

                    @Override
                    public Backoff throttlingBackoff() {
                        return resolvedBackoff(c -> c.sdk().retry().throttlingBackoff());
                    }
                };
            }

            @Override
            public Advanced advanced() {
                return new Advanced() {
                    @Override
                    public Optional<String> userAgentPrefix() {
                        return first(c -> c.sdk().advanced().userAgentPrefix());
                    }

                    @Override
                    public Optional<String> userAgentSuffix() {
                        return first(c -> c.sdk().advanced().userAgentSuffix());
                    }

                    @Override
                    public Optional<Boolean> disableHostPrefixInjection() {
                        return first(c -> c.sdk().advanced().disableHostPrefixInjection());
                    }

                    @Override
                    public Optional<Boolean> useQuarkusScheduledExecutorService() {
                        return first(c -> c.sdk().advanced().useQuarkusScheduledExecutorService());
                    }
                };
            }
        };
    }

    private RetryConfig.Backoff resolvedBackoff(Function<AmazonClientConfig, RetryConfig.Backoff> backoff) {
        return new RetryConfig.Backoff() {
            @Override
            public Optional<RetryConfig.Type> type() {
                return first(c -> backoff.apply(c).type());
            }

            @Override
            public Optional<Duration> baseDelay() {
                return first(c -> backoff.apply(c).baseDelay());
            }

            @Override
            public Optional<Duration> maxDelay() {
                return first(c -> backoff.apply(c).maxDelay());
            }
        };
    }
}
