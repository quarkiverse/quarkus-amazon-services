package io.quarkiverse.amazon.dynamodb.enhanced.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;

import org.junit.jupiter.api.Test;

import io.quarkus.runtime.configuration.ConfigurationException;
import io.smallrye.config.SmallRyeConfigBuilder;

class DynamoDbEnhancedTableNamingTest {

    @Test
    void handlesAcronymsAndRuntimeEnvironments() {
        assertEquals("http_order_item", name(HTTPOrderItem.class, Map.of()));
        assertEquals("dev_http_order_item", name(HTTPOrderItem.class,
                Map.of("quarkus.dynamodbenhanced.table-name-prefix", "dev")));
        assertEquals("http_order_item_archive", name(HTTPOrderItem.class,
                Map.of("quarkus.dynamodbenhanced.table-name-suffix", "archive")));
        assertEquals("prod.http.order.item.v2", name(HTTPOrderItem.class, Map.of(
                "quarkus.dynamodbenhanced.table-name-prefix", "prod",
                "quarkus.dynamodbenhanced.table-name-suffix", "v2",
                "quarkus.dynamodbenhanced.table-name-separator", ".")));
        assertEquals("httporderitem", name(HTTPOrderItem.class,
                Map.of("quarkus.dynamodbenhanced.table-name-separator", "")));
    }

    @Test
    void rejectsNamesOutsideDynamoDbLimits() {
        assertThrows(ConfigurationException.class, () -> name(HTTPOrderItem.class,
                Map.of("quarkus.dynamodbenhanced.table-name-prefix", "bad/name")));
        assertThrows(ConfigurationException.class, () -> name(HTTPOrderItem.class,
                Map.of("quarkus.dynamodbenhanced.table-name-separator", "$")));
        assertThrows(ConfigurationException.class, () -> name(HTTPOrderItem.class,
                Map.of("quarkus.dynamodbenhanced.table-name-prefix", "a".repeat(255))));
        assertThrows(ConfigurationException.class, () -> name(ID.class, Map.of()));
    }

    private static String name(Class<?> entity, Map<String, String> properties) {
        var config = new SmallRyeConfigBuilder().withMapping(DynamoDbEnhancedRuntimeConfig.class)
                .withDefaultValues(properties).build().getConfigMapping(DynamoDbEnhancedRuntimeConfig.class);
        return DynamoDbEnhancedTableCreator.conventionalTableName(entity, config);
    }

    static class HTTPOrderItem {
    }

    static class ID {
    }
}
