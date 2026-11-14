package io.quarkiverse.amazon.common.runtime;

import io.quarkus.runtime.annotations.ConfigDocFilename;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;

/** Build-time client settings shared by every service; each service can override them. */
@ConfigMapping(prefix = "quarkus.aws")
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
@ConfigDocFilename("quarkus-amazon-clients.adoc")
public interface GlobalClientBuildTimeConfig extends HasSdkBuildTimeConfig, HasTransportBuildTimeConfig {
    @Override
    default String configPrefix(String extension) {
        return "aws";
    }
}
