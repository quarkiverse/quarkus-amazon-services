package io.quarkiverse.amazon.s3.runtime;

import java.util.Map;
import java.util.Optional;
import java.util.Set;

import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.HasAmazonClientRuntimeConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig;
import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.quarkus.runtime.configuration.MemorySize;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefaults;
import io.smallrye.config.WithParentName;
import io.smallrye.config.WithUnnamedKey;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;

@ConfigMapping(prefix = "quarkus.s3")
@ConfigRoot(phase = ConfigPhase.RUN_TIME)
public interface S3Config extends HasAmazonClientRuntimeConfig {

    /**
     * AWS SDK client configurations
     */
    // Shares the client path with sdk(): the doc generator merges both into the same section.
    @ConfigDocSection
    @ConfigDocMapKey("client-name")
    @WithParentName
    @WithDefaults
    @WithUnnamedKey(ClientUtil.DEFAULT_CLIENT_NAME)
    Map<String, S3ClientConfig> s3Clients();

    default S3ClientConfig s3ConfigFor(String clientName) {
        return s3Clients().getOrDefault(clientName, s3Clients().get(ClientUtil.DEFAULT_CLIENT_NAME));
    }

    @ConfigGroup
    interface S3ClientConfig {

        /**
         * Enable using the accelerate endpoint when accessing S3.
         *
         * <p>
         * Accelerate endpoints allow faster transfer of objects by using Amazon CloudFront's globally distributed edge
         * locations.
         */
        @ConfigDocDefault("false")
        Optional<Boolean> accelerateMode();

        /**
         * Enable doing a validation of the checksum of an object stored in S3.
         * Superseded by the request/response checksum policies when either policy is configured.
         */
        @ConfigDocDefault("true")
        Optional<Boolean> checksumValidation();

        /**
         * Enable using chunked encoding when signing the request payload for
         * {@link software.amazon.awssdk.services.s3.model.PutObjectRequest}
         * and {@link software.amazon.awssdk.services.s3.model.UploadPartRequest}.
         */
        @ConfigDocDefault("true")
        Optional<Boolean> chunkedEncoding();

        /**
         * Enable dualstack mode for accessing S3. If you want to use IPv6 when accessing S3, dualstack
         * must be enabled.
         * An explicit common AWS dualstack-enabled setting takes precedence over this legacy setting.
         * Does not apply to the dedicated CRT client.
         *
         * @deprecated use {@code quarkus.s3.aws.dualstack-enabled} or {@code quarkus.aws.dualstack-enabled}.
         */
        @Deprecated(forRemoval = true)
        @ConfigDocDefault("false")
        Optional<Boolean> dualstack();

        /**
         * Enable using path style access for accessing S3 objects instead of DNS style access.
         * DNS style access is preferred as it will result in better load balancing when accessing S3.
         */
        @ConfigDocDefault("false")
        Optional<Boolean> pathStyleAccess();

        /**
         * Enable cross-region call to the region specified in the S3 resource ARN different than the region
         * the client was configured with.
         * If this flag is not set to 'true', the cross-region call will throw an exception.
         */
        @ConfigDocDefault("false")
        Optional<Boolean> useArnRegionEnabled();

        /** Enable the HTTP Expect: 100-continue handshake on standard clients. */
        @ConfigDocDefault("true")
        Optional<Boolean> expectContinueEnabled();

        /**
         * Payload size above which standard clients use Expect: 100-continue. Must be non-negative.
         * Zero sends the header for every non-empty payload.
         */
        @ConfigDocDefault("1M")
        Optional<MemorySize> expectContinueThresholdInBytes();

        /**
         * Enable multi-region access points on standard clients and the presigner.
         * On standard clients, cannot be combined with disable-multi-region-access-points, including inherited values.
         * <p>
         * If absent, the SDK resolves it from {@code AWS_S3_DISABLE_MULTIREGION_ACCESS_POINTS}, then the profile's
         * {@code s3_disable_multiregion_access_points}, then enables it.
         */
        Optional<Boolean> multiRegionEnabled();

        /**
         * Disable multi-region access points on standard clients. Cannot be combined with multi-region-enabled.
         * <p>
         * If absent, the SDK resolves it from {@code AWS_S3_DISABLE_MULTIREGION_ACCESS_POINTS}, then the profile's
         * {@code s3_disable_multiregion_access_points}, then {@code false}.
         */
        Optional<Boolean> disableMultiRegionAccessPoints();

