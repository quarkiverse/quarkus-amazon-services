package io.quarkiverse.amazon.s3.encryption.runtime;

import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ScheduledExecutorService;
import java.util.function.Consumer;
import java.util.function.Function;

import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Instance;

import io.quarkiverse.amazon.common.AmazonClient.AmazonClientLiteral;
import io.quarkiverse.amazon.common.runtime.AmazonClientAsyncTransport;
import io.quarkiverse.amazon.common.runtime.AmazonClientBuilderConfigurator;
import io.quarkiverse.amazon.common.runtime.AmazonClientConfigurator;
import io.quarkiverse.amazon.common.runtime.AmazonClientSyncTransport;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.ResolvedClientConfig;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionConfig.Connection;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionConfig.LocalKms;
import io.quarkiverse.amazon.s3.encryption.runtime.S3EncryptionConfig.LocalServices;
import io.quarkiverse.amazon.s3.runtime.S3ClientFactory;
import io.quarkiverse.amazon.s3.runtime.S3CrtClientFactory;
import io.quarkus.runtime.configuration.ConfigurationException;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3AsyncClientBuilder;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.S3CrtAsyncClientBuilder;
import software.amazon.awssdk.utils.SdkAutoCloseable;
import software.amazon.awssdk.utils.Validate;
import software.amazon.encryption.s3.materials.CryptographicMaterialsManager;
import software.amazon.encryption.s3.materials.Keyring;
import software.amazon.encryption.s3.materials.KmsKeyring;

/** Builds only extension-owned underlying clients; borrowed CDI clients remain untouched. */
public class S3EncryptionClientFactory implements SdkAutoCloseable {
    private final S3EncryptionConfig config;
    private final AmazonSdkConfig global;
    private final AmazonClientSyncTransport syncTransport;
    private final AmazonClientAsyncTransport asyncTransport;
    private final ScheduledExecutorService executor;
    private final List<String> interceptors;
    private final S3ClientFactory s3Factory;
    private final S3CrtClientFactory crtFactory;
    private final List<SdkAutoCloseable> owned = new ArrayList<>();
    private Consumer<AwsClientBuilder<?, ?>> propagateContext = builder -> {
    };
    private Consumer<S3CrtAsyncClientBuilder> propagateCrtContext = builder -> {
    };

    public S3EncryptionClientFactory(S3EncryptionConfig config, AmazonSdkConfig global,
            AmazonClientSyncTransport syncTransport, AmazonClientAsyncTransport asyncTransport,
            ScheduledExecutorService executor, List<String> interceptors) {
        this.config = config;
        this.global = global;
        this.syncTransport = syncTransport;
        this.asyncTransport = asyncTransport;
        this.executor = executor;
        this.interceptors = interceptors;
        this.s3Factory = new S3ClientFactory(config, global) {
            @Override
            protected S3Configuration.Builder s3ConfigurationBuilder(String name) {
                var builder = super.s3ConfigurationBuilder(name);
                localS3(name).ifPresent(connection -> builder.pathStyleAccessEnabled(pathStyle(name)));
                return builder;
            }
        };
        this.crtFactory = new S3CrtClientFactory(config, global);
    }

    /** Only called by a service registered when Vert.x is present. */
    public S3EncryptionClientFactory withVertxContext() {
        var asyncConfig = s3Factory.getAsyncClientConfig();
        propagateContext = builder -> AmazonClientBuilderConfigurator.propagateVertxContext(builder, asyncConfig);
        propagateCrtContext = crtFactory::propagateVertxContext;
        return this;
    }

    public S3Client sync(String name, ExecutionInterceptor telemetry) {
        var builder = (S3ClientBuilder) s3Factory.getSyncBuilder(name);
        configure(AmazonClientBuilderConfigurator.createSyncBuilder(builder, syncTransport.builder()), name, telemetry);
        localS3(name).ifPresent(connection -> {
            builder.endpointOverride(connection.endpointOverride().orElseThrow()).region(connection.region().orElseThrow())
                    .credentialsProvider(localCredentials(connection));
        });
        return own(builder.build());
    }

