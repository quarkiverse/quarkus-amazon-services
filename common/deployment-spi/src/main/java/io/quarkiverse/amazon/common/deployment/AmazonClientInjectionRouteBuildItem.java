package io.quarkiverse.amazon.common.deployment;

import java.util.function.Function;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.DotName;

import io.quarkus.builder.item.MultiBuildItem;

/**
 * Maps a requested injection type and qualifier to the client type that owns it, optionally qualifying the generated bean.
 * A route alone does not request a client or a transport.
 */
public final class AmazonClientInjectionRouteBuildItem extends MultiBuildItem {
    private final DotName injectionType;
    private final DotName qualifier;
    private final DotName clientType;
    private final Function<String, AnnotationInstance> beanQualifier;

    public AmazonClientInjectionRouteBuildItem(DotName injectionType, DotName qualifier, DotName clientType,
            Function<String, AnnotationInstance> beanQualifier) {
        this.injectionType = injectionType;
        this.qualifier = qualifier;
        this.clientType = clientType;
        this.beanQualifier = beanQualifier;
    }

    public DotName getInjectionType() {
        return injectionType;
    }

    /** Null for an unqualified route, which is considered only after qualified routes. */
    public DotName getQualifier() {
        return qualifier;
    }

    public DotName getClientType() {
        return clientType;
    }

    public AnnotationInstance beanQualifier(String name) {
        return beanQualifier == null ? null : beanQualifier.apply(name);
    }
}
