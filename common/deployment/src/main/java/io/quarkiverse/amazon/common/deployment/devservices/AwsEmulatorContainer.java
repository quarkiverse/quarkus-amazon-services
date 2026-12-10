package io.quarkiverse.amazon.common.deployment.devservices;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;

import org.eclipse.microprofile.config.Config;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.ContainerState;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.ImageFromDockerfile;
import org.testcontainers.utility.DockerImageName;

import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.exception.NotFoundException;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports.Binding;

import io.quarkiverse.amazon.common.deployment.spi.AwsStackContainer;
import io.quarkiverse.amazon.common.runtime.AwsEmulatorDevServicesBuildTimeConfig;
import io.quarkus.devservices.common.StartableContainer;
import io.quarkus.runtime.util.HashUtil;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.awscore.client.builder.AwsClientBuilder;
import software.amazon.awssdk.core.client.config.SdkAdvancedClientOption;
import software.amazon.awssdk.http.SdkHttpClient;
import software.amazon.awssdk.http.SdkHttpConfigurationOption;
import software.amazon.awssdk.profiles.ProfileFile;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.utils.AttributeMap;

final class AwsEmulatorContainer extends StartableContainer<GenericContainer<?>>
        implements AwsEmulatorDevServicesProcessor.Connection {
    private static final int DEFAULT_PORT = 9297;
    private static final long MEMORY_LIMIT = 2L * 1024 * 1024 * 1024;
    private static final String EMULATOR_HOME = "/home/emulator";
    private static final Region REGION = Region.US_EAST_1;
    private static final String CREDENTIALS_FILE = "emulator_credentials";
    private static final String TRUSTSTORE_FILE = "truststore.p12";
    private static final String TRUSTSTORE_PASSWORD = "changeit";
    private static final String PACKAGE_VERSION = "1.0.1111";

    private final int port;
    private final Config applicationConfig;
    private Stack stack;

    AwsEmulatorContainer(AwsEmulatorDevServicesBuildTimeConfig config, Map<String, String> environment,
            Config applicationConfig, boolean shared) {
        super(createContainer(config, environment, shared), container -> endpoint(container.getMappedPort(port(config))));
        port = port(config);
        this.applicationConfig = applicationConfig;
    }

    static int port(AwsEmulatorDevServicesBuildTimeConfig config) {
        int port = config.port().orElse(DEFAULT_PORT);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("quarkus.aws.devservices.aws-emulator.port must be between 1 and 65535");
        }
        return port;
    }

    private static String endpoint(int hostPort) {
        return "https://127.0.0.1:" + hostPort;
    }

    private static GenericContainer<?> createContainer(AwsEmulatorDevServicesBuildTimeConfig config,
            Map<String, String> environment, boolean shared) {
        int port = port(config);
        Binding binding = config.port().isPresent() ? Binding.bindIpAndPort("127.0.0.1", port) : Binding.bindIp("127.0.0.1");
        GenericContainer<?> container = config.imageName()
                .<GenericContainer<?>> map(name -> new GenericContainer<>(DockerImageName.parse(name)))
                .orElseGet(() -> fromOfficialPackage().withImagePullPolicy(ignored -> false));
        AbstractDevServicesAwsStackProcessor.configureHostAccess(container);
        if (shared) {
            container.withLabel(AwsEmulatorDevServicesProcessor.LABEL, config.serviceName());
        }
        return container.withEnv("EMULATOR_TELEMETRY", "off")
                .withEnv(environment)
                .withEnv("HOME", EMULATOR_HOME)
                .withCommand("--bind", "0.0.0.0", "--port", Integer.toString(port), "--auth", "on")
                .withExposedPorts(port)
                .withCreateContainerCmdModifier(command -> command.getHostConfig()
                        .withPortBindings(new PortBinding(binding, ExposedPort.tcp(port)))
                        .withMemory(MEMORY_LIMIT).withMemorySwap(MEMORY_LIMIT))
                .waitingFor(Wait.forLogMessage(".*emulator server information.*\\n", 1)
                        .withStartupTimeout(Duration.ofMinutes(2)));
    }

    private static GenericContainer<?> fromOfficialPackage() {
        var docker = DockerClientFactory.instance().client();
        String engineArchitecture = docker.infoCmd().exec().getArchitecture();
        String rpmArchitecture = switch (engineArchitecture) {
            case "amd64", "x86_64" -> "x86_64";
            case "arm64", "aarch64" -> "aarch64";
            default -> throw new IllegalArgumentException("AWS Emulator provides Linux packages for amd64 and arm64. "
                    + "Set quarkus.aws.devservices.aws-emulator.image-name for engine architecture " + engineArchitecture);
        };
        String dockerfile;
        try (var resource = AwsEmulatorContainer.class.getResourceAsStream("/aws-emulator/Dockerfile")) {
            dockerfile = new String(resource.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to read the AWS Emulator Dockerfile", e);
        }
        String tag = "localhost/quarkus-aws-emulator:" + PACKAGE_VERSION + "-" + rpmArchitecture + "-"
                + HashUtil.sha256(dockerfile).substring(0, 16);
        try {
            docker.inspectImageCmd(tag).exec();
            return new GenericContainer<>(DockerImageName.parse(tag));
        } catch (NotFoundException e) {
            return new GenericContainer<>(new ImageFromDockerfile(tag, false)
                    .withFileFromString("Dockerfile", dockerfile)
                    .withBuildArg("EMULATOR_VERSION", PACKAGE_VERSION));
        }
    }

    @Override
    public void start() {
        try {
            super.start();
            stack = connect(getContainer(), port, getConnectionInfo(), applicationConfig);
        } catch (RuntimeException e) {
            try {
                close();
            } catch (RuntimeException closeFailure) {
                e.addSuppressed(closeFailure);
            }
            throw e;
        }
    }

    private static Stack connect(ContainerState container, int port, String endpoint, Config applicationConfig) {
        Path directory = null;
        try {
            directory = Files.createTempDirectory("quarkus-aws-emulator-");
            String statePath = EMULATOR_HOME + "/.aws/emulator/" + port + "/";
            Path credentials = directory.resolve(CREDENTIALS_FILE);
            container.copyFileFromContainer(statePath + CREDENTIALS_FILE, input -> Files.copy(input, credentials));
            writeTrustStore(container, statePath + "ca.pem", directory.resolve(TRUSTSTORE_FILE));
            var stack = new Stack(URI.create(endpoint), directory, applicationConfig);
            verifyHealth(stack);
            var state = container.getCurrentContainerInfo().getState();
            if (!Boolean.TRUE.equals(state.getRunning())
                    || !Objects.equals(container.getContainerInfo().getState().getStartedAt(), state.getStartedAt())) {
                throw new IllegalStateException("AWS Emulator changed state while loading its connection files");
            }
            return stack;
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            if (directory != null) {
                try {
                    deleteConnectionFiles(directory);
                } catch (RuntimeException closeFailure) {
                    e.addSuppressed(closeFailure);
                }
            }
            throw new IllegalStateException(
                    "Unable to load connection files for AWS Emulator Dev Services and verify its local HTTPS endpoint", e);
        }
    }

    private static void writeTrustStore(ContainerState container, String certificatePath, Path path)
            throws IOException, GeneralSecurityException {
        var certificate = container.copyFileFromContainer(certificatePath,
                input -> CertificateFactory.getInstance("X.509").generateCertificate(input));
        var store = KeyStore.getInstance("PKCS12");
        store.load(null, null);
        store.setCertificateEntry("aws-emulator", certificate);
        // The file-store validator requires a password even for a store containing only public certificates.
        try (var output = Files.newOutputStream(path)) {
            store.store(output, TRUSTSTORE_PASSWORD.toCharArray());
        }
    }

    private static void verifyHealth(Stack started) throws Exception {
        var context = SSLContext.getInstance("TLS");
        context.init(null, started.trustManagers(), null);
        try (var client = HttpClient.newBuilder().sslContext(context).connectTimeout(Duration.ofSeconds(5)).build()) {
            var request = HttpRequest.newBuilder(started.getEndpoint().resolve("/__admin/health"))
                    .timeout(Duration.ofSeconds(10)).build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200 || !response.body().strip().equals("ok")) {
                throw new IllegalStateException("AWS Emulator health check returned HTTP " + response.statusCode());
            }
        }
    }

    @Override
    public Stack stack() {
        return stack;
    }

    @Override
    public void close() {
        try {
            super.close();
        } finally {
            if (stack != null) {
                deleteConnectionFiles(stack.directory());
            }
        }
    }

    private static void deleteConnectionFiles(Path directory) {
        try {
            Files.deleteIfExists(directory.resolve(CREDENTIALS_FILE));
            Files.deleteIfExists(directory.resolve(TRUSTSTORE_FILE));
            Files.deleteIfExists(directory);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to remove AWS Emulator connection files", e);
        }
    }

    static final class Attached implements ContainerState, AwsEmulatorDevServicesProcessor.Connection {
        private final InspectContainerResponse info;
        private final int port;
        private final String endpoint;
        private final Config applicationConfig;
        private Stack stack;

        Attached(InspectContainerResponse info, int hostPort, int port, Config applicationConfig) {
            this.info = info;
            this.port = port;
            this.endpoint = endpoint(hostPort);
            this.applicationConfig = applicationConfig;
        }

        @Override
        public InspectContainerResponse getContainerInfo() {
            return info;
        }

        @Override
        public String getContainerId() {
            return info.getId();
        }

        @Override
        public List<Integer> getExposedPorts() {
            return List.of(port);
        }

        @Override
        public String getConnectionInfo() {
            return endpoint;
        }

        @Override
        public void start() {
            stack = connect(this, port, endpoint, applicationConfig);
        }

        @Override
        public Stack stack() {
            return stack;
        }

        @Override
        public void close() {
            if (stack != null) {
                deleteConnectionFiles(stack.directory());
            }
        }
    }

    static final class Stack implements AwsStackContainer {
        private final URI endpoint;
        private final Path directory;
        private final AwsBasicCredentials credentials;
        private final Config applicationConfig;

        Stack(URI endpoint, Path directory, Config applicationConfig) {
            this.endpoint = endpoint;
            this.directory = directory;
            this.applicationConfig = applicationConfig;
            try {
                var profile = ProfileFile.builder().type(ProfileFile.Type.CREDENTIALS)
                        .content(directory.resolve(CREDENTIALS_FILE)).build().profile("default").orElseThrow();
                credentials = AwsBasicCredentials.create(profile.properties().get("aws_access_key_id"),
                        profile.properties().get("aws_secret_access_key"));
            } catch (RuntimeException e) {
                throw new IllegalStateException("Unable to load credentials generated by AWS Emulator", e);
            }
        }

        @Override
        public URI getEndpoint() {
            return endpoint;
        }

        Path directory() {
            return directory;
        }

        @Override
        public String getRegion() {
            return REGION.id();
        }

        @Override
        public String getAccessKey() {
            return credentials.accessKeyId();
        }

        @Override
        public String getSecretKey() {
            return credentials.secretAccessKey();
        }

        @Override
        public Map<String, String> sdkProperties() {
            return Map.of("advanced.disable-host-prefix-injection", "true");
        }

        @Override
        public void addTransportProperties(Map<String, String> properties, String prefix) {
            for (String transport : new String[] { "sync-client", "async-client" }) {
                String suffix = "." + transport + ".tls-trust-managers-provider";
                String target = prefix + suffix;
                // A service-level store overrides a global one, so only an explicit setting on this transport wins.
                if (applicationConfig.getOptionalValue(target + ".type", String.class).isEmpty()) {
                    properties.put(target + ".type", "file-store");
                    properties.put(target + ".file-store.type", "PKCS12");
                    properties.put(target + ".file-store.path", directory.resolve(TRUSTSTORE_FILE).toString());
                    properties.put(target + ".file-store.password", TRUSTSTORE_PASSWORD);
                }
            }
        }

        @Override
        public <B extends AwsClientBuilder<B, ?>> B configure(B builder) {
            return AwsStackContainer.super.configure(builder)
                    .overrideConfiguration(config -> config.putAdvancedOption(
                            SdkAdvancedClientOption.DISABLE_HOST_PREFIX_INJECTION, true));
        }

        @Override
        public SdkHttpClient.Builder<?> provisioningHttpClient(SdkHttpClient.Builder<?> builder) {
            return new ProvisioningHttpClient(builder, this);
        }

        private TrustManager[] trustManagers() {
            try (var input = Files.newInputStream(directory.resolve(TRUSTSTORE_FILE))) {
                var store = KeyStore.getInstance("PKCS12");
                store.load(input, TRUSTSTORE_PASSWORD.toCharArray());
                if (store.size() == 0) {
                    throw new IllegalStateException("AWS Emulator generated an empty TLS truststore");
                }
                var factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                factory.init(store);
                return factory.getTrustManagers();
            } catch (IOException | GeneralSecurityException e) {
                throw new IllegalStateException("Unable to load the TLS truststore generated by AWS Emulator", e);
            }
        }

        private record ProvisioningHttpClient(SdkHttpClient.Builder<?> transport, Stack stack)
                implements
                    SdkHttpClient.Builder<ProvisioningHttpClient> {
            @Override
            public SdkHttpClient buildWithDefaults(AttributeMap defaults) {
                return transport.buildWithDefaults(defaults.toBuilder()
                        .put(SdkHttpConfigurationOption.TLS_TRUST_MANAGERS_PROVIDER, stack::trustManagers).build());
            }
        }
    }
}
