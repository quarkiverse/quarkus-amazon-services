package io.quarkiverse.amazon.sdk.deployment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;

import io.quarkiverse.amazon.common.deployment.AmazonClientRequirementBuildItem;
import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsStackProviderBuildItem;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.DevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig.AwsStack;
import io.quarkiverse.amazon.sdk.runtime.AmazonSdkBuildTimeConfig;
import io.quarkiverse.amazon.sdk.runtime.AmazonSdkDevServicesRuntimeConfig;
import io.quarkus.deployment.IsDevServicesSupportedByLaunchMode;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.annotations.BuildSteps;

@BuildSteps(onlyIf = IsDevServicesSupportedByLaunchMode.class)
public class AmazonSdkDevServicesProcessor {
    @BuildStep
    void setup(List<AmazonSdkServiceBuildItem> services, List<AmazonClientRequirementBuildItem> requirements,
            AmazonSdkBuildTimeConfig config, GlobalDevServicesBuildTimeConfig globalConfig,
            BuildProducer<DevServicesAwsStackProviderBuildItem> providers) {
        if (!globalConfig.enabled().orElse(true)) {
            return;
        }
        for (AmazonSdkServiceBuildItem service : services) {
            List<String> clients = requirements.stream()
                    .filter(i -> i.getClassName().equals(service.syncClient) || i.getClassName().equals(service.asyncClient))
                    .map(AmazonClientRequirementBuildItem::getName).distinct().sorted().toList();
            providers(service.service, clients, config, globalConfig, ConfigProvider.getConfig()).forEach(providers::produce);
        }
    }

    static List<DevServicesAwsStackProviderBuildItem> providers(String service, List<String> clients,
            AmazonSdkBuildTimeConfig config, GlobalDevServicesBuildTimeConfig globalConfig, Config properties) {
        AwsStack defaultProvider = globalConfig.provider();
        Map<AwsStack, List<String>> groups = clients.stream().collect(Collectors.groupingBy(name -> {
            var named = config.clients().get(name);
            return named == null ? defaultProvider : named.devservices().provider().orElse(defaultProvider);
        }));
        List<DevServicesAwsStackProviderBuildItem> result = new ArrayList<>();
        groups.forEach((stack, names) -> {
            // The shared quarkus.aws.devservices settings are generic clients' own: stacks already apply their properties.
            var settings = new StackSettings(globalConfig.enabled(), Map.of(), Optional.of(stack));
            var request = provider(service, names, settings, properties);
            if (request != null) {
                result.add(request);
            }
        });
        return result;
    }

    record StackSettings(Optional<Boolean> enabled, Map<String, String> containerProperties,
            Optional<AwsStack> provider) implements DevServicesBuildTimeConfig {
    }

    static DevServicesAwsStackProviderBuildItem provider(String service, List<String> clients,
            DevServicesBuildTimeConfig settings, Config config) {
        List<String> localClients = clients.stream()
                .filter(name -> prefixes(name).stream()
                        .noneMatch(p -> config.getOptionalValue(p + ".endpoint-override", String.class).isPresent()))
                .toList();
        if (localClients.isEmpty() || !settings.enabled().orElse(true)) {
            return null;
        }
        return new DevServicesAwsStackProviderBuildItem(service, settings, (ignored, stack) -> {
        }, stack -> {
            Map<String, String> defaults = new HashMap<>();
            for (String name : localClients) {
                // Scope defaults to the generic SDK client.
                String target = AmazonSdkDevServicesRuntimeConfig.clientPrefix(name);
                defaults.put(target + ".endpoint-override", stack.getEndpoint().toString());
                defaults.put(target + ".region", stack.getRegion());
                defaults.put(target + ".credentials.type", "static");
                defaults.put(target + ".credentials.static-provider.access-key-id", stack.getAccessKey());
                defaults.put(target + ".credentials.static-provider.secret-access-key", stack.getSecretKey());
            }
            return defaults;
        });
    }

    private static List<String> prefixes(String name) {
        List<String> prefixes = new ArrayList<>();
        if (!ClientUtil.isDefaultClient(name)) {
            if (name.indexOf('.') < 0) {
                prefixes.add("quarkus.aws." + name);
            }
            prefixes.add("quarkus.aws.\"" + name + '"');
        }
        prefixes.add("quarkus.aws");
        return prefixes;
    }

}
