package io.quarkiverse.amazon.dynamodb.enhanced.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.dynamodb.enhanced.runtime.NamedDynamoDbTable;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

class DynamoDbEnhancedConfiguredTableNameTest {

    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .withApplicationRoot(jar -> jar.addClasses(CustomerOrder.class)
                    .addAsResource("full-config.properties", "application.properties"))
            .overrideConfigKey("quarkus.dynamodbenhanced.table-name-prefix", "prod")
            .overrideConfigKey("quarkus.dynamodbenhanced.table-name-suffix", "v2")
            .overrideConfigKey("quarkus.dynamodbenhanced.table-name-separator", "-");

    @Inject
    @NamedDynamoDbTable
    DynamoDbTable<CustomerOrder> table;

    @Inject
    @NamedDynamoDbTable
    DynamoDbAsyncTable<CustomerOrder> asyncTable;

    @Inject
    @NamedDynamoDbTable("Literal_Table")
    DynamoDbTable<CustomerOrder> literalTable;

    @Inject
    @NamedDynamoDbTable("Literal_Table")
    DynamoDbAsyncTable<CustomerOrder> literalAsyncTable;

    @Test
    void namingConfigurationOnlyAffectsImplicitNames() {
        assertEquals("prod-customer-order-v2", table.tableName());
        assertEquals("prod-customer-order-v2", asyncTable.tableName());
        assertEquals("Literal_Table", literalTable.tableName());
        assertEquals("Literal_Table", literalAsyncTable.tableName());
    }
}
