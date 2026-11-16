package io.quarkiverse.amazon.dynamodb.enhanced.deployment;

import jakarta.enterprise.inject.spi.DeploymentException;
import jakarta.inject.Inject;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkiverse.amazon.dynamodb.enhanced.runtime.NamedDynamoDbTable;
import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

class DynamoDbEnhancedRawTableTest {

    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .setExpectedException(DeploymentException.class)
            .withApplicationRoot(jar -> jar.addAsResource("full-config.properties", "application.properties"));

    @Inject
    @NamedDynamoDbTable
    DynamoDbTable table;

    @Test
    void rejectsMissingEntityType() {
        org.junit.jupiter.api.Assertions.fail("Deployment should reject a raw table type");
    }
}
