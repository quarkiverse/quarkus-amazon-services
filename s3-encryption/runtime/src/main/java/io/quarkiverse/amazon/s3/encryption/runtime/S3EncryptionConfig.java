package io.quarkiverse.amazon.s3.encryption.runtime;

import java.net.URI;
import java.util.Map;
import java.util.Optional;

import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.s3.runtime.S3Config;
import io.quarkus.runtime.annotations.ConfigDocIgnore;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.quarkus.runtime.configuration.MemorySize;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;
import io.smallrye.config.WithDefaults;
import io.smallrye.config.WithParentName;
import io.smallrye.config.WithUnnamedKey;
import software.amazon.awssdk.regions.Region;

/** S3 and common AWS settings apply only to internally constructed clients. */
@ConfigMapping(prefix = "quarkus.s3-encryption")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface S3EncryptionConfig extends S3Config {
    /** Encryption options, with default-client fallback. */
    @WithParentName
    @WithDefaults
    @WithUnnamedKey(ClientUtil.DEFAULT_CLIENT_NAME)
    @ConfigDocMapKey("client-name")
    Map<String, EncryptionConfig> encryption();

    default EncryptionConfig encryptionFor(String name) {
        return encryption().getOrDefault(name, encryption().get(ClientUtil.DEFAULT_CLIENT_NAME));
    }

    @ConfigGroup
    interface EncryptionConfig {
        /** Internal per-service Dev Services connections, not inherited between named clients. */
        @ConfigDocIgnore
        LocalServices devservices();

        /** KMS wrapping key ID, ARN or alias. Alternatively supply a CDI keyring/materials manager or customize the builder. */
        Optional<String> kmsKeyId();

        /** Endpoint of internally constructed KMS clients; never inherited from the S3 endpoint. */
        Optional<URI> kmsEndpointOverride();

        /** Maximum authenticated-read buffer; upstream defaults to 64 MiB. */
        Optional<MemorySize> bufferSize();
    }

    @ConfigGroup
    interface LocalServices {
        /** Connection of the local S3 service only. */
        Connection s3();

        /** Connection of the local KMS service only. */
        LocalKms kms();
    }

    @ConfigGroup
    interface LocalKms extends Connection {
        /** Test alias provisioned for this connection, never inherited by another client. */
        Optional<String> keyAlias();

        /** True when the app explicitly requested local KMS, even if S3 is not local. */
        @WithDefault("false")
        boolean allowRemoteS3();
    }

    @ConfigGroup
    interface Connection {
        /** Local service endpoint. */
        Optional<URI> endpointOverride();

        /** Local signing region. */
        Optional<Region> region();

        /** Local test access key. */
        Optional<String> accessKey();

        /** Local test secret key. */
        Optional<String> secretKey();
    }
}
