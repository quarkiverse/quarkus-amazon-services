package io.quarkiverse.amazon.s3.encryption.runtime;

import java.lang.annotation.Annotation;

import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import software.amazon.awssdk.utils.builder.SdkBuilder;

/** Builds a concrete client or exposes it through its SDK interface. */
public class S3EncryptionClientCreator implements BeanCreator<Object> {
    @Override
    public Object create(SyntheticCreationalContext<Object> context) {
        var params = context.getParams();
        Object reference = context.getInjectedReference((Class<?>) params.get("type"),
                (Annotation[]) params.get("qualifiers"));
        return Boolean.TRUE.equals(params.get("build")) ? ((SdkBuilder<?, ?>) reference).build() : reference;
    }
}
