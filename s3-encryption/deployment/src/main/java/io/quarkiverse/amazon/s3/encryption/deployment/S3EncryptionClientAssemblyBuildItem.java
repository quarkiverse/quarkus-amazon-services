package io.quarkiverse.amazon.s3.encryption.deployment;

import java.util.Optional;

import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionBuildTimeConfig;
import io.quarkus.builder.item.MultiBuildItem;

/** Resolved build-fixed assembly choices, shared by client creation and Dev Services intent discovery. */
public final class S3EncryptionClientAssemblyBuildItem extends MultiBuildItem {
    final String name;
    final Class<?> clientType;
    final Dependencies dependencies;

    S3EncryptionClientAssemblyBuildItem(String name, Class<?> clientType, boolean crt, S3EncryptionBuildTimeConfig config) {
        this.name = name;
        this.clientType = clientType;
        var client = config.clientsFor(name);
        var defaults = config.clientsFor(ClientUtil.DEFAULT_CLIENT_NAME);
        dependencies = new Dependencies(client.s3ClientName().or(defaults::s3ClientName),
                client.s3AsyncClientName().or(defaults::s3AsyncClientName), client.kmsClientName().or(defaults::kmsClientName),
                crt, client.multipartPutObject().or(defaults::multipartPutObject).orElse(false));
    }

    record Dependencies(Optional<String> s3, Optional<String> s3Async, Optional<String> kms, boolean crt, boolean multipart) {
    }
}
