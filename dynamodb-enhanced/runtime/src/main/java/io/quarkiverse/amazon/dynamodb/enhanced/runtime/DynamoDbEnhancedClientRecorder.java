package io.quarkiverse.amazon.dynamodb.enhanced.runtime;

import java.lang.annotation.Annotation;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import io.smallrye.common.annotation.Identifier;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClientExtension;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;
import software.amazon.awssdk.enhanced.dynamodb.internal.client.ExtensionResolver;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

/**
 * Creates a {@code DynamoDbEnhancedClient} or a {@code DynamoDbEnhancedAsyncClient} from the injected low-level client.
 */
public class DynamoDbEnhancedClientRecorder implements BeanCreator<Object> {
    private static final Log LOG = LogFactory.getLog(DynamoDbEnhancedClientRecorder.class);

    /** The name of the client. */
    public static final String CLIENT_NAME = "clientName";
    /** Whether the enhanced client uses the async low-level client. */
    public static final String ASYNC = "async";

    /** Identifies the internal bean holding the extensions of the enhanced clients of the given name. */
    public static String extensionsIdentifier(String clientName) {
        return "quarkus-amazon-dynamodb-enhanced-extensions-" + clientName;
    }

    public static void createTableSchema(List<Class<?>> tableSchemClasses) {
        for (Class<?> tableSchemaClass : tableSchemClasses) {
            TableSchema.fromClass(tableSchemaClass);
        }
    }

    public static DynamoDbEnhancedClientExtension createExtensionList(List<String> extensionClassNames) {

        List<DynamoDbEnhancedClientExtension> extensions = new ArrayList<>();
        for (String item : extensionClassNames) {
            DynamoDbEnhancedClientExtension extension = createExtension(item.trim());
            if (Objects.nonNull(extension)) {
                extensions.add(extension);
            }
        }
        if (extensions.isEmpty()) {
            extensions.addAll(ExtensionResolver.defaultExtensions());
        }
        return ExtensionResolver.resolveExtensions(extensions);
    }

    private static DynamoDbEnhancedClientExtension createExtension(String extensionClassName) {

        Class<?> clazz = null;
        try {
            clazz = Class.forName(extensionClassName, false, Thread.currentThread().getContextClassLoader());
            try {
                Method builderMethod = clazz.getMethod("builder");
                Object builder = builderMethod.invoke(null);
                return (DynamoDbEnhancedClientExtension) builder.getClass().getMethod("build").invoke(builder);
            } catch (NoSuchMethodException e) {
                Method createMethod = clazz.getMethod("create");
                return (DynamoDbEnhancedClientExtension) createMethod.invoke(null);
            }
        } catch (ClassNotFoundException | IllegalAccessException | InvocationTargetException e) {
            LOG.error("Unable to create extension " + extensionClassName, e);
            return null;
        } catch (NoSuchMethodException e) {
            try {
                return (DynamoDbEnhancedClientExtension) clazz.getDeclaredConstructor().newInstance();
            } catch (InstantiationException | IllegalAccessException | InvocationTargetException | NoSuchMethodException ex) {
                LOG.error("Unable to create extension " + extensionClassName, ex);
                return null;
            }
        }
    }

    @Override
    public Object create(SyntheticCreationalContext<Object> context) {
        String clientName = (String) context.getParams().get(CLIENT_NAME);
        Annotation[] qualifiers = ClientUtil.isDefaultClient(clientName) ? new Annotation[0]
                : new Annotation[] { new AmazonClient.AmazonClientLiteral(clientName) };
        DynamoDbEnhancedClientExtension extensions = context.getInjectedReference(DynamoDbEnhancedClientExtension.class,
                Identifier.Literal.of(extensionsIdentifier(clientName)));

        if ((Boolean) context.getParams().get(ASYNC)) {
            return DynamoDbEnhancedAsyncClient.builder()
                    .dynamoDbClient(context.getInjectedReference(DynamoDbAsyncClient.class, qualifiers))
                    .extensions(extensions).build();
        }
        return DynamoDbEnhancedClient.builder()
                .dynamoDbClient(context.getInjectedReference(DynamoDbClient.class, qualifiers))
                .extensions(extensions).build();
    }
}
