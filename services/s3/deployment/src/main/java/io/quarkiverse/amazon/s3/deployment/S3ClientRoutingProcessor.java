package io.quarkiverse.amazon.s3.deployment;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.enterprise.inject.Default;
import jakarta.enterprise.inject.Typed;

import org.jboss.jandex.AnnotationInstance;
import org.jboss.jandex.AnnotationInstanceBuilder;
import org.jboss.jandex.AnnotationTarget;
import org.jboss.jandex.ClassType;
import org.jboss.jandex.DotName;
import org.jboss.jandex.IndexView;
import org.jboss.jandex.Type;

import io.quarkiverse.amazon.common.AmazonClient;
import io.quarkiverse.amazon.common.AmazonClientBuilder;
import io.quarkiverse.amazon.common.deployment.AmazonClientInjectionRouteBuildItem;
import io.quarkiverse.amazon.common.runtime.ClientUtil;
import io.quarkiverse.amazon.s3.runtime.S3ClientRoute;
import io.quarkiverse.amazon.s3.runtime.S3Crt;
import io.quarkus.arc.deployment.AnnotationsTransformerBuildItem;
import io.quarkus.arc.deployment.InjectionPointTransformerBuildItem;
import io.quarkus.arc.processor.AnnotationsTransformer;
import io.quarkus.arc.processor.DotNames;
import io.quarkus.arc.processor.InjectionPointsTransformer;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.CombinedIndexBuildItem;
import software.amazon.awssdk.services.s3.S3AsyncClient;
import software.amazon.awssdk.services.s3.S3Client;

public class S3ClientRoutingProcessor {
    @BuildStep
    io.quarkus.arc.deployment.AdditionalBeanBuildItem qualifier() {
        return new io.quarkus.arc.deployment.AdditionalBeanBuildItem(S3ClientRoute.class);
    }

    private static final DotName CLIENT = DotName.createSimple(S3AsyncClient.class);
    private static final DotName SYNC = DotName.createSimple(S3Client.class);
    private static final DotName MANAGER = DotName.createSimple("software.amazon.awssdk.transfer.s3.S3TransferManager");
    private static final DotName NAMED = DotName.createSimple(AmazonClient.class);
    private static final DotName NAMED_BUILDER = DotName.createSimple(AmazonClientBuilder.class);
    private static final DotName CRT = DotName.createSimple(S3Crt.class);
    private static final Set<DotName> LOOKUP_TYPES = Set.of(DotNames.INSTANCE, DotNames.INJECTABLE_INSTANCE, DotNames.PROVIDER);

    static AnnotationInstance route(String name, boolean crt) {
        return AnnotationInstance.builder(S3ClientRoute.class).add("value", name).add("crt", crt).build();
    }

    private static List<AmazonClientInjectionRouteBuildItem> variants(List<AmazonClientInjectionRouteBuildItem> bindings) {
        return bindings.stream().filter(b -> b.getQualifier() != null)
                .filter(b -> b.getInjectionType().equals(CLIENT) || b.getInjectionType().equals(SYNC))
                .toList();
    }

    private static Map<DotName, DotName> variantBuilders(List<AmazonClientInjectionRouteBuildItem> bindings,
            List<AmazonClientInjectionRouteBuildItem> variants) {
        var clients = variants.stream().map(AmazonClientInjectionRouteBuildItem::getClientType).collect(Collectors.toSet());
        var builders = new HashMap<DotName, DotName>();
        for (var binding : bindings) {
            if (binding.getQualifier() == null && clients.contains(binding.getClientType())
                    && !binding.getInjectionType().equals(binding.getClientType())) {
                builders.put(binding.getInjectionType(), binding.getClientType());
            }
        }
        return builders;
    }

    private static AmazonClientInjectionRouteBuildItem binding(DotName type, Collection<AnnotationInstance> annotations,
            List<AmazonClientInjectionRouteBuildItem> variants, IndexView index) {
        var explicit = variants.stream().filter(b -> assignable(type, b.getInjectionType(), index)
                && annotations.stream().anyMatch(a -> a.name().equals(b.getQualifier()))).toList();
        var matches = explicit.isEmpty() ? variants.stream()
                .filter(b -> !b.getClientType().equals(b.getInjectionType()) && assignable(type, b.getClientType(), index))
                .toList() : explicit;
        if (matches.size() > 1) {
            throw new IllegalStateException("Ambiguous contributed S3 bindings for " + type + ": "
                    + matches.stream().map(b -> b.getQualifier().toString()).toList());
        }
        return matches.isEmpty() ? null : matches.getFirst();
    }

