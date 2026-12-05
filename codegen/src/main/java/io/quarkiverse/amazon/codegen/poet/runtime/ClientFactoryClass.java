package io.quarkiverse.amazon.codegen.poet.runtime;

import static javax.lang.model.element.Modifier.FINAL;
import static javax.lang.model.element.Modifier.PUBLIC;

import java.util.List;

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.MethodSpec.Builder;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeSpec;
import com.squareup.javapoet.WildcardTypeName;

import io.quarkiverse.amazon.codegen.model.QuarkusServiceModel;
import io.quarkiverse.amazon.codegen.poet.PoetUtils;
import software.amazon.awssdk.awscore.client.builder.AwsAsyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;
import software.amazon.awssdk.codegen.model.intermediate.IntermediateModel;
import software.amazon.awssdk.codegen.model.internal.LocalParameter;
import software.amazon.awssdk.codegen.poet.ClassSpec;
import software.amazon.awssdk.http.auth.aws.signer.RegionSet;

public class ClientFactoryClass implements ClassSpec {
    private final IntermediateModel model;
    private final ClassName syncClientClassName;
    private final ClassName asyncClientClassName;
    private final ClassName clientFactoryClassName;
    private final ClassName configClassName;
    private final String basePackage;
    private final List<LocalParameter> serviceClientParameters;

