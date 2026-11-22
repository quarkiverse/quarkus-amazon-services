package io.quarkiverse.amazon.common.deployment;

import org.jboss.jandex.DotName;

import io.quarkiverse.amazon.common.runtime.AsyncHttpClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasSdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasTransportBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientBuildTimeConfig;
import io.quarkus.builder.item.MultiBuildItem;

/**
 * Represents a declared Amazon client extension with its configuration and builder classes.
 * <p>
 * The extension registers its {@code AmazonClientFactory} as a service named {@link #getConfigName()}.
 */
public final class AmazonClientExtensionBuildItem extends MultiBuildItem {

    private final String configName;
    private final HasTransportBuildTimeConfig transportBuildTimeConfig;
    private final String amazonServiceClientName;
    private final String builtinInterceptorsPath;
    private final DotName syncClientName;
    private final DotName asyncClientName;
    private final DotName presignerClientName;
    private final HasSdkBuildTimeConfig hasSdkBuildTimeConfig;
    private final Class<?> syncClientBuilderClass;
    private final Class<?> asyncClientBuilderClass;
    private final Class<?> presignerBuilderClass;
    private final boolean customClientCreation;

    public AmazonClientExtensionBuildItem(
            String configName,
            String amazonServiceClientName,
            String builtinInterceptorsPath,
            DotName syncClientName,
            Class<?> syncClientBuilderClass,
            DotName asyncClientName,
            Class<?> asyncClientBuilderClass,
            DotName presignerClientName,
            Class<?> presignerBuilderClass,
            HasTransportBuildTimeConfig transportBuildTimeConfig,
            HasSdkBuildTimeConfig hasSdkBuildTimeConfig) {
        this(configName, amazonServiceClientName, builtinInterceptorsPath, syncClientName, syncClientBuilderClass,
                asyncClientName, asyncClientBuilderClass, presignerClientName, presignerBuilderClass, transportBuildTimeConfig,
                hasSdkBuildTimeConfig, false);
    }

    public AmazonClientExtensionBuildItem(
            String configName,
            String amazonServiceClientName,
            String builtinInterceptorsPath,
            DotName syncClientName,
            Class<?> syncClientBuilderClass,
            DotName asyncClientName,
            Class<?> asyncClientBuilderClass,
            DotName presignerClientName,
            Class<?> presignerBuilderClass,
            HasTransportBuildTimeConfig transportBuildTimeConfig,
            HasSdkBuildTimeConfig hasSdkBuildTimeConfig,
            boolean customClientCreation) {
        this.configName = configName;
        this.amazonServiceClientName = amazonServiceClientName;
        this.builtinInterceptorsPath = builtinInterceptorsPath;
        this.syncClientName = syncClientName;
        this.syncClientBuilderClass = syncClientBuilderClass;
        this.asyncClientName = asyncClientName;
        this.asyncClientBuilderClass = asyncClientBuilderClass;
        this.presignerClientName = presignerClientName;
        this.presignerBuilderClass = presignerBuilderClass;
        this.transportBuildTimeConfig = transportBuildTimeConfig;
        this.hasSdkBuildTimeConfig = hasSdkBuildTimeConfig;
        this.customClientCreation = customClientCreation;
    }

    public String getConfigName() {
        return configName;
    }

    public String getConfigPrefix() {
        return hasSdkBuildTimeConfig.configPrefix(configName);
    }

    public String getAmazonServiceClientName() {
        return amazonServiceClientName;
    }

    public String getBuiltinInterceptorsPath() {
        return builtinInterceptorsPath;
    }

    public DotName getSyncClientName() {
        return syncClientName;
    }

    public DotName getAsyncClientName() {
        return asyncClientName;
    }

    public DotName getPresignerClientName() {
        return presignerClientName;
    }

    public AsyncHttpClientBuildTimeConfig getBuildAsyncConfig() {
        return transportBuildTimeConfig.asyncClient();
    }

    public SyncHttpClientBuildTimeConfig getBuildSyncConfig() {
        return transportBuildTimeConfig.syncClient();
    }

    public HasSdkBuildTimeConfig getHasSdkBuildTimeConfig() {
        return hasSdkBuildTimeConfig;
    }

    public Class<?> getSyncClientBuilderClass() {
        return syncClientBuilderClass;
    }

    public Class<?> getAsyncClientBuilderClass() {
        return asyncClientBuilderClass;
    }

    public Class<?> getPresignerBuilderClass() {
        return presignerBuilderClass;
    }

    /** Whether the extension assembles its own clients and declares their transports. */
    public boolean hasCustomClientCreation() {
        return customClientCreation;
    }
}
