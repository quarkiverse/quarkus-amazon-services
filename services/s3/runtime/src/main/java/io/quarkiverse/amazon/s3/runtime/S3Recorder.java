package io.quarkiverse.amazon.s3.runtime;

import java.util.Optional;

import io.quarkiverse.amazon.common.runtime.AmazonClientRecorder;
import io.quarkiverse.amazon.common.runtime.AmazonSdkConfig;
import io.quarkiverse.amazon.common.runtime.AsyncHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.common.runtime.ResolvedHttpClientConfig;
import io.quarkiverse.amazon.common.runtime.SyncHttpClientConfig;
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.runtime.annotations.Recorder;
import software.amazon.awssdk.awscore.client.builder.AwsAsyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;
import software.amazon.awssdk.awscore.presigner.SdkPresigner;
import software.amazon.awssdk.http.auth.aws.signer.RegionSet;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3AsyncClientBuilder;
import software.amazon.awssdk.services.s3.S3BaseClientBuilder;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.multipart.MultipartConfiguration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.utils.Validate;

@Recorder
public class S3Recorder extends AmazonClientRecorder {

    final RuntimeValue<S3Config> config;
    final RuntimeValue<AmazonSdkConfig> globalConfig;

    public S3Recorder(RuntimeValue<S3Config> config, RuntimeValue<AmazonSdkConfig> globalConfig) {
        this.config = config;
        this.globalConfig = globalConfig;
    }

    @Override
    public RuntimeValue<S3Config> getAmazonClientsConfig() {
        return config;
    }

    @Override
    public AsyncHttpClientConfig getAsyncClientConfig() {
        return ResolvedHttpClientConfig.async(config.getValue().asyncClient(), globalConfig.getValue().asyncClient());
    }

    @Override
    public SyncHttpClientConfig getSyncClientConfig() {
        return ResolvedHttpClientConfig.sync(config.getValue().syncClient(), globalConfig.getValue().syncClient());
    }

    @Override
    public AwsSyncClientBuilder<?, ?> getSyncClientBuilder() {
        return getSyncBuilder(ClientUtil.DEFAULT_CLIENT_NAME).getValue();
    }

    @Override
    public RuntimeValue<AwsSyncClientBuilder<?, ?>> getSyncBuilder(String clientName) {
        S3ClientBuilder builder = S3Client.builder();
        configureS3Client(builder, clientName);
        return new RuntimeValue<>(builder);
    }

    @Override
    public AwsAsyncClientBuilder<?, ?> getAsyncClientBuilder() {
        return getAsyncBuilder(ClientUtil.DEFAULT_CLIENT_NAME).getValue();
    }

    @Override
    public RuntimeValue<AwsAsyncClientBuilder<?, ?>> getAsyncBuilder(String clientName) {
        S3AsyncClientBuilder builder = S3AsyncClient.builder();
        configureS3Client(builder, clientName);

        S3Config.MultipartConfig multipart = config.getValue().s3ConfigFor(clientName).multipart();
        S3Config.MultipartConfig defaults = config.getValue().s3ConfigFor(ClientUtil.DEFAULT_CLIENT_NAME).multipart();
        if (multipart.enabled().or(defaults::enabled).orElse(false)) {
            builder.multipartEnabled(true);
            MultipartConfiguration.Builder multipartBuilder = MultipartConfiguration.builder();
            String prefix = config.getValue().configPrefix("quarkus.s3", clientName) + ".multipart.";
            multipart.thresholdInBytes().or(defaults::thresholdInBytes).ifPresent(value -> multipartBuilder
                    .thresholdInBytes(Validate.isPositive(value.asLongValue(), prefix + "threshold-in-bytes")));
            multipart.minimumPartSizeInBytes().or(defaults::minimumPartSizeInBytes).ifPresent(value -> multipartBuilder
                    .minimumPartSizeInBytes(
                            Validate.isPositive(value.asLongValue(), prefix + "minimum-part-size-in-bytes")));
            multipart.apiCallBufferSizeInBytes().or(defaults::apiCallBufferSizeInBytes).ifPresent(value -> multipartBuilder
                    .apiCallBufferSizeInBytes(
                            Validate.isPositive(value.asLongValue(), prefix + "api-call-buffer-size-in-bytes")));
            multipart.parallelConfiguration().maxInFlightParts().or(defaults.parallelConfiguration()::maxInFlightParts)
                    .ifPresent(value -> multipartBuilder.parallelConfiguration(parallel -> parallel.maxInFlightParts(
                            Validate.isPositive(value, prefix + "parallel-configuration.max-in-flight-parts"))));
            builder.multipartConfiguration(multipartBuilder.build());
        }

        return new RuntimeValue<>(builder);
    }

    @Override
    public RuntimeValue<SdkPresigner.Builder> createPresignerBuilder() {
        return createPresignerBuilder(ClientUtil.DEFAULT_CLIENT_NAME);
    }

