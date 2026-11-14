package io.quarkiverse.amazon.common.runtime;

import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.smallrye.config.WithName;

@ConfigGroup
public interface TlsKeyManagersProviderConfig {

    // @formatter:off
    /**
     * TLS key managers provider type.
     *
     * Available providers:
     *
     * * `none` - Use this provider if you don't want the client to present any certificates to the remote TLS host.
     * * `system-property` - Provider checks the standard `javax.net.ssl.keyStore`, `javax.net.ssl.keyStorePassword`, and
     *                       `javax.net.ssl.keyStoreType` properties defined by the
     *                        https://docs.oracle.com/javase/8/docs/technotes/guides/security/jsse/JSSERefGuide.html[JSSE].
     * * `file-store` - Provider that loads the key store from a file.
     *
     * @asciidoclet
     */
    // @formatter:on
    @WithName("type")
    @ConfigDocDefault("system-property")
    Optional<TlsKeyManagersProviderType> configuredType();

    default TlsKeyManagersProviderType type() {
        return configuredType().orElse(TlsKeyManagersProviderType.SYSTEM_PROPERTY);
    }

    /**
     * Configuration of the file store provider.
     * <p>
     * Used only if {@code FILE_STORE} type is chosen.
     */
    public FileStoreTlsManagersProviderConfig fileStore();

}
