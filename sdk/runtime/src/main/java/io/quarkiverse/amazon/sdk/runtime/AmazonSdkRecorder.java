package io.quarkiverse.amazon.sdk.runtime;

import java.util.AbstractMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import io.quarkiverse.amazon.common.runtime.AmazonClientConfig;
import io.quarkiverse.amazon.common.runtime.AmazonClientRecorder;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.HasAmazonClientRuntimeConfig;
import io.quarkiverse.amazon.common.runtime.ResolvedClientConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig;
import software.amazon.awssdk.awscore.client.builder.AwsAsyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;

/**
 * Creates the builders of an AWS SDK service that has no dedicated extension, configured by quarkus.aws alone.
 */
public class AmazonSdkRecorder extends AmazonClientRecorder {
    private final AmazonSdkConfig config;
    private final HasAmazonClientRuntimeConfig configuration;
    private final String syncClient;
    private final String asyncClient;

    public AmazonSdkRecorder(AmazonSdkConfig config, String syncClient, String asyncClient) {
        this.config = config;
        this.configuration = configuration(config);
        this.syncClient = syncClient;
        this.asyncClient = asyncClient;
    }

    public static HasAmazonClientRuntimeConfig configuration(AmazonSdkConfig global) {
        // Resolve on lookup: an injected named client need not have any explicit configuration.
        Map<String, AmazonClientConfig> clients = new AbstractMap<>() {
            @Override
            public AmazonClientConfig get(Object name) {
                return ResolvedClientConfig.generic(global, (String) name);
            }

            @Override
            public Set<Entry<String, AmazonClientConfig>> entrySet() {
                Set<String> names = new HashSet<>(global.clients().keySet());
                names.remove(AmazonSdkConfig.SHARED_CLIENT_NAME);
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
        return (AwsSyncClientBuilder<?, ?>) builder(syncClient);
    }

    @Override
    public AwsAsyncClientBuilder<?, ?> getAsyncClientBuilder() {
        return (AwsAsyncClientBuilder<?, ?>) builder(asyncClient);
    }

    // The client is only known by name: its static builder() factory is registered for reflection at build time.
    private static Object builder(String client) {
        try {
            return Class.forName(client, false, Thread.currentThread().getContextClassLoader()).getMethod("builder")
                    .invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot create the builder of AWS SDK client " + client, e);
        }
    }
}
