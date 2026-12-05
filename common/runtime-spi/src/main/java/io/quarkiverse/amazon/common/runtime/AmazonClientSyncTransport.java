package io.quarkiverse.amazon.common.runtime;

import java.util.function.Supplier;

import software.amazon.awssdk.http.SdkHttpClient;

/**
 * The configured sync transport builder of an extension, registered as a service named after its config name.
 * The SDK builder type is generic, hence cannot be a service type itself.
 */
public record AmazonClientSyncTransport(SdkHttpClient.Builder<?> builder,
        Supplier<SdkHttpClient.Builder<?>> isolatedBuilder) {
    public AmazonClientSyncTransport(SdkHttpClient.Builder<?> builder) {
        this(builder, () -> builder);
    }
}
