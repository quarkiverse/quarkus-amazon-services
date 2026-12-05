package io.quarkiverse.amazon.bedrockruntime.deployment;

import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.telemetryBuilder;

import java.util.List;

import io.quarkiverse.amazon.bedrockruntime.runtime.BedrockRuntimeTelemetryBuilderCreator;
import io.quarkiverse.amazon.common.deployment.AmazonClientBuilderBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientBuilderOverrideBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonTelemetryBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeAsyncClientBuilder;

public class BedrockRuntimeOtelProcessor {
    @BuildStep
    void wrapClientBuilders(List<AmazonClientBuilderBuildItem> clientBuilders,
            List<RequireAmazonTelemetryBuildItem> amazonRequireTelemtryClients,
            BuildProducer<SyntheticBeanBuildItem> syntheticBeans,
            BuildProducer<AmazonClientBuilderOverrideBuildItem> overrides) {

        boolean addOpenTelemetry = amazonRequireTelemtryClients
                .stream()
                .anyMatch(c -> "bedrockruntime".equals(c.getConfigName()));

        if (!addOpenTelemetry) {
            return;
        }

        for (AmazonClientBuilderBuildItem clientBuilder : clientBuilders) {
            if (clientBuilder.getBuilderClass().equals(BedrockRuntimeAsyncClientBuilder.class)) {
                syntheticBeans.produce(telemetryBuilder(clientBuilder, BedrockRuntimeTelemetryBuilderCreator.class).done());

                overrides.produce(new AmazonClientBuilderOverrideBuildItem(
                        clientBuilder.getBuilderClass(),
                        clientBuilder.getClientName()));
            }
        }
    }
}
