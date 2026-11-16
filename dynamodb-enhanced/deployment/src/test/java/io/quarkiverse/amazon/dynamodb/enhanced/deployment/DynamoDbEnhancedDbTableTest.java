package io.quarkiverse.amazon.dynamodb.enhanced.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.dynamodb.enhanced.runtime.NamedDynamoDbTable;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

public class DynamoDbEnhancedDbTableTest {

    @NamedDynamoDbTable
    @Inject
    DynamoDbTable<DynamoDBExampleTableEntry> conventionalTable;

    @NamedDynamoDbTable("")
    @Inject
    DynamoDbAsyncTable<DynamoDBExampleTableEntry> conventionalAsyncTable;

    @NamedDynamoDbTable
    @Inject
    DynamoDbTable<CustomerOrder> orderTable;

    @NamedDynamoDbTable
    @Inject
    DynamoDbAsyncTable<CustomerOrder> asyncOrderTable;

    @NamedDynamoDbTable("sync")
    @Inject
    DynamoDbTable<DynamoDBExampleTableEntry> syncTable;

    @NamedDynamoDbTable("sync")
    @Inject
    DynamoDbTable<DynamoDBExampleTableEntry> syncTableDuplicate;

    @NamedDynamoDbTable("sync-other")
    @Inject
    DynamoDbTable<DynamoDBExampleTableEntry> syncTableOther;

    @NamedDynamoDbTable("async")
    @Inject
    DynamoDbAsyncTable<DynamoDBExampleTableEntry> asyncTable;

    @NamedDynamoDbTable("async")
    @Inject
    DynamoDbAsyncTable<DynamoDBExampleTableEntry> asyncTableDuplicate;

    @NamedDynamoDbTable("async-other")
    @Inject
    DynamoDbAsyncTable<DynamoDBExampleTableEntry> asyncTableOther;

    @Inject
    DynamoDBEnhancedDbTableConstructorInjection constructorInjection;

    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .withApplicationRoot((jar) -> jar
                    .addClass(DynamoDBExampleTableEntry.class)
                    .addClass(CustomerOrder.class)
                    .addClass(DynamoDBEnhancedDbTableConstructorInjection.class)
                    .addAsResource("full-config.properties", "application.properties"));

    @Test
    public void test() {
        // should finish with success
        assertEquals("sync", syncTable.tableName());
        assertEquals("sync", syncTableDuplicate.tableName());
        assertEquals("sync-other", syncTableOther.tableName());
        assertEquals("async", asyncTable.tableName());
        assertEquals("async", asyncTableDuplicate.tableName());
        assertEquals("async-other", asyncTableOther.tableName());
        assertEquals("sync", constructorInjection.getSyncTable().tableName());
        assertEquals("dynamo_db_example_table_entry", conventionalTable.tableName());
        assertEquals("dynamo_db_example_table_entry", conventionalAsyncTable.tableName());
        assertEquals("customer_order", orderTable.tableName());
        assertEquals("customer_order", asyncOrderTable.tableName());
        assertSame(conventionalTable, constructorInjection.getConventionalTable());
        assertSame(conventionalAsyncTable, constructorInjection.getConventionalAsyncTable());
    }
}