    public S3AsyncClient async(String name, boolean crt, ExecutionInterceptor telemetry) {
        if (crt) {
            var builder = crtFactory.setExecutor(crtFactory.getCrtAsyncClientBuilder("s3-encryption", name), executor);
            localS3(name).ifPresent(connection -> builder.endpointOverride(connection.endpointOverride().orElseThrow())
                    .region(connection.region().orElseThrow()).credentialsProvider(localCredentials(connection))
                    .forcePathStyle(pathStyle(name)));
            propagateCrtContext.accept(builder);
            return own(builder.build());
        }
        var builder = (S3AsyncClientBuilder) s3Factory.getAsyncBuilder(name);
        configure(AmazonClientBuilderConfigurator.createAsyncBuilder(builder, asyncTransport.builder(), executor,
                s3Factory.getAsyncClientConfig()), name, telemetry);
        propagateContext.accept(builder);
        localS3(name).ifPresent(connection -> builder.endpointOverride(connection.endpointOverride().orElseThrow())
                .region(connection.region().orElseThrow()).credentialsProvider(localCredentials(connection)));
        return own(builder.build());
    }

    private void configure(AwsClientBuilder<?, ?> builder, String name, ExecutionInterceptor telemetry) {
        AmazonClientConfigurator.configure(builder, config, global, interceptors, executor, "s3-encryption", name);
        addTelemetry(builder, telemetry);
    }

    private boolean pathStyle(String name) {
        return config.s3ConfigFor(name).pathStyleAccess()
                .or(config.s3ConfigFor(ClientUtil.DEFAULT_CLIENT_NAME)::pathStyleAccess).orElse(true);
    }

    private Optional<Connection> localS3(String name) {
        if (ResolvedClientConfig.dedicated(config, global, "s3-encryption", name).sdk().endpointOverride().isPresent()) {
            return Optional.empty();
        }
        return local(name, LocalServices::s3);
    }

    private <T extends Connection> Optional<T> local(String name, Function<LocalServices, T> service) {
        var client = config.encryption().get(name);
        if (client == null) {
            return Optional.empty();
        }
        var connection = service.apply(client.devservices());
        if (connection.endpointOverride().isEmpty() && connection.region().isEmpty()
                && connection.accessKey().isEmpty() && connection.secretKey().isEmpty()) {
            return Optional.empty();
        }
        if (connection.endpointOverride().isEmpty() || connection.region().isEmpty()
                || connection.accessKey().isEmpty() || connection.secretKey().isEmpty()) {
            throw new ConfigurationException("Incomplete internal S3 encryption Dev Services connection");
        }
        return Optional.of(connection);
    }

