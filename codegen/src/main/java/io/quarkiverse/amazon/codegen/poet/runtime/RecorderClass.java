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
import io.quarkus.runtime.RuntimeValue;
import io.quarkus.runtime.annotations.Recorder;
import software.amazon.awssdk.awscore.client.builder.AwsAsyncClientBuilder;
import software.amazon.awssdk.awscore.client.builder.AwsSyncClientBuilder;
import software.amazon.awssdk.codegen.model.intermediate.IntermediateModel;
import software.amazon.awssdk.codegen.model.internal.LocalParameter;
import software.amazon.awssdk.codegen.poet.ClassSpec;
import software.amazon.awssdk.http.auth.aws.signer.RegionSet;

public class RecorderClass implements ClassSpec {
    private final IntermediateModel model;
    private final ClassName syncClientClassName;
    private final ClassName asyncClientClassName;
    private final ClassName recorderClassName;
    private final ClassName configClassName;
    private final String basePackage;
    private final List<LocalParameter> serviceClientParameters;

    private final static ClassName AMAZON_CLIENT_RUNTIME_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "HasAmazonClientRuntimeConfig");
    private final static ClassName AMAZON_SDK_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "AmazonSdkConfig");
    private final static ClassName RESOLVED_HTTP_CLIENT_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "ResolvedHttpClientConfig");
    private final static ClassName AMAZON_CLIENT_RECORDER = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "AmazonClientRecorder");
    private final static ClassName ASYNC_HTTP_CLIENT_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "AsyncHttpClientConfig");
    private final static ClassName SYNC_HTTP_CLIENT_CONFIG = ClassName.get("io.quarkiverse.amazon.common.runtime",
            "SyncHttpClientConfig");

    public RecorderClass(QuarkusServiceModel quarkusModel) {
        this.model = quarkusModel.intermediateModel();
        this.basePackage = model.getMetadata().getFullClientPackageName();
        this.syncClientClassName = ClassName.get(basePackage, model.getMetadata().getSyncInterface());
        this.asyncClientClassName = ClassName.get(basePackage, model.getMetadata().getAsyncInterface());
        this.recorderClassName = quarkusModel.runtimeClass("Recorder");
        this.configClassName = quarkusModel.runtimeClass("Config");
        this.serviceClientParameters = ServiceClientParameters.forModel(model);
    }

    @Override
    public TypeSpec poetSpec() {
        ParameterizedTypeName runtimeConfig = ParameterizedTypeName.get(ClassName.get(RuntimeValue.class), configClassName);
        ParameterizedTypeName globalConfig = ParameterizedTypeName.get(ClassName.get(RuntimeValue.class), AMAZON_SDK_CONFIG);
        TypeSpec.Builder builder = PoetUtils.createClassBuilder(recorderClassName)
                .addModifiers(PUBLIC)
                .addAnnotation(Recorder.class)
                .superclass(AMAZON_CLIENT_RECORDER)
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
    // public RuntimeValue<? extends HasAmazonClientRuntimeConfig> getAmazonClientsConfig() {
    //     return config;
    // }
    private MethodSpec getAmazonClientsConfigMethod() {
        return MethodSpec.methodBuilder("getAmazonClientsConfig")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(ParameterizedTypeName.get(ClassName.get(RuntimeValue.class),
                        WildcardTypeName.subtypeOf(AMAZON_CLIENT_RUNTIME_CONFIG)))
                .addStatement("return config")
                .build();
    }

    // @Override
    // public AsyncHttpClientConfig getAsyncClientConfig() {
    //     return ResolvedHttpClientConfig.async(config.getValue().asyncClient(), globalConfig.getValue().asyncClient());
    // }
    private MethodSpec getAsyncClientConfigMethod() {
        return MethodSpec.methodBuilder("getAsyncClientConfig")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(ASYNC_HTTP_CLIENT_CONFIG)
                .addStatement("return $T.async(config.getValue().asyncClient(), globalConfig.getValue().asyncClient())",
                        RESOLVED_HTTP_CLIENT_CONFIG)
                .build();
    }

    // @Override
    // public SyncHttpClientConfig getSyncClientConfig() {
    //     return ResolvedHttpClientConfig.sync(config.getValue().syncClient(), globalConfig.getValue().syncClient());
    // }
    private MethodSpec getSyncClientConfigMethod() {
        return MethodSpec.methodBuilder("getSyncClientConfig")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .returns(SYNC_HTTP_CLIENT_CONFIG)
                .addStatement("return $T.sync(config.getValue().syncClient(), globalConfig.getValue().syncClient())",
                        RESOLVED_HTTP_CLIENT_CONFIG)
                .build();
    }

    // @Override
    // public AwsSyncClientBuilder<?, ?> getSyncClientBuilder() {
    //     var builder = DynamoDbClient.builder();
    //     config.getValue().enableEndpointDiscovery()
    //             .ifPresent(enableEndpointDiscovery -> builder.endpointDiscoveryEnabled(enableEndpointDiscovery));
    //     config.getValue().accountIdEndpointMode().ifPresent(builder::accountIdEndpointMode);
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
                    "config.getValue().enableEndpointDiscovery().ifPresent(enableEndpointDiscovery -> builder.endpointDiscoveryEnabled(enableEndpointDiscovery))");
        }
        addBuilderSettersFromConfig(builder, "");

        return builder
                .addStatement("return builder")
                .build();
    }

    // @Override
    // public AwsAsyncClientBuilder<?, ?> getAsyncClientBuilder() {
    //     var builder = DynamoDbAsyncClient.builder();
    //     config.getValue().enableEndpointDiscovery()
    //             .ifPresent(enableEndpointDiscovery -> builder.endpointDiscoveryEnabled(enableEndpointDiscovery));
    //     config.getValue().accountIdEndpointMode().ifPresent(builder::accountIdEndpointMode);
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
                    "config.getValue().enableEndpointDiscovery().ifPresent(enableEndpointDiscovery -> builder.endpointDiscoveryEnabled(enableEndpointDiscovery))");
        }
        addBuilderSettersFromConfig(builder, "");

        return builder
                .addStatement("return builder")
                .build();
    }

    // @Override
    // public RuntimeValue<AwsSyncClientBuilder<?, ?>> getSyncBuilder(String clientName) {
    //     var builder = DynamoDbClient.builder();
    //     config.getValue().enableEndpointDiscovery(clientName).ifPresent(builder::endpointDiscoveryEnabled);
    //     config.getValue().accountIdEndpointMode(clientName).ifPresent(builder::accountIdEndpointMode);
    //     return new RuntimeValue<>(builder);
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
                .returns(ParameterizedTypeName.get(ClassName.get(RuntimeValue.class), builderType))
                .addStatement("var builder = $T.builder()", async ? asyncClientClassName : syncClientClassName);
        if (model.getEndpointOperation().isPresent()) {
            builder.addStatement(
                    "config.getValue().enableEndpointDiscovery(clientName).ifPresent(builder::endpointDiscoveryEnabled)");
        }
        addBuilderSettersFromConfig(builder, "clientName");
        return builder.addStatement("return new $T<>(builder)", RuntimeValue.class)
                .build();
    }

    // config.getValue().accountIdEndpointMode(clientName).ifPresent(builder::accountIdEndpointMode);
    // config.getValue().sigv4aSigningRegionSet(clientName).map(RegionSet::create).ifPresent(builder::sigv4aSigningRegionSet);
    private void addBuilderSettersFromConfig(Builder builder, String clientName) {
        for (LocalParameter parameter : serviceClientParameters) {
            if (parameter.type() == RegionSet.class) {
                builder.addStatement("config.getValue().$L($L).map($T::create).ifPresent(builder::$L)",
                        parameter.name(), clientName, RegionSet.class, parameter.name());
            } else {
                builder.addStatement("config.getValue().$L($L).ifPresent(builder::$L)",
                        parameter.name(), clientName, parameter.name());
            }
        }
    }

    @Override
    public ClassName className() {
        return recorderClassName;
    }
}
