package io.quarkiverse.amazon.common.runtime;

import java.util.Map;

import io.quarkus.runtime.annotations.ConfigDocFilename;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefaults;
import io.smallrye.config.WithParentName;
import io.smallrye.config.WithUnnamedKey;

@ConfigMapping(prefix = "quarkus.aws")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
@ConfigDocFilename("quarkus-amazon-clients.adoc")
public interface AmazonSdkConfig {
    /**
     * Map key of the shared settings under {@code quarkus.aws}. It differs from the default client name so that
     * {@code quarkus.aws."<default>"} stays the generic default client's own entry, which nothing inherits.
     */
    String SHARED_CLIENT_NAME = "<shared>";

    /** Shared client settings; a named client overrides them for every service. */
    @ConfigDocMapKey("client-name")
    @WithParentName
    @WithDefaults
    @WithUnnamedKey(SHARED_CLIENT_NAME)
    Map<String, GenericClientConfig> clients();

    /** The shared settings under {@code quarkus.aws}. */
    default GenericClientConfig shared() {
        return clients().get(SHARED_CLIENT_NAME);
    }

    /** Shared synchronous HTTP transport settings. */
    SyncHttpClientConfig syncClient();

    /** Shared asynchronous HTTP transport settings. */
    AsyncHttpClientConfig asyncClient();
}
