package io.quarkiverse.amazon.fake.deployment;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.fake.runtime.FakeConfig;
import io.quarkiverse.amazon.fake.runtime.FakeRecorder;
import io.quarkus.runtime.RuntimeValue;
import io.smallrye.config.SmallRyeConfigBuilder;
import io.smallrye.config.common.MapBackedConfigSource;
import software.amazon.awssdk.awscore.client.config.AwsClientOption;
import software.amazon.awssdk.awscore.endpoints.AccountIdEndpointMode;
import software.amazon.awssdk.core.client.config.SdkClientConfiguration;
import software.amazon.awssdk.services.fake.endpoints.FakeClientContextParams;
import software.amazon.awssdk.utils.AttributeMap;

/** Service-specific settings generated from the fake service model, applied to the default and named builders. */
class ServiceSpecificConfigTest {
    private static final String PREFIX = "quarkus.fake-service";

    @Test
    void namedClientsOverrideOrInheritEachSettingIncludingExplicitFalse() throws Exception {
        FakeConfig config = config(Map.of(
                PREFIX + ".enable-endpoint-discovery", "true",
                PREFIX + ".service-type", "default-type",
                PREFIX + ".checksum-validation-enabled", "true",
                PREFIX + ".account-id-endpoint-mode", "preferred",
                PREFIX + ".sigv4a-signing-region-set", "us-east-1,eu-west-1",
                PREFIX + ".\"named\".enable-endpoint-discovery", "false",
                PREFIX + ".\"named\".service-type", "named-type",
                PREFIX + ".\"named\".checksum-validation-enabled", "false",
                PREFIX + ".\"named\".account-id-endpoint-mode", "required",
                PREFIX + ".\"named\".sigv4a-signing-region-set", "*"));
        for (String name : new String[] { ClientUtil.DEFAULT_CLIENT_NAME, "unconfigured" }) {
            assertBuilders(config, name, true, "default-type", true, AccountIdEndpointMode.PREFERRED,
                    Set.of("us-east-1", "eu-west-1"));
        }
        assertBuilders(config, "named", false, "named-type", false, AccountIdEndpointMode.REQUIRED, Set.of("*"));
    }

    @Test
    void namedSettingsApplyIndividuallyAndAbsentSettingsKeepSdkDefaults() throws Exception {
        FakeConfig config = config(Map.of(
                PREFIX + ".enable-endpoint-discovery", "true",
                PREFIX + ".checksum-validation-enabled", "false",
                PREFIX + ".service-type", "default-type",
                PREFIX + ".account-id-endpoint-mode", "preferred",
                PREFIX + ".sigv4a-signing-region-set", "us-east-1",
                PREFIX + ".\"named\".checksum-validation-enabled", "true"));
        Set<String> regions = Set.of("us-east-1");
        for (String name : new String[] { ClientUtil.DEFAULT_CLIENT_NAME, "unconfigured" }) {
            assertBuilders(config, name, true, "default-type", false, AccountIdEndpointMode.PREFERRED, regions);
            assertBuilders(config(Map.of()), name, false, null, null, null, null);
        }
        // A configured named client still inherits each setting it leaves unset.
        assertBuilders(config, "named", true, "default-type", true, AccountIdEndpointMode.PREFERRED, regions);
    }

    private void assertBuilders(FakeConfig config, String name, boolean discovery, String serviceType, Boolean checksums,
            AccountIdEndpointMode accountMode, Set<String> regions) throws Exception {
        FakeRecorder recorder = new FakeRecorder(new RuntimeValue<>(config), null);
        Object[] builders = ClientUtil.isDefaultClient(name)
                ? new Object[] { recorder.getSyncClientBuilder(), recorder.getAsyncClientBuilder() }
                : new Object[] { recorder.getSyncBuilder(name).getValue(), recorder.getAsyncBuilder(name).getValue() };
        for (Object builder : builders) {
            // The SDK exposes no getters for these settings on its client builders.
            assertEquals(discovery, FakeClientInspector.field(builder, "endpointDiscoveryEnabled"), name);
            var contextParams = (AttributeMap.Builder) FakeClientInspector.field(builder, "clientContextParams");
            assertEquals(serviceType, contextParams.get(FakeClientContextParams.SERVICE_TYPE), name);
            assertEquals(checksums, contextParams.get(FakeClientContextParams.CHECKSUM_VALIDATION_ENABLED), name);
            Function<AwsClientOption<?>, Object> option = key -> ((SdkClientConfiguration.Builder) FakeClientInspector
                    .field(builder, "clientConfiguration")).option(key);
            assertEquals(accountMode, option.apply(AwsClientOption.ACCOUNT_ID_ENDPOINT_MODE), name);
            assertEquals(regions, option.apply(AwsClientOption.AWS_SIGV4A_SIGNING_REGION_SET), name);
        }
    }

    private FakeConfig config(Map<String, String> properties) {
        return new SmallRyeConfigBuilder().addDefaultInterceptors().withMapping(FakeConfig.class)
                .withSources(new MapBackedConfigSource("test", properties) {
                }).build().getConfigMapping(FakeConfig.class);
    }
}
