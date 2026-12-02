package com.github.jinahya.bit.bind.processor;

/*-
 * #%L
 * bit-bind
 * %%
 * Copyright (C) 2026 Jinahya, Inc.
 * %%
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 * #L%
 */

import com.github.jinahya.bit.bind.BitbBoolean;
import com.github.jinahya.bit.bind.BitbCodec;
import com.github.jinahya.bit.bind.BitbCount;
import com.github.jinahya.bit.bind.BitbFloating;
import com.github.jinahya.bit.bind.BitbIntegral;
import com.github.jinahya.bit.bind.BitbLength;
import com.github.jinahya.bit.bind.BitbTransient;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
import java.lang.annotation.Annotation;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Reports invalid {@link BitbIntegral}, {@link BitbFloating}, and {@link BitbBoolean} declarations on fields and
 * record components, with the same rules as the runtime. Also warns about {@code nullable = true} on a primitive,
 * which the runtime ignores.
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
@SupportedAnnotationTypes({
        "com.github.jinahya.bit.bind.BitbIntegral",
        "com.github.jinahya.bit.bind.BitbFloating",
        "com.github.jinahya.bit.bind.BitbBoolean",
        "com.github.jinahya.bit.bind.BitbLength"
})
public final class BitbProcessor extends AbstractProcessor {

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(final Set<? extends TypeElement> annotations, final RoundEnvironment round) {
        final Set<Element> properties = new LinkedHashSet<>();
        for (final Element element : round.getElementsAnnotatedWithAny(Set.of(BitbIntegral.class,
                                                                               BitbFloating.class,
                                                                               BitbBoolean.class,
                                                                               BitbLength.class))) {
            if (element.getKind() == ElementKind.FIELD || element.getKind() == ElementKind.RECORD_COMPONENT) {
                properties.add(property(element));
            }
        }
        properties.forEach(this::validate);
        return false;
    }

    private static Element property(final Element element) {
        // javac also exposes the annotations on the backing field of an annotated record component.
        final TypeElement owner = (TypeElement) element.getEnclosingElement();
        if (element.getKind() == ElementKind.FIELD && owner.getKind() == ElementKind.RECORD) {
            for (final RecordComponentElement component : owner.getRecordComponents()) {
                if (component.getSimpleName().contentEquals(element.getSimpleName())) {
                    return component;
                }
            }
        }
        return element;
    }

    private void validate(final Element element) {
        final BitbIntegral integral = element.getAnnotation(BitbIntegral.class);
        final BitbFloating floating = element.getAnnotation(BitbFloating.class);
        final BitbBoolean bool = element.getAnnotation(BitbBoolean.class);
        final BitbLength length = element.getAnnotation(BitbLength.class);
        final Class<? extends Annotation> first = integral != null ? BitbIntegral.class
                                                  : floating != null ? BitbFloating.class
                                                  : bool != null ? BitbBoolean.class : BitbLength.class;
        if (element.getAnnotation(BitbTransient.class) != null) {
            error(element, first, null,
                  "@BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, @BitbCodec, and @BitbCount are not"
                  + " applicable to a @BitbTransient");
            return;
        }
        if (element.getAnnotation(BitbCodec.class) != null) {
            error(element, first, null,
                  "@BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, and @BitbCount"
                  + " are not applicable to a @BitbCodec");
            return;
        }
        if (length != null) {
            validateLength(element, length);
        }
        final var type = element.asType() instanceof ArrayType array ? array.getComponentType() : element.asType();
        if (bool != null) {
            validateBoolean(element, bool, type);
        }
        final TypeMirror primitive = primitive(type);
        switch (primitive.getKind()) {
            case BYTE, SHORT, INT, LONG, CHAR -> {
                if (floating != null) {
                    error(element, BitbFloating.class, null, "@BitbFloating is not applicable to " + type);
                }
                if (integral != null) {
                    validateIntegral(element, integral, primitive, type);
                    if (integral.nullable() && type.getKind().isPrimitive()) {
                        warnIgnoredNullable(element, BitbIntegral.class, type);
                    }
                }
            }
            case FLOAT, DOUBLE -> {
                if (integral != null) {
                    error(element, BitbIntegral.class, null, "@BitbIntegral is not applicable to " + type);
                }
                if (floating != null) {
                    validateFloating(element, floating, primitive);
                    if (floating.nullable() && type.getKind().isPrimitive()) {
                        warnIgnoredNullable(element, BitbFloating.class, type);
                    }
                }
            }
            default -> {
                if (integral != null) {
                    error(element, BitbIntegral.class, null, "@BitbIntegral is not applicable to " + type);
                }
                if (floating != null) {
                    error(element, BitbFloating.class, null, "@BitbFloating is not applicable to " + type);
                }
            }
        }
    }

    // arrays and Strings only; 1..31, same as bit-io's lengthSize; not with @BitbCount
    private void validateLength(final Element element, final BitbLength length) {
        final TypeMirror type = element.asType();
        final var stringType = processingEnv.getElementUtils().getTypeElement(String.class.getName()).asType();
        if (type.getKind() != TypeKind.ARRAY && !processingEnv.getTypeUtils().isSameType(type, stringType)) {
            error(element, BitbLength.class, null, "@BitbLength is applicable only to an array or a java.lang.String");
            return;
        }
        if (element.getAnnotation(BitbCount.class) != null) {
            error(element, BitbLength.class, null, "@BitbCount and @BitbLength are mutually exclusive");
        }
        if (length.size() < 1 || length.size() > LENGTH_SIZE_MAX) {
            error(element, BitbLength.class, "size",
                  "@BitbLength.size must be in 1.." + LENGTH_SIZE_MAX + ", but was " + length.size());
        }
    }

