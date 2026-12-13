package io.quarkiverse.amazon.common.deployment.spi;

import java.util.HashMap;
import java.util.Map;

import org.eclipse.microprofile.config.Config;

import io.smallrye.config.DefaultValuesConfigSource;

/** A consumer's local-service connection namespace, independent of every other service and named client. */
public record DevServicesAwsClientTarget(String prefix, String transportPrefix, Map<String, String> defaults) {
    public DevServicesAwsClientTarget(String prefix, Map<String, String> defaults) {
        this(prefix, null, defaults);
    }

    public DevServicesAwsClientTarget {
        defaults = Map.copyOf(defaults);
    }

    public static String configuredPrefix(Config config, String preferred, String alternate) {
        if (preferred.equals(alternate)) {
            return preferred;
        }
        // Do not add a second spelling of a map entry: SmallRye can then drop the user's settings.
        for (String prefix : new String[] { preferred, alternate }) {
            for (String property : config.getPropertyNames()) {
                String actual = property.startsWith("%") ? property.substring(property.indexOf('.') + 1) : property;
                if (actual.startsWith(prefix + ".")
                        && config.getConfigValue(actual).getSourceOrdinal() > DefaultValuesConfigSource.ORDINAL
                        && config.getOptionalValue(actual, String.class).isPresent()) {
                    return prefix;
                }
            }
        }
        return preferred;
    }

    public Map<String, String> configuration(AwsStackContainer stack) {
        var values = new HashMap<>(defaults);
        values.put(prefix + ".endpoint-override", stack.getEndpoint().toString());
        values.put(prefix + ".region", stack.getRegion());
        values.put(prefix + ".access-key", stack.getAccessKey());
        values.put(prefix + ".secret-key", stack.getSecretKey());
        if (transportPrefix != null) {
            stack.addTransportProperties(values, transportPrefix);
            stack.sdkProperties().forEach((key, value) -> values.put(transportPrefix + "." + key, value));
        }
        return values;
    }
}
