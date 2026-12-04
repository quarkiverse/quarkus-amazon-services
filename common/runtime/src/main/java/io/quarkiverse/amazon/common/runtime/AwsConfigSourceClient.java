package io.quarkiverse.amazon.common.runtime;

import java.util.ArrayList;
import java.util.Collections;

import io.quarkus.runtime.RuntimeValue;
import io.smallrye.config.ConfigSourceContext;
import io.smallrye.config.SmallRyeConfigBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;

/** Configure bootstrap clients before CDI and the Quarkus executor are available. */
public final class AwsConfigSourceClient {
    private AwsConfigSourceClient() {
    }

    public static SmallRyeConfigBuilder configBuilder(ConfigSourceContext context) {
        var profiles = new ArrayList<>(context.getProfiles());
        Collections.reverse(profiles);
        return new SmallRyeConfigBuilder().withProfiles(profiles)
                .withSources(new ConfigSourceContext.ConfigSourceContextConfigSource(context))
                .withSources(context.getConfigSources()).withValidateUnknown(false);
    }

    public static <B extends AwsClientBuilder<B, C> & AwsSyncClientBuilder<B, C>, C> void configure(B builder, String service,
            AmazonClientConfig client,
            SyncHttpClientConfig transport, ConfigSourceContext context) {
        var global = configBuilder(context).withMapping(AmazonSdkConfig.class).build()
                .getConfigMapping(AmazonSdkConfig.class);
        var resolved = ResolvedClientConfig.bootstrap(client, global, service);
        if (resolved.aws().credentials().filter(config -> config.type() == AwsCredentialsProviderType.CUSTOM).isPresent()) {
            throw new RuntimeConfigurationError(resolved.aws().configPrefix("quarkus." + service)
                    + ".credentials.type=custom requires CDI, which is not available to config sources.");
        }
        try {
            AmazonClientCommonRecorder.initAwsClient(builder, service, resolved.aws());
            AmazonClientCommonRecorder.resolveEndpointOverride(service, resolved.sdk()).ifPresent(builder::endpointOverride);
            // Leave SDK timeout/retry scheduling to the SDK; the Quarkus executor has not started yet.
            builder.overrideConfiguration(overrides -> AmazonClientCommonRecorder.initSdkOverrides(overrides, resolved.sdk()));
            // Bootstrap always uses the bundled JDK transport, independently of CDI clients' transport selection.
            builder.httpClientBuilder(new AmazonClientUrlConnectionTransportRecorder()
                    .configureSync(service, new RuntimeValue<>(ResolvedHttpClientConfig.sync(transport, global.syncClient())))
                    .getValue());
        } catch (RuntimeException failure) {
            throw new RuntimeConfigurationError("Unable to configure quarkus." + service + " bootstrap client ["
                    + failure.getClass().getSimpleName() + "]; check AWS, API timeout and sync-client settings.");
        }
    }

}
