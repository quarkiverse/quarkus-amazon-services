package io.quarkiverse.amazon.s3.deployment;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.reflect.Proxy;
import java.util.List;

import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Inject;
import jakarta.inject.Provider;
import jakarta.inject.Qualifier;
import jakarta.inject.Singleton;

import org.eclipse.microprofile.config.ConfigProvider;
import org.jboss.jandex.DotName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.deployment.AmazonClientExtensionBuildItem;
import io.quarkiverse.amazon.common.deployment.AmazonClientInjectionRouteBuildItem;
import io.quarkiverse.amazon.common.deployment.RequireAmazonClientInjectionBuildItem;
import io.quarkiverse.amazon.s3.runtime.S3BuildTimeConfig;
import io.quarkus.arc.InjectableInstance;
import io.quarkus.deployment.builditem.ServiceStartBuildItem;
import io.quarkus.test.QuarkusExtensionTest;
import io.smallrye.config.SmallRyeConfig;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;

class S3ContributedBindingTest {
    @RegisterExtension
    static final QuarkusExtensionTest app = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(Wrapped.class, First.class, Other.class, SpecialS3.class, ChildS3.class,
                    DualS3.class, Producer.class, Base.class, GenericConsumer.class))
            .overrideConfigKey("quarkus.devservices.enabled", "false")
            .overrideConfigKey("quarkus.s3.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.s3.aws.credentials.type", "anonymous")
            .addBuildChainCustomizer(builder -> {
                var special = DotName.createSimple(SpecialS3.class);
                var dual = DotName.createSimple(DualS3.class);
                builder.addBuildStep(context -> {
                    context.produce(new AmazonClientInjectionRouteBuildItem(DotName.createSimple(S3Client.class),
                            DotName.createSimple(Wrapped.class), special, null));
                    context.produce(new AmazonClientInjectionRouteBuildItem(DotName.createSimple(S3Client.class),
                            DotName.createSimple(First.class), dual, null));
                    context.produce(new AmazonClientInjectionRouteBuildItem(DotName.createSimple(S3Client.class),
                            DotName.createSimple(Other.class), dual, null));
                    var config = ConfigProvider.getConfig().unwrap(SmallRyeConfig.class)
                            .getConfigMapping(S3BuildTimeConfig.class);
                    context.produce(new AmazonClientExtensionBuildItem("s3-variant", "s3-test-variant",
                            "software/amazon/awssdk/services/s3/execution.interceptors", special, null, dual, null,
                            null, null, config, config, true));
                }).produces(AmazonClientInjectionRouteBuildItem.class).produces(AmazonClientExtensionBuildItem.class).build();
                builder.addBuildStep(context -> {
                    for (var name : List.of("child-method", "child-field")) {
                        assertTrue(context.consumeMulti(RequireAmazonClientInjectionBuildItem.class).stream()
                                .anyMatch(request -> request.getClassName().equals(special) && request.getName().equals(name)),
                                name);
                    }
                    context.produce(new ServiceStartBuildItem("verify-s3-variant-discovery"));
                }).consumes(RequireAmazonClientInjectionBuildItem.class).produces(ServiceStartBuildItem.class).build();
            });

    @Inject
    @Wrapped
    S3Client wrapped;
    @Inject
    SpecialS3 concrete;
    @Inject
    S3Client standard;
    @Inject
    @AmazonClient("archive")
    S3Client archive;
    @Inject
    @Wrapped
    @AmazonClient("child-method")
    S3Client childMethod;
    @Inject
    @AmazonClient("child-method")
    S3Client childPlain;
    @Inject
    @Wrapped
    @AmazonClient("child-field")
    S3Client childField;
    @Inject
    @Wrapped
    S3AsyncClient unrelatedAsync;
    @Inject
    @Other
    @AmazonClient("dual")
    S3Client dual;
    @Inject
    Producer producer;
    @Inject
    GenericConsumer generic;
    @Inject
    @Wrapped
    Instance<S3Client> instances;
    @Inject
    @Wrapped
    @AmazonClient("child-method")
    InjectableInstance<ChildS3> childInstances;
    @Inject
    @Wrapped
    @AmazonClient("child-field")
    Provider<ChildS3> childProvider;

    @Test
    void routesAnUnknownContributedVariantWithoutChangingS3() {
        assertSame(concrete, wrapped);
        assertNotSame(concrete, standard);
        assertSame(producer.archive, archive);
        assertNotSame(archive, standard);
        assertSame(producer.childField, childField);
        assertSame(childField, childProvider.get());
        assertSame(producer.childMethod, childMethod);
        assertNotSame(childMethod, childPlain);
        assertSame(producer.async, unrelatedAsync);
        assertSame(producer.dual, dual);
        assertSame(concrete, generic.client);
        assertSame(childMethod, generic.named);
        assertSame(concrete, instances.get());
    }

    @Test
    void routesNamedSubtypeInjectionAndItsDisposer() {
        var child = childInstances.get();
        assertSame(producer.childMethod, child);
        childInstances.destroy(child);
        assertSame(child, producer.disposed);
    }

    @Qualifier
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Wrapped {
    }

    @Qualifier
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Other {
    }

    @Qualifier
    @Retention(RetentionPolicy.RUNTIME)
    public @interface First {
    }

    public interface SpecialS3 extends S3Client {
    }

    public interface ChildS3 extends SpecialS3 {
    }

    public interface DualS3 extends S3Client {
    }

    public abstract static class Base<T> {
        @Inject
        @Wrapped
        T client;
    }

    @Singleton
    public static class GenericConsumer extends Base<S3Client> {
        S3Client named;

        @Inject
        void useNamed(@Wrapped @AmazonClient("child-method") S3Client named) {
            this.named = named;
        }
    }

    @Singleton
    public static class Producer {
        final ChildS3 childMethod = stub(ChildS3.class);
        ChildS3 disposed;
        @Produces
        @Singleton
        @AmazonClient("archive")
        S3Client archive = stub(S3Client.class);
        @Produces
        @Singleton
        @Wrapped
        @AmazonClient("child-field")
        ChildS3 childField = stub(ChildS3.class);
        @Produces
        @Singleton
        @Wrapped
        S3AsyncClient async = stub(S3AsyncClient.class);
        @Produces
        @Singleton
        @Other
        @AmazonClient("dual")
        DualS3 dual = stub(DualS3.class);

        @Produces
        @Singleton
        @Wrapped
        @AmazonClient("child-method")
        ChildS3 child() {
            return childMethod;
        }

        void closeChild(@Disposes @Wrapped @AmazonClient("child-method") ChildS3 child) {
            disposed = child;
        }

        @Produces
        @Singleton
        SpecialS3 client() {
            return stub(SpecialS3.class);
        }

        @Produces
        @Singleton
        @Wrapped
        S3Client wrapped(SpecialS3 client) {
            return client;
        }

        private static <T> T stub(Class<T> type) {
            return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type },
                    (proxy, method, args) -> {
                        throw new UnsupportedOperationException(method.getName());
                    }));
        }
    }
}
