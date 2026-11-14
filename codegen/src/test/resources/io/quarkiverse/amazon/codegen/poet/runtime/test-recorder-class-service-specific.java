package io.quarkiverse.amazon.ecr.runtime;

import io.quarkiverse.amazon.common.runtime.AmazonClientRecorder;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.HasAmazonClientRuntimeConfig;
import io.quarkiverse.amazon.common.runtime.ResolvedHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig;
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.runtime.annotations.Recorder;
import software.amazon.awssdk.annotations.Generated;
import software.amazon.awssdk.awscore.client.builder.AwsAsyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;
import software.amazon.awssdk.http.auth.aws.signer.RegionSet;
import software.amazon.awssdk.services.ecr.EcrAsyncClient;
import software.amazon.awssdk.services.ecr.EcrClient;

@Generated("io.quarkiverse.amazon:codegen")
@Recorder
public class EcrRecorder extends AmazonClientRecorder {
    final RuntimeValue<EcrConfig> config;

    final RuntimeValue<AmazonSdkConfig> globalConfig;

    public EcrRecorder(RuntimeValue<EcrConfig> config, RuntimeValue<AmazonSdkConfig> globalConfig) {
        this.config = config;
        this.globalConfig = globalConfig;
    }

    @Override
    public RuntimeValue<? extends HasAmazonClientRuntimeConfig> getAmazonClientsConfig() {
        return config;
    }

    @Override
    public AsyncHttpClientConfig getAsyncClientConfig() {
        return ResolvedHttpClientConfig.async(config.getValue().asyncClient(), globalConfig.getValue().asyncClient());
    }

    @Override
    public SyncHttpClientConfig getSyncClientConfig() {
        return ResolvedHttpClientConfig.sync(config.getValue().syncClient(), globalConfig.getValue().syncClient());
    }

    @Override
    public AwsSyncClientBuilder<?, ?> getSyncClientBuilder() {
        var builder = EcrClient.builder();
        config.getValue().serviceType().ifPresent(builder::serviceType);
        config.getValue().checksumValidationEnabled().ifPresent(builder::checksumValidationEnabled);
        config.getValue().accountIdEndpointMode().ifPresent(builder::accountIdEndpointMode);
        config.getValue().sigv4aSigningRegionSet().map(RegionSet::create).ifPresent(builder::sigv4aSigningRegionSet);
        return builder;
    }

    @Override
    public AwsAsyncClientBuilder<?, ?> getAsyncClientBuilder() {
        var builder = EcrAsyncClient.builder();
        config.getValue().serviceType().ifPresent(builder::serviceType);
        config.getValue().checksumValidationEnabled().ifPresent(builder::checksumValidationEnabled);
        config.getValue().accountIdEndpointMode().ifPresent(builder::accountIdEndpointMode);
        config.getValue().sigv4aSigningRegionSet().map(RegionSet::create).ifPresent(builder::sigv4aSigningRegionSet);
        return builder;
    }

    @Override
    public RuntimeValue<AwsSyncClientBuilder<?, ?>> getSyncBuilder(String clientName) {
        var builder = EcrClient.builder();
        config.getValue().serviceType(clientName).ifPresent(builder::serviceType);
        config.getValue().checksumValidationEnabled(clientName).ifPresent(builder::checksumValidationEnabled);
        config.getValue().accountIdEndpointMode(clientName).ifPresent(builder::accountIdEndpointMode);
        config.getValue().sigv4aSigningRegionSet(clientName).map(RegionSet::create).ifPresent(builder::sigv4aSigningRegionSet);
        return new RuntimeValue<>(builder);
    }

    @Override
    public RuntimeValue<AwsAsyncClientBuilder<?, ?>> getAsyncBuilder(String clientName) {
        var builder = EcrAsyncClient.builder();
        config.getValue().serviceType(clientName).ifPresent(builder::serviceType);
        config.getValue().checksumValidationEnabled(clientName).ifPresent(builder::checksumValidationEnabled);
        config.getValue().accountIdEndpointMode(clientName).ifPresent(builder::accountIdEndpointMode);
        config.getValue().sigv4aSigningRegionSet(clientName).map(RegionSet::create).ifPresent(builder::sigv4aSigningRegionSet);
        return new RuntimeValue<>(builder);
    }
}
