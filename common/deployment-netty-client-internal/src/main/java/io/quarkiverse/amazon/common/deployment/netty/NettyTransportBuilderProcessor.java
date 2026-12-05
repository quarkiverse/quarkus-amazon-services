package io.quarkiverse.amazon.common.deployment.netty;

import java.util.List;
import java.util.Optional;

import io.quarkiverse.amazon.common.deployment.AmazonClientAsyncTransportBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonHttpClientsCheckedBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonClientTransportBuilderBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientAsyncTransport;
import io.quarkiverse.amazon.common.runtime.AmazonClientFactory;
import io.quarkiverse.amazon.common.runtime.AmazonClientNettyEventLoopGroups;
import io.quarkiverse.amazon.common.runtime.AmazonClientNettyTransportConfigurator;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientBuildTimeConfig;
import io.quarkus.arc.ArcContainer;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.Consume;

public class NettyTransportBuilderProcessor {

    @BuildStep()
    @Consume(AmazonHttpClientsCheckedBuildItem.class)
    void setupNettyAsyncTransport(
            List<AmazonClientExtensionBuildItem> extensions,
            List<RequireAmazonClientTransportBuilderBuildItem> amazonClients,
            ServiceRegistrar registrar,
            BuildProducer<AmazonClientAsyncTransportBuildItem> asyncTransports) {

        // Started before the CDI container so that it stops after it: the groups outlive the clients using them.
        registrar.forService(AmazonClientNettyEventLoopGroups.class)
                .atPhase(Phase.STATIC_INIT)
                .before(ArcContainer.class)
                .onStart(ctx -> {
                    AmazonClientNettyEventLoopGroups eventLoopGroups = new AmazonClientNettyEventLoopGroups();
                    ctx.onStop(eventLoopGroups::shutdown);
                    return eventLoopGroups;
                });

        extensions.forEach(extension -> createNettyAsyncTransportBuilder(
                extension.getConfigName(),
                extension.getConfigPrefix(),
                amazonClients,
                registrar,
                extension.getBuildAsyncConfig(),
                asyncTransports));
    }

    void createNettyAsyncTransportBuilder(String configName, String configPrefix,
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
            if (buildAsyncConfig.type() != AsyncHttpClientBuildTimeConfig.AsyncClientType.NETTY) {
                return;
            }

            registrar.forService(AmazonClientAsyncTransport.class, configName)
                    .atPhase(Phase.DATA)
                    .require(AmazonClientFactory.class, configName)
                    .require(AmazonClientNettyEventLoopGroups.class)
                    .onStart((ctx, factory,
                            eventLoopGroups) -> new AmazonClientAsyncTransport(new AmazonClientNettyTransportConfigurator()
                                    .configureNettyAsync(configPrefix, factory.getAsyncClientConfig(), eventLoopGroups)));

            clientAsyncTransports.produce(
                    new AmazonClientAsyncTransportBuildItem(
                            client.getAwsClientName(),
                            client.getAsyncClassName().get()));
        });
    }

}
