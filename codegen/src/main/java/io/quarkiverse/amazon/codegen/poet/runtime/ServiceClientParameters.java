package io.quarkiverse.amazon.codegen.poet.runtime;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.TypeName;

import software.amazon.awssdk.codegen.model.intermediate.IntermediateModel;
import software.amazon.awssdk.codegen.model.internal.LocalParameter;
import software.amazon.awssdk.codegen.model.service.ClientContextParam;
import software.amazon.awssdk.codegen.poet.auth.scheme.AuthSchemeSpecUtils;
import software.amazon.awssdk.codegen.poet.rules.EndpointParamsKnowledgeIndex;
import software.amazon.awssdk.codegen.poet.rules.EndpointRulesSpecUtils;
import software.amazon.awssdk.http.auth.aws.signer.RegionSet;

/** Service-specific client builder settings, discovered with the AWS SDK code generator's own model classes. */
final class ServiceClientParameters {
    private ServiceClientParameters() {
    }

    static List<LocalParameter> forModel(IntermediateModel model) {
        List<LocalParameter> parameters = new ArrayList<>();
        Map<String, ClientContextParam> contextParams = new LinkedHashMap<>();
        if (model.getClientContextParams() != null) {
            contextParams.putAll(model.getClientContextParams());
        }
        if (model.getCustomizationConfig().getCustomClientContextParams() != null) {
            contextParams.putAll(model.getCustomizationConfig().getCustomClientContextParams());
        }
        EndpointRulesSpecUtils endpointRules = new EndpointRulesSpecUtils(model);
        contextParams.forEach((name, parameter) -> {
            TypeName type;
            try {
                type = endpointRules.toJavaType(parameter.getType());
            } catch (RuntimeException unsupported) {
                return;
            }
            // shortcut: stringArray context parameters (List<String>) are skipped, no service module uses one yet;
            // map them to a list configuration when one does.
            if (type instanceof ClassName) {
                parameters.add(new LocalParameter(endpointRules.clientContextParamMethodName(name), javaClass(type),
                        CodeBlock.of("$L", parameter.getDocumentation() == null ? "" : parameter.getDocumentation())));
            }
        });
        EndpointParamsKnowledgeIndex.of(model).accountIdEndpointModeInterfaceMethodSpec()
                .ifPresent(setter -> parameters.add(new LocalParameter(setter.name,
                        javaClass(setter.parameters.get(0).type), setter.javadoc)));
        if (new AuthSchemeSpecUtils(model).hasSigV4aSupport()) {
            parameters.add(new LocalParameter("sigv4aSigningRegionSet", RegionSet.class,
                    CodeBlock.of("Comma-separated regions used for SigV4a signing. Use * for all regions.")));
        }
        return parameters;
    }

    private static Class<?> javaClass(TypeName type) {
        try {
            return Class.forName(type.toString());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("Unsupported client setting type " + type, e);
        }
    }
}
