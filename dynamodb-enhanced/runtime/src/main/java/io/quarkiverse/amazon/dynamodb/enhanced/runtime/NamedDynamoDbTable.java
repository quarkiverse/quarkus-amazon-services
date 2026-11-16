package io.quarkiverse.amazon.dynamodb.enhanced.runtime;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.ElementType.PARAMETER;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

import java.lang.annotation.Documented;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import jakarta.inject.Qualifier;

/**
 * Specification of DynamoDb table to be injected.
 */
@Target({ FIELD, PARAMETER })
@Retention(RUNTIME)
@Qualifier
@Documented
public @interface NamedDynamoDbTable {

    /**
     * @return literal name of the table, or an empty string to derive it from the entity type and runtime naming configuration
     */
    String value() default "";
}
