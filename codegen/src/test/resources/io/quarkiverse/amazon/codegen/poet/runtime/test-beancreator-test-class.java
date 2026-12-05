package io.quarkiverse.amazon.ecr;

import io.quarkiverse.amazon.ecr.runtime.EcrSyntheticBean;
import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.util.TypeLiteral;
import software.amazon.awssdk.annotations.Generated;
import software.amazon.awssdk.services.ecr.EcrAsyncClient;
import software.amazon.awssdk.services.ecr.EcrClient;

@Generated("io.quarkiverse.amazon:codegen")
public class EcrTestBeanCreator implements BeanCreator<EcrSyntheticBean> {
    public EcrTestBeanCreator() {
    }

    @Override
    public EcrSyntheticBean create(SyntheticCreationalContext<EcrSyntheticBean> context) {
        Instance<EcrAsyncClient> asyncRef = context.getInjectedReference(new TypeLiteral<Instance<EcrAsyncClient>>() {
        });
        Instance<EcrClient> syncRef = context.getInjectedReference(new TypeLiteral<Instance<EcrClient>>() {
        });
        return new EcrSyntheticBean(asyncRef, syncRef);
    }
}