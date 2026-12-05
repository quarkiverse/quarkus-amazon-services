package io.quarkiverse.amazon.common.deployment;

import java.util.Set;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.DotName;

import io.quarkus.builder.item.MultiBuildItem;

/** Early discovery request for a client type and name, before dependencies of composed clients are resolved. */
public final class RequireAmazonClientInjectionBuildItem extends MultiBuildItem {
    private final DotName className;
    private final String name;
    private final Set<AnnotationInstance> qualifiers;

    public RequireAmazonClientInjectionBuildItem(DotName className, String name) {
        this(className, name, Set.of());
    }

    public RequireAmazonClientInjectionBuildItem(DotName className, String name, Set<AnnotationInstance> qualifiers) {
        this.className = className;
        this.name = name;
        this.qualifiers = Set.copyOf(qualifiers);
    }

    public DotName getClassName() {
        return className;
    }

    public String getName() {
        return name;
    }

    public Set<AnnotationInstance> getQualifiers() {
        return qualifiers;
    }
}