    @Override
    public RuntimeValue<SdkPresigner.Builder> createPresignerBuilder(String clientName) {
        S3Presigner.Builder builder = S3Presigner.builder()
                .serviceConfiguration(s3ConfigurationBuilder(clientName).build());
        dualstack(clientName).ifPresent(builder::dualstackEnabled);
        config.getValue().s3ConfigFor(clientName).disableS3ExpressSessionAuth()
                .or(config.getValue().s3ConfigFor(ClientUtil.DEFAULT_CLIENT_NAME)::disableS3ExpressSessionAuth)
                .ifPresent(builder::disableS3ExpressSessionAuth);
        return new RuntimeValue<>(builder);
    }

    private void configureS3Client(S3BaseClientBuilder builder, String clientName) {
        builder.serviceConfiguration(s3ConfigurationBuilder(clientName).build());
        dualstack(clientName).ifPresent(builder::dualstackEnabled);
        S3Config.S3ClientConfig client = config.getValue().s3ConfigFor(clientName);
        S3Config.S3ClientConfig defaults = config.getValue().s3ConfigFor(ClientUtil.DEFAULT_CLIENT_NAME);
        client.disableMultiRegionAccessPoints().or(defaults::disableMultiRegionAccessPoints).ifPresent(value -> {
            Validate.isTrue(client.multiRegionEnabled().or(defaults::multiRegionEnabled).isEmpty(),
                    config.getValue().configPrefix("quarkus.s3", clientName)
                            + ": multi-region-enabled and disable-multi-region-access-points cannot both be configured");
            builder.disableMultiRegionAccessPoints(value);
        });
        client.disableS3ExpressSessionAuth().or(defaults::disableS3ExpressSessionAuth)
                .ifPresent(builder::disableS3ExpressSessionAuth);
        client.crossRegionAccessEnabled().or(defaults::crossRegionAccessEnabled).ifPresent(builder::crossRegionAccessEnabled);
        client.requestChecksumCalculation().or(defaults::requestChecksumCalculation)
                .ifPresent(builder::requestChecksumCalculation);
        client.responseChecksumValidation().or(defaults::responseChecksumValidation)
                .ifPresent(builder::responseChecksumValidation);
        client.sigv4aSigningRegionSet().or(defaults::sigv4aSigningRegionSet)
                .ifPresent(value -> builder.sigv4aSigningRegionSet(RegionSet.create(value)));
    }

    private Optional<Boolean> dualstack(String clientName) {
        return config.getValue().s3ConfigFor(clientName).dualstack()
                .or(config.getValue().s3ConfigFor(ClientUtil.DEFAULT_CLIENT_NAME)::dualstack);
    }

    private S3Configuration.Builder s3ConfigurationBuilder(String clientName) {
        S3Config.S3ClientConfig client = config.getValue().s3ConfigFor(clientName);
        S3Config.S3ClientConfig defaults = config.getValue().s3ConfigFor(ClientUtil.DEFAULT_CLIENT_NAME);
        S3Configuration.Builder s3ConfigBuilder = S3Configuration.builder()
                .accelerateModeEnabled(client.accelerateMode().or(defaults::accelerateMode).orElse(false))
                .chunkedEncodingEnabled(client.chunkedEncoding().or(defaults::chunkedEncoding).orElse(true))
                .pathStyleAccessEnabled(client.pathStyleAccess().or(defaults::pathStyleAccess).orElse(false))
                .useArnRegionEnabled(client.useArnRegionEnabled().or(defaults::useArnRegionEnabled).orElse(false));
        client.profileName().or(defaults::profileName).ifPresent(s3ConfigBuilder::profileName);
        // The SDK rejects the legacy checksum boolean together with either checksum policy.
        if (client.requestChecksumCalculation().or(defaults::requestChecksumCalculation).isEmpty()
                && client.responseChecksumValidation().or(defaults::responseChecksumValidation).isEmpty()) {
            s3ConfigBuilder
                    .checksumValidationEnabled(client.checksumValidation().or(defaults::checksumValidation).orElse(true));
        }
        client.expectContinueEnabled().or(defaults::expectContinueEnabled).ifPresent(s3ConfigBuilder::expectContinueEnabled);
        client.expectContinueThresholdInBytes().or(defaults::expectContinueThresholdInBytes)
                .ifPresent(value -> s3ConfigBuilder.expectContinueThresholdInBytes(Validate.isNotNegative(value.asLongValue(),
                        config.getValue().configPrefix("quarkus.s3", clientName) + ".expect-continue-threshold-in-bytes")));
        client.multiRegionEnabled().or(defaults::multiRegionEnabled).ifPresent(s3ConfigBuilder::multiRegionEnabled);
        return s3ConfigBuilder;
    }
}
