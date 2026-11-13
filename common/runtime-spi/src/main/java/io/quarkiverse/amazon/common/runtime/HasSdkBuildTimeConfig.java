package io.quarkiverse.amazon.common.runtime;

import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.smallrye.config.WithParentName;

@ConfigGroup
public interface HasSdkBuildTimeConfig {

    /** Configuration prefix used in diagnostics, independently of the service identifier. */
    default String configPrefix(String extension) {
        return extension;
    }

    /**
     * AWS SDK client configurations
     */
    // Shares the client path with the runtime sdk(): the doc generator merges both into the same section.
    @ConfigDocSection
    @WithParentName
    SdkBuildTimeConfig sdk();
}
