package io.quarkiverse.amazon.dynamodb.enhanced.runtime;

import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import io.quarkus.runtime.configuration.ConfigurationException;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

/**
 * Creates a {@code DynamoDbTable} or a {@code DynamoDbAsyncTable} from the injected enhanced client.
 */
public class DynamoDbEnhancedTableCreator implements BeanCreator<Object> {

    /** The name of the table. */
    public static final String TABLE_NAME = "tableName";
    /** The name of the class mapped to the table. */
    public static final String BEAN_CLASS_NAME = "beanClassName";
    /** Whether the table uses the async enhanced client. */
    public static final String ASYNC = "async";

    @Override
    public Object create(SyntheticCreationalContext<Object> creationalContext) {
        String beanClassName = creationalContext.getParams().get(BEAN_CLASS_NAME).toString();
        String tableName = creationalContext.getParams().get(TABLE_NAME).toString();
        Class<?> beanClass;
        try {
            beanClass = Thread.currentThread().getContextClassLoader().loadClass(beanClassName);
        } catch (ClassNotFoundException e) {
            throw new RuntimeException("Failed to load class for DynamoDbTable: " + beanClassName, e);
        }
        if (tableName.isEmpty()) {
            tableName = conventionalTableName(beanClass,
                    creationalContext.getInjectedReference(DynamoDbEnhancedRuntimeConfig.class));
        }
        TableSchema<?> tableSchema = TableSchema.fromClass(beanClass);
        if ((Boolean) creationalContext.getParams().get(ASYNC)) {
            return creationalContext.getInjectedReference(DynamoDbEnhancedAsyncClient.class).table(tableName, tableSchema);
        }
        return creationalContext.getInjectedReference(DynamoDbEnhancedClient.class).table(tableName, tableSchema);
    }

    static String conventionalTableName(Class<?> beanClass, DynamoDbEnhancedRuntimeConfig config) {
        String separator = config.tableNameSeparator().orElse("");
        String baseName = beanClass.getSimpleName()
                .replaceAll("([A-Z]+)([A-Z][a-z])", "$1_$2")
                .replaceAll("([a-z0-9])([A-Z])", "$1_$2")
                .toLowerCase(Locale.ROOT)
                .replace("_", separator);
        String tableName = Stream.of(config.tableNamePrefix().orElse(""), baseName, config.tableNameSuffix().orElse(""))
                .filter(part -> !part.isEmpty())
                .collect(Collectors.joining(separator));
        if (!tableName.matches("[a-zA-Z0-9_.-]{3,255}")) {
            throw new ConfigurationException("Invalid conventional DynamoDB table name '" + tableName + "' for "
                    + beanClass.getName() + ": check quarkus.dynamodbenhanced.table-name-prefix, table-name-suffix and "
                    + "table-name-separator (3-255 characters, letters, digits, '_', '-' or '.')");
        }
        return tableName;
    }
}
