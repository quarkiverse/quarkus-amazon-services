/*
 * Part of this file is derived from the AWS SDK for Java 2.x, which is licensed under the Apache License, Version 2.0.
 * https://github.com/aws/aws-sdk-java-v2/blob/40b8869c5a24ceae5c41e520ab43e7fbfd06187a/codegen/src/test/java/software/amazon/awssdk/codegen/poet/ClientTestModels.java
 */
package io.quarkiverse.amazon.codegen.poet;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.quarkiverse.amazon.codegen.QuarkusCustomizationConfig;
import io.quarkiverse.amazon.codegen.model.QuarkusServiceModel;
import io.quarkiverse.amazon.codegen.model.QuarkusServiceModelBuilder;
import software.amazon.awssdk.codegen.C2jModels;
import software.amazon.awssdk.codegen.model.config.customization.CustomizationConfig;
import software.amazon.awssdk.codegen.model.rules.endpoints.ParameterModel;
import software.amazon.awssdk.codegen.model.service.AuthType;
import software.amazon.awssdk.codegen.model.service.ClientContextParam;
import software.amazon.awssdk.codegen.model.service.EndpointBddModel;
import software.amazon.awssdk.codegen.model.service.ServiceModel;
import software.amazon.awssdk.codegen.utils.ModelLoaderUtils;

public class ClientTestModels {

    public static QuarkusServiceModel restJsonQuarkusModel() {
        return new QuarkusServiceModelBuilder(restJsonC2jModels()).build();
    }

    /** Synthetic service covering the scalar capabilities used by ACM, SQS, DynamoDB/Kinesis and SigV4a services. */
    public static QuarkusServiceModel serviceSpecificQuarkusModel() {
        C2jModels models = restJsonC2jModels();
        ClientContextParam serviceType = new ClientContextParam();
        serviceType.setType("string");
        serviceType.setDocumentation("The service endpoint type.");
        ClientContextParam checksumValidation = new ClientContextParam();
        checksumValidation.setType("boolean");
        checksumValidation.setDocumentation("Enable checksum validation.");
        Map<String, ClientContextParam> parameters = new LinkedHashMap<>();
        parameters.put("ServiceType", serviceType);
        models.serviceModel().setClientContextParams(parameters);
        models.customizationConfig().setCustomClientContextParams(Map.of("checksumValidationEnabled", checksumValidation));
        ParameterModel accountMode = new ParameterModel();
        accountMode.setBuiltIn("AWS::Auth::AccountIdEndpointMode");
        EndpointBddModel endpoints = new EndpointBddModel();
        endpoints.setParameters(Map.of("AccountIdEndpointMode", accountMode));
        var model = new QuarkusServiceModelBuilder(C2jModels.builder().serviceModel(models.serviceModel())
                .customizationConfig(models.customizationConfig()).endpointBddModel(endpoints).build()).build();
        model.intermediateModel().getMetadata().setAuth(List.of(AuthType.V4, AuthType.V4A, AuthType.BEARER));
        return model;
    }

    public static C2jModels restJsonC2jModels() {
        File serviceModel = new File(ClientTestModels.class.getResource("client/c2j/rest-json/service-2.json").getFile());
        File customizationModel = new File(
                ClientTestModels.class.getResource("client/c2j/rest-json/customization.config").getFile());
        return C2jModels.builder()
                .serviceModel(getServiceModel(serviceModel))
                .customizationConfig(getCustomizationConfig(customizationModel))
                .build();
    }

    /**
     * Quarkus model of the rest-json service, with names customized to differ from the SDK defaults.
     */
    public static QuarkusServiceModel customNamesQuarkusModel() {
        return new QuarkusServiceModelBuilder(restJsonC2jModels())
                .quarkusCustomizationConfig(customNamesConfig())
                .build();
    }

    /**
     * Quarkus customization with names differing from the SDK defaults.
     */
    public static QuarkusCustomizationConfig customNamesConfig() {
        QuarkusCustomizationConfig config = QuarkusCustomizationConfig.create();
        config.setPackageName("myecr");
        config.setClassPrefix("MyEcr");
        config.setConfigName("my-ecr");
        config.setFeatureName("amazon-sdk-my-ecr");
        return config;
    }

    private static ServiceModel getServiceModel(File file) {
        return ModelLoaderUtils.loadModel(ServiceModel.class, file);
    }

    private static CustomizationConfig getCustomizationConfig(File file) {
        return ModelLoaderUtils.loadModel(CustomizationConfig.class, file);
    }
}
