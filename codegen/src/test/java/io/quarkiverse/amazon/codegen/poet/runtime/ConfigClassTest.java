package io.quarkiverse.amazon.codegen.poet.runtime;

import static io.quarkiverse.amazon.codegen.poet.ClientTestModels.customNamesQuarkusModel;
import static io.quarkiverse.amazon.codegen.poet.ClientTestModels.restJsonQuarkusModel;
import static io.quarkiverse.amazon.codegen.poet.ClientTestModels.serviceSpecificQuarkusModel;
import static io.quarkiverse.amazon.codegen.poet.PoetMatchers.generatesTo;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import java.util.List;
import java.util.Map;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import io.quarkiverse.amazon.codegen.model.QuarkusServiceModel;
import software.amazon.awssdk.codegen.model.intermediate.OperationModel;
import software.amazon.awssdk.codegen.model.service.AuthType;
import software.amazon.awssdk.codegen.model.service.ClientContextParam;
import software.amazon.awssdk.codegen.poet.ClassSpec;

public class ConfigClassTest {

    @Test
    public void testConfigClass() {
        validateGeneration(ConfigClass::new, restJsonQuarkusModel(), "test-config-class.java");
        validateGeneration(ConfigClass::new, customNamesQuarkusModel(), "test-config-class-customnames.java");
    }

    @Test
    void serviceSpecificScalarsSupportPerPropertyNamedOverrides() {
        validateGeneration(ConfigClass::new, serviceSpecificQuarkusModel(), "test-config-class-service-specific.java");
    }

    @Test
    void endpointBasedAuthAlsoExposesSigningRegions() {
        var model = restJsonQuarkusModel();
        model.intermediateModel().getCustomizationConfig().setEnableEndpointAuthSchemeParams(true);
        String source = new ConfigClass(model).poetSpec().toString().replaceAll("\\s+", "");
        assertThat(source, containsString("sigv4aSigningRegionSet(java.lang.StringclientName)"));
    }

    @Test
    void servicesWithoutScalarCapabilitiesKeepProvidersJavaOnly() {
        var model = serviceSpecificQuarkusModel();
        model.intermediateModel().getClientContextParams().clear();
        model.intermediateModel().getCustomizationConfig().setCustomClientContextParams(Map.of());
        ClientContextParam unsupported = new ClientContextParam();
        unsupported.setType("object");
        model.intermediateModel().getClientContextParams().put("CustomProvider", unsupported);
        model.intermediateModel().setEndpointParameters(Map.of());
        model.intermediateModel().getMetadata().setAuth(List.of(AuthType.BEARER));
        String source = new ConfigClass(model).poetSpec().toString();
        assertThat(source, not(containsString("ServiceClientConfig")));
        assertThat(source, not(containsString("endpointProvider")));
        assertThat(source, not(containsString("authSchemeProvider")));
        assertThat(source, not(containsString("tokenProvider")));
        assertThat(source, not(containsString("customProvider")));
    }

    @Test
    void endpointDiscoverySupportsNamedOverrides() {
        var model = restJsonQuarkusModel();
        model.intermediateModel().setEndpointOperation(new OperationModel());
        String source = new ConfigClass(model).poetSpec().toString().replaceAll("\\s+", "");
        assertThat(source, containsString("ServiceClientConfig>serviceClients()"));
        assertThat(source, containsString("enableEndpointDiscovery(java.lang.StringclientName)"));
        assertThat(source, containsString("client.enableEndpointDiscovery().or(defaults::enableEndpointDiscovery)"));
    }

    static void validateGeneration(Function<QuarkusServiceModel, ClassSpec> generatorConstructor,
            QuarkusServiceModel model,
            String expectedClassName) {

        assertThat(generatorConstructor.apply(model), generatesTo(expectedClassName));
    }
}
