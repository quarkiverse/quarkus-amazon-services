package io.quarkiverse.amazon.common.deployment;

import jakarta.enterprise.context.ApplicationScoped;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;

import io.opentelemetry.instrumentation.awssdk.v2_2.AwsSdkTelemetry;
import io.quarkiverse.amazon.common.runtime.AmazonClientTelemetryBuilderCreator;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem;
import io.quarkus.arc.deployment.SyntheticBeanBuildItem.ExtendedBeanConfigurator;
import io.quarkus.arc.deployment.TransformedAnnotationsBuildItem;
import io.quarkus.arc.processor.DotNames;
import io.quarkus.arc.processor.InjectionPointInfo;
import io.smallrye.common.annotation.Identifier;

public final class ClientDeploymentUtil {

    private static final DotName AWS_CLIENT_NAME = DotName
            .createSimple(io.quarkiverse.amazon.common.AmazonClient.class.getName());
    private static final DotName AWS_CLIENT_BUILDER_NAME = DotName
            .createSimple(io.quarkiverse.amazon.common.AmazonClientBuilder.class.getName());
    private static final AnnotationInstance[] EMPTY_ANNOTATIONS = new AnnotationInstance[0];

    private ClientDeploymentUtil() {
    }

    public static String getNamedClientInjection(InjectionPointInfo injectionPoint) {
        return getNamedInjection(injectionPoint, false, null);
    }

    static String getNamedInjection(InjectionPointInfo injectionPoint, boolean builder,
            TransformedAnnotationsBuildItem annotations) {
        DotName qualifier = builder ? AWS_CLIENT_BUILDER_NAME : AWS_CLIENT_NAME;
        var named = injectionPoint.getRequiredQualifier(qualifier);
        if (named == null && annotations != null && injectionPoint.getAnnotationTarget() != null) {
            // A route can replace the public qualifier without changing the requested client name.
            named = annotations.getAnnotation(injectionPoint.getAnnotationTarget(), qualifier);
        }
        return named == null ? ClientUtil.DEFAULT_CLIENT_NAME : named.value("value").asString();
    }

    public static ExtendedBeanConfigurator namedClient(ExtendedBeanConfigurator beanConfigurator, String clientName) {
        return named(beanConfigurator, AWS_CLIENT_NAME, clientName);
    }

    public static ExtendedBeanConfigurator namedBuilder(ExtendedBeanConfigurator beanConfigurator, String clientName) {
        return named(beanConfigurator, AWS_CLIENT_BUILDER_NAME, clientName);
    }

    public static AnnotationInstance[] injectionPointAnnotationsClient(String clientName) {
        return injectionPointAnnotations(AWS_CLIENT_NAME, clientName);
    }

    public static AnnotationInstance[] injectionPointAnnotationsBuilder(String clientName) {
        return injectionPointAnnotations(AWS_CLIENT_BUILDER_NAME, clientName);
    }

    /** The qualifier of the internal bean holding the configured builder of a client, before telemetry is added. */
    public static AnnotationInstance untracedBuilder(String clientName) {
        return AnnotationInstance.builder(Identifier.class)
                .value(AmazonClientTelemetryBuilderCreator.untracedBuilderIdentifier(clientName)).build();
    }

    /** The builder bean of a client with telemetry, created from its configured builder by the given creator. */
    public static ExtendedBeanConfigurator telemetryBuilder(AmazonClientBuilderBuildItem clientBuilder,
            Class<? extends AmazonClientTelemetryBuilderCreator> creator) {
        return namedBuilder(SyntheticBeanBuildItem.configure(clientBuilder.getBuilderClass()), clientBuilder.getClientName())
                .unremovable()
                .reserve(true)
                .priority(0)
                .scope(ApplicationScoped.class)
                .creator(creator)
                .param(AmazonClientTelemetryBuilderCreator.BUILDER_CLASS, clientBuilder.getBuilderClass())
                .param(AmazonClientTelemetryBuilderCreator.CLIENT_NAME, clientBuilder.getClientName())
                .addInjectionPoint(ClassType.create(clientBuilder.getBuilderClass()),
                        untracedBuilder(clientBuilder.getClientName()))
                .addInjectionPoint(ClassType.create(AwsSdkTelemetry.class));
    }

    private static ExtendedBeanConfigurator named(ExtendedBeanConfigurator beanConfigurator, DotName annotationName,
            String clientName) {
        if (ClientUtil.isDefaultClient(clientName)) {
            beanConfigurator.addQualifier(DotNames.DEFAULT);
        } else {
            beanConfigurator.addQualifier().annotation(annotationName).addValue("value", clientName).done();
        }

        return beanConfigurator;
    }

    private static AnnotationInstance[] injectionPointAnnotations(DotName annotationName, String clientName) {
        if (ClientUtil.isDefaultClient(clientName)) {
            return EMPTY_ANNOTATIONS;
        } else {
            return new AnnotationInstance[] {
                    AnnotationInstance.builder(annotationName).add("value", clientName).build()
            };
        }
    }
}