    private final static ClassName AMAZON_CLIENT_RUNTIME_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "HasAmazonClientRuntimeConfig");
    private final static ClassName AMAZON_SDK_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "AmazonSdkConfig");
    private final static ClassName RESOLVED_HTTP_CLIENT_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "ResolvedHttpClientConfig");
    private final static ClassName AMAZON_CLIENT_FACTORY = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "AmazonClientFactory");
    private final static ClassName ASYNC_HTTP_CLIENT_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "AsyncHttpClientConfig");
    private final static ClassName SYNC_HTTP_CLIENT_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "SyncHttpClientConfig");

    public ClientFactoryClass(QuarkusServiceModel quarkusModel) {
        this.model = quarkusModel.intermediateModel();
        this.basePackage = model.getMetadata().getFullClientPackageName();
        this.syncClientClassName = ClassName.get(basePackage, model.getMetadata().getSyncInterface());
        this.asyncClientClassName = ClassName.get(basePackage, model.getMetadata().getAsyncInterface());
        this.clientFactoryClassName = quarkusModel.runtimeClass("ClientFactory");
        this.configClassName = quarkusModel.runtimeClass("Config");
        this.serviceClientParameters = ServiceClientParameters.forModel(model);
    }

    @Override
    public TypeSpec poetSpec() {
        ClassName runtimeConfig = configClassName;
        ClassName globalConfig = AMAZON_SDK_CONFIG;
        TypeSpec.Builder builder = PoetUtils.createClassBuilder(clientFactoryClassName)
                .addModifiers(PUBLIC)
                .superclass(AMAZON_CLIENT_FACTORY)
                .addField(FieldSpec
                        .builder(runtimeConfig, "config")
                        .addModifiers(FINAL).build())
                .addField(FieldSpec
                        .builder(globalConfig, "globalConfig")
                        .addModifiers(FINAL).build())
                .addMethod(MethodSpec.constructorBuilder().addModifiers(PUBLIC)
                        .addParameter(runtimeConfig, "config")
                        .addParameter(globalConfig, "globalConfig")
                        .addStatement("this.config = config")
                        .addStatement("this.globalConfig = globalConfig")
                        .build());

        builder.addMethod(getAmazonClientsConfigMethod());
        builder.addMethod(getAsyncClientConfigMethod());
        builder.addMethod(getSyncClientConfigMethod());
        builder.addMethod(getSyncClientBuilderMethod());
        builder.addMethod(getAsyncClientBuilderMethod());
        if (model.getEndpointOperation().isPresent() || !serviceClientParameters.isEmpty()) {
            builder.addMethod(getNamedClientBuilderMethod(false));
            builder.addMethod(getNamedClientBuilderMethod(true));
        }

        return builder.build();
    }

    // @Override
    // public HasAmazonClientRuntimeConfig getAmazonClientsConfig() {
    //     return config;
    // }
    private MethodSpec getAmazonClientsConfigMethod() {
        return MethodSpec.methodBuilder("getAmazonClientsConfig")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(AMAZON_CLIENT_RUNTIME_CONFIG)
                .addStatement("return config")
                .build();
    }

    // @Override
    // public AsyncHttpClientConfig getAsyncClientConfig() {
    //     return ResolvedHttpClientConfig.async(config.asyncClient(), globalConfig.asyncClient());
    // }
    private MethodSpec getAsyncClientConfigMethod() {
        return MethodSpec.methodBuilder("getAsyncClientConfig")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(ASYNC_HTTP_CLIENT_CONFIG)
                .addStatement("return $T.async(config.asyncClient(), globalConfig.asyncClient())",
                        RESOLVED_HTTP_CLIENT_CONFIG)
                .build();
    }

    // @Override
    // public SyncHttpClientConfig getSyncClientConfig() {
    //     return ResolvedHttpClientConfig.sync(config.syncClient(), globalConfig.syncClient());
    // }
    private MethodSpec getSyncClientConfigMethod() {
        return MethodSpec.methodBuilder("getSyncClientConfig")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(SYNC_HTTP_CLIENT_CONFIG)
                .addStatement("return $T.sync(config.syncClient(), globalConfig.syncClient())",
                        RESOLVED_HTTP_CLIENT_CONFIG)
                .build();
    }

    // @Override
    // public AwsSyncClientBuilder<?, ?> getSyncClientBuilder() {
    //     var builder = DynamoDbClient.builder();
    //     config.enableEndpointDiscovery()
    //             .ifPresent(enableEndpointDiscovery -> builder.endpointDiscoveryEnabled(enableEndpointDiscovery));
    //     config.accountIdEndpointMode().ifPresent(builder::accountIdEndpointMode);
    //     return builder;
    // }
    private MethodSpec getSyncClientBuilderMethod() {
        Builder builder = MethodSpec.methodBuilder("getSyncClientBuilder")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(ParameterizedTypeName.get(ClassName.get(AwsSyncClientBuilder.class),
                        WildcardTypeName.subtypeOf(Object.class), WildcardTypeName.subtypeOf(Object.class)))
                .addStatement("var builder = $T.builder()", syncClientClassName);

        if (model.getEndpointOperation().isPresent()) {
            builder.addStatement(
                    "config.enableEndpointDiscovery().ifPresent(enableEndpointDiscovery -> builder.endpointDiscoveryEnabled(enableEndpointDiscovery))");
        }
        addBuilderSettersFromConfig(builder, "");

        return builder
                .addStatement("return builder")
                .build();
    }

    // @Override
    // public AwsAsyncClientBuilder<?, ?> getAsyncClientBuilder() {
    //     var builder = DynamoDbAsyncClient.builder();
    //     config.enableEndpointDiscovery()
    //             .ifPresent(enableEndpointDiscovery -> builder.endpointDiscoveryEnabled(enableEndpointDiscovery));
    //     config.accountIdEndpointMode().ifPresent(builder::accountIdEndpointMode);
    //     return builder;
    // }
    private MethodSpec getAsyncClientBuilderMethod() {
        Builder builder = MethodSpec.methodBuilder("getAsyncClientBuilder")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(ParameterizedTypeName.get(ClassName.get(AwsAsyncClientBuilder.class),
                        WildcardTypeName.subtypeOf(Object.class), WildcardTypeName.subtypeOf(Object.class)))
                .addStatement("var builder = $T.builder()", asyncClientClassName);

        if (model.getEndpointOperation().isPresent()) {
            builder.addStatement(
                    "config.enableEndpointDiscovery().ifPresent(enableEndpointDiscovery -> builder.endpointDiscoveryEnabled(enableEndpointDiscovery))");
        }
        addBuilderSettersFromConfig(builder, "");

        return builder
                .addStatement("return builder")
                .build();
    }

    // @Override
    // public AwsSyncClientBuilder<?, ?> getSyncBuilder(String clientName) {
    //     var builder = DynamoDbClient.builder();
    //     config.enableEndpointDiscovery(clientName).ifPresent(builder::endpointDiscoveryEnabled);
    //     config.accountIdEndpointMode(clientName).ifPresent(builder::accountIdEndpointMode);
    //     return builder;
    // }
    // getAsyncBuilder is the same with DynamoDbAsyncClient.
    private MethodSpec getNamedClientBuilderMethod(boolean async) {
        ParameterizedTypeName builderType = ParameterizedTypeName.get(
                ClassName.get(async ? AwsAsyncClientBuilder.class : AwsSyncClientBuilder.class),
                WildcardTypeName.subtypeOf(Object.class), WildcardTypeName.subtypeOf(Object.class));
        Builder builder = MethodSpec.methodBuilder(async ? "getAsyncBuilder" : "getSyncBuilder")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .addParameter(String.class, "clientName")
                .returns(builderType)
                .addStatement("var builder = $T.builder()", async ? asyncClientClassName : syncClientClassName);
        if (model.getEndpointOperation().isPresent()) {
            builder.addStatement(
                    "config.enableEndpointDiscovery(clientName).ifPresent(builder::endpointDiscoveryEnabled)");
        }
        addBuilderSettersFromConfig(builder, "clientName");
        return builder.addStatement("return builder")
                .build();
    }

    // config.accountIdEndpointMode(clientName).ifPresent(builder::accountIdEndpointMode);
    // config.sigv4aSigningRegionSet(clientName).map(RegionSet::create).ifPresent(builder::sigv4aSigningRegionSet);
    private void addBuilderSettersFromConfig(Builder builder, String clientName) {
        for (LocalParameter parameter : serviceClientParameters) {
            if (parameter.type() == RegionSet.class) {
                builder.addStatement("config.$L($L).map($T::create).ifPresent(builder::$L)",
                        parameter.name(), clientName, RegionSet.class, parameter.name());
            } else {
                builder.addStatement("config.$L($L).ifPresent(builder::$L)",
                        parameter.name(), clientName, parameter.name());
            }
        }
    }

    @Override
    public ClassName className() {
        return clientFactoryClassName;
    }
}
