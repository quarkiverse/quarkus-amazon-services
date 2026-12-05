package io.quarkiverse.amazon.sqs.deployment;

import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.telemetryBuilder;

import java.util.List;

import io.quarkiverse.amazon.common.deployment.AmazonClientBuilderBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientBuilderOverrideBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonTelemetryBuildItem;
import io.quarkiverse.amazon.sqs.runtime.SqsTelemetryBuilderCreator;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import software.amazon.awssdk.services.sqs.SqsAsyncClientBuilder;
import software.amazon.awssdk.services.sqs.SqsClientBuilder;

public class SqsOtelProcessor {
    @BuildStep
    void wrapClientBuilders(List<AmazonClientBuilderBuildItem> clientBuilders,
            List<RequireAmazonTelemetryBuildItem> amazonRequireTelemtryClients,
            BuildProducer<SyntheticBeanBuildItem> syntheticBeans,
            BuildProducer<AmazonClientBuilderOverrideBuildItem> overrides) {

        boolean addOpenTelemetry = amazonRequireTelemtryClients
                .stream()
                .anyMatch(c -> "sqs".equals(c.getConfigName()));

        if (!addOpenTelemetry) {
            return;
        }

        for (AmazonClientBuilderBuildItem clientBuilder : clientBuilders) {
            if (clientBuilder.getBuilderClass().equals(SqsClientBuilder.class)
                    || clientBuilder.getBuilderClass().equals(SqsAsyncClientBuilder.class)) {
                syntheticBeans.produce(telemetryBuilder(clientBuilder, SqsTelemetryBuilderCreator.class).done());

                overrides.produce(new AmazonClientBuilderOverrideBuildItem(
                        clientBuilder.getBuilderClass(),
                        clientBuilder.getClientName()));
            }
        }
    }
}
