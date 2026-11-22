package io.quarkiverse.amazon.s3.encryption.runtime;

import java.lang.annotation.Annotation;
import java.util.function.Consumer;

import jakarta.enterprise.inject.Any;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.util.TypeLiteral;

import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;
import software.amazon.awssdk.services.kms.KmsClient;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3BaseClientBuilder;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.encryption.s3.S3AsyncEncryptionClient;
import software.amazon.encryption.s3.S3EncryptionClient;
import software.amazon.encryption.s3.materials.CryptographicMaterialsManager;
import software.amazon.encryption.s3.materials.Keyring;

public class S3EncryptionBuilderCreator implements BeanCreator<S3BaseClientBuilder<?, ?>> {
    protected ExecutionInterceptor telemetry(SyntheticCreationalContext<?> context) {
        return null;
    }

    @Override
    public S3BaseClientBuilder<?, ?> create(SyntheticCreationalContext<S3BaseClientBuilder<?, ?>> context) {
        var params = context.getParams();
        String name = (String) params.get("name");
        Class<?> clientType = (Class<?>) params.get("clientType");
        boolean crt = (boolean) params.get("crt");
        boolean multipart = (boolean) params.get("multipart");
        var telemetry = telemetry(context);
        var factory = context.getInjectedReference(S3EncryptionClientFactory.class);
        var wrappedAsync = borrowed(context, S3AsyncClient.class, "s3Async");
        boolean borrowsAsync = wrappedAsync != null;
        if (!borrowsAsync) {
            wrappedAsync = factory.async(name, crt, telemetry);
        }
        if (clientType == S3AsyncEncryptionClient.class) {
            var builder = S3AsyncEncryptionClient.builderV4()
                    .wrappedClient(wrappedAsync)
                    .enableMultipartPutObject(multipart);
            configureMaterials(context, factory, name, borrowsAsync, telemetry, builder::keyring,
                    builder::cryptoMaterialsManager);
            factory.bufferSize(name).ifPresent(builder::setBufferSize);
            return builder;
        }
        var builder = S3EncryptionClient.builderV4()
                .wrappedAsyncClient(wrappedAsync)
                .enableMultipartPutObject(multipart);
        var wrappedSync = borrowed(context, S3Client.class, "s3");
        configureMaterials(context, factory, name, borrowsAsync || wrappedSync != null, telemetry, builder::keyring,
                builder::cryptoMaterialsManager);
        builder.wrappedClient(wrappedSync == null ? factory.sync(name, telemetry) : wrappedSync);
        factory.bufferSize(name).ifPresent(builder::setBufferSize);
        return builder;
    }

    private static void configureMaterials(SyntheticCreationalContext<?> context, S3EncryptionClientFactory factory,
            String name, boolean borrowsS3, ExecutionInterceptor telemetry, Consumer<Keyring> setKeyring,
            Consumer<CryptographicMaterialsManager> setManager) {
        var keyrings = context.getInjectedReference(new TypeLiteral<Instance<Keyring>>() {
        }, Any.Literal.INSTANCE);
        var managers = context.getInjectedReference(new TypeLiteral<Instance<CryptographicMaterialsManager>>() {
        }, Any.Literal.INSTANCE);
        factory.configureMaterials(name, borrowed(context, KmsClient.class, "kms"), borrowsS3, telemetry, keyrings, managers,
                setKeyring, setManager);
    }

    private static <T> T borrowed(SyntheticCreationalContext<?> context, Class<T> type, String key) {
        var qualifiers = (Annotation[]) context.getParams().get(key);
        return qualifiers == null ? null : context.getInjectedReference(type, qualifiers);
    }
}
