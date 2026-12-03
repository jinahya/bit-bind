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
import com.github.jinahya.bit.io.BitInput;
import com.github.jinahya.bit.io.BitOutput;

import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.UndeclaredThrowableException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The binding of a type: its properties in wire order, how to get them, and how to create an instance from them.
 * Instances are immutable and, hence, safe for concurrent use.
 *
 * @param <T> the bound type.
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
final class Model<T>
        implements BitCodec<T> {

    // -----------------------------------------------------------------------------------------------------------------

    /**
     * A property of a bound type, before its codec is resolved.
     *
     * @param name      the name of the property.
     * @param type      the type of the property.
     * @param annotated the element carrying the property's annotations.
     * @param getter    a {@code (Object)Object} handle getting the property's value.
     */
    private record Member(String name, Class<?> type, AnnotatedElement annotated, MethodHandle getter) {

    }

    /**
     * A property of a bound type, with its codec.
     *
     * @param name       the name of the property.
     * @param getter     a {@code (Object)Object} handle getting the property's value.
     * @param codec      the codec of the property's value; of the elements, for an array property.
     * @param countIndex the index of the property holding the number of elements; {@code -1} for a non-array.
     * @param element    the element type, for an array property; {@code null} otherwise.
     * @param nullable   whether the {@code codec} takes {@code null}; e.g. a {@link BitbCodec} property, or a
     *                   {@code @BitbBoolean(nullable = true)} {@link Boolean} property. For an array property, it
     *                   applies to each element; the array itself is never {@code null}.
     */
    private record Property(String name, MethodHandle getter, BitCodec<Object> codec, int countIndex, Class<?> element,
                            boolean nullable) {

        Object read(final BitInput input, final Object[] values) throws IOException {
            if (countIndex < 0) {
                return codec.read(input);
            }
            final long count = ((Number) values[countIndex]).longValue();
            if (count < 0L || count > Integer.MAX_VALUE) {
                throw new IOException(name + ": invalid count(" + count + ")");
            }
            final Object array = Array.newInstance(element, (int) count);
            for (int i = 0; i < count; i++) {
                Array.set(array, i, codec.read(input));
            }
            return array;
        }

        void write(final BitOutput output, final Object[] values, final Object value) throws IOException {
            if (countIndex < 0) {
                if (!nullable) {
                    Objects.requireNonNull(value, () -> name + " is null");
                }
                codec.write(output, value);
                return;
            }
            Objects.requireNonNull(value, () -> name + " is null");
            final int length = Array.getLength(value);
            final long count = ((Number) values[countIndex]).longValue();
            if (length != count) {
                throw new IllegalArgumentException(name + ".length(" + length + ") != count(" + count + ")");
            }
            for (int i = 0; i < length; i++) {
                final Object element = Array.get(value, i);
                if (!nullable && element == null) {
                    throw new NullPointerException(name + "[" + i + "] is null");
                }
                codec.write(output, element);
            }
        }
    }

    // -----------------------------------------------------------------------------------------------------------------

    /**
     * Returns the model of specified type.
     *
     * @param type   the type to bind.
     * @param lookup a lookup with which members of {@code type} are accessed; {@code null} for public members only.
     * @param <T>    type parameter
     * @return the model of {@code type}.
     * @throws IllegalArgumentException if {@code type} can't be bound.
     */
    static <T> Model<T> of(final Class<T> type, final MethodHandles.Lookup lookup) {
        return of(type, lookup, new HashSet<>());
    }

    static <T> Model<T> of(final Class<T> type, final MethodHandles.Lookup lookup, final Set<Class<?>> models) {
        Objects.requireNonNull(type, "type is null");
        if (!models.add(type)) {
            throw new IllegalArgumentException("cyclic binding: " + type.getName());
        }
        try {
            return new Model<>(type, lookup, models);
        } finally {
            models.remove(type);
        }
    }

    // -----------------------------------------------------------------------------------------------------------------

    private Model(final Class<T> type, final MethodHandles.Lookup lookup, final Set<Class<?>> models) {
        super();
        this.type = type;
        final MethodHandles.Lookup access = access(type, lookup);
        final List<Member> members = type.isRecord() ? recordMembers(type, access) : classMembers(type, lookup);
        final Constructor<?> constructor = type.isRecord() ? canonical(type) : creator(type);
        final MethodHandle unreflected = unreflect(type, () -> access.unreflectConstructor(constructor));
        if (type.isRecord() || constructor.isAnnotationPresent(BitbCreator.class)) {
            arguments = arguments(type, constructor, members);
            defaults = defaults(constructor, arguments);
            creator = unreflected.asSpreader(Object[].class, arguments.length)
                    .asType(MethodType.methodType(Object.class, Object[].class));
            setters = null;
        } else {
            arguments = null;
            defaults = null;
            creator = unreflected.asType(MethodType.methodType(Object.class));
            setters = setters(type, members, lookup);
        }
        properties = new Property[members.size()];
        for (int i = 0; i < properties.length; i++) {
            properties[i] = property(type, members, i, lookup, models);
        }
    }

    // ------------------------------------------------------------------------------------------- reader/writer

    @Override
    public T read(final BitInput input) throws IOException {
        Objects.requireNonNull(input, "input is null");
        final Object[] values = new Object[properties.length];
        for (int i = 0; i < values.length; i++) {
            values[i] = properties[i].read(input, values);
        }
        if (setters != null) {
            try {
                final Object instance = (Object) creator.invokeExact();
                for (int i = 0; i < setters.length; i++) {
                    setters[i].invokeExact(instance, values[i]);
                }
                return type.cast(instance);
            } catch (final Throwable t) {
                throw rethrow(t);
            }
        }
        final Object[] args = new Object[arguments.length];
        for (int i = 0; i < args.length; i++) {
            args[i] = arguments[i] < 0 ? defaults[i] : values[arguments[i]];
        }
        try {
            return type.cast((Object) creator.invokeExact(args));
        } catch (final Throwable t) {
            throw rethrow(t);
        }
    }

    @Override
    public void write(final BitOutput output, final T value) throws IOException {
        Objects.requireNonNull(output, "output is null");
        Objects.requireNonNull(value, "value is null");
        final Object[] values = new Object[properties.length];
        for (int i = 0; i < values.length; i++) {
            try {
                values[i] = (Object) properties[i].getter().invokeExact((Object) value);
            } catch (final Throwable t) {
                throw rethrow(t);
            }
        }
        for (int i = 0; i < values.length; i++) {
            properties[i].write(output, values, values[i]);
        }
    }

    void writeObject(final BitOutput output, final Object value) throws IOException {
        write(output, type.cast(value));
    }

    // -----------------------------------------------------------------------------------------------------------------

    static MethodHandles.Lookup access(final Class<?> type, final MethodHandles.Lookup lookup) {
        if (lookup == null) {
            return MethodHandles.publicLookup();
        }
        try {
            return MethodHandles.privateLookupIn(type, lookup);
        } catch (final IllegalAccessException iae) {
            throw new IllegalArgumentException("no access to " + type.getName() + " with " + lookup, iae);
        }
    }

    @FunctionalInterface
    private interface Unreflection {

        MethodHandle get() throws IllegalAccessException;
    }

    private static MethodHandle unreflect(final Class<?> type, final Unreflection unreflection) {
        try {
            return unreflection.get();
        } catch (final IllegalAccessException iae) {
            throw new IllegalArgumentException(
                    "no access to " + type.getName() + "; pass a MethodHandles.Lookup which has access to it", iae);
        }
    }

    private static MethodHandle generic(final MethodHandle getter) {
        return getter.asType(MethodType.methodType(Object.class, Object.class));
    }

    // ---------------------------------------------------------------------------------------------------- records

    private static List<Member> recordMembers(final Class<?> type, final MethodHandles.Lookup access) {
        final List<RecordComponent> components = new ArrayList<>();
        for (final RecordComponent c : type.getRecordComponents()) {
            if (excluded(type.getName() + "." + c.getName(), c)) {
                continue;
            }
            components.add(c);
        }
        final List<String> names = components.stream().map(RecordComponent::getName).toList();
        final BitbStruct struct = type.getAnnotation(BitbStruct.class);
        if (struct != null && struct.order().length > 0 && !List.of(struct.order()).equals(names)) {
            throw new IllegalArgumentException(
                    type.getName() + ": @BitbStruct.order " + Arrays.toString(struct.order())
                    + " doesn't match the declaration order " + names + " of the bound components");
        }
        final List<Member> members = new ArrayList<>(components.size());
        for (final RecordComponent c : components) {
            final MethodHandle getter = unreflect(type, () -> access.unreflect(c.getAccessor()));
            members.add(new Member(c.getName(), c.getType(), c, generic(getter)));
        }
        return members;
    }

    private static Constructor<?> canonical(final Class<?> type) {
        try {
            return type.getDeclaredConstructor(
                    Arrays.stream(type.getRecordComponents()).map(RecordComponent::getType).toArray(Class<?>[]::new));
        } catch (final NoSuchMethodException nsme) {
            throw new AssertionError("no canonical constructor of " + type.getName(), nsme);
        }
    }

    // ---------------------------------------------------------------------------------------------------- classes

    private static List<Member> classMembers(final Class<?> type, final MethodHandles.Lookup lookup) {
        if (!type.isAnnotationPresent(BitbStruct.class)) {
            throw new IllegalArgumentException(type.getName() + ": a class must be annotated with @BitbStruct");
        }
        if (type.isMemberClass() && !Modifier.isStatic(type.getModifiers())) {
            throw new IllegalArgumentException(type.getName() + ": an inner class can't be bound");
        }
        if (Modifier.isAbstract(type.getModifiers())) {
            throw new IllegalArgumentException(type.getName() + ": an abstract class can't be bound");
        }
        final List<Class<?>> hierarchy = new ArrayList<>(); // top-down
        for (Class<?> c = type; c != Object.class; c = c.getSuperclass()) {
            hierarchy.add(0, c);
        }
        final List<Member> members = new ArrayList<>();
        final Set<String> bound = new HashSet<>();
        for (final Class<?> c : hierarchy) {
            // even a transient field must not shadow a bound one; the bound one would be set, silently
            Arrays.stream(c.getDeclaredFields())
                    .filter(f -> !f.isSynthetic() && !Modifier.isStatic(f.getModifiers()))
                    .filter(f -> bound.contains(f.getName()))
                    .findFirst()
                    .ifPresent(f -> {
                        throw new IllegalArgumentException(
                                c.getName() + "." + f.getName() + ": shadows a property of a superclass");
                    });
            final List<Field> fields = new ArrayList<>();
            for (final Field f : c.getDeclaredFields()) {
                if (f.isSynthetic()) {
                    continue;
                }
                if (excluded(c.getName() + "." + f.getName(), f)) {
                    if (Modifier.isStatic(f.getModifiers())) {
                        throw new IllegalArgumentException(
                                c.getName() + "." + f.getName()
                                + ": a static field is never bound; remove @BitbTransient");
                    }
                    continue;
                }
                if ((f.getModifiers() & (Modifier.STATIC | Modifier.TRANSIENT)) == 0) {
                    fields.add(f);
                }
            }
            final BitbStruct struct = c.getAnnotation(BitbStruct.class);
            if (struct == null) {
                if (!fields.isEmpty()) {
                    throw new IllegalArgumentException(
                            c.getName() + ": a superclass with fields must be annotated with @BitbStruct");
                }
                continue;
            }
            final Set<String> names = new LinkedHashSet<>(fields.stream().map(Field::getName).toList());
            final List<String> order = List.of(struct.order());
            if (new HashSet<>(order).size() != order.size() || !names.equals(new HashSet<>(order))) {
                throw new IllegalArgumentException(
                        c.getName() + ": @BitbStruct.order " + order + " must list each of " + names + " exactly once"
                        + " (mark a field transient or @BitbTransient to exclude it)");
            }
            final MethodHandles.Lookup access = access(c, lookup);
            bound.addAll(order);
            for (final String name : order) {
                final Field field = fields.stream().filter(f -> f.getName().equals(name)).findFirst().orElseThrow();
                final MethodHandle getter = unreflect(c, () -> access.unreflectGetter(field));
                members.add(new Member(name, field.getType(), field, generic(getter)));
            }
        }
        return members;
    }

    /**
     * Returns the constructor annotated with {@link BitbCreator}, or, if none is annotated, the no-arg constructor.
     */
    private static Constructor<?> creator(final Class<?> type) {
        final List<Constructor<?>> creators = Arrays.stream(type.getDeclaredConstructors())
                .filter(c -> c.isAnnotationPresent(BitbCreator.class))
                .toList();
        if (creators.size() > 1) {
            throw new IllegalArgumentException(
                    type.getName() + ": at most one constructor may be annotated with @BitbCreator; found "
                    + creators.size());
        }
        if (creators.size() == 1) {
            return creators.get(0);
        }
        try {
            return type.getDeclaredConstructor();
        } catch (final NoSuchMethodException nsme) {
            throw new IllegalArgumentException(
                    type.getName() + ": either a no-arg constructor or a @BitbCreator constructor is required", nsme);
        }
    }

    /**
     * Returns {@code (Object, Object)void} handles setting the fields of specified members, for a class instantiated
     * with its no-arg constructor.
     */
    private static MethodHandle[] setters(final Class<?> type, final List<Member> members,
                                          final MethodHandles.Lookup lookup) {
        final MethodHandle[] setters = new MethodHandle[members.size()];
        for (int i = 0; i < setters.length; i++) {
            final Field field = (Field) members.get(i).annotated();
            if (Modifier.isFinal(field.getModifiers())) {
                throw new IllegalArgumentException(
                        type.getName() + "." + field.getName()
                        + ": a final field can't be set; annotate a constructor with @BitbCreator");
            }
            final Class<?> c = field.getDeclaringClass();
            final MethodHandles.Lookup access = access(c, lookup);
            setters[i] = unreflect(c, () -> access.unreflectSetter(field))
                    .asType(MethodType.methodType(void.class, Object.class, Object.class));
        }
        return setters;
    }

    // ------------------------------------------------------------------------------------------------ common

    /**
     * Maps each constructor parameter to the index of the property it takes.
     */
    private static int[] arguments(final Class<?> type, final Constructor<?> constructor,
                                   final List<Member> members) {
        if (type.isRecord()) { // -1 for an excluded component
            return Arrays.stream(type.getRecordComponents())
                    .mapToInt(c -> indexOf(members, c.getName(), members.size()))
                    .toArray();
        }
        final Parameter[] parameters = constructor.getParameters();
        if (parameters.length != members.size()) {
            throw new IllegalArgumentException(
                    type.getName() + ": the creator takes " + parameters.length + " parameter(s) for "
                    + members.size() + " properties");
        }
        final int[] arguments = new int[parameters.length];
        for (int i = 0; i < parameters.length; i++) {
            final Parameter parameter = parameters[i];
            if (!parameter.isNamePresent()) {
                throw new IllegalArgumentException(
                        type.getName() + ": parameter names are not present; compile with javac -parameters");
            }
            final String name = parameter.getName();
            final int index = indexOf(members, name, members.size());
            if (index < 0) {
                throw new IllegalArgumentException(type.getName() + ": no property for creator parameter " + name);
            }
            if (parameter.getType() != members.get(index).type()) {
                throw new IllegalArgumentException(
                        type.getName() + ": the type of creator parameter " + name + " doesn't match its property");
            }
            arguments[i] = index;
        }
        if (Arrays.stream(arguments).distinct().count() != arguments.length) {
            throw new AssertionError("duplicate parameter names");
        }
        return arguments;
    }

    private static Property property(final Class<?> type, final List<Member> members, final int index,
                                     final MethodHandles.Lookup lookup, final Set<Class<?>> models) {
        final Member member = members.get(index);
        final String where = type.getName() + "." + member.name();
        final BitbIntegral integral = member.annotated().getAnnotation(BitbIntegral.class);
        final BitbFloating floating = member.annotated().getAnnotation(BitbFloating.class);
        final BitbBoolean bool = member.annotated().getAnnotation(BitbBoolean.class);
        final BitbCount count = member.annotated().getAnnotation(BitbCount.class);
        final BitbLength length = member.annotated().getAnnotation(BitbLength.class);
        final BitbCodec coded = member.annotated().getAnnotation(BitbCodec.class);
        if (coded != null) {
            if (integral != null || floating != null || bool != null || length != null || count != null) {
                throw new IllegalArgumentException(
                        where + ": @BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, and @BitbCount are not"
                        + " applicable to a @BitbCodec");
            }
            final BitCodec<Object> codec = ValueCodec.coded(member.type(), coded.value(), where, lookup);
            return new Property(member.name(), member.getter(), codec, -1, null, true);
        }
        if (member.type() == String.class) {
            if (count != null) {
                throw new IllegalArgumentException(where + ": @BitbCount is applicable only to an array");
            }
            final int lengthSize = length == null ? ValueCodec.LENGTH_SIZE_MAX
                                                  : ValueCodec.requireLengthSize(length, where);
            final boolean nullable = length != null && length.nullable();
            final BitCodec<Object> codec = ValueCodec.nullable(
                    ValueCodec.string(integral, floating, bool, lengthSize, where), nullable);
            return new Property(member.name(), member.getter(), codec, -1, null, nullable);
        }
        if (!member.type().isArray()) {
            if (count != null) {
                throw new IllegalArgumentException(where + ": @BitbCount is applicable only to an array");
            }
            if (length != null) {
                throw new IllegalArgumentException(
                        where + ": @BitbLength is applicable only to an array or a java.lang.String");
            }
            final BitCodec<Object> codec = ValueCodec.of(member.type(), integral, floating, bool, where, lookup,
                                                         models);
            return new Property(member.name(), member.getter(), codec, -1, null,
                                nullable(member.type(), integral, floating, bool));
        }
        final Class<?> element = member.type().getComponentType();
        if (count != null && length != null) {
            throw new IllegalArgumentException(where + ": @BitbCount and @BitbLength are mutually exclusive");
        }
        if (count == null) { // inline length
            if (length == null && element != byte.class) {
                throw new IllegalArgumentException(where + ": an array requires either @BitbCount or @BitbLength");
            }
            final int lengthSize = length == null ? ValueCodec.LENGTH_SIZE_MAX
                                                  : ValueCodec.requireLengthSize(length, where);
            final boolean nullable = length != null && length.nullable();
            final BitCodec<Object> elementCodec = ValueCodec.of(element, integral, floating, bool, where + "[]",
                                                                lookup, models); // validates, even for byte[]
            final BitCodec<Object> codec = element == byte.class
                                           ? ValueCodec.bytes(integral, lengthSize)
                                           : ValueCodec.prefixed(element, elementCodec,
                                                                 nullable(element, integral, floating, bool),
                                                                 lengthSize, member.name());
            return new Property(member.name(), member.getter(), ValueCodec.nullable(codec, nullable), -1, null,
                                nullable);
        }
        final int countIndex = indexOf(members, count.value(), index);
        if (countIndex < 0) {
            throw new IllegalArgumentException(
                    where + ": @BitbCount(\"" + count.value() + "\") must name an earlier property");
        }
        final Class<?> countType = members.get(countIndex).type();
        if (countType != byte.class && countType != short.class && countType != int.class
            && countType != long.class) {
            throw new IllegalArgumentException(where + ": @BitbCount(\"" + count.value() + "\") must be integral");
        }
        final BitCodec<Object> codec = ValueCodec.of(element, integral, floating, bool, where + "[]", lookup,
                                                     models);
        return new Property(member.name(), member.getter(), codec, countIndex, element,
                            nullable(element, integral, floating, bool));
    }

    /**
     * Checks whether values of specified type may be {@code null}; only a {@code @BitbBoolean(nullable = true)}
     * {@link Boolean} (an unannotated one is non-null), a {@code @BitbIntegral(nullable = true)} integral wrapper, or a
     * {@code @BitbFloating(nullable = true)} floating-point wrapper. {@code nullable} on a primitive is ignored.
     */
    private static boolean nullable(final Class<?> type, final BitbIntegral integral, final BitbFloating floating,
                                    final BitbBoolean bool) {
        if (type.isPrimitive()) {
            return false;
        }
        if (type == Boolean.class) {
            return bool != null && bool.nullable();
        }
        if (type == Float.class || type == Double.class) {
            return floating != null && floating.nullable();
        }
        return integral != null && integral.nullable(); // ValueCodec rejected it on any other type
    }

    /**
     * Returns the value of each parameter of specified constructor which takes no property; the default value of its
     * type.
     */
    private static Object[] defaults(final Constructor<?> constructor, final int[] arguments) {
        final Class<?>[] types = constructor.getParameterTypes();
        final Object[] defaults = new Object[types.length];
        for (int i = 0; i < defaults.length; i++) {
            if (arguments[i] < 0 && types[i].isPrimitive()) {
                defaults[i] = Array.get(Array.newInstance(types[i], 1), 0);
            }
        }
        return defaults;
    }

    /**
     * Checks whether specified element is annotated with {@link BitbTransient}, and, if so, isn't annotated with any
     * binding annotation.
     */
    private static boolean excluded(final String where, final AnnotatedElement element) {
        if (!element.isAnnotationPresent(BitbTransient.class)) {
            return false;
        }
        if (element.isAnnotationPresent(BitbIntegral.class) || element.isAnnotationPresent(BitbFloating.class)
            || element.isAnnotationPresent(BitbBoolean.class) || element.isAnnotationPresent(BitbLength.class)
            || element.isAnnotationPresent(BitbCodec.class) || element.isAnnotationPresent(BitbCount.class)) {
            throw new IllegalArgumentException(
                    where + ": @BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, @BitbCodec, and @BitbCount are"
                    + " not applicable to a @BitbTransient");
        }
        return true;
    }

    private static int indexOf(final List<Member> members, final String name, final int limit) {
        for (int i = 0; i < limit; i++) {
            if (members.get(i).name().equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private static IOException rethrow(final Throwable t) {
        if (t instanceof IOException ioe) {
            return ioe;
        }
        if (t instanceof RuntimeException re) {
            throw re;
        }
        if (t instanceof Error e) {
            throw e;
        }
        throw new UndeclaredThrowableException(t);
    }

    // -----------------------------------------------------------------------------------------------------------------
    private final Class<T> type;

    private final Property[] properties;

    /**
     * A {@code (Object[])Object} handle invoking the {@link BitbCreator} (or the canonical) constructor; or, when
     * {@link #setters} is not {@code null}, a {@code ()Object} handle invoking the no-arg constructor.
     */
    private final MethodHandle creator;

    /**
     * The index of the property each parameter of the {@link #creator} takes, or {@code -1} for an excluded record
     * component; {@code null} with {@link #setters}.
     */
    private final int[] arguments;

    /**
     * The value of each parameter of the {@link #creator} which takes no property, i.e. the default value of an
     * excluded record component's type; {@code null} with {@link #setters}.
     */
    private final Object[] defaults;

    /**
     * {@code (Object, Object)void} handles setting each property, after the no-arg constructor; {@code null} when
     * instantiated with a {@link BitbCreator} (or the canonical) constructor.
     */
    private final MethodHandle[] setters;
}
