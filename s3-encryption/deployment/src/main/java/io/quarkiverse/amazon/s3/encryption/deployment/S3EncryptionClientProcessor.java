package io.quarkiverse.amazon.s3.encryption.deployment;

import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.injectionPointAnnotationsBuilder;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.injectionPointAnnotationsClient;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.namedBuilder;
import static io.quarkiverse.amazon.common.deployment.ClientDeploymentUtil.namedClient;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;

import jakarta.enterprise.context.Dependent;
import jakarta.inject.Singleton;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;
import org.jboss.jandex.ParameterizedType;

import io.opentelemetry.instrumentation.awssdk.v2_2.AwsSdkTelemetry;
import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientRequirementBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonClientInjectionBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonClientTransportBuilderBuildItem;
import io.quarkiverse.amazon.common.runtime.AmazonClientAsyncTransport;
import io.quarkiverse.amazon.common.runtime.AmazonClientSyncTransport;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.SdkAutoCloseableDestroyer;
import io.quarkiverse.amazon.s3.deployment.S3CrtProcessor.IsAmazonCrtS3ClientPresent;
import io.quarkiverse.amazon.s3.encryption.S3Encryption;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionBuildTimeConfig;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionBuilderCreator;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionClientCreator;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionClientFactory;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionConfig;
import io.quarkiverse.amazon.s3.encryption.runtime.TelemetryS3EncryptionBuilderCreator;
import io.quarkiverse.amazon.s3.runtime.S3ClientRoute;
import io.quarkus.arc.deployment.BeanRegistrationPhaseBuildItem;
import io.quarkus.arc.deployment.LookupConditionsProcessor;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.processor.DotNames;
import io.quarkus.core.Phase;
import io.quarkus.core.deployment.service.ServiceRegistrar;
import io.quarkus.deployment.Capabilities;
import io.quarkus.deployment.Capability;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.runtime.configuration.ConfigurationException;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;
import software.amazon.encryption.s3.materials.CryptographicMaterialsManager;
import software.amazon.encryption.s3.materials.Keyring;

public class S3EncryptionClientProcessor {
    private static final String CONFIG = "s3-encryption";
    private static final DotName SYNC = DotName.createSimple(S3EncryptionClient.class);
    private static final DotName ASYNC = DotName.createSimple(S3AsyncEncryptionClient.class);
    private static final DotName ENCRYPTION = DotName.createSimple(S3Encryption.class);
    private static final DotName S3_ROUTE = DotName.createSimple(S3ClientRoute.class);
    private static final Set<DotName> MATERIAL_TYPES = Set.of(DotName.createSimple(Keyring.class),
            DotName.createSimple(CryptographicMaterialsManager.class));

    private record ClientKey(Class<?> type, String name, boolean crt) {
    }

    S3EncryptionBuildTimeConfig buildConfig;

    @BuildStep
    void discoverClient(List<RequireAmazonClientInjectionBuildItem> injections,
            BuildProducer<S3EncryptionClientAssemblyBuildItem> clients,
            BuildProducer<AmazonClientRequirementBuildItem> underlying) {
        var discovered = new HashSet<ClientKey>();
        for (var injection : injections) {
            DotName requestedType = injection.getClassName();
            Class<?> clientType;
            if (SYNC.equals(requestedType)) {
                clientType = S3EncryptionClient.class;
            } else if (ASYNC.equals(requestedType)) {
                clientType = S3AsyncEncryptionClient.class;
            } else {
                continue;
            }
            var route = injectionRoute(injection);
            boolean crt = route.map(a -> a.value("crt").asBoolean()).orElse(false);
            String name = route.map(a -> a.value().asString()).orElse(injection.getName());
            if (!discovered.add(new ClientKey(clientType, name, crt))) {
                continue;
            }
            var client = new S3EncryptionClientAssemblyBuildItem(name, clientType, crt, buildConfig);
            var options = client.dependencies;
            String prefix = ClientUtil.isDefaultClient(name) ? "quarkus." + CONFIG : "quarkus." + CONFIG + ".\"" + name + '"';
            if (crt && options.s3Async().isPresent()) {
                throw new ConfigurationException("@S3Crt cannot be combined with " + prefix
                        + ".s3-async-client-name (including "
                        + "an inherited value). Remove the reference to create an internal CRT client, or remove @S3Crt to borrow a client.");
            }
            if (clientType == S3AsyncEncryptionClient.class && options.multipart() && !crt) {
                String multipartPrefix = buildConfig.encryption().containsKey(name)
                        && buildConfig.clientsFor(name).multipartPutObject().isPresent() ? prefix : "quarkus." + CONFIG;
                throw new ConfigurationException(multipartPrefix + ".multipart-put-object for the async encryption client "
                        + "requires @S3Crt; a CRT HTTP transport is not a dedicated S3 CRT client");
            }
            if (crt && !new IsAmazonCrtS3ClientPresent().getAsBoolean()) {
                throw new ConfigurationException("S3 encryption with @S3Crt requires "
                        + "io.quarkiverse.amazonservices:quarkus-amazon-crt");
            }
            clients.produce(client);
            if (clientType == S3EncryptionClient.class) {
                options.s3().ifPresent(value -> underlying.produce(new AmazonClientRequirementBuildItem(
                        DotName.createSimple(S3Client.class), value)));
            }
            options.s3Async().ifPresent(value -> underlying.produce(new AmazonClientRequirementBuildItem(
                    DotName.createSimple(S3AsyncClient.class), value)));
            options.kms().ifPresent(value -> underlying.produce(new AmazonClientRequirementBuildItem(
                    DotName.createSimple(KmsClient.class), value)));
        }
    }

