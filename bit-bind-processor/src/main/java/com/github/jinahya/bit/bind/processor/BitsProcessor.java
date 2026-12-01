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

import com.github.jinahya.bit.bind.BitTransient;
import com.github.jinahya.bit.bind.Bits;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
import java.util.HashSet;
import java.util.Set;

/**
 * Reports invalid {@link Bits} declarations on fields and record components, with the same rules as the runtime.
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
@SupportedAnnotationTypes("com.github.jinahya.bit.bind.Bits")
public final class BitsProcessor extends AbstractProcessor {

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(final Set<? extends TypeElement> annotations, final RoundEnvironment round) {
        final Set<Element> validated = new HashSet<>();
        for (final Element element : round.getElementsAnnotatedWith(Bits.class)) {
            if (element.getKind() == ElementKind.FIELD || element.getKind() == ElementKind.RECORD_COMPONENT) {
                final Element property = property(element);
                if (validated.add(property)) {
                    validate(property);
                }
            }
        }
        return false;
    }

    private static Element property(final Element element) {
        // javac also exposes @Bits on the backing field of an annotated record component.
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
        final Bits bits = element.getAnnotation(Bits.class);
        if (element.getAnnotation(BitTransient.class) != null) {
            error(element, null, "@Bits and @Count are not applicable to a @BitTransient");
            return;
        }
        final var type = element.asType() instanceof ArrayType array ? array.getComponentType() : element.asType();
        switch (type.getKind()) {
            case BYTE -> validateIntegral(element, bits, type, Byte.SIZE, bits.unsigned());
            case SHORT -> validateIntegral(element, bits, type, Short.SIZE, bits.unsigned());
            case INT -> validateIntegral(element, bits, type, Integer.SIZE, bits.unsigned());
            case LONG -> validateIntegral(element, bits, type, Long.SIZE, bits.unsigned());
            case CHAR -> validateIntegral(element, bits, type, Character.SIZE, false); // always unsigned
            case FLOAT -> validateFloating(element, bits, FLOAT_EXPONENT_SIZE_MAX, FLOAT_FRACTION_SIZE_MAX);
            case DOUBLE -> validateFloating(element, bits, DOUBLE_EXPONENT_SIZE_MAX, DOUBLE_FRACTION_SIZE_MAX);
            default -> error(element, null, "@Bits is not applicable to " + type);
        }
    }

    // signed: 1..width; unsigned: 1..width-1; same as bit-io's
    private void validateIntegral(final Element element, final Bits bits, final TypeMirror type, final int width,
                                  final boolean unsigned) {
        if (bits.exponentSize() != 0 || bits.fractionSize() != 0) {
            error(element, bits.exponentSize() != 0 ? "exponentSize" : "fractionSize",
                  "@Bits.exponentSize and @Bits.fractionSize are applicable only to float and double");
            return;
        }
        final int maximum = unsigned ? width - 1 : width;
        if (bits.size() < 1 || bits.size() > maximum) {
            error(element, "size", "@Bits size for " + type + " must be in 1.." + maximum
                                   + (unsigned ? " (unsigned)" : "") + ", but was " + bits.size());
        }
    }

    // same as bit-io's readFloat/readDouble(exponentSize, fractionSize)
    private void validateFloating(final Element element, final Bits bits, final int exponentMax,
                                  final int fractionMax) {
        if (bits.size() != 0 || bits.unsigned()) {
            error(element, bits.size() != 0 ? "size" : "unsigned",
                  "@Bits.size and @Bits.unsigned are not applicable to float and double");
            return;
        }
        if (bits.exponentSize() < FLOATING_SIZE_MIN || bits.exponentSize() > exponentMax) {
            error(element, "exponentSize", "@Bits.exponentSize must be in " + FLOATING_SIZE_MIN + ".." + exponentMax
                                           + ", but was " + bits.exponentSize());
        }
        if (bits.fractionSize() < FLOATING_SIZE_MIN || bits.fractionSize() > fractionMax) {
            error(element, "fractionSize", "@Bits.fractionSize must be in " + FLOATING_SIZE_MIN + ".." + fractionMax
                                           + ", but was " + bits.fractionSize());
        }
    }

    // reports at the named annotation element if explicitly given, else at the annotation, else at the element
    private void error(final Element element, final String name, final String message) {
        for (final var annotation : element.getAnnotationMirrors()) {
            if (annotation.getAnnotationType().toString().equals(Bits.class.getCanonicalName())) {
                for (final var entry : annotation.getElementValues().entrySet()) {
                    if (entry.getKey().getSimpleName().contentEquals(String.valueOf(name))) {
                        processingEnv.getMessager().printMessage(
                                Diagnostic.Kind.ERROR, message, element, annotation, entry.getValue());
                        return;
                    }
                }
                processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element, annotation);
                return;
            }
        }
        processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR, message, element);
    }

    // -----------------------------------------------------------------------------------------------------------------

    private static final int FLOATING_SIZE_MIN = 2;

    private static final int FLOAT_EXPONENT_SIZE_MAX = 8;

    private static final int FLOAT_FRACTION_SIZE_MAX = 23;

    private static final int DOUBLE_EXPONENT_SIZE_MAX = 11;

    private static final int DOUBLE_FRACTION_SIZE_MAX = 52;
}
