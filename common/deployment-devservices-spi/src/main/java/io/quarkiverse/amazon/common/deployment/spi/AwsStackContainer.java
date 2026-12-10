package io.quarkiverse.amazon.common.deployment.spi;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.regions.Region;

/**
 * Exposes configuration of an aws container
 */
public interface AwsStackContainer {
    public URI getEndpoint();

    public String getRegion();

    public String getAccessKey();

    public String getSecretKey();

    /** Additional SDK defaults relative to the selected client namespace. */
    default Map<String, String> sdkProperties() {
        return Map.of();
    }

    default Map<String, String> clientProperties(String prefix, String awsPrefix) {
        var properties = new HashMap<String, String>();
        properties.put(prefix + ".endpoint-override", getEndpoint().toString());
        properties.put(awsPrefix + ".region", getRegion());
        properties.put(awsPrefix + ".credentials.type", "static");
        properties.put(awsPrefix + ".credentials.static-provider.access-key-id", getAccessKey());
        properties.put(awsPrefix + ".credentials.static-provider.secret-access-key", getSecretKey());
        sdkProperties().forEach((key, value) -> properties.put(prefix + "." + key, value));
        return properties;
    }

    /** Adds properties for the transport shared by clients in this namespace. */
    default void addTransportProperties(Map<String, String> properties, String prefix) {
    }

    default SdkHttpClient.Builder<?> provisioningHttpClient(SdkHttpClient.Builder<?> builder) {
        return builder;
    }

    /**
     * Points the client builder at this container: endpoint, region and static credentials.
     */
    default <B extends AwsClientBuilder<B, ?>> B configure(B builder) {
        return builder
                .endpointOverride(getEndpoint())
                .region(Region.of(getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials
                        .create(getAccessKey(), getSecretKey())));
    }
}
