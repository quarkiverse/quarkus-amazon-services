package io.quarkiverse.amazon.common.runtime;

import software.amazon.awssdk.http.async.SdkAsyncHttpClient;

/**
 * The configured async transport builder of an extension, registered as a service named after its config name.
 * The SDK builder type is generic, hence cannot be a service type itself.
 */
public record AmazonClientAsyncTransport(SdkAsyncHttpClient.Builder<?> builder) {
}
