package io.quarkiverse.amazon.dynamodb.enhanced.deployment;

import jakarta.enterprise.context.ApplicationScoped;

import io.quarkiverse.amazon.dynamodb.enhanced.runtime.NamedDynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbAsyncTable;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

@ApplicationScoped
public class DynamoDBEnhancedDbTableConstructorInjection {

    private DynamoDbTable<DynamoDBExampleTableEntry> syncTable;
    private final DynamoDbTable<DynamoDBExampleTableEntry> conventionalTable;
    private final DynamoDbAsyncTable<DynamoDBExampleTableEntry> conventionalAsyncTable;

    DynamoDBEnhancedDbTableConstructorInjection(
            @NamedDynamoDbTable("sync") DynamoDbTable<DynamoDBExampleTableEntry> syncTable,
            @NamedDynamoDbTable DynamoDbTable<DynamoDBExampleTableEntry> conventionalTable,
            @NamedDynamoDbTable DynamoDbAsyncTable<DynamoDBExampleTableEntry> conventionalAsyncTable) {
        this.syncTable = syncTable;
        this.conventionalTable = conventionalTable;
        this.conventionalAsyncTable = conventionalAsyncTable;
    }

    public DynamoDbTable<DynamoDBExampleTableEntry> getSyncTable() {
        return syncTable;
    }

    public DynamoDbTable<DynamoDBExampleTableEntry> getConventionalTable() {
        return conventionalTable;
    }

    public DynamoDbAsyncTable<DynamoDBExampleTableEntry> getConventionalAsyncTable() {
        return conventionalAsyncTable;
    }
}
