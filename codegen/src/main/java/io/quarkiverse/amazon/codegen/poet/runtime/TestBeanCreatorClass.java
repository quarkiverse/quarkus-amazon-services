package io.quarkiverse.amazon.codegen.poet.runtime;

import static javax.lang.model.element.Modifier.PUBLIC;

import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.util.TypeLiteral;

import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeSpec;

import io.quarkiverse.amazon.codegen.model.QuarkusServiceModel;
import io.quarkiverse.amazon.codegen.poet.PoetUtils;
import software.amazon.awssdk.codegen.model.intermediate.IntermediateModel;
import software.amazon.awssdk.codegen.poet.ClassSpec;

public class TestBeanCreatorClass implements ClassSpec {
    private final IntermediateModel model;
    private final ClassName asyncClientClassName;
    private final ClassName syncClientClassName;
    private final ClassName beanCreatorClassName;
    private final ClassName syntheticBeanClassName;
    private final String basePackage;

    public TestBeanCreatorClass(QuarkusServiceModel quarkusModel) {
        this.model = quarkusModel.intermediateModel();
        this.basePackage = model.getMetadata().getFullClientPackageName();
        this.asyncClientClassName = ClassName.get(basePackage, model.getMetadata().getAsyncInterface());
        this.syncClientClassName = ClassName.get(basePackage, model.getMetadata().getSyncInterface());
        this.beanCreatorClassName = quarkusModel.baseClass("TestBeanCreator");
        this.syntheticBeanClassName = quarkusModel.runtimeClass("SyntheticBean");
    }

    @Override
    public TypeSpec poetSpec() {
        TypeSpec.Builder builder = PoetUtils.createClassBuilder(beanCreatorClassName)
                .addModifiers(PUBLIC)
                .addSuperinterface(ParameterizedTypeName.get(ClassName.get("io.quarkus.arc", "BeanCreator"),
                        syntheticBeanClassName))
                .addMethod(MethodSpec.constructorBuilder().addModifiers(PUBLIC).build());

        builder.addMethod(getSyntheticBeanMethod());
        return builder.build();
    }

    private MethodSpec getSyntheticBeanMethod() {
        var syntheticBeanClass = syntheticBeanClassName;

        ParameterizedTypeName contextType = ParameterizedTypeName.get(
                ClassName.get("io.quarkus.arc", "SyntheticCreationalContext"),
                syntheticBeanClass);
        ParameterizedTypeName asyncInstanceType = ParameterizedTypeName.get(
                ClassName.get(Instance.class),
                asyncClientClassName);
        ParameterizedTypeName syncInstanceType = ParameterizedTypeName.get(
                ClassName.get(Instance.class),
                syncClientClassName);

        String asyncRefName = "asyncRef";
        String syncRefName = "syncRef";
        String contextName = "context";

        var lambda = CodeBlock.builder()
                .addStatement("$T $N = $N.getInjectedReference(new $T() {})", asyncInstanceType, asyncRefName, contextName,
                        ParameterizedTypeName.get(ClassName.get(TypeLiteral.class), asyncInstanceType))
                .addStatement("$T $N = $N.getInjectedReference(new $T() {})", syncInstanceType, syncRefName, contextName,
                        ParameterizedTypeName.get(ClassName.get(TypeLiteral.class), syncInstanceType))
                .addStatement("return new $T($L, $L)", syntheticBeanClass, asyncRefName, syncRefName)
                .build();

        return MethodSpec.methodBuilder("create")
                .addAnnotation(Override.class)
                .addModifiers(PUBLIC)
                .addParameter(contextType, contextName)
                .returns(syntheticBeanClass)
                .addCode(lambda)
                .build();
    }

    @Override
    public ClassName className() {
        return beanCreatorClassName;
    }
}