        /**
         * Disable S3 Express session authentication on standard clients, the CRT client and the presigner.
         * <p>
         * If absent, the SDK resolves it from {@code AWS_S3_DISABLE_EXPRESS_SESSION_AUTH}, then the profile's
         * {@code s3_disable_express_session_auth}, then {@code false}.
         */
        Optional<Boolean> disableS3ExpressSessionAuth();

        /**
         * Enable access to buckets in regions other than the client region. This differs from use-arn-region-enabled.
         * On the dedicated CRT client only, an absent value retains the legacy use-arn-region-enabled fallback.
         */
        @ConfigDocDefault("false")
        Optional<Boolean> crossRegionAccessEnabled();

        /**
         * When to calculate request checksums on standard and dedicated CRT clients.
         * <p>
         * If absent, the SDK resolves it from {@code AWS_REQUEST_CHECKSUM_CALCULATION}, then the profile's
         * {@code request_checksum_calculation}, then {@code when-supported}.
         */
        Optional<RequestChecksumCalculation> requestChecksumCalculation();

        /**
         * When to validate response checksums on standard and dedicated CRT clients.
         * <p>
         * If absent, the SDK resolves it from {@code AWS_RESPONSE_CHECKSUM_VALIDATION}, then the profile's
         * {@code response_checksum_validation}, then {@code when-supported}.
         */
        Optional<ResponseChecksumValidation> responseChecksumValidation();

        /** Comma-separated SigV4a signing regions, including region patterns or '*'. Standard clients only. */
        Optional<Set<String>> sigv4aSigningRegionSet();

        /**
         * Define the profile name that should be consulted to determine the default value of {@link #useArnRegionEnabled}.
         * This is not used, if the {@link #useArnRegionEnabled} is configured to 'true'.
         * <p>
         * If not specified, the value in `AWS_PROFILE` environment variable or `aws.profile` system property is used and
         * defaults to `default` name.
         *
         * @deprecated use {@code quarkus.s3.default-profile-name}, which the SDK also uses for this setting and applies
         *             to the other profile-based settings of the client.
         */
        @Deprecated(forRemoval = true)
        Optional<String> profileName();

        /**
         * Multipart transfer configuration for the standard S3 asynchronous client
         */
        @ConfigDocSection
        MultipartConfig multipart();

        /** AWS CRT-based S3 client configuration. */
        @ConfigDocSection
        S3CrtConfig crtClient();
    }

    /**
     * Sync HTTP transport configurations
     */
    @ConfigDocSection
    SyncHttpClientConfig syncClient();

    /**
     * Async HTTP transport configurations
     */
    @ConfigDocSection
    AsyncHttpClientConfig asyncClient();

    @ConfigGroup
    interface MultipartConfig {

        /**
         * Enable automatic multipart transfers for the standard S3 asynchronous client, with either Netty or the AWS CRT HTTP
         * transport. Includes direct calls and transfers through the Transfer Manager.
         * Named clients inherit absent settings from the default client.
         * Does not apply to the synchronous client or the dedicated {@code @S3Crt} client.
         */
        @ConfigDocDefault("false")
        Optional<Boolean> enabled();

        /**
         * Size above which a transfer uses multipart when enabled. Must be greater than zero.
         * If not set, the AWS SDK default is used.
         */
        @ConfigDocDefault("Same as minimum-part-size-in-bytes")
        Optional<MemorySize> thresholdInBytes();

        /**
         * Minimum part size for multipart transfers when enabled. Must be greater than zero.
         * If not set, the AWS SDK default is used.
         */
        @ConfigDocDefault("8M")
        Optional<MemorySize> minimumPartSizeInBytes();

        /** Maximum buffer size for an API call during multipart transfers. Must be greater than zero. */
        @ConfigDocDefault("4 x minimum-part-size-in-bytes")
        Optional<MemorySize> apiCallBufferSizeInBytes();

        /** Parallel multipart upload configuration. */
        @ConfigDocSection
        ParallelConfig parallelConfiguration();
    }

    @ConfigGroup
    interface ParallelConfig {
        /** Maximum upload parts in flight at once. Must be greater than zero. */
        @ConfigDocDefault("50")
        Optional<Integer> maxInFlightParts();
    }
}
