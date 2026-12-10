package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.s3.encryption.deployment.S3EncryptionClientProcessor.hasUnconditionalMaterials;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.config.Config;
import org.eclipse.microprofile.config.ConfigProvider;

import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsClientTarget;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.GlobalDevServicesBuildTimeConfig;
import io.quarkiverse.amazon.devservices.kms.RequireKmsDevServicesBuildItem;
import io.quarkiverse.amazon.devservices.s3.RequireS3DevServicesBuildItem;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionDevServicesConfig;
import io.quarkus.arc.deployment.BeanRegistrationPhaseBuildItem;
import io.quarkus.deployment.IsDevServicesSupportedByLaunchMode;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.dev.devservices.DevServicesConfig;
import io.quarkus.runtime.configuration.ConfigurationException;
import software.amazon.encryption.s3.S3EncryptionClient;

public class S3EncryptionDevServicesProcessor {
    private static final String ENCRYPTION = "quarkus.s3-encryption";
    private static final String AWS = "quarkus.aws";
    private static final String ENDPOINT = "endpoint-override";
    private static final String KMS_ENDPOINT = "kms-endpoint-override";
    private static final String KMS_KEY = "kms-key-id";

    @BuildStep(onlyIf = { IsDevServicesSupportedByLaunchMode.class, DevServicesConfig.Enabled.class })
    void requirements(List<S3EncryptionClientAssemblyBuildItem> clients,
            S3EncryptionDevServicesConfig config, GlobalDevServicesBuildTimeConfig global,
            BeanRegistrationPhaseBuildItem beans, BuildProducer<RequireS3DevServicesBuildItem> s3,
            BuildProducer<RequireKmsDevServicesBuildItem> kms) {
        var provisioning = config.devservices();
        if (clients.isEmpty() || !provisioning.enabled().or(global::enabled).orElse(true)) {
            return;
        }
        var properties = ConfigProvider.getConfig();
        var backend = provisioning.provider().orElseGet(global::provider);
        String backendName = backend.name().toLowerCase(Locale.ROOT).replace('_', '-');
        if (!properties.getOptionalValue(AWS + ".devservices." + backendName + ".enabled",
                Boolean.class).orElse(true)) {
            return;
        }
        var configuredAliases = provisioning.keyAliases().orElse(List.of());
        var localS3 = new LinkedHashSet<String>();
        var localKms = new LinkedHashSet<String>();
        for (var client : clients) {
            var dependencies = client.dependencies;
            boolean sync = client.clientType == S3EncryptionClient.class;
            String name = client.name;
            String prefix = ENCRYPTION;
            if (!ClientUtil.isDefaultClient(name)) {
                prefix = namedPrefix(ENCRYPTION, name);
                if (name.indexOf('.') < 0) {
                    prefix = DevServicesAwsClientTarget.configuredPrefix(properties, prefix, ENCRYPTION + "." + name);
                }
            }
            boolean noS3Endpoint = s3Endpoint(properties, name).isEmpty();
            if (noS3Endpoint && (dependencies.s3Async().isEmpty() || (sync && dependencies.s3().isEmpty()))
                    && localS3.add(name)) {
                s3.produce(new RequireS3DevServicesBuildItem(provisioning, provisioning.buckets(),
                        new DevServicesAwsClientTarget(prefix + ".devservices.s3", ENCRYPTION, Map.of())));
            }
            // Do not wrap data written to remote S3 with an emulator key unless the app opts in.
            boolean borrowsS3 = dependencies.s3Async().isPresent() || (sync && dependencies.s3().isPresent());
            if ((configuredAliases.isEmpty()
                    && (!noS3Endpoint || borrowsS3))
                    || dependencies.kms().isPresent()
                    || namedProperty(properties, ENCRYPTION, name, KMS_ENDPOINT)
                            .or(() -> property(properties, ENCRYPTION, KMS_ENDPOINT)).isPresent()) {
                continue;
            }
            var key = namedProperty(properties, ENCRYPTION, name, KMS_KEY);
            if (key.isEmpty() && !ClientUtil.isDefaultClient(name) && hasUnconditionalMaterials(name, beans)) {
                continue;
            }
            if (key.isEmpty()) {
                key = property(properties, ENCRYPTION, KMS_KEY);
            }
            if (key.isEmpty() && hasUnconditionalMaterials(ClientUtil.DEFAULT_CLIENT_NAME, beans)) {
                continue;
            }
            var selected = key.or(() -> configuredAliases.stream().findFirst());
            if (selected.isEmpty() || !localKms.add(name)) {
                continue;
            }
            String alias = selected.get();
            var aliases = new LinkedHashSet<>(configuredAliases);
            if (aliases.stream().anyMatch(value -> !isAlias(value))) {
                throw new ConfigurationException(ENCRYPTION + ".devservices.key-aliases must contain only alias/... keys.");
            }
            if (!isAlias(alias)) {
                throw new ConfigurationException(prefix + "." + KMS_KEY
                        + ": KMS Dev Services can provision only alias/... keys. "
                        + "For a key ID or ARN, set " + prefix + "." + KMS_ENDPOINT + " or " + prefix + ".kms-client-name.");
            }
            aliases.add(alias);
            String target = prefix + ".devservices.kms";
            var defaults = new HashMap<String, String>();
            if (key.isEmpty()) {
                defaults.put(target + ".key-alias", alias);
            }
            if (!configuredAliases.isEmpty()) {
                defaults.put(target + ".allow-remote-s3", "true");
            }
            kms.produce(new RequireKmsDevServicesBuildItem(provisioning, aliases,
                    new DevServicesAwsClientTarget(target, ENCRYPTION, defaults)));
        }
    }

    private static boolean isAlias(String key) {
        return key.startsWith("alias/") && key.length() > "alias/".length();
    }

    private static Optional<String> s3Endpoint(Config properties, String name) {
        return namedProperty(properties, ENCRYPTION, name, ENDPOINT)
                .or(() -> namedProperty(properties, AWS, name, ENDPOINT))
                .or(() -> property(properties, ENCRYPTION, ENDPOINT))
                .or(() -> property(properties, AWS, ENDPOINT));
    }

    private static Optional<String> namedProperty(Config properties, String root, String name, String key) {
        if (ClientUtil.isDefaultClient(name)) {
            return Optional.empty();
        }
        var quoted = property(properties, namedPrefix(root, name), key);
        return name.indexOf('.') >= 0 ? quoted : quoted.or(() -> property(properties, root + "." + name, key));
    }

    private static String namedPrefix(String root, String name) {
        return root + ".\"" + name + '"';
    }

    private static Optional<String> property(Config properties, String prefix, String key) {
        return properties.getOptionalValue(prefix + "." + key, String.class);
    }
}
