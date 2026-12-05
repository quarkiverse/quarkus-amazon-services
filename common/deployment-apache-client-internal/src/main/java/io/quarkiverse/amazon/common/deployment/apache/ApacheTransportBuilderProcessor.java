package io.quarkiverse.amazon.common.deployment.apache;

import java.util.List;
import java.util.Optional;

import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientSyncTransportBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonHttpClientsCheckedBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonClientTransportBuilderBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientApacheTransportConfigurator;
import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonClientSyncTransport;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientBuildTimeConfig;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.Consume;

public class ApacheTransportBuilderProcessor {

    @BuildStep()
    @Consume(AmazonHttpClientsCheckedBuildItem.class)
    void setupApacheSyncTransport(
            List<AmazonClientExtensionBuildItem> extensions,
            List<RequireAmazonClientTransportBuilderBuildItem> amazonClients,
            ServiceRegistrar registrar,
            BuildProducer<AmazonClientSyncTransportBuildItem> syncTransports) {

        extensions.forEach(extension -> createApacheSyncTransportBuilder(
                extension.getConfigName(),
                extension.getConfigPrefix(),
                amazonClients,
                registrar,
                extension.getBuildSyncConfig(),
                syncTransports));
    }

    void createApacheSyncTransportBuilder(String configName, String configPrefix,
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
            if (buildSyncConfig.type() != SyncHttpClientBuildTimeConfig.SyncClientType.APACHE) {
                return;
            }

            registrar.forService(AmazonClientSyncTransport.class, configName)
                    .atPhase(Phase.DATA)
                    .require(AmazonClientFactory.class, configName)
                    .onStart((ctx, factory) -> new AmazonClientSyncTransport(new AmazonClientApacheTransportConfigurator()
                            .configureSync(configPrefix, factory.getSyncClientConfig())));

            clientSyncTransports.produce(
                    new AmazonClientSyncTransportBuildItem(
                            client.getAwsClientName(),
                            client.getSyncClassName().get()));
        });
    }
}
