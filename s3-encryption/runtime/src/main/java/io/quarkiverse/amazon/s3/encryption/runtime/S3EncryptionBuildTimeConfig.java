package io.quarkiverse.amazon.s3.encryption.runtime;

import java.util.Map;
import java.util.Optional;

import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.HasSdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasTransportBuildTimeConfig;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefaults;
import io.smallrye.config.WithParentName;
import io.smallrye.config.WithUnnamedKey;

@ConfigMapping(prefix = "quarkus.s3-encryption")
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
public interface S3EncryptionBuildTimeConfig extends HasSdkBuildTimeConfig, HasTransportBuildTimeConfig {
    /** Underlying-client references and encryption multipart activation. */
    @WithParentName
    @WithDefaults
    @WithUnnamedKey(ClientUtil.DEFAULT_CLIENT_NAME)
    @ConfigDocMapKey("client-name")
    Map<String, Clients> encryption();

    @ConfigGroup
    interface Clients {
        /** Borrow a standard S3 sync client selected by {@code @AmazonClient}; use {@code <default>} for the default client. */
        Optional<String> s3ClientName();

        /** Borrow a named S3 async client. Cannot be combined with {@code @S3Crt} on the encryption client. */
        Optional<String> s3AsyncClientName();

        /** Borrow a synchronous KMS client selected by {@code @AmazonClient}. */
        Optional<String> kmsClientName();

        /** Enable the encryption library's high-level multipart putObject. */
        Optional<Boolean> multipartPutObject();
    }

    default Clients clientsFor(String name) {
        return encryption().getOrDefault(name, encryption().get(ClientUtil.DEFAULT_CLIENT_NAME));
    }
}
