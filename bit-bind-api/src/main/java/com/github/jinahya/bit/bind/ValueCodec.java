package com.github.jinahya.bit.bind;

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

import com.github.jinahya.bit.io.BitCodec;
import com.github.jinahya.bit.io.ByteArrayReader;
import com.github.jinahya.bit.io.ByteArrayWriter;
import com.github.jinahya.bit.io.StringReader;
import com.github.jinahya.bit.io.StringWriter;
import com.github.jinahya.bit.io.BitInput;
import com.github.jinahya.bit.io.BitOutput;
import com.github.jinahya.bit.io.BitReader;
import com.github.jinahya.bit.io.BitReaders;
import com.github.jinahya.bit.io.BitWriter;
import com.github.jinahya.bit.io.BitWriters;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

/**
 * Creates {@link BitCodec codecs} reading and writing single values, of single types, from and to bit streams.
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
final class ValueCodec {

    /**
     * Returns a codec for values of specified type.
     *
     * @param type     the type of values.
     * @param integral the {@link BitbIntegral} annotation; may be {@code null}.
     * @param floating the {@link BitbFloating} annotation; may be {@code null}.
     * @param bool     the {@link BitbBoolean} annotation; may be {@code null}.
     * @param where    a description of the property, for error messages.
     * @param lookup   the lookup for nested types; may be {@code null}.
     * @param models   the models being built, for detecting cycles.
     * @return a codec for values of {@code type}.
     * @throws IllegalArgumentException if {@code type} is not supported, or an annotation is not valid for it.
     */
    static BitCodec<Object> of(final Class<?> type, final BitbIntegral integral, final BitbFloating floating,
                               final BitbBoolean bool, final String where, final MethodHandles.Lookup lookup,
                               final Set<Class<?>> models) {
        if (bool != null && type != boolean.class && type != Boolean.class) {
            throw new IllegalArgumentException(where + ": @BitbBoolean is not applicable to " + type.getName());
        }
        if (type == boolean.class) { // @BitbBoolean, if any, is ignored; a boolean is never null
            requireNoIntegral(integral, type, where);
            requireNoFloating(floating, type, where);
            return BOOLEAN;
        }
        if (type == Boolean.class) {
            requireNoIntegral(integral, type, where);
            requireNoFloating(floating, type, where);
            if (bool == null) {
                throw new IllegalArgumentException(
                        where + ": java.lang.Boolean requires @BitbBoolean(nullable = ...)");
            }
            if (!bool.nullable()) {
                return BOOLEAN;
            }
            return codec(BitReaders.nullable(BOOLEAN), BitWriters.nullable(BOOLEAN));
        }
        if (type == byte.class) {
            requireNoFloating(floating, type, where);
            if (integral == null) {
                return codec(BitInput::readByte8, (o, v) -> o.writeByte8((Byte) v));
            }
            final boolean u = integral.unsigned();
            final int s = requireIntegralSize(integral, Byte.SIZE, u, where);
            if (u) {
                return codec(i -> i.readUnsignedByte(s), (o, v) -> o.writeUnsignedByte(s, (Byte) v));
            }
            return codec(i -> i.readByte(s), (o, v) -> o.writeByte(s, (Byte) v));
        }
        if (type == short.class) {
            requireNoFloating(floating, type, where);
            if (integral == null) {
                return codec(BitInput::readShort16, (o, v) -> o.writeShort16((Short) v));
            }
            final boolean u = integral.unsigned();
            final int s = requireIntegralSize(integral, Short.SIZE, u, where);
            if (u) {
                return codec(i -> i.readUnsignedShort(s), (o, v) -> o.writeUnsignedShort(s, (Short) v));
            }
            return codec(i -> i.readShort(s), (o, v) -> o.writeShort(s, (Short) v));
        }
        if (type == int.class) {
            requireNoFloating(floating, type, where);
            if (integral == null) {
                return codec(BitInput::readInt32, (o, v) -> o.writeInt32((Integer) v));
            }
            final boolean u = integral.unsigned();
            final int s = requireIntegralSize(integral, Integer.SIZE, u, where);
            if (u) {
                return codec(i -> i.readUnsignedInt(s), (o, v) -> o.writeUnsignedInt(s, (Integer) v));
            }
            return codec(i -> i.readInt(s), (o, v) -> o.writeInt(s, (Integer) v));
        }
        if (type == long.class) {
            requireNoFloating(floating, type, where);
            if (integral == null) {
                return codec(BitInput::readLong64, (o, v) -> o.writeLong64((Long) v));
            }
            final boolean u = integral.unsigned();
            final int s = requireIntegralSize(integral, Long.SIZE, u, where);
            if (u) {
                return codec(i -> i.readUnsignedLong(s), (o, v) -> o.writeUnsignedLong(s, (Long) v));
            }
            return codec(i -> i.readLong(s), (o, v) -> o.writeLong(s, (Long) v));
        }
        if (type == char.class) {
            requireNoFloating(floating, type, where);
            if (integral == null) {
                return codec(BitInput::readChar16, (o, v) -> o.writeChar16((Character) v));
            }
            // unsigned is ignored; a char is always unsigned
            final int s = requireIntegralSize(integral, Character.SIZE, false, where);
            return codec(i -> i.readChar(s), (o, v) -> o.writeChar(s, (Character) v));
        }
        if (type == float.class) {
            requireNoIntegral(integral, type, where);
            if (floating == null) {
                return codec(BitInput::readFloat32, (o, v) -> o.writeFloat32((Float) v));
            }
            requireFloatingSizes(floating, FLOAT_EXPONENT_SIZE_MAX, FLOAT_FRACTION_SIZE_MAX, where);
            final int e = floating.exponentSize();
            final int f = floating.fractionSize();
            return codec(i -> i.readFloat(e, f), (o, v) -> o.writeFloat(e, f, (Float) v));
        }
        if (type == double.class) {
            requireNoIntegral(integral, type, where);
            if (floating == null) {
                return codec(BitInput::readDouble64, (o, v) -> o.writeDouble64((Double) v));
            }
            requireFloatingSizes(floating, DOUBLE_EXPONENT_SIZE_MAX, DOUBLE_FRACTION_SIZE_MAX, where);
            final int e = floating.exponentSize();
            final int f = floating.fractionSize();
            return codec(i -> i.readDouble(e, f), (o, v) -> o.writeDouble(e, f, (Double) v));
        }
        if (type.isRecord() || type.isAnnotationPresent(BitbStruct.class)) {
            requireNoIntegral(integral, type, where);
            requireNoFloating(floating, type, where);
            final Model<?> model = Model.of(type, lookup, models);
            return BitCodec.of(model::read, model::writeObject);
        }
        if (type == Byte.class || type == Short.class || type == Integer.class || type == Long.class
            || type == Character.class) {
            requireNoFloating(floating, type, where);
            if (integral == null) {
                throw new IllegalArgumentException(
                        where + ": " + type.getName() + " requires @BitbIntegral(size = ...[, nullable = ...])");
            }
            final Class<?> primitive = MethodType.methodType(type).unwrap().returnType();
            final BitCodec<Object> codec = of(primitive, integral, null, null, where, lookup, models);
            if (!integral.nullable()) {
                return codec;
            }
            return codec(BitReaders.nullable(codec), BitWriters.nullable(codec));
        }
        if (type == Float.class || type == Double.class) {
            requireNoIntegral(integral, type, where);
            if (floating == null) {
                throw new IllegalArgumentException(
                        where + ": " + type.getName()
                        + " requires @BitbFloating(exponentSize = ..., fractionSize = ...[, nullable = ...])");
            }
            final Class<?> primitive = MethodType.methodType(type).unwrap().returnType();
            final BitCodec<Object> codec = of(primitive, null, floating, null, where, lookup, models);
            if (!floating.nullable()) {
                return codec;
            }
            return codec(BitReaders.nullable(codec), BitWriters.nullable(codec));
        }
        throw new IllegalArgumentException(where + ": unsupported type " + type.getName());
    }

    /**
     * Returns a codec for {@link String} values; bit-io's {@link StringReader}/{@link StringWriter} with
     * {@link StandardCharsets#UTF_8 UTF-8}.
     *
     * @param integral   the {@link BitbIntegral} annotation, which must be {@code null}.
     * @param floating   the {@link BitbFloating} annotation, which must be {@code null}.
     * @param bool       the {@link BitbBoolean} annotation, which must be {@code null}.
     * @param lengthSize the number of bits of the (byte) length.
     * @param where      a description of the property, for error messages.
     * @return a codec for non-{@code null} {@link String} values.
     */
    static BitCodec<Object> string(final BitbIntegral integral, final BitbFloating floating, final BitbBoolean bool,
                                   final int lengthSize, final String where) {
        requireNoIntegral(integral, String.class, where);
        requireNoFloating(floating, String.class, where);
        if (bool != null) {
            throw new IllegalArgumentException(where + ": @BitbBoolean is not applicable to java.lang.String");
        }
        final StringReader reader = new StringReader(lengthSize, StandardCharsets.UTF_8);
        final StringWriter writer = new StringWriter(lengthSize, StandardCharsets.UTF_8);
        return codec(reader, (o, v) -> writer.write(o, (String) v));
    }

    /**
     * Returns a codec for {@code byte[]} values, prefixed with their lengths; bit-io's
     * {@link ByteArrayReader}/{@link ByteArrayWriter}.
     *
     * @param integral   the {@link BitbIntegral} annotation, for each element; may be {@code null}.
     * @param lengthSize the number of bits of the length.
     * @return a codec for non-{@code null} {@code byte[]} values.
     */
    static BitCodec<Object> bytes(final BitbIntegral integral, final int lengthSize) {
        final boolean unsigned = integral != null && integral.unsigned();
        final int elementSize = integral == null ? Byte.SIZE : integral.size(); // validated by of(byte.class, ...)
        final ByteArrayReader reader = new ByteArrayReader(lengthSize, unsigned, elementSize);
        final ByteArrayWriter writer = new ByteArrayWriter(lengthSize, unsigned, elementSize);
        return codec(reader, (o, v) -> writer.write(o, (byte[]) v));
    }

    /**
     * Returns a codec for arrays, prefixed with their lengths, of elements read and written with specified codec.
     *
     * @param element         the element type.
     * @param codec           the codec of each element.
     * @param elementNullable whether {@code codec} takes {@code null} elements.
     * @param lengthSize      the number of bits of the length.
     * @param name            the name of the property, for error messages.
     * @return a codec for non-{@code null} arrays.
     */
    static BitCodec<Object> prefixed(final Class<?> element, final BitCodec<Object> codec,
                                     final boolean elementNullable, final int lengthSize, final String name) {
        return BitCodec.of(
                i -> {
                    final int length = i.readUnsignedInt(lengthSize);
                    final Object array = Array.newInstance(element, length);
                    for (int j = 0; j < length; j++) {
                        Array.set(array, j, codec.read(i));
                    }
                    return array;
                },
                (o, v) -> {
                    final int length = Array.getLength(v);
                    if ((length >>> lengthSize) != 0) {
                        throw new IllegalArgumentException(
                                name + ".length(" + length + ") requires more than " + lengthSize + " bits");
                    }
                    o.writeUnsignedInt(lengthSize, length);
                    for (int j = 0; j < length; j++) {
                        final Object e = Array.get(v, j);
                        if (!elementNullable && e == null) {
                            throw new NullPointerException(name + "[" + j + "] is null");
                        }
                        codec.write(o, e);
                    }
                });
    }

    /**
     * Returns specified codec, or, if {@code nullable}, a codec which prefixes a presence flag to it.
     */
    static BitCodec<Object> nullable(final BitCodec<Object> codec, final boolean nullable) {
        if (!nullable) {
            return codec;
        }
        return codec(BitReaders.nullable(codec), BitWriters.nullable(codec));
    }

    // 1..31; same as bit-io's lengthSize
    static int requireLengthSize(final BitbLength length, final String where) {
        final int size = length.size();
        if (size < 1 || size > LENGTH_SIZE_MAX) {
            throw new IllegalArgumentException(
                    where + ": @BitbLength.size must be in 1.." + LENGTH_SIZE_MAX + ", but was " + size);
        }
        return size;
    }

    /**
     * Returns a codec for values of specified type; an instance of specified class.
     *
     * @param type       the type of values.
     * @param codecClass the class reading and writing values; {@link BitbCodec#value()}.
     * @param where      a description of the property, for error messages.
     * @param lookup     the lookup with which {@code codecClass} is instantiated; {@code null} for a public one.
     * @return a codec for values of {@code type}.
     * @throws IllegalArgumentException if {@code codecClass} is not valid for {@code type}, or can't be
     *                                  instantiated.
     */
    @SuppressWarnings({"unchecked"})
    static BitCodec<Object> coded(final Class<?> type, final Class<?> codecClass, final String where,
                            final MethodHandles.Lookup lookup) {
        final String prefix = where + ": @BitbCodec(" + codecClass.getName() + ")";
        if (!BitCodec.class.isAssignableFrom(codecClass)) { // e.g. a raw Class from reflection
            throw new IllegalArgumentException(prefix + " must implement BitCodec");
        }
        if (codecClass.isInterface() || Modifier.isAbstract(codecClass.getModifiers())) {
            throw new IllegalArgumentException(prefix + " must be a concrete class");
        }
        if (codecClass.isMemberClass() && !Modifier.isStatic(codecClass.getModifiers())) {
            throw new IllegalArgumentException(prefix + " must not be an inner class");
        }
        final Class<?> boxed = MethodType.methodType(type).wrap().returnType();
        final Class<?> handled = typeArgument(codecClass, BitCodec.class, prefix);
        if (handled != boxed) {
            throw new IllegalArgumentException(
                    prefix + " is a BitCodec<" + handled.getName() + ">, but the property is of "
                    + type.getName() + (type.isPrimitive() ? " (use " + boxed.getName() + ")" : ""));
        }
        final Object codec;
        try {
            final MethodHandles.Lookup access = lookup == null ? MethodHandles.publicLookup()
                                                               : Model.access(codecClass, lookup);
            codec = access.findConstructor(codecClass, MethodType.methodType(void.class)).invoke();
        } catch (final NoSuchMethodException | IllegalAccessException e) {
            throw new IllegalArgumentException(prefix + " requires an accessible no-arg constructor", e);
        } catch (final Throwable t) {
            throw new IllegalArgumentException(prefix + " failed to be instantiated", t);
        }
        return (BitCodec<Object>) codec;
    }

    /**
     * Returns the (raw) type argument with which specified class implements specified generic interface.
     */
    private static Class<?> typeArgument(final Class<?> type, final Class<?> generic, final String prefix) {
        final Type argument = resolve(type, generic, new HashMap<>());
        if (argument instanceof Class<?> c) {
            return c;
        }
        if (argument instanceof ParameterizedType p) {
            return (Class<?>) p.getRawType();
        }
        throw new IllegalArgumentException(
                prefix + " must declare a concrete type argument of " + generic.getSimpleName() + ", but was "
                + argument);
    }

    // walks up from type, binding type variables, until it reaches generic; null if type doesn't implement generic
    private static Type resolve(final Class<?> type, final Class<?> generic, final Map<TypeVariable<?>, Type> bound) {
        final List<Type> supertypes = new ArrayList<>(Arrays.asList(type.getGenericInterfaces()));
        if (type.getGenericSuperclass() != null) {
            supertypes.add(type.getGenericSuperclass());
        }
        for (final Type supertype : supertypes) {
            final Class<?> raw = supertype instanceof ParameterizedType p ? (Class<?>) p.getRawType()
                                                                           : (Class<?>) supertype;
            if (!generic.isAssignableFrom(raw)) {
                continue;
            }
            final Map<TypeVariable<?>, Type> binding = new HashMap<>();
            final TypeVariable<?>[] parameters = raw.getTypeParameters();
            if (supertype instanceof ParameterizedType p) {
                final Type[] arguments = p.getActualTypeArguments();
                for (int i = 0; i < parameters.length; i++) {
                    final Type argument = arguments[i];
                    binding.put(parameters[i], argument instanceof TypeVariable<?> v && bound.containsKey(v)
                                               ? bound.get(v) : argument);
                }
            } // else, a raw supertype leaves its type variables unbound
            if (raw == generic) {
                return binding.getOrDefault(parameters[0], parameters[0]);
            }
            return resolve(raw, generic, binding);
        }
        return null;
    }

    private static BitCodec<Object> codec(final BitReader<?> reader, final BitWriter<Object> writer) {
        return BitCodec.of(reader, writer);
    }

    private static void requireNoIntegral(final BitbIntegral integral, final Class<?> type, final String where) {
        if (integral != null) {
            throw new IllegalArgumentException(where + ": @BitbIntegral is not applicable to " + type.getName());
        }
    }

    private static void requireNoFloating(final BitbFloating floating, final Class<?> type,
                                          final String where) {
        if (floating != null) {
            throw new IllegalArgumentException(
                    where + ": @BitbFloating is not applicable to " + type.getName());
        }
    }

    // signed: 1..width; unsigned: 1..width-1; same as bit-io's
    private static int requireIntegralSize(final BitbIntegral integral, final int width, final boolean unsigned,
                                           final String where) {
        final int size = integral.size();
        final int max = unsigned ? width - 1 : width;
        if (size < 1 || size > max) {
            throw new IllegalArgumentException(
                    where + ": @BitbIntegral.size must be in 1.." + max + (unsigned ? " (unsigned)" : "")
                    + ", but was " + size);
        }
        return size;
    }

    // same as bit-io's readFloat/readDouble(exponentSize, fractionSize)
    private static void requireFloatingSizes(final BitbFloating floating, final int exponentMax,
                                             final int fractionMax, final String where) {
        final int e = floating.exponentSize();
        if (e < FLOATING_SIZE_MIN || e > exponentMax) {
            throw new IllegalArgumentException(
                    where + ": @BitbFloating.exponentSize must be in " + FLOATING_SIZE_MIN + ".." + exponentMax
                    + ", but was " + e);
        }
        final int f = floating.fractionSize();
        if (f < FLOATING_SIZE_MIN || f > fractionMax) {
            throw new IllegalArgumentException(
                    where + ": @BitbFloating.fractionSize must be in " + FLOATING_SIZE_MIN + ".." + fractionMax
                    + ", but was " + f);
        }
    }

    // -----------------------------------------------------------------------------------------------------------------

    private ValueCodec() {
        throw new AssertionError("instantiation is not allowed");
    }

    // -----------------------------------------------------------------------------------------------------------------

    /**
     * The codec of non-{@code null} {@code boolean}/{@link Boolean} values; {@code 1} bit each.
     */
    private static final BitCodec<Object> BOOLEAN =
            BitCodec.of(BitInput::readBoolean, (o, v) -> o.writeBoolean((Boolean) v));

    /**
     * The maximum (and the implicit) size of a {@link BitbLength}; bit-io's maximum {@code lengthSize}.
     */
    static final int LENGTH_SIZE_MAX = Integer.SIZE - 1;

    private static final int FLOATING_SIZE_MIN = 2;

    private static final int FLOAT_EXPONENT_SIZE_MAX = 8;

    private static final int FLOAT_FRACTION_SIZE_MAX = 23;

    private static final int DOUBLE_EXPONENT_SIZE_MAX = 11;

    private static final int DOUBLE_FRACTION_SIZE_MAX = 52;
}