    private static boolean assignable(DotName type, DotName parent, IndexView index) {
        return type.equals(parent) || index.getAllKnownImplementors(parent).stream().anyMatch(c -> c.name().equals(type))
                || index.getAllKnownSubinterfaces(parent).stream().anyMatch(c -> c.name().equals(type))
                || index.getAllKnownSubclasses(parent).stream().anyMatch(c -> c.name().equals(type));
    }

    private static AnnotationInstanceBuilder route(Collection<AnnotationInstance> annotations, DotName nameQualifier,
            AmazonClientInjectionRouteBuildItem binding) {
        String name = annotations.stream().filter(a -> a.name().equals(nameQualifier)).findFirst()
                .map(a -> a.value().asString()).orElse(ClientUtil.DEFAULT_CLIENT_NAME);
        return AnnotationInstance.builder(S3ClientRoute.class).add("value", name)
                .add("crt", annotations.stream().anyMatch(a -> a.name().equals(CRT)))
                .add("variant", binding == null ? "" : binding.getQualifier().toString());
    }

    private static boolean isDirectClientQualifier(AnnotationInstance qualifier) {
        return CRT.equals(qualifier.name()) || NAMED_BUILDER.equals(qualifier.name()) || isPlainClientQualifier(qualifier);
    }

    private static boolean isPlainClientQualifier(AnnotationInstance qualifier) {
        return NAMED.equals(qualifier.name()) || DotNames.DEFAULT.equals(qualifier.name());
    }

    private static void addClientTypes(Set<DotName> types, DotName type, IndexView index) {
        types.add(type);
        index.getAllKnownImplementors(type).forEach(c -> types.add(c.name()));
        index.getAllKnownSubinterfaces(type).forEach(c -> types.add(c.name()));
        index.getAllKnownSubclasses(type).forEach(c -> types.add(c.name()));
    }

    @BuildStep
    void injections(List<AmazonClientInjectionRouteBuildItem> bindings, CombinedIndexBuildItem index,
            BuildProducer<InjectionPointTransformerBuildItem> transformers) {
        var variants = variants(bindings);
        var builders = variantBuilders(bindings, variants);
        var variantQualifiers = variants.stream().map(AmazonClientInjectionRouteBuildItem::getQualifier)
                .collect(Collectors.toSet());
        var routedTypes = new HashSet<>(List.of(CLIENT, MANAGER));
        for (var variant : variants) {
            addClientTypes(routedTypes, variant.getInjectionType(), index.getIndex());
            addClientTypes(routedTypes, variant.getClientType(), index.getIndex());
        }
        routedTypes.addAll(builders.keySet());
        for (DotName clientType : routedTypes) {
            boolean sdkInterface = CLIENT.equals(clientType) || SYNC.equals(clientType) || MANAGER.equals(clientType);
            DotName builderClient = builders.get(clientType);
            transformers.produce(new InjectionPointTransformerBuildItem(new InjectionPointsTransformer() {
                public boolean appliesTo(Type type) {
                    if (type.kind() == Type.Kind.PARAMETERIZED_TYPE && LOOKUP_TYPES.contains(type.name())) {
                        type = type.asParameterizedType().arguments().get(0);
                    }
                    return type.name().equals(clientType);
                }

                public void transform(TransformationContext context) {
                    var qualifiers = context.getQualifiers();
                    boolean crt = qualifiers.stream().anyMatch(a -> a.name().equals(CRT));
                    if (!sdkInterface && !crt
                            && (builderClient != null || qualifiers.stream()
                                    .noneMatch(a -> a.name().equals(NAMED) || variantQualifiers.contains(a.name())))) {
                        return;
                    }
                    var binding = binding(builderClient == null ? clientType : builderClient, qualifiers, variants,
                            index.getIndex());
                    if (crt && binding != null) {
                        // A composed CRT client must not match a standalone @S3Crt or named lookup.
                        context.transform().remove(S3ClientRoutingProcessor::isDirectClientQualifier)
                                .add(route(qualifiers, builderClient == null ? NAMED : NAMED_BUILDER, binding).build()).done();
                        return;
                    }
                    if (binding == null && (clientType.equals(SYNC) || !sdkInterface)) {
                        return; // Preserve ordinary CDI resolution, including synthetic beans registered by other extensions.
                    }
                    if (qualifiers.stream().noneMatch(a -> a.name().equals(DotNames.ANY))) {
                        var transformation = context.transform().add(route(qualifiers, NAMED, binding).build());
                        if (binding != null) {
                            transformation.remove(S3ClientRoutingProcessor::isPlainClientQualifier);
                        }
                        transformation.done();
                    }
                }
            }));
        }
    }

