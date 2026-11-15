package io.quarkiverse.amazon.common.runtime;

import io.opentelemetry.instrumentation.awssdk.v2_2.AwsSdkTelemetry;
import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import io.smallrye.common.annotation.Identifier;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;

/**
 * Creates a client builder bean by adding telemetry to the configured builder, itself exposed as an internal bean.
 */
public class AmazonClientTelemetryBuilderCreator implements BeanCreator<Object> {

    /** The builder bean class. */
    public static final String BUILDER_CLASS = "builderClass";
    /** The name of the client. */
    public static final String CLIENT_NAME = "clientName";

    /** Identifies the internal bean holding the configured builder of a client, before telemetry is added. */
    public static String untracedBuilderIdentifier(String clientName) {
        return "quarkus-amazon-untraced-builder-" + clientName;
    }

    @Override
    public Object create(SyntheticCreationalContext<Object> context) {
        Class<?> builderClass = (Class<?>) context.getParams().get(BUILDER_CLASS);
        String clientName = (String) context.getParams().get(CLIENT_NAME);
        AwsClientBuilder builder = (AwsClientBuilder) context.getInjectedReference(builderClass,
                Identifier.Literal.of(untracedBuilderIdentifier(clientName)));
        AwsSdkTelemetry awsSdkTelemetry = context.getInjectedReference(AwsSdkTelemetry.class);

        builder.overrideConfiguration(
                builder.overrideConfiguration().toBuilder()
                        .addExecutionInterceptor(awsSdkTelemetry.createExecutionInterceptor())
                        .build());

        return wrap(builder, awsSdkTelemetry);
    }

    /** Lets a service replace the builder, typically to wrap the clients it builds. */
    protected AwsClientBuilder wrap(AwsClientBuilder builder, AwsSdkTelemetry awsSdkTelemetry) {
        return builder;
    }
}
