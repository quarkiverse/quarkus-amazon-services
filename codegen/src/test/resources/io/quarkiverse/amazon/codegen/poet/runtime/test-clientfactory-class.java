package io.quarkiverse.amazon.ecr.runtime;

import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.HasAmazonClientRuntimeConfig;
import io.quarkiverse.amazon.common.runtime.ResolvedHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig;
import software.amazon.awssdk.annotations.Generated;
import software.amazon.awssdk.awscore.client.builder.AwsAsyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;
import software.amazon.awssdk.services.ecr.EcrAsyncClient;
import software.amazon.awssdk.services.ecr.EcrClient;

@Generated("io.quarkiverse.amazon:codegen")
public class EcrClientFactory extends AmazonClientFactory {
    final EcrConfig config;

    final AmazonSdkConfig globalConfig;

    public EcrClientFactory(EcrConfig config, AmazonSdkConfig globalConfig) {
        this.config = config;
        this.globalConfig = globalConfig;
    }

    @Override
    public HasAmazonClientRuntimeConfig getAmazonClientsConfig() {
        return config;
    }

    @Override
    public AsyncHttpClientConfig getAsyncClientConfig() {
        return ResolvedHttpClientConfig.async(config.asyncClient(), globalConfig.asyncClient());
    }

    @Override
    public SyncHttpClientConfig getSyncClientConfig() {
        return ResolvedHttpClientConfig.sync(config.syncClient(), globalConfig.syncClient());
    }

    @Override
    public AwsSyncClientBuilder<?, ?> getSyncClientBuilder() {
        var builder = EcrClient.builder();
        return builder;
    }

    @Override
    public AwsAsyncClientBuilder<?, ?> getAsyncClientBuilder() {
        var builder = EcrAsyncClient.builder();
        return builder;
    }
}
