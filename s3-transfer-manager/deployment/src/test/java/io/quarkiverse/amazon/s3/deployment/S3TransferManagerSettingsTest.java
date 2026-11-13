package io.quarkiverse.amazon.s3.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.s3.runtime.S3TransferManagerConfig;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.common.MapBackedConfigSource;
import software.amazon.awssdk.transfer.s3.S3TransferManager;
import software.amazon.awssdk.transfer.s3.internal.TransferManagerFactory.DefaultBuilder;

class S3TransferManagerSettingsTest {
    @Test
    void absentSettingsLeaveSdkDefaultsUntouched() {
        DefaultBuilder builder = builder(config(Map.of()), ClientUtil.DEFAULT_CLIENT_NAME);
        assertNull(builder.getUploadDirectoryFollowSymbolicLinks());
        assertNull(builder.getUploadDirectoryMaxDepth());
        assertNull(builder.getTransferDirectoryMaxConcurrency());
    }

    @Test
    void namedSettingsOverrideOrInheritIndividually() {
        S3TransferManagerConfig config = config(Map.of(
                "quarkus.s3-transfer-manager.upload-directory-follow-symbolic-links", "true",
                "quarkus.s3-transfer-manager.upload-directory-max-depth", "7",
                "quarkus.s3-transfer-manager.transfer-directory-max-concurrency", "13",
                "quarkus.s3-transfer-manager.\"archive\".upload-directory-follow-symbolic-links", "false",
                "quarkus.s3-transfer-manager.\"archive\".transfer-directory-max-concurrency", "3"));
        DefaultBuilder archive = builder(config, "archive");
        assertEquals(false, archive.getUploadDirectoryFollowSymbolicLinks());
        assertEquals(7, archive.getUploadDirectoryMaxDepth());
        assertEquals(3, archive.getTransferDirectoryMaxConcurrency());
        DefaultBuilder inherited = builder(config, "inherited");
        assertEquals(true, inherited.getUploadDirectoryFollowSymbolicLinks());
        assertEquals(7, inherited.getUploadDirectoryMaxDepth());
        assertEquals(13, inherited.getTransferDirectoryMaxConcurrency());
    }

    @Test
    void rejectsInvalidDepthAndConcurrency() {
        for (String property : new String[] { "upload-directory-max-depth", "transfer-directory-max-concurrency" }) {
            String key = "quarkus.s3-transfer-manager." + property;
            IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                    () -> builder(config(Map.of(key, "-1")), ClientUtil.DEFAULT_CLIENT_NAME));
            assertTrue(failure.getMessage().contains(key));
        }
        assertThrows(IllegalArgumentException.class, () -> builder(config(Map.of(
                "quarkus.s3-transfer-manager.transfer-directory-max-concurrency", "0")), ClientUtil.DEFAULT_CLIENT_NAME));
    }

    @Test
    void directoryDepthAcceptsZero() {
        DefaultBuilder builder = builder(config(Map.of(
                "quarkus.s3-transfer-manager.upload-directory-max-depth", "0")), ClientUtil.DEFAULT_CLIENT_NAME);
        assertEquals(0, builder.getUploadDirectoryMaxDepth());
    }

    private DefaultBuilder builder(S3TransferManagerConfig config, String name) {
        return (DefaultBuilder) config.configure(S3TransferManager.builder(), name);
    }

    private S3TransferManagerConfig config(Map<String, String> properties) {
        return new SmallRyeConfigBuilder().addDefaultInterceptors().withMapping(S3TransferManagerConfig.class)
                .withSources(new MapBackedConfigSource("test", properties) {
                }).build().getConfigMapping(S3TransferManagerConfig.class);
    }
}
