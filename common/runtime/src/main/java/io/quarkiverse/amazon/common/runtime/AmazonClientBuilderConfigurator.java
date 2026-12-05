package io.quarkiverse.amazon.common.runtime;

import java.util.concurrent.Executor;

import software.amazon.awssdk.awscore.client.builder.AwsAsyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;
import software.amazon.awssdk.core.client.config.SdkAdvancedAsyncClientOption;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.async.SdkAsyncHttpClient;

public class AmazonClientBuilderConfigurator {

    private AmazonClientBuilderConfigurator() {
    }

    public static AwsClientBuilder createSyncBuilder(AwsSyncClientBuilder<?, ?> sdkBuilder,
            SdkHttpClient.Builder transport) {
        sdkBuilder.httpClientBuilder(transport);
        return (AwsClientBuilder) sdkBuilder;
    }

    public static AwsClientBuilder createAsyncBuilder(AwsAsyncClientBuilder<?, ?> sdkBuilder,
            SdkAsyncHttpClient.Builder transport,
            Executor executor, AsyncHttpClientConfig config) {
        sdkBuilder.httpClientBuilder(transport);

        Executor futureCompletionExecutor = AsyncClientCompletion.futureCompletionExecutor(config, executor);
        sdkBuilder.asyncConfiguration(asyncConfigBuilder -> asyncConfigBuilder
                .advancedOption(SdkAdvancedAsyncClientOption.FUTURE_COMPLETION_EXECUTOR, futureCompletionExecutor));

        return (AwsClientBuilder) sdkBuilder;
    }

    /**
     * Only called when the Vert.x extension is present, see {@link AsyncClientCompletion}.
     */
    public static void propagateVertxContext(AwsClientBuilder builder, AsyncHttpClientConfig config) {
        if (config.advanced().vertxContextPropagation()) {
            // A plugin, unlike the override configuration, survives the application replacing the configuration
            builder.addPlugin(new VertxContextPropagationPlugin(new VertxContextCapturingInterceptor(true)));
        }
    }
}