    private static Optional<AnnotationInstance> injectionRoute(RequireAmazonClientInjectionBuildItem injection) {
        return injection.getQualifiers().stream()
                .filter(a -> S3_ROUTE.equals(a.name()))
                .filter(a -> a.value("variant") != null && ENCRYPTION.toString().equals(a.value("variant").asString()))
                .findFirst();
    }

    @BuildStep
    void setupClient(List<S3EncryptionClientAssemblyBuildItem> clients, List<AmazonClientExtensionBuildItem> extensions,
            BeanRegistrationPhaseBuildItem beans,
            BuildProducer<RequireAmazonClientTransportBuilderBuildItem> requirements) {
        // A runtime key ID can override CDI materials inherited from the default client.
        boolean syncTransport = clients.stream()
                .anyMatch(c -> (c.clientType == S3EncryptionClient.class && c.dependencies.s3().isEmpty())
                        || (c.dependencies.kms().isEmpty() && !hasUnconditionalMaterials(c.name, beans)));
        boolean asyncTransport = clients.stream()
                .anyMatch(c -> c.dependencies.s3Async().isEmpty() && !c.dependencies.crt());
        if (syncTransport || asyncTransport) {
            var extension = encryptionExtension(extensions);
            requirements.produce(new RequireAmazonClientTransportBuilderBuildItem(
                    syncTransport ? Optional.of(SYNC) : Optional.empty(),
                    asyncTransport ? Optional.of(ASYNC) : Optional.empty(),
                    extension.getConfigName(), extension.getHasSdkBuildTimeConfig().sdk(), extension.getBuildSyncConfig(),
                    extension.getBuildAsyncConfig()));
        }
    }

    private static AmazonClientExtensionBuildItem encryptionExtension(List<AmazonClientExtensionBuildItem> extensions) {
        return extensions.stream().filter(extension -> CONFIG.equals(extension.getConfigName())).findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing client extension declaration for " + CONFIG));
    }

    static boolean hasUnconditionalMaterials(String name, BeanRegistrationPhaseBuildItem beans) {
        return !beans.getContext().beans()
                .matchBeanTypes(beanTypes -> beanTypes.stream().anyMatch(t -> MATERIAL_TYPES.contains(t.name())))
                .filter(bean -> ClientUtil.isDefaultClient(name)
                        ? bean.getQualifier(DotNames.DEFAULT).isPresent()
                        : bean.getQualifier(DotName.createSimple(AmazonClient.class))
                                .filter(a -> name.equals(a.value().asString())).isPresent())
                .filter(bean -> bean.getTarget().filter(target -> !hasLookupCondition(target)).isPresent()
                        && bean.getStereotypes().stream().noneMatch(stereotype -> hasLookupCondition(stereotype.getTarget())))
                .isEmpty();
    }

    private static boolean hasLookupCondition(AnnotationTarget target) {
        return target == null || target.declaredAnnotations().stream()
                .anyMatch(annotation -> LookupConditionsProcessor.LOOKUP_BEAN_ANNOTATIONS.contains(annotation.name()));
    }

