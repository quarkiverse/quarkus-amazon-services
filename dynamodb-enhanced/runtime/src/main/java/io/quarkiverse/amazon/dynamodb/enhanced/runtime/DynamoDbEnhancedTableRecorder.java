package io.quarkiverse.amazon.dynamodb.enhanced.runtime;

import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedAsyncClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

/**
 * Creates a {@code DynamoDbTable} or a {@code DynamoDbAsyncTable} from the injected enhanced client.
 */
public class DynamoDbEnhancedTableRecorder implements BeanCreator<Object> {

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
        TableSchema<?> tableSchema = TableSchema.fromClass(beanClass);
        if ((Boolean) creationalContext.getParams().get(ASYNC)) {
            return creationalContext.getInjectedReference(DynamoDbEnhancedAsyncClient.class).table(tableName, tableSchema);
        }
        return creationalContext.getInjectedReference(DynamoDbEnhancedClient.class).table(tableName, tableSchema);
    }
}
