package io.quarkiverse.amazon.sdk.runtime;

import java.util.Map;

import io.quarkiverse.amazon.common.runtime.GenericClientConfig;
import io.quarkus.runtime.annotations.ConfigDocIgnore;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithParentName;

@ConfigMapping(prefix = AmazonSdkDevServicesRuntimeConfig.PREFIX)
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface AmazonSdkDevServicesRuntimeConfig {
    String PREFIX = "quarkus.aws-sdk.devservices";

    @ConfigDocIgnore
    @WithParentName
    Map<String, GenericClientConfig> clients();

    static String clientPrefix(String name) {
        return PREFIX + ".\"" + name + '"';
    }
}
