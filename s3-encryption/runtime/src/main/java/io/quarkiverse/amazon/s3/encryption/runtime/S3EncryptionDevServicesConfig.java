package io.quarkiverse.amazon.s3.encryption.runtime;

import java.util.List;
import java.util.Optional;

import io.quarkiverse.amazon.kms.runtime.KmsDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.s3.runtime.S3DevServicesBuildTimeConfig;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;

@ConfigMapping(prefix = "quarkus.s3-encryption")
@ConfigRoot(phase = ConfigPhase.BUILD_AND_RUN_TIME_FIXED)
public interface S3EncryptionDevServicesConfig {
    /** Unified bucket and KMS alias provisioning using the shared AWS Dev Services stack. */
    Provisioning devservices();

    @ConfigGroup
    interface Provisioning extends S3DevServicesBuildTimeConfig, KmsDevServicesBuildTimeConfig {
        /**
         * Local KMS aliases to provision. The first alias is used as the wrapping key when no material source is configured.
         */
        @Override
        Optional<List<String>> keyAliases();
    }
}