    // the primitive type of specified numeric wrapper type; specified type itself otherwise
    private TypeMirror primitive(final TypeMirror type) {
        if (type.getKind() != TypeKind.DECLARED) {
            return type;
        }
        try {
            final TypeMirror unboxed = processingEnv.getTypeUtils().unboxedType(type);
            return unboxed.getKind() == TypeKind.BOOLEAN ? type : unboxed;
        } catch (final IllegalArgumentException iae) { // not a wrapper type
            return type;
        }
    }

    private void warnIgnoredNullable(final Element element, final Class<? extends Annotation> annotationType,
                                     final TypeMirror type) {
        report(Diagnostic.Kind.WARNING, element, annotationType, "nullable",
               "@" + annotationType.getSimpleName() + "(nullable = true) is ignored on " + type
               + ", which is never null");
    }

    // Boolean only; ignored, yet warned when nullable, on boolean
    private void validateBoolean(final Element element, final BitbBoolean bool, final TypeMirror type) {
        if (type.getKind() == TypeKind.BOOLEAN) {
            if (bool.nullable()) {
                warnIgnoredNullable(element, BitbBoolean.class, type);
            }
            return;
        }
        final var booleanType = processingEnv.getElementUtils().getTypeElement(Boolean.class.getName()).asType();
        if (!processingEnv.getTypeUtils().isSameType(type, booleanType)) {
            error(element, BitbBoolean.class, null, "@BitbBoolean is not applicable to " + type);
        }
    }

    // signed: 1..width; unsigned: 1..width-1; same as bit-io's
    private void validateIntegral(final Element element, final BitbIntegral integral, final TypeMirror primitive,
                                  final TypeMirror type) {
        final int width = switch (primitive.getKind()) {
            case BYTE -> Byte.SIZE;
            case SHORT -> Short.SIZE;
            case INT -> Integer.SIZE;
            case LONG -> Long.SIZE;
            default -> Character.SIZE;
        };
        final boolean unsigned = integral.unsigned() && primitive.getKind() != TypeKind.CHAR;
        final int maximum = unsigned ? width - 1 : width;
        if (integral.size() < 1 || integral.size() > maximum) {
            error(element, BitbIntegral.class, "size",
                  "@BitbIntegral.size for " + type + " must be in 1.." + maximum + (unsigned ? " (unsigned)" : "")
                  + ", but was " + integral.size());
        }
    }

    // same as bit-io's readFloat/readDouble(exponentSize, fractionSize)
    private void validateFloating(final Element element, final BitbFloating floating, final TypeMirror type) {
        final boolean single = type.getKind() == TypeKind.FLOAT;
        final int exponentMax = single ? FLOAT_EXPONENT_SIZE_MAX : DOUBLE_EXPONENT_SIZE_MAX;
        final int fractionMax = single ? FLOAT_FRACTION_SIZE_MAX : DOUBLE_FRACTION_SIZE_MAX;
        if (floating.exponentSize() < FLOATING_SIZE_MIN || floating.exponentSize() > exponentMax) {
            error(element, BitbFloating.class, "exponentSize",
                  "@BitbFloating.exponentSize must be in " + FLOATING_SIZE_MIN + ".." + exponentMax
                  + ", but was " + floating.exponentSize());
        }
        if (floating.fractionSize() < FLOATING_SIZE_MIN || floating.fractionSize() > fractionMax) {
            error(element, BitbFloating.class, "fractionSize",
                  "@BitbFloating.fractionSize must be in " + FLOATING_SIZE_MIN + ".." + fractionMax
                  + ", but was " + floating.fractionSize());
        }
    }

    private void error(final Element element, final Class<? extends Annotation> annotationType, final String name,
                       final String message) {
        report(Diagnostic.Kind.ERROR, element, annotationType, name, message);
    }

    // reports at the named annotation element if explicitly given, else at the annotation, else at the element
    private void report(final Diagnostic.Kind kind, final Element element,
                        final Class<? extends Annotation> annotationType, final String name, final String message) {
        for (final var annotation : element.getAnnotationMirrors()) {
            if (annotation.getAnnotationType().toString().equals(annotationType.getCanonicalName())) {
                for (final var entry : annotation.getElementValues().entrySet()) {
                    if (entry.getKey().getSimpleName().contentEquals(String.valueOf(name))) {
                        processingEnv.getMessager().printMessage(
                                kind, message, element, annotation, entry.getValue());
                        return;
                    }
                }
                processingEnv.getMessager().printMessage(kind, message, element, annotation);
                return;
            }
        }
        processingEnv.getMessager().printMessage(kind, message, element);
    }

    // -----------------------------------------------------------------------------------------------------------------

    private static final int LENGTH_SIZE_MAX = Integer.SIZE - 1;

    private static final int FLOATING_SIZE_MIN = 2;

    private static final int FLOAT_EXPONENT_SIZE_MAX = 8;

    private static final int FLOAT_FRACTION_SIZE_MAX = 23;

    private static final int DOUBLE_EXPONENT_SIZE_MAX = 11;

    private static final int DOUBLE_FRACTION_SIZE_MAX = 52;
}
