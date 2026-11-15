package io.quarkiverse.amazon.common.runtime;

import io.quarkiverse.amazon.common.AmazonClientBuilder.AmazonClientBuilderLiteral;
import io.quarkus.arc.BeanCreator;
import io.quarkus.arc.SyntheticCreationalContext;
import software.amazon.awssdk.awscore.presigner.SdkPresigner;
import software.amazon.awssdk.utils.builder.SdkBuilder;

/**
 * Builds a client or a presigner from its injected builder bean.
 */
public class AmazonClientCreator implements BeanCreator<Object> {

    /** The builder bean class. */
    public static final String BUILDER_CLASS = "builderClass";
    /** The name of the client. */
    public static final String CLIENT_NAME = "clientName";

    @Override
    public Object create(SyntheticCreationalContext<Object> context) {
        Class<?> builderClass = (Class<?>) context.getParams().get(BUILDER_CLASS);
        String clientName = (String) context.getParams().get(CLIENT_NAME);
        Object builder = ClientUtil.isDefaultClient(clientName)
                ? context.getInjectedReference(builderClass)
                : context.getInjectedReference(builderClass, new AmazonClientBuilderLiteral(clientName));

        if (builder instanceof SdkPresigner.Builder presignerBuilder) {
            return presignerBuilder.build();
        }
        return ((SdkBuilder<?, ?>) builder).build();
    }
}
