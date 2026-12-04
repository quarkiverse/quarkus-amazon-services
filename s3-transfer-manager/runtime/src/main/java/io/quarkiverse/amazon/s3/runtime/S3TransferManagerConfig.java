package io.quarkiverse.amazon.s3.runtime;

import java.util.Map;
import java.util.Optional;

import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefaults;
import io.smallrye.config.WithParentName;
import io.smallrye.config.WithUnnamedKey;
import software.amazon.awssdk.transfer.s3.S3TransferManager;
import software.amazon.awssdk.utils.Validate;

@ConfigMapping(prefix = "quarkus.s3-transfer-manager")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface S3TransferManagerConfig {
    /** Transfer managers. Named managers inherit absent settings from the default manager. */
    @ConfigDocMapKey("client-name")
    @WithParentName
    @WithDefaults
    @WithUnnamedKey(ClientUtil.DEFAULT_CLIENT_NAME)
    Map<String, ManagerConfig> managers();

    default S3TransferManager.Builder configure(S3TransferManager.Builder builder, String clientName) {
        ManagerConfig defaults = managers().get(ClientUtil.DEFAULT_CLIENT_NAME);
        ManagerConfig client = managers().getOrDefault(clientName, defaults);
        String prefix = "quarkus.s3-transfer-manager."
                + (ClientUtil.isDefaultClient(clientName) ? "" : "\"" + clientName + "\".");
        client.uploadDirectoryFollowSymbolicLinks().or(defaults::uploadDirectoryFollowSymbolicLinks)
                .ifPresent(builder::uploadDirectoryFollowSymbolicLinks);
        client.uploadDirectoryMaxDepth().or(defaults::uploadDirectoryMaxDepth).ifPresent(value -> builder
                .uploadDirectoryMaxDepth(Validate.isNotNegative(value, prefix + "upload-directory-max-depth")));
        client.transferDirectoryMaxConcurrency().or(defaults::transferDirectoryMaxConcurrency).ifPresent(value -> builder
                .transferDirectoryMaxConcurrency(Validate.isPositive(value, prefix + "transfer-directory-max-concurrency")));
        return builder;
    }

    @ConfigGroup
    interface ManagerConfig {
        /** Whether directory uploads follow symbolic links. The SDK default is false. */
        Optional<Boolean> uploadDirectoryFollowSymbolicLinks();

        /** Maximum directory traversal depth for uploads. Must be non-negative; zero does not descend into the directory. */
        Optional<Integer> uploadDirectoryMaxDepth();

        /** Maximum concurrent transfers for directory operations. Must be greater than zero. */
        Optional<Integer> transferDirectoryMaxConcurrency();
    }
}
