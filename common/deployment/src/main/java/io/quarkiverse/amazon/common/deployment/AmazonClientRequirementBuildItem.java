package io.quarkiverse.amazon.common.deployment;

import org.jboss.jandex.DotName;

import io.quarkus.builder.item.MultiBuildItem;

/** One named client to assemble, whether requested directly or as a dependency of another client. */
public final class AmazonClientRequirementBuildItem extends MultiBuildItem {
    private final DotName className;
    private final String name;

    public AmazonClientRequirementBuildItem(DotName className, String name) {
        this.className = className;
        this.name = name;
    }

    public DotName getClassName() {
        return className;
    }

    public String getName() {
        return name;
    }
}
