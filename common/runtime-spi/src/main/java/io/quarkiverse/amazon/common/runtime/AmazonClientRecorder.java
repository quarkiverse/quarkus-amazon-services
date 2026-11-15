package io.quarkiverse.amazon.common.runtime;

import software.amazon.awssdk.awscore.client.builder.AwsAsyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;
import software.amazon.awssdk.awscore.presigner.SdkPresigner;

/**
 * Creates the unconfigured client builders of one extension and exposes its runtime configuration.
 * Each extension registers one instance as a service named after its config name.
 */
public abstract class AmazonClientRecorder {

    public abstract HasAmazonClientRuntimeConfig getAmazonClientsConfig();

    public abstract AsyncHttpClientConfig getAsyncClientConfig();

    public abstract SyncHttpClientConfig getSyncClientConfig();

    public abstract AwsSyncClientBuilder<?, ?> getSyncClientBuilder();

    public abstract AwsAsyncClientBuilder<?, ?> getAsyncClientBuilder();

    public AwsSyncClientBuilder<?, ?> getSyncBuilder(String clientName) {
        return getSyncClientBuilder();
    }

    public AwsAsyncClientBuilder<?, ?> getAsyncBuilder(String clientName) {
        return getAsyncClientBuilder();
    }

    public SdkPresigner.Builder createPresignerBuilder(String clientName) {
        throw new UnsupportedOperationException();
    }
}
