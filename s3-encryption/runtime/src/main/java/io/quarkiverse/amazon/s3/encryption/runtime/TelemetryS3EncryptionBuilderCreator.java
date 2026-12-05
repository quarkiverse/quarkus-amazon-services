package io.quarkiverse.amazon.s3.encryption.runtime;

import io.opentelemetry.instrumentation.awssdk.v2_2.AwsSdkTelemetry;
import io.quarkus.arc.SyntheticCreationalContext;
import software.amazon.awssdk.core.interceptor.ExecutionInterceptor;

/** Loaded only when the OpenTelemetry extension is present and telemetry is enabled. */
public class TelemetryS3EncryptionBuilderCreator extends S3EncryptionBuilderCreator {
    @Override
    protected ExecutionInterceptor telemetry(SyntheticCreationalContext<?> context) {
        return context.getInjectedReference(AwsSdkTelemetry.class).createExecutionInterceptor();
    }
}
