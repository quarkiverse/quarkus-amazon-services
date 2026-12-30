package io.quarkiverse.amazon.common.runtime;

import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.smallrye.config.WithName;

@ConfigGroup
public interface TlsTrustManagersProviderConfig {

    // @formatter:off
    /**
     * TLS trust managers provider type.
     *
     * Available providers:
     *
     * * `trust-all` - Use this provider to disable the validation of servers certificates and therefore trust all server certificates.
     * * `system-property` - Provider checks the standard `javax.net.ssl.trustStore`, `javax.net.ssl.trustStorePassword`, and
     *                       `javax.net.ssl.trustStoreType` properties defined by the
     *                        https://docs.oracle.com/javase/8/docs/technotes/guides/security/jsse/JSSERefGuide.html[JSSE].
     * * `file-store` - Provider that loads the trust store from a file. Not supported by the `aws-crt` transports.
     *
     * When unset, the `aws-crt` transports use the trust store of the operating system.
     *
     * @asciidoclet
     */
    // @formatter:on
    @WithName("type")
    @ConfigDocDefault("system-property")
    Optional<TlsTrustManagersProviderType> configuredType();

    default TlsTrustManagersProviderType type() {
        return configuredType().orElse(TlsTrustManagersProviderType.SYSTEM_PROPERTY);
    }

    /**
     * Configuration of the file store provider.
     * <p>
     * Used only if {@code FILE_STORE} type is chosen.
     */
    FileStoreTlsManagersProviderConfig fileStore();

}
