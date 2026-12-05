package io.quarkiverse.amazon.common.deployment;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.jboss.jandex.DotName;

import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientBuildTimeConfig.AsyncClientType;
import io.quarkiverse.amazon.common.runtime.GlobalClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasSdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.HasTransportBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.SdkBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientBuildTimeConfig.SyncClientType;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;

abstract public class AbstractAmazonServiceProcessor {

    @BuildStep
    public AmazonClientOwnershipBuildItem clientOwnership() {
        return new AmazonClientOwnershipBuildItem(syncClientName(), asyncClientName());
    }

    abstract protected String amazonServiceClientName();

    abstract protected String configName();

    abstract protected DotName syncClientName();

    abstract protected Class<?> syncClientBuilderClass();

    abstract protected DotName asyncClientName();

    abstract protected Class<?> asyncClientBuilderClass();

    protected DotName presignerClientName() {
        return null;
    }

    protected Class<?> presignerBuilderClass() {
        return null;
    }

    abstract protected String builtinInterceptorsPath();

    abstract protected HasTransportBuildTimeConfig transportBuildTimeConfig();

    abstract protected HasSdkBuildTimeConfig sdkBuildTimeConfig();

    /** Build-time settings under quarkus.aws, shared by every service. */
    abstract protected GlobalClientBuildTimeConfig globalBuildTimeConfig();

    /** Whether the extension assembles its own clients and declares their transports. */
    protected boolean customClientCreation() {
        return false;
    }

    /**
     * Declares the extension. The caller registers its {@link AmazonClientFactory} as a service named
     * {@link #configName()}.
     */
    protected void setupExtension(
            BuildProducer<AmazonClientExtensionBuildItem> amazonExtensions) {
        amazonExtensions.produce(new AmazonClientExtensionBuildItem(
                configName(),
                amazonServiceClientName(),
                builtinInterceptorsPath(),
                syncClientName(),
                syncClientBuilderClass(),
                asyncClientName(),
                asyncClientBuilderClass(),
                presignerClientName(),
                presignerBuilderClass(),
                resolveTransport(transportBuildTimeConfig(), globalBuildTimeConfig()),
                resolveSdk(sdkBuildTimeConfig(), globalBuildTimeConfig()),
                customClientCreation()));
    }

    /** The service's transport types, falling back to quarkus.aws.sync-client.type and quarkus.aws.async-client.type. */
    public static HasTransportBuildTimeConfig resolveTransport(HasTransportBuildTimeConfig service,
            GlobalClientBuildTimeConfig global) {
        if (service == global) {
            return service;
        }
        Optional<SyncClientType> sync = service.syncClient().configuredType()
                .or(() -> global.syncClient().configuredType());
        Optional<AsyncClientType> async = service.asyncClient().configuredType()
                .or(() -> global.asyncClient().configuredType());
        return new HasTransportBuildTimeConfig() {
            @Override
            public SyncHttpClientBuildTimeConfig syncClient() {
                return () -> sync;
            }

            @Override
            public AsyncHttpClientBuildTimeConfig asyncClient() {
                return () -> async;
            }
        };
    }

    /** The service's SDK settings: quarkus.aws.interceptors come first, telemetry falls back to quarkus.aws. */
    public static HasSdkBuildTimeConfig resolveSdk(HasSdkBuildTimeConfig service, GlobalClientBuildTimeConfig globalConfig) {
        if (service == globalConfig) {
            return service;
        }
        SdkBuildTimeConfig global = globalConfig.sdk();
        List<String> interceptors = Stream.concat(global.interceptors().orElse(List.of()).stream(),
                service.sdk().interceptors().orElse(List.of()).stream()).toList();
        Optional<Boolean> telemetry = service.sdk().telemetry().or(global::telemetry);
        SdkBuildTimeConfig sdk = new SdkBuildTimeConfig() {
            @Override
            public Optional<List<String>> interceptors() {
                return interceptors.isEmpty() ? Optional.empty() : Optional.of(interceptors);
            }

            @Override
            public Optional<Boolean> telemetry() {
                return telemetry;
            }
        };
        return new HasSdkBuildTimeConfig() {
            @Override
            public SdkBuildTimeConfig sdk() {
                return sdk;
            }

            @Override
            public String configPrefix(String extension) {
                return service.configPrefix(extension);
            }
        };
    }

}
