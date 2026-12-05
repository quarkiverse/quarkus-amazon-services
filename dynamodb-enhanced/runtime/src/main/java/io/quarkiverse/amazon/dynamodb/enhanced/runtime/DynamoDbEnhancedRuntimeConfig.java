package io.quarkiverse.amazon.dynamodb.enhanced.runtime;

import java.util.Optional;

import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

@ConfigMapping(prefix = "quarkus.dynamodbenhanced")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface DynamoDbEnhancedRuntimeConfig {

    /**
     * Prefix for conventionally named tables. Explicit table names are not affected.
     */
    Optional<String> tableNamePrefix();

    /**
     * Suffix for conventionally named tables. Explicit table names are not affected.
     */
    Optional<String> tableNameSuffix();

    /**
     * Separator between words of the entity's simple class name and between the prefix, base name and suffix.
     * Set to an empty value to concatenate without a separator. Explicit table names are not affected.
     */
    @WithDefault("_")
    Optional<String> tableNameSeparator();
}
