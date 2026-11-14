package io.quarkiverse.amazon.common.deployment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.jboss.jandex.DotName;

import io.quarkiverse.amazon.common.runtime.AmazonClientRecorder;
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

    protected void createExtensionBuilders(AmazonClientRecorder recorder,
            List<RequireAmazonClientInjectionBuildItem> amazonClientInjections,
            BuildProducer<AmazonClientExtensionBuilderInstanceBuildItem> builderIstances) {
        // requiring named clients can originate from multiple sources and we may have duplicates
        Collection<String> syncClientNames = amazonClientInjections.stream()
                .filter(c -> syncClientName().equals(c.getClassName()))
                .map(c -> c.getName())
                .distinct()
                .collect(Collectors.toSet());

        Collection<String> asyncClientNames = amazonClientInjections.stream()
                .filter(c -> asyncClientName().equals(c.getClassName()))
                .map(c -> c.getName())
                .distinct()
                .collect(Collectors.toSet());

        Collection<String> presignerClientNames = amazonClientInjections.stream()
                .filter(c -> presignerClientName() != null && presignerClientName().equals(c.getClassName()))
                .map(c -> c.getName())
                .distinct()
                .collect(Collectors.toSet());

        for (String clientName : syncClientNames) {
            builderIstances.produce(new AmazonClientExtensionBuilderInstanceBuildItem(clientName,
                    syncClientBuilderClass(), recorder.getSyncBuilder(clientName)));
        }

        for (String clientName : asyncClientNames) {
            builderIstances.produce(new AmazonClientExtensionBuilderInstanceBuildItem(clientName,
                    asyncClientBuilderClass(), recorder.getAsyncBuilder(clientName)));
        }

        for (String clientName : presignerClientNames) {
            builderIstances.produce(new AmazonClientExtensionBuilderInstanceBuildItem(clientName,
                    presignerBuilderClass(), recorder.createPresignerBuilder(clientName)));
        }
    }

    protected void setupExtension(
            AmazonClientRecorder recorder,
            BuildProducer<AmazonClientExtensionBuildItem> amazonExtensions) {
        amazonExtensions.produce(
                new AmazonClientExtensionBuildItem(
                        configName(),
                        amazonServiceClientName(),
                        builtinInterceptorsPath(),
                        syncClientName(),
                        syncClientBuilderClass(),
                        asyncClientName(),
                        asyncClientBuilderClass(),
                        presignerClientName(),
                        presignerBuilderClass(),
                        recorder,
                        resolveTransport(transportBuildTimeConfig(), globalBuildTimeConfig()),
                        resolveSdk(sdkBuildTimeConfig(), globalBuildTimeConfig())));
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
