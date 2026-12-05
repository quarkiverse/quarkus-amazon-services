package io.quarkiverse.amazon.common.deployment.crt;

import java.util.List;
import java.util.Optional;

import io.quarkiverse.amazon.common.deployment.AmazonClientAsyncTransportBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientSyncTransportBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonHttpClientsCheckedBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonClientTransportBuilderBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientAsyncTransport;
import io.quarkiverse.amazon.common.runtime.AmazonClientAwsCrtTransportConfigurator;
import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonClientSyncTransport;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientBuildTimeConfig;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.Consume;

public class AwsCrtTransportBuilderProcessor {

    @BuildStep()
    @Consume(AmazonHttpClientsCheckedBuildItem.class)
    void setupAwsCrtSyncTransport(
            List<AmazonClientExtensionBuildItem> extensions,
            List<RequireAmazonClientTransportBuilderBuildItem> amazonClients,
            ServiceRegistrar registrar,
            BuildProducer<AmazonClientSyncTransportBuildItem> syncTransports) {

        extensions.forEach(extension -> createAwsCrtSyncTransportBuilder(
                extension.getConfigName(),
                extension.getConfigPrefix(),
                amazonClients,
                registrar,
                extension.getBuildSyncConfig(),
                syncTransports));
    }

    @BuildStep()
    @Consume(AmazonHttpClientsCheckedBuildItem.class)
    void setupAwsCrtAsyncTransport(
            List<AmazonClientExtensionBuildItem> extensions,
            List<RequireAmazonClientTransportBuilderBuildItem> amazonClients,
            ServiceRegistrar registrar,
            BuildProducer<AmazonClientAsyncTransportBuildItem> asyncTransports) {

        extensions.forEach(extension -> createAwsCrtAsyncTransportBuilder(
                extension.getConfigName(),
                extension.getConfigPrefix(),
                amazonClients,
                registrar,
                extension.getBuildAsyncConfig(),
                asyncTransports));
    }

    void createAwsCrtSyncTransportBuilder(String configName, String configPrefix,
            List<RequireAmazonClientTransportBuilderBuildItem> amazonClients,
            ServiceRegistrar registrar,
            SyncHttpClientBuildTimeConfig buildSyncConfig,
            BuildProducer<AmazonClientSyncTransportBuildItem> clientSyncTransports) {

        Optional<RequireAmazonClientTransportBuilderBuildItem> matchingClientBuildItem = amazonClients.stream()
                .filter(c -> c.getAwsClientName().equals(configName))
                .findAny();

        matchingClientBuildItem.ifPresent(client -> {
            if (!client.getSyncClassName().isPresent()) {
                return;
            }
            if (buildSyncConfig.type() != SyncHttpClientBuildTimeConfig.SyncClientType.AWS_CRT) {
                return;
            }

            registrar.forService(AmazonClientSyncTransport.class, configName)
                    .atPhase(Phase.DATA)
                    .require(AmazonClientFactory.class, configName)
                    .onStart((ctx, factory) -> {
                        var configurator = new AmazonClientAwsCrtTransportConfigurator();
                        var config = factory.getSyncClientConfig();
                        return new AmazonClientSyncTransport(configurator.configureSync(configPrefix, config),
                                () -> configurator.configureSyncWithDedicatedEventLoop(configPrefix, config));
                    });

            clientSyncTransports.produce(
                    new AmazonClientSyncTransportBuildItem(
                            client.getAwsClientName(),
                            client.getSyncClassName().get()));
        });
    }

    void createAwsCrtAsyncTransportBuilder(
            String configName,
            String configPrefix,
            List<RequireAmazonClientTransportBuilderBuildItem> amazonClients,
            ServiceRegistrar registrar,
            AsyncHttpClientBuildTimeConfig buildAsyncConfig,
            BuildProducer<AmazonClientAsyncTransportBuildItem> clientAsyncTransports) {

        Optional<RequireAmazonClientTransportBuilderBuildItem> matchingClientBuildItem = amazonClients.stream()
                .filter(c -> c.getAwsClientName().equals(configName))
                .findAny();

        matchingClientBuildItem.ifPresent(client -> {
            if (!client.getAsyncClassName().isPresent()) {
                return;
            }
            if (buildAsyncConfig.type() != AsyncHttpClientBuildTimeConfig.AsyncClientType.AWS_CRT) {
                return;
            }

            registrar.forService(AmazonClientAsyncTransport.class, configName)
                    .atPhase(Phase.DATA)
                    .require(AmazonClientFactory.class, configName)
                    .onStart((ctx, factory) -> new AmazonClientAsyncTransport(new AmazonClientAwsCrtTransportConfigurator()
                            .configureAsync(configPrefix, factory.getAsyncClientConfig())));

            clientAsyncTransports.produce(
                    new AmazonClientAsyncTransportBuildItem(
                            client.getAwsClientName(),
                            client.getAsyncClassName().get()));
        });
    }
}