    private static StaticCredentialsProvider localCredentials(S3EncryptionConfig.Connection connection) {
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(connection.accessKey().orElseThrow(),
                connection.secretKey().orElseThrow()));
    }

    private static void addTelemetry(AwsClientBuilder<?, ?> builder, ExecutionInterceptor telemetry) {
        if (telemetry != null) {
            builder.overrideConfiguration(builder.overrideConfiguration().toBuilder()
                    .addExecutionInterceptor(telemetry).build());
        }
    }

    void configureMaterials(String name, KmsClient borrowed, boolean borrowsS3, ExecutionInterceptor telemetry,
            Instance<Keyring> keyrings, Instance<CryptographicMaterialsManager> managers,
            Consumer<Keyring> setKeyring, Consumer<CryptographicMaterialsManager> setManager) {
        var client = config.encryptionFor(name);
        var defaults = config.encryptionFor(ClientUtil.DEFAULT_CLIENT_NAME);
        var keyId = config.encryption().containsKey(name) ? client.kmsKeyId() : Optional.<String> empty();
        var manager = selectMaterials(managers, name);
        var keyring = selectMaterials(keyrings, name);
        // Resolve the material source as a whole: a named source overrides every default source type.
        if (!ClientUtil.isDefaultClient(name) && keyId.isEmpty() && manager.isUnsatisfied() && keyring.isUnsatisfied()) {
            keyId = defaults.kmsKeyId();
            manager = selectMaterials(managers, ClientUtil.DEFAULT_CLIENT_NAME);
            keyring = selectMaterials(keyrings, ClientUtil.DEFAULT_CLIENT_NAME);
        }
        boolean hasManager = !manager.isUnsatisfied();
        boolean hasKeyring = !keyring.isUnsatisfied();
        Validate.isTrue((hasManager ? 1 : 0) + (hasKeyring ? 1 : 0) + (keyId.isPresent() ? 1 : 0) <= 1,
                "quarkus.s3-encryption: choose only one of kms-key-id, CDI Keyring or CryptographicMaterialsManager");
        if (hasManager) {
            setManager.accept(manager.get());
            return;
        }
        if (hasKeyring) {
            setKeyring.accept(keyring.get());
            return;
        }
        var kmsEndpoint = client.kmsEndpointOverride().or(defaults::kmsEndpointOverride);
        Optional<LocalKms> localKms = borrowed == null && kmsEndpoint.isEmpty()
                ? local(name, LocalServices::kms)
                        .filter(connection -> connection.allowRemoteS3() || (!borrowsS3 && localS3(name).isPresent()))
                : Optional.empty();
        keyId = keyId.or(() -> localKms.flatMap(LocalKms::keyAlias));
        if (keyId.isEmpty()) {
            return; // A producer may configure materials through the native builder before building.
        }
        KmsClient kms = borrowed;
        if (kms == null) {
            // Decryption calls KMS from an S3 response callback, so CRT must use a separate event loop for KMS.
            var builder = KmsClient.builder().httpClientBuilder(syncTransport.isolatedBuilder().get());
            var resolved = ResolvedClientConfig.dedicated(config, global, "s3-encryption", name);
            AmazonClientConfigurator.initAwsClient(builder, config.configPrefix("s3-encryption", name), resolved.aws());
            AmazonClientConfigurator.initSdkClient(builder, resolved.sdk(), interceptors, executor);
            addTelemetry(builder, telemetry);
            kmsEndpoint.ifPresent(endpoint -> {
                Validate.isTrue(("http".equals(endpoint.getScheme()) || "https".equals(endpoint.getScheme()))
                        && endpoint.getHost() != null,
                        "quarkus.s3-encryption.kms-endpoint-override must be an absolute HTTP(S) URI");
                builder.endpointOverride(endpoint);
            });
            localKms.ifPresent(connection -> builder.endpointOverride(connection.endpointOverride().orElseThrow())
                    .region(connection.region().orElseThrow()).credentialsProvider(localCredentials(connection)));
            kms = own(builder.build());
        }
        setKeyring.accept(KmsKeyring.builder().kmsClient(kms).wrappingKeyId(keyId.get()).build());
    }

    private static <T> Instance<T> selectMaterials(Instance<T> beans, String name) {
        Annotation qualifier = ClientUtil.isDefaultClient(name) ? Default.Literal.INSTANCE : new AmazonClientLiteral(name);
        return beans.select(qualifier);
    }

    public Optional<Long> bufferSize(String name) {
        return config.encryptionFor(name).bufferSize()
                .or(config.encryptionFor(ClientUtil.DEFAULT_CLIENT_NAME)::bufferSize)
                .map(value -> Validate.isPositive(value.asLongValue(), "quarkus.s3-encryption.buffer-size"));
    }

    private synchronized <T extends SdkAutoCloseable> T own(T client) {
        owned.add(client);
        return client;
    }

    @Override
    public synchronized void close() {
        RuntimeException failure = null;
        for (int i = owned.size() - 1; i >= 0; i--) {
            try {
                owned.get(i).close();
            } catch (RuntimeException e) {
                if (failure == null) {
                    failure = e;
                } else {
                    failure.addSuppressed(e);
                }
            }
        }
        owned.clear();
        if (failure != null) {
            throw failure;
        }
    }
}
