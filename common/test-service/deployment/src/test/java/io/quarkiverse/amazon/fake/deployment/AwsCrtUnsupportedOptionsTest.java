package io.quarkiverse.amazon.fake.deployment;

import static io.quarkiverse.amazon.fake.deployment.FakeClientInspector.httpClientName;
import static io.quarkiverse.amazon.fake.deployment.SdkHttpClients.AWS_CRT;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.logging.Level;

import jakarta.inject.Inject;

import org.jboss.logmanager.formatters.PatternFormatter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import io.quarkus.test.QuarkusExtensionTest;
import software.amazon.awssdk.services.fake.FakeAsyncClient;
import software.amazon.awssdk.services.fake.FakeClient;

public class AwsCrtUnsupportedOptionsTest {

    @Inject
    FakeClient sync;

    @Inject
    FakeAsyncClient async;

    @RegisterExtension
    static final QuarkusExtensionTest config = new QuarkusExtensionTest()
            .setForcedDependencies(SdkHttpClients.of(AWS_CRT))
            .withApplicationRoot(jar -> jar.addClasses(SdkHttpClients.class, FakeClientInspector.class)
                    .addAsResource("crt-http-config.properties", "application.properties"))
            .overrideConfigKey("quarkus.fake-service.devservices.enabled", "false")
            .overrideConfigKey("quarkus.fake-service.aws.region", "us-east-1")
            .overrideConfigKey("quarkus.fake-service.sync-client.type", "aws-crt")
            .overrideConfigKey("quarkus.fake-service.async-client.type", "aws-crt")
            .overrideConfigKey("quarkus.fake-service.sync-client.socket-timeout", "30S")
            .overrideConfigKey("quarkus.fake-service.sync-client.tls-trust-managers-provider.type", "trust-all")
            .overrideConfigKey("quarkus.aws.sync-client.tls-key-managers-provider.type", "system-property")
            .overrideConfigKey("quarkus.fake-service.async-client.read-timeout", "30S")
            .overrideConfigKey("quarkus.fake-service.async-client.tls-negotiation-timeout", "5S")
            .overrideConfigKey("quarkus.fake-service.async-client.http2.initial-window-size", "1048576")
            .overrideConfigKey("quarkus.fake-service.async-client.event-loop.override", "false")
            .overrideConfigKey("quarkus.fake-service.async-client.tls-key-managers-provider.type", "file-store")
            .overrideConfigKey("quarkus.aws.async-client.tls-trust-managers-provider.file-store.path", "emulator.p12")
            .setLogRecordPredicate(r -> r.getLevel().intValue() == Level.WARNING.intValue()
                    && (r.getMessage().contains("ignores the configured")
                            || r.getMessage().startsWith("Deprecated configuration property")))
            .assertLogRecords(records -> {
                var messages = records.stream().map(new PatternFormatter("%s")::format).sorted().toList();
                assertEquals(List.of(
                        warning("async", "event-loop"),
                        warning("async", "http2"),
                        warning("async", "read-timeout"),
                        warning("async", "tls-key-managers-provider"),
                        warning("async", "tls-trust-managers-provider.file-store"),
                        warning("sync", "socket-timeout"),
                        warning("sync", "tls-key-managers-provider")),
                        messages.stream().filter(message -> message.contains("ignores the configured")).toList());
                assertEquals(List.of(
                        "quarkus.fake-service.async-client.crt.connection-acquisition-timeout",
                        "quarkus.fake-service.async-client.crt.connection-max-idle-time",
                        "quarkus.fake-service.async-client.crt.max-concurrency",
                        "quarkus.fake-service.async-client.crt.tcp-keep-alive.enabled",
                        "quarkus.fake-service.async-client.crt.tls-negotiation-timeout"),
                        messages.stream().filter(message -> message.startsWith("Deprecated configuration property"))
                                .map(message -> message.split(" ")[3]).toList());
            });

    @Test
    void startsBothCrtClients() {
        assertEquals("AwsCommonRuntime", httpClientName(sync));
        assertEquals("AwsCommonRuntime", httpClientName(async));
    }

    private static String warning(String transport, String setting) {
        return "The aws-crt transport for `quarkus.fake-service." + transport + "-client` ignores the configured `" + setting
                + "` setting.";
    }
}