    @BuildStep
    AnnotationsTransformerBuildItem producers(CombinedIndexBuildItem index,
            List<AmazonClientInjectionRouteBuildItem> bindings) {
        var variants = variants(bindings);
        var builders = variantBuilders(bindings, variants);
        var types = new HashSet<DotName>();
        addClientTypes(types, CLIENT, index.getIndex());
        addClientTypes(types, SYNC, index.getIndex());
        addClientTypes(types, MANAGER, index.getIndex());
        variants.forEach(variant -> addClientTypes(types, variant.getClientType(), index.getIndex()));
        types.addAll(builders.keySet());
        return new AnnotationsTransformerBuildItem(new AnnotationsTransformer() {
            public void transform(TransformationContext context) {
                // Arc matches a disposer against the producer's transformed qualifiers.
                var target = context.isMethod() && !variants.isEmpty() ? context.getAnnotations().stream()
                        .filter(a -> a.name().equals(DotNames.DISPOSES)).map(AnnotationInstance::target)
                        .findFirst().orElse(context.getTarget()) : context.getTarget();
                boolean disposer = target.kind() == AnnotationTarget.Kind.METHOD_PARAMETER;
                DotName type = switch (target.kind()) {
                    case CLASS -> target.asClass().name();
                    case METHOD -> target.asMethod().returnType().name();
                    case FIELD -> target.asField().type().name();
                    case METHOD_PARAMETER -> target.asMethodParameter().type().name();
                    default -> null;
                };
                if (!types.contains(type)) {
                    return;
                }
                var annotations = context.getAnnotations().stream()
                        .filter(a -> target.equals(a.target())).toList();
                if (!context.isClass() && !disposer
                        && annotations.stream().noneMatch(a -> a.name().equals(DotNames.PRODUCES))) {
                    return;
                }
                DotName builderClient = builders.get(type);
                boolean crt = annotations.stream().anyMatch(a -> a.name().equals(CRT));
                if (!crt && (builderClient != null
                        || (disposer && annotations.stream().noneMatch(S3ClientRoutingProcessor::isPlainClientQualifier)))) {
                    return;
                }
                var binding = binding(builderClient == null ? type : builderClient, annotations, variants, index.getIndex());
                if (binding == null && (disposer || builderClient != null || assignable(type, SYNC, index.getIndex()))) {
                    return;
                }
                var transformation = context.transform().add(
                        route(annotations, builderClient == null ? NAMED : NAMED_BUILDER, binding).buildWithTarget(target));
                if (disposer) {
                    transformation.remove(a -> target.equals(a.target())
                            && (crt ? isDirectClientQualifier(a) : isPlainClientQualifier(a))).done();
                    return;
                }
                boolean explicitVariant = binding != null
                        && annotations.stream().anyMatch(a -> a.name().equals(binding.getQualifier()));
                boolean hasQualifier = explicitVariant || annotations.stream().anyMatch(a -> {
                    if (isDirectClientQualifier(a)) {
                        return true;
                    }
                    var annotation = index.getIndex().getClassByName(a.name());
                    return annotation != null && annotation.hasDeclaredAnnotation(DotNames.QUALIFIER)
                            && !a.name().equals(DotNames.NAMED) && !a.name().equals(DotNames.ANY);
                });
                boolean concreteVariant = builderClient == null && binding != null && !type.equals(binding.getInjectionType())
                        && assignable(type, binding.getClientType(), index.getIndex());
                if (concreteVariant && !explicitVariant) {
                    transformation.add(AnnotationInstance.builder(binding.getQualifier()).build());
                }
                if (binding != null && crt) {
                    transformation.remove(a -> context.getTarget().equals(a.target()) && isDirectClientQualifier(a));
                } else if (concreteVariant && (!hasQualifier
                        || annotations.stream().anyMatch(a -> a.name().equals(DotNames.DEFAULT))
                        || (!explicitVariant && annotations.stream().anyMatch(a -> a.name().equals(NAMED))))) {
                    // A concrete wrapper may share plain qualifiers, but must not also expose the SDK interface.
                    var typed = annotations.stream().filter(a -> a.name().equals(DotNames.TYPED)).findFirst().orElse(null);
                    if (typed == null) {
                        transformation.add(
                                AnnotationInstance.builder(Typed.class).value(new Type[] { ClassType.create(type) }).build());
                    } else if (typed.value() != null) {
                        for (Type exposed : typed.value().asClassArray()) {
                            if (exposed.name().equals(binding.getInjectionType())) {
                                throw new IllegalStateException("Remove " + exposed.name() + " from @Typed on "
                                        + context.getTarget() + "; an S3 variant must not expose the plain SDK interface.");
                            }
                        }
                    }
                } else if (explicitVariant) {
                    // Qualifier matching is a subset test: an extra variant qualifier does not hide a public client name.
                    transformation.remove(a -> context.getTarget().equals(a.target()) && isPlainClientQualifier(a));
                }
                if (!hasQualifier) {
                    transformation.add(Default.class);
                }
                transformation.done();
            }
        });
    }
}
