package io.quarkiverse.amazon.devservices.s3;

import java.util.Set;

import io.quarkiverse.amazon.common.deployment.spi.DevServicesAwsClientTarget;
import io.quarkiverse.amazon.common.runtime.DevServicesBuildTimeConfig;
import io.quarkus.builder.item.MultiBuildItem;

/** Requests S3 resources and a scoped local connection after the consumer has checked its Dev Services eligibility. */
public final class RequireS3DevServicesBuildItem extends MultiBuildItem {
    public final DevServicesBuildTimeConfig config;
    public final Set<String> buckets;
    public final DevServicesAwsClientTarget target;

    public RequireS3DevServicesBuildItem(DevServicesBuildTimeConfig config, Set<String> buckets,
            DevServicesAwsClientTarget target) {
        this.config = config;
        this.buckets = Set.copyOf(buckets);
        this.target = target;
    }
}
