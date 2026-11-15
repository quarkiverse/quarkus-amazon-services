package io.quarkiverse.amazon.codegen.poet.runtime;

import static javax.lang.model.element.Modifier.ABSTRACT;
import static javax.lang.model.element.Modifier.DEFAULT;
import static javax.lang.model.element.Modifier.PUBLIC;
import static javax.lang.model.element.Modifier.STATIC;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.squareup.javapoet.AnnotationSpec;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeSpec;

import io.quarkiverse.amazon.codegen.model.QuarkusServiceModel;
import io.quarkiverse.amazon.codegen.poet.PoetUtils;
import io.quarkus.runtime.annotations.ConfigDocDefault;
import io.quarkus.runtime.annotations.ConfigDocMapKey;
import io.quarkus.runtime.annotations.ConfigDocSection;
import io.quarkus.runtime.annotations.ConfigGroup;
import io.quarkus.runtime.annotations.ConfigPhase;
import io.quarkus.runtime.annotations.ConfigRoot;
import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefaults;
import io.smallrye.config.WithParentName;
import io.smallrye.config.WithUnnamedKey;
import software.amazon.awssdk.codegen.model.intermediate.IntermediateModel;
import software.amazon.awssdk.codegen.model.internal.LocalParameter;
import software.amazon.awssdk.codegen.poet.ClassSpec;
import software.amazon.awssdk.http.auth.aws.signer.RegionSet;

public class ConfigClass implements ClassSpec {
    private final IntermediateModel model;
    private final ClassName configClassName;
    private final QuarkusServiceModel quarkusModel;

