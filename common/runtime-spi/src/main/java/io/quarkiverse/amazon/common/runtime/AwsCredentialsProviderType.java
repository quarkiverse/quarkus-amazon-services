package io.quarkiverse.amazon.common.runtime;

import java.net.URI;
import java.time.Duration;

import io.quarkiverse.amazon.common.runtime.AwsCredentialsProviderConfig.ProfileCredentialsProviderConfig;
import io.quarkus.arc.Arc;
import software.amazon.awssdk.auth.credentials.AnonymousCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.auth.credentials.ContainerCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.EnvironmentVariableCredentialsProvider;
import software.amazon.awssdk.auth.credentials.InstanceProfileCredentialsProvider;
import software.amazon.awssdk.auth.credentials.ProcessCredentialsProvider;
import software.amazon.awssdk.auth.credentials.ProfileCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.auth.credentials.SystemPropertyCredentialsProvider;

public enum AwsCredentialsProviderType {
    DEFAULT {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            DefaultCredentialsProvider.Builder builder = DefaultCredentialsProvider.builder()
                    .asyncCredentialUpdateEnabled(config.defaultProvider().asyncCredentialUpdateEnabled().orElse(false))
                    .reuseLastProviderEnabled(config.defaultProvider().reuseLastProviderEnabled().orElse(true));
            config.defaultProvider().profileName().ifPresent(builder::profileName);
            return builder.build();
        }
    },
    STATIC {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            if (!config.staticProvider().accessKeyId().isPresent()
                    || !config.staticProvider().secretAccessKey().isPresent()) {
                throw new RuntimeConfigurationError(
                        String.format("%1$s.credentials.static-provider.access-key-id and "
                                + "%1$s.credentials.static-provider.secret-access-key cannot be empty if STATIC credentials provider used.",
                                configKeyRoot));
            }
            var cfg = config.staticProvider();
            if (cfg.expirationTime().isPresent() && cfg.sessionToken().isEmpty()) {
                throw new RuntimeConfigurationError(configKeyRoot
                        + ".credentials.static-provider.expiration-time requires credentials.static-provider.session-token.");
            }
            if (cfg.sessionToken().isPresent()) {
                AwsSessionCredentials.Builder builder = AwsSessionCredentials.builder()
                        .accessKeyId(cfg.accessKeyId().get()).secretAccessKey(cfg.secretAccessKey().get())
                        .sessionToken(cfg.sessionToken().get());
                cfg.accountId().ifPresent(builder::accountId);
                cfg.expirationTime().ifPresent(builder::expirationTime);
                return StaticCredentialsProvider.create(builder.build());
            }
            AwsBasicCredentials.Builder builder = AwsBasicCredentials.builder()
                    .accessKeyId(cfg.accessKeyId().get()).secretAccessKey(cfg.secretAccessKey().get());
            cfg.accountId().ifPresent(builder::accountId);
            return StaticCredentialsProvider.create(builder.build());
        }
    },

    SYSTEM_PROPERTY {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            return SystemPropertyCredentialsProvider.create();
        }
    },
    ENV_VARIABLE {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            return EnvironmentVariableCredentialsProvider.create();
        }
    },
    PROFILE {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            ProfileCredentialsProviderConfig cfg = config.profileProvider();
            ProfileCredentialsProvider.Builder builder = ProfileCredentialsProvider.builder();
            cfg.profileName().ifPresent(builder::profileName);

            return builder.build();
        }
    },
    CONTAINER {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            ContainerCredentialsProvider.Builder builder = ContainerCredentialsProvider.builder();
            var cfg = config.containerProvider();
            cfg.asyncCredentialUpdateEnabled().ifPresent(builder::asyncCredentialUpdateEnabled);
            cfg.asyncThreadName().ifPresent(builder::asyncThreadName);
            cfg.endpoint().ifPresent(value -> builder.endpoint(validateMetadataEndpoint(value,
                    configKeyRoot + ".credentials.container-provider.endpoint")));
            return builder.build();
        }
    },
    INSTANCE_PROFILE {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            InstanceProfileCredentialsProvider.Builder builder = InstanceProfileCredentialsProvider.builder();
            var cfg = config.instanceProfileProvider();
            cfg.asyncCredentialUpdateEnabled().ifPresent(builder::asyncCredentialUpdateEnabled);
            cfg.asyncThreadName().ifPresent(builder::asyncThreadName);
            cfg.endpoint().ifPresent(value -> builder.endpoint(validateMetadataEndpoint(value,
                    configKeyRoot + ".credentials.instance-profile-provider.endpoint")));
            cfg.profileName().ifPresent(builder::profileName);
            cfg.staleTime().ifPresent(value -> {
                if (value.isNegative()) {
                    throw new RuntimeConfigurationError(configKeyRoot
                            + ".credentials.instance-profile-provider.stale-time must not be negative.");
                }
                builder.staleTime(value);
            });
            return builder.build();
        }
    },
    PROCESS {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            if (!config.processProvider().command().isPresent()) {
                throw new RuntimeConfigurationError(
                        String.format(
                                "%s.credentials.process-provider.command cannot be empty if PROCESS credentials provider used.",
                                configKeyRoot));
            }
            ProcessCredentialsProvider.Builder builder = ProcessCredentialsProvider.builder()
                    .asyncCredentialUpdateEnabled(config.processProvider().asyncCredentialUpdateEnabled().orElse(false));

            builder.credentialRefreshThreshold(
                    config.processProvider().credentialRefreshThreshold().orElse(Duration.ofSeconds(15)));
            builder.processOutputLimit(config.processProvider().processOutputLimit()
                    .map(size -> size.asLongValue()).orElse(1024L * 1024));
            builder.command(config.processProvider().command().get());
            config.processProvider().staticAccountId().ifPresent(builder::staticAccountId);

            return builder.build();
        }
    },
    CUSTOM {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            String beanName = config.customProvider().name().orElseThrow(() -> new RuntimeConfigurationError(
                    String.format(
                            "%s.credentials.custom-provider.name cannot be empty if CUSTOM credentials provider used.",
                            configKeyRoot)));
            AwsCredentialsProvider credentialsProvider = (AwsCredentialsProvider) Arc.container().instance(beanName).get();
            if (credentialsProvider == null) {
                throw new RuntimeConfigurationError(
                        String.format("cannot find bean '%s' specified in %s.credentials.custom-provider.name", beanName,
                                configKeyRoot));
            }
            return credentialsProvider;
        }
    },
    ANONYMOUS {
        @Override
        public AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot) {
            return AnonymousCredentialsProvider.create();
        }
    };

    private static String validateMetadataEndpoint(String endpoint, String key) {
        try {
            URI uri = URI.create(endpoint);
            if (("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getRawUserInfo() == null && uri.getRawQuery() == null
                    && uri.getRawFragment() == null) {
                return endpoint;
            }
        } catch (IllegalArgumentException ignored) {
            // URI parser errors can contain credentials, so do not retain the cause.
        }
        throw new RuntimeConfigurationError(key
                + " must be an absolute HTTP(S) URI with a host and without user-info, query or fragment.");
    }

    /** Creates the provider; configKeyRoot is the full AWS group prefix, for example quarkus.s3.aws. */
    public abstract AwsCredentialsProvider create(AwsCredentialsProviderConfig config, String configKeyRoot);
}
