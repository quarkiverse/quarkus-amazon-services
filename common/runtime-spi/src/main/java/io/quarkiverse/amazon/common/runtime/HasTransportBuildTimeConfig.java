package io.quarkiverse.amazon.common.runtime;

import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;

// Section titles match the runtime transport sections: the doc generator merges sections sharing a path and title.
@ConfigGroup
public interface HasTransportBuildTimeConfig {
    /**
     * Sync HTTP transport configurations
     */
    @ConfigDocSection
    SyncHttpClientBuildTimeConfig syncClient();

    /**
     * Async HTTP transport configurations
     */
    @ConfigDocSection
    AsyncHttpClientBuildTimeConfig asyncClient();
}