    @BuildStep
    void create(List<S3EncryptionClientAssemblyBuildItem> clients, List<AmazonClientExtensionBuildItem> extensions,
            ServiceRegistrar registrar,
            BuildProducer<SyntheticBeanBuildItem> beans,
            Capabilities capabilities) {
        if (clients.isEmpty()) {
            return;
        }
        var sdkConfig = encryptionExtension(extensions).getHasSdkBuildTimeConfig().sdk();
        var interceptors = List.copyOf(sdkConfig.interceptors()
                .orElse(List.of()));
        boolean telemetry = sdkConfig.telemetry()
                .orElse(capabilities.isPresent(Capability.OPENTELEMETRY_TRACER));
        var service = registrar.forService(S3EncryptionClientFactory.class)
                .atPhase(Phase.DATA)
                .require(S3EncryptionConfig.class)
                .require(AmazonSdkConfig.class)
                .request(AmazonClientSyncTransport.class, CONFIG)
                .require(ScheduledExecutorService.class)
                .request(AmazonClientAsyncTransport.class, CONFIG);
        if (capabilities.isPresent(Capability.VERTX)) {
            service.onStart((ctx, config, aws, sync, executor,
                    async) -> new S3EncryptionClientFactory(config, aws, sync.orElse(null), async.orElse(null), executor,
                            interceptors)
                            .withVertxContext());
        } else {
            service.onStart((ctx, config, aws, sync, executor, async) -> new S3EncryptionClientFactory(config, aws,
                    sync.orElse(null), async.orElse(null), executor, interceptors));
        }
        beans.produce(SyntheticBeanBuildItem.configure(S3EncryptionClientFactory.class)
                .scope(Singleton.class)
                .unremovable()
                .setRuntimeInit()
                .serviceValue(S3EncryptionClientFactory.class)
                .destroyer(SdkAutoCloseableDestroyer.class)
                .done());
        var any = AnnotationInstance.builder(DotNames.ANY).build();
        for (var client : clients) {
            boolean sync = client.clientType == S3EncryptionClient.class;
            Class<?> builder = sync ? S3EncryptionClient.Builder.class : S3AsyncEncryptionClient.Builder.class;
            Class<?> sdk = sync ? S3Client.class : S3AsyncClient.class;
            var options = client.dependencies;
            var route = encryptionRoute(client.name, options.crt());
            var builderQualifiers = options.crt() ? new AnnotationInstance[] { route }
                    : injectionPointAnnotationsBuilder(client.name);
            var clientQualifiers = new AnnotationInstance[] { route };
            var builderBean = SyntheticBeanBuildItem.configure(builder)
                    // shortcut: long-lived builder consumers only; extension-owned clients are closed at shutdown.
                    .scope(Dependent.class)
                    .setRuntimeInit()
                    .unremovable()
                    .reserve(true)
                    .priority(0)
                    .creator(telemetry ? TelemetryS3EncryptionBuilderCreator.class : S3EncryptionBuilderCreator.class)
                    .param("name", client.name)
                    .param("clientType", client.clientType)
                    .param("crt", options.crt())
                    .param("multipart", options.multipart())
                    .addInjectionPoint(ClassType.create(S3EncryptionClientFactory.class))
                    .addInjectionPoint(ParameterizedType.create(DotNames.INSTANCE, ClassType.create(Keyring.class)), any)
                    .addInjectionPoint(ParameterizedType.create(DotNames.INSTANCE,
                            ClassType.create(CryptographicMaterialsManager.class)), any);
            if (options.crt()) {
                builderBean.addQualifier(route);
            } else {
                namedBuilder(builderBean, client.name);
            }
            if (telemetry) {
                builderBean.addInjectionPoint(ClassType.create(AwsSdkTelemetry.class));
            }
            if (client.clientType == S3EncryptionClient.class) {
                borrow(builderBean, S3Client.class, "s3", options.s3());
            }
            borrow(builderBean, S3AsyncClient.class, "s3Async", options.s3Async());
            borrow(builderBean, KmsClient.class, "kms", options.kms());
            beans.produce(builderBean.done());
            // Do not call encryption.close(): upstream would also close borrowed CDI clients.
            var wrapper = SyntheticBeanBuildItem.configure(client.clientType)
                    .addQualifier(S3Encryption.class)
                    .addQualifier(route)
                    .scope(Singleton.class)
                    .unremovable()
                    .reserve(true)
                    .priority(0)
                    .creator(S3EncryptionClientCreator.class)
                    .param("type", builder)
                    .param("qualifiers", builderQualifiers)
                    .param("build", true)
                    .addInjectionPoint(ClassType.create(builder), builderQualifiers);
            if (!options.crt()) {
                namedClient(wrapper, client.name);
            }
            beans.produce(wrapper.done());
            beans.produce(SyntheticBeanBuildItem.configure(sdk)
                    .scope(Singleton.class)
                    .unremovable()
                    .reserve(true)
                    .priority(options.crt() ? -4 : -3)
                    .addQualifier(S3Encryption.class)
                    .addQualifier(route)
                    .creator(S3EncryptionClientCreator.class)
                    .param("type", client.clientType)
                    .param("qualifiers", clientQualifiers)
                    .addInjectionPoint(ClassType.create(client.clientType), clientQualifiers)
                    .done());
        }
    }

    private static AnnotationInstance encryptionRoute(String name, boolean crt) {
        return AnnotationInstance.builder(S3ClientRoute.class)
                .add("value", name)
                .add("crt", crt)
                .add("variant", ENCRYPTION.toString())
                .build();
    }

    private static void borrow(SyntheticBeanBuildItem.ExtendedBeanConfigurator builder, Class<?> type, String key,
            Optional<String> name) {
        name.ifPresent(value -> {
            var qualifiers = new ArrayList<>(List.of(injectionPointAnnotationsClient(value)));
            if (type == S3AsyncClient.class) {
                if (ClientUtil.isDefaultClient(value)) {
                    qualifiers.add(AnnotationInstance.builder(DotNames.DEFAULT).build());
                }
                qualifiers.add(AnnotationInstance.builder(S3ClientRoute.class).add("value", value).add("crt", false).build());
            }
            var declared = qualifiers.toArray(AnnotationInstance[]::new);
            builder.param(key, declared).addInjectionPoint(ClassType.create(type), declared);
        });
    }

}
