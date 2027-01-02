package com.thenathe.lightwork.engine.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Compares a mixin with the classes it is for, before either is loaded. It looks for the classes, the methods that are
 * injected into, the calls and fields that injection points name, and shadowed members. What it can't read, such as a
 * selector with a wildcard or a slice, it lets through.
 */
final class MixinFit {
    interface ClassSource {
        @Nullable ClassNode read(String name) throws IOException;
    }

    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final Pattern METHOD = Pattern.compile("(?:L[^;]+;)?([\\w$<>]+)(\\(.*)?");
    /** Owner, name, and the descriptor of a method or, after a colon, of a field. */
    private static final Pattern MEMBER = Pattern.compile("L([^;]+);([\\w$<>]+)(?::(.+)|(\\(.*))?");

    private MixinFit() {
    }

    /** What doesn't fit, or null. */
    static @Nullable String findProblem(String mixinClass, ClassSource classes) {
        try {
            ClassNode mixin = classes.read(mixinClass);
            if (mixin == null) {
                return "its patch " + mixinClass + " is not there";
            }
            for (String targetName : targets(mixin)) {
                ClassNode target = classes.read(targetName);
                if (target == null) {
                    return "there is no class " + targetName;
                }
                String problem = findProblem(mixin, target);
                if (problem != null) {
                    return problem;
                }
            }
            return null;
        } catch (IOException | RuntimeException problem) {
            return "its patch " + mixinClass + " could not be checked: " + problem;
        }
    }

    private static List<String> targets(ClassNode mixin) {
        List<String> names = new ArrayList<>();
        for (AnnotationNode annotation : both(mixin.visibleAnnotations, mixin.invisibleAnnotations)) {
            if (annotation.desc.equals(MIXIN)) {
                asList(value(annotation, "value")).forEach(type -> names.add(((Type) type).getClassName()));
                asList(value(annotation, "targets")).forEach(name -> names.add(((String) name).replace('/', '.')));
            }
        }
        return names;
    }

    private static @Nullable String findProblem(ClassNode mixin, ClassNode target) {
        for (FieldNode field : mixin.fields) {
            if (isShadow(field.visibleAnnotations, field.invisibleAnnotations)
                    && target.fields.stream().noneMatch(candidate -> candidate.name.equals(field.name) && candidate.desc.equals(field.desc))) {
                return "there is no field " + field.name + " in " + target.name;
            }
        }
        for (MethodNode method : mixin.methods) {
            if (isShadow(method.visibleAnnotations, method.invisibleAnnotations)
                    && target.methods.stream().noneMatch(candidate -> candidate.name.equals(method.name) && candidate.desc.equals(method.desc))) {
                return "there is no method " + method.name + " in " + target.name;
            }
            for (AnnotationNode annotation : both(method.visibleAnnotations, method.invisibleAnnotations)) {
                String problem = findProblem(annotation, target);
                if (problem != null) {
                    return problem;
                }
            }
        }
        return null;
    }

    /** An aliased or prefixed member goes by another name, so those are let through. */
    private static boolean isShadow(@Nullable List<AnnotationNode> visible, @Nullable List<AnnotationNode> invisible) {
        return both(visible, invisible).stream()
                .anyMatch(annotation -> annotation.desc.equals(SHADOW) && (annotation.values == null || annotation.values.isEmpty()));
    }

    /** {@code injector} is anything with a {@code method}, such as Inject or WrapOperation. */
    private static @Nullable String findProblem(AnnotationNode injector, ClassNode target) {
        List<?> selectors = asList(value(injector, "method"));
        if (selectors.isEmpty()) {
            return null;
        }
        List<MethodNode> found = new ArrayList<>();
        for (Object selector : selectors) {
            Matcher matcher = METHOD.matcher((String) selector);
            if (!matcher.matches()) {
                return null;
            }
            target.methods.stream()
                    .filter(method -> method.name.equals(matcher.group(1)) && (matcher.group(2) == null || method.desc.equals(matcher.group(2))))
                    .forEach(found::add);
        }
        if (found.isEmpty()) {
            return "there is no method " + selectors.getFirst() + " in " + target.name;
        }
        for (Object at : asList(value(injector, "at"))) {
            if (value((AnnotationNode) at, "target") instanceof String member) {
                Matcher matcher = MEMBER.matcher(member);
                if (matcher.matches() && found.stream().noneMatch(method -> uses(method, matcher))) {
                    return found.getFirst().name + " in " + target.name + " no longer uses " + member;
                }
            }
        }
        return null;
    }

    private static boolean uses(MethodNode method, Matcher member) {
        for (AbstractInsnNode instruction : method.instructions) {
            boolean isSame = switch (instruction) {
                case MethodInsnNode call -> call.owner.equals(member.group(1)) && call.name.equals(member.group(2))
                        && (member.group(4) == null || call.desc.equals(member.group(4)));
                case FieldInsnNode field -> field.owner.equals(member.group(1)) && field.name.equals(member.group(2))
                        && (member.group(3) == null || field.desc.equals(member.group(3)));
                default -> false;
            };
            if (isSame) {
                return true;
            }
        }
        return false;
    }

    private static List<AnnotationNode> both(@Nullable List<AnnotationNode> visible, @Nullable List<AnnotationNode> invisible) {
        List<AnnotationNode> all = new ArrayList<>();
        if (visible != null) {
            all.addAll(visible);
        }
        if (invisible != null) {
            all.addAll(invisible);
        }
        return all;
    }

    private static @Nullable Object value(AnnotationNode annotation, String key) {
        if (annotation.values != null) {
            for (int i = 0; i < annotation.values.size(); i += 2) {
                if (annotation.values.get(i).equals(key)) {
                    return annotation.values.get(i + 1);
                }
            }
        }
        return null;
    }

    private static List<?> asList(@Nullable Object value) {
        return switch (value) {
            case null -> List.of();
            case List<?> list -> list;
            default -> List.of(value);
        };
    }
}
