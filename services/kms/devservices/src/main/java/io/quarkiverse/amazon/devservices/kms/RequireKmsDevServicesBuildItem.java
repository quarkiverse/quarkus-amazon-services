package io.quarkiverse.amazon.devservices.kms;

import java.util.Set;

import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsClientTarget;
import io.quarkiverse.amazon.common.runtime.DevServicesBuildTimeConfig;
import io.quarkus.builder.item.MultiBuildItem;

/** Requests KMS aliases and a scoped local connection after the consumer has checked its Dev Services eligibility. */
public final class RequireKmsDevServicesBuildItem extends MultiBuildItem {
    public final DevServicesBuildTimeConfig config;
    public final Set<String> aliases;
    public final DevServicesAwsClientTarget target;

    public RequireKmsDevServicesBuildItem(DevServicesBuildTimeConfig config, Set<String> aliases,
            DevServicesAwsClientTarget target) {
        this.config = config;
        this.aliases = Set.copyOf(aliases);
        this.target = target;
    }
}