    private final static ClassName HAS_AMAZON_CLIENT_RUNTIME_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "HasAmazonClientRuntimeConfig");
    private final static ClassName ASYNC_HTTP_CLIENT_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "AsyncHttpClientConfig");
    private final static ClassName SYNC_HTTP_CLIENT_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "SyncHttpClientConfig");
    private final static ClassName CLIENT_UTIL = ClassName.get("io.quarkiverse.amazon.common.runtime", "ClientUtil");

    public ConfigClass(QuarkusServiceModel quarkusModel) {
        this.model = quarkusModel.intermediateModel();
        this.quarkusModel = quarkusModel;
        this.configClassName = quarkusModel.runtimeClass("Config");
    }

    @Override
    public TypeSpec poetSpec() {
        TypeSpec.Builder builder = PoetUtils.createInterfaceBuilder(configClassName)
                .addModifiers(PUBLIC)
                .addSuperinterface(HAS_AMAZON_CLIENT_RUNTIME_CONFIG)
                // @ConfigMapping(prefix = "quarkus.ecr")
                .addAnnotation(AnnotationSpec.builder(ConfigMapping.class)
                        .addMember("prefix", "$S", quarkusModel.configPrefix())
                        .build())
                // @ConfigRoot(phase = ConfigPhase.RUN_TIME)
                .addAnnotation(AnnotationSpec.builder(ConfigRoot.class)
                        .addMember("phase", "$T.RUN_TIME", ConfigPhase.class)
                        .build());

        builder.addMethod(syncClientMethod());
        builder.addMethod(asyncClientMethod());

        addServiceClientParameters(builder);
        return builder.build();
    }

    private void addServiceClientParameters(TypeSpec.Builder builder) {
        List<LocalParameter> parameters = ServiceClientParameters.forModel(model);
        boolean endpointDiscovery = model.getEndpointOperation().isPresent();
        if (parameters.isEmpty() && !endpointDiscovery) {
            return;
        }
        ClassName serviceConfig = configClassName.nestedClass("ServiceClientConfig");
        TypeSpec.Builder group = serviceClientConfigBuilder(serviceConfig);
        builder.addMethod(serviceClientsMethod(serviceConfig));
        if (endpointDiscovery) {
            // The SDK builder setter is named endpointDiscoveryEnabled: the client factory applies it separately.
            ParameterizedTypeName type = ParameterizedTypeName.get(Optional.class, Boolean.class);
            group.addMethod(enableEndpointDiscoveryMethod());
            builder.addMethod(defaultClientAccessorMethod("enableEndpointDiscovery", type));
            builder.addMethod(namedClientAccessorMethod("enableEndpointDiscovery", type));
        }
        for (LocalParameter parameter : parameters) {
            // RegionSet has no string converter: configure it as its comma-separated form.
            Class<?> javaType = parameter.type() == RegionSet.class ? String.class : parameter.type();
            ParameterizedTypeName type = ParameterizedTypeName.get(ClassName.get(Optional.class), ClassName.get(javaType));
            group.addMethod(serviceClientParameterMethod(parameter, type));
            builder.addMethod(defaultClientAccessorMethod(parameter.name(), type));
            builder.addMethod(namedClientAccessorMethod(parameter.name(), type));
        }
        builder.addType(group.build());
    }

    // @ConfigGroup
    // interface ServiceClientConfig {
    //     ...
    // }
    private static TypeSpec.Builder serviceClientConfigBuilder(ClassName serviceConfig) {
        return TypeSpec.interfaceBuilder(serviceConfig.simpleName())
                .addModifiers(PUBLIC, STATIC)
                .addAnnotation(ConfigGroup.class);
    }

    // /**
    //  * AWS SDK client configurations
    //  */
    // @ConfigDocMapKey("client-name")
    // @WithParentName
    // @WithDefaults
    // @WithUnnamedKey(ClientUtil.DEFAULT_CLIENT_NAME)
    // @ConfigDocSection
    // Map<String, ServiceClientConfig> serviceClients();
    private static MethodSpec serviceClientsMethod(ClassName serviceConfig) {
        return MethodSpec.methodBuilder("serviceClients")
                .addModifiers(PUBLIC, ABSTRACT)
                .addAnnotation(AnnotationSpec.builder(ConfigDocMapKey.class).addMember("value", "$S", "client-name").build())
                .addAnnotation(WithParentName.class)
                .addAnnotation(WithDefaults.class)
                .addAnnotation(AnnotationSpec.builder(WithUnnamedKey.class)
                        .addMember("value", "$T.DEFAULT_CLIENT_NAME", CLIENT_UTIL).build())
                // Shares the client path with sdk(): the doc generator merges both into the same section.
                .addAnnotation(ConfigDocSection.class)
                .addJavadoc("AWS SDK client configurations")
                .returns(ParameterizedTypeName.get(ClassName.get(Map.class), ClassName.get(String.class), serviceConfig))
                .build();
    }

    // In ServiceClientConfig:
    // /**
    //  * Sets the behavior when account ID based endpoints are created. See {@link AccountIdEndpointMode} for values
    //  * <p>
    //  * If not set, the AWS SDK default is used.
    //  */
    // Optional<AccountIdEndpointMode> accountIdEndpointMode();
    private static MethodSpec serviceClientParameterMethod(LocalParameter parameter, ParameterizedTypeName type) {
        return MethodSpec.methodBuilder(parameter.name())
                .addModifiers(PUBLIC, ABSTRACT)
                .addJavadoc(parameter.documentation().isEmpty() ? CodeBlock.of("Configure $L.", parameter.name())
                        : parameter.documentation())
                .addJavadoc("\n<p>\nIf not set, the AWS SDK default is used.")
                .returns(type)
                .build();
    }

    // default Optional<AccountIdEndpointMode> accountIdEndpointMode() {
    //     return accountIdEndpointMode(ClientUtil.DEFAULT_CLIENT_NAME);
    // }
    private static MethodSpec defaultClientAccessorMethod(String name, ParameterizedTypeName type) {
        return MethodSpec.methodBuilder(name)
                .addModifiers(PUBLIC, DEFAULT)
                .returns(type)
                .addStatement("return $L($T.DEFAULT_CLIENT_NAME)", name, CLIENT_UTIL)
                .build();
    }

    // Service-specific settings: a named client inherits each absent setting from the service's default client
    // (quarkus.<service>.*); there is no quarkus.aws level for them.
    // default Optional<AccountIdEndpointMode> accountIdEndpointMode(String clientName) {
    //     var defaults = serviceClients().get(ClientUtil.DEFAULT_CLIENT_NAME);
    //     var client = serviceClients().getOrDefault(clientName, defaults);
    //     return client.accountIdEndpointMode().or(defaults::accountIdEndpointMode);
    // }
    private static MethodSpec namedClientAccessorMethod(String name, ParameterizedTypeName type) {
        return MethodSpec.methodBuilder(name)
                .addModifiers(PUBLIC, DEFAULT)
                .addParameter(String.class, "clientName")
                .returns(type)
                .addStatement("var defaults = serviceClients().get($T.DEFAULT_CLIENT_NAME)", CLIENT_UTIL)
                .addStatement("var client = serviceClients().getOrDefault(clientName, defaults)")
                .addStatement("return client.$L().or(defaults::$L)", name, name)
                .build();
    }

    // /**
    // * Sync HTTP transport configurations
    // */
    // @ConfigDocSection
    // SyncHttpClientConfig syncClient();
    private MethodSpec syncClientMethod() {
        return MethodSpec.methodBuilder("syncClient")
                .addModifiers(ABSTRACT, PUBLIC)
                .addAnnotation(ConfigDocSection.class)
                .addJavadoc("Sync HTTP transport configurations")
                .returns(SYNC_HTTP_CLIENT_CONFIG)
                .build();
    }

    // /**
    // * Async HTTP transport configurations
    // */
    // @ConfigDocSection
    // AsyncHttpClientConfig asyncClient();
    private MethodSpec asyncClientMethod() {
        return MethodSpec.methodBuilder("asyncClient")
                .addModifiers(ABSTRACT, PUBLIC)
                .addAnnotation(ConfigDocSection.class)
                .addJavadoc("Async HTTP transport configurations")
                .returns(ASYNC_HTTP_CLIENT_CONFIG)
                .build();
    }

    // In ServiceClientConfig:
    // /**
    //  * Enable service endpoint discovery.
    //  */
    // @ConfigDocDefault("true for services that requires endpoint discovery.")
    // Optional<Boolean> enableEndpointDiscovery();
    private MethodSpec enableEndpointDiscoveryMethod() {
        return MethodSpec.methodBuilder("enableEndpointDiscovery")
                .addModifiers(ABSTRACT, PUBLIC)
                .addAnnotation(AnnotationSpec.builder(ConfigDocDefault.class)
                        .addMember("value", "$S", "true for services that requires endpoint discovery.")
                        .build())
                .addJavadoc("Enable service endpoint discovery.")
                .returns(ParameterizedTypeName.get(Optional.class, Boolean.class))
                .build();
    }

    @Override
    public ClassName className() {
        return configClassName;
    }
}
