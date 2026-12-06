package io.quarkiverse.amazon.sdk.runtime;

import java.util.AbstractMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import io.quarkiverse.amazon.common.runtime.AmazonClientConfig;
import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.GenericClientConfig;
import io.quarkiverse.amazon.common.runtime.HasAmazonClientRuntimeConfig;
import io.quarkiverse.amazon.common.runtime.ResolvedClientConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig;
import io.quarkus.arc.runtime.BeanContainer;
import io.smallrye.common.annotation.Identifier;
import software.amazon.awssdk.awscore.client.builder.AwsAsyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;

/**
 * Creates the builders of an AWS SDK service that has no service-specific extension, configured by quarkus.aws alone.
 */
public class AmazonSdkClientFactory extends AmazonClientFactory {
    /** Identifies the internal beans creating a new, unconfigured builder on each lookup. */
    public static final String NEW_BUILDER = "quarkus-amazon-sdk-new-builder";

    private final AmazonSdkConfig config;
    private final HasAmazonClientRuntimeConfig configuration;
    private final BeanContainer container;
    private final Class<?> syncBuilder;
    private final Class<?> asyncBuilder;

    public AmazonSdkClientFactory(AmazonSdkConfig config, AmazonSdkDevServicesRuntimeConfig local, BeanContainer container,
            Class<?> syncBuilder,
            Class<?> asyncBuilder) {
        this.config = config;
        this.configuration = configuration(config, local.clients());
        this.container = container;
        this.syncBuilder = syncBuilder;
        this.asyncBuilder = asyncBuilder;
    }

    public static HasAmazonClientRuntimeConfig configuration(AmazonSdkConfig global) {
        return configuration(global, Map.of());
    }

    private static HasAmazonClientRuntimeConfig configuration(AmazonSdkConfig global, Map<String, GenericClientConfig> local) {
        // Resolve on lookup: an injected named client need not have any explicit configuration.
        Map<String, AmazonClientConfig> clients = new AbstractMap<>() {
            @Override
            public AmazonClientConfig get(Object key) {
                String name = (String) key;
                return ResolvedClientConfig.generic(global, name, local.get(name),
                        AmazonSdkDevServicesRuntimeConfig.clientPrefix(name));
            }

            @Override
            public Set<Entry<String, AmazonClientConfig>> entrySet() {
                Set<String> names = new HashSet<>(global.clients().keySet());
                names.remove(AmazonSdkConfig.SHARED_CLIENT_NAME);
                names.addAll(local.keySet());
                names.add(ClientUtil.DEFAULT_CLIENT_NAME);
                return names.stream().map(name -> Map.entry(name, get(name))).collect(Collectors.toSet());
            }
        };
        return new HasAmazonClientRuntimeConfig() {
            @Override
            public Map<String, AmazonClientConfig> clients() {
                return clients;
            }

            @Override
            public AmazonClientConfig defaultsFor(String clientName) {
                // Named clients must never inherit another client's emulator settings.
                return clients.get(clientName);
            }

            @Override
            public String configPrefix(String extension, String clientName) {
                return HasAmazonClientRuntimeConfig.super.configPrefix("aws", clientName);
            }
        };
    }

    @Override
    public HasAmazonClientRuntimeConfig getAmazonClientsConfig() {
        return configuration;
    }

    @Override
    public SyncHttpClientConfig getSyncClientConfig() {
        return config.syncClient();
    }

    @Override
    public AsyncHttpClientConfig getAsyncClientConfig() {
        return config.asyncClient();
    }

    @Override
    public AwsSyncClientBuilder<?, ?> getSyncClientBuilder() {
        return (AwsSyncClientBuilder<?, ?>) newBuilder(syncBuilder);
    }

    @Override
    public AwsAsyncClientBuilder<?, ?> getAsyncClientBuilder() {
        return (AwsAsyncClientBuilder<?, ?>) newBuilder(asyncBuilder);
    }

    // The client is only known by name: a dependent bean generated at build time calls its static builder() factory.
    private Object newBuilder(Class<?> builder) {
        return container.beanInstance(builder, Identifier.Literal.of(NEW_BUILDER));
    }
}
