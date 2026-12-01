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

import com.github.jinahya.bit.io.BitInput;
import com.github.jinahya.bit.io.BitOutput;
import com.github.jinahya.bit.io.BitReader;
import com.github.jinahya.bit.io.BitWriter;

import java.lang.invoke.MethodHandles;
import java.util.Set;

/**
 * Reads and writes a single value, of a single type, from and to bit streams.
 *
 * @param reader the function reading a value.
 * @param writer the function writing a value.
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
record ValueCodec(BitReader<Object> reader, BitWriter<Object> writer) {

    /**
     * Returns a codec for values of specified type.
     *
     * @param type   the type of values.
     * @param bits   the {@link Bits} annotation; may be {@code null}.
     * @param where  a description of the property, for error messages.
     * @param lookup the lookup for nested types; may be {@code null}.
     * @param models the models being built, for detecting cycles.
     * @return a codec for values of {@code type}.
     * @throws IllegalArgumentException if {@code type} is not supported, or {@code bits} is not valid for it.
     */
    static ValueCodec of(final Class<?> type, final Bits bits, final String where,
                         final MethodHandles.Lookup lookup,
                         final Set<Class<?>> models) {
        if (type == boolean.class) {
            requireNoBits(bits, where);
            return new ValueCodec(BitInput::readBoolean, (o, v) -> o.writeBoolean((Boolean) v));
        }
        if (type == byte.class) {
            if (bits == null) {
                return new ValueCodec(BitInput::readByte8, (o, v) -> o.writeByte8((Byte) v));
            }
            final boolean u = bits.unsigned();
            final int s = requireIntegralSize(bits, Byte.SIZE, u, where);
            if (u) {
                return new ValueCodec(i -> i.readUnsignedByte(s), (o, v) -> o.writeUnsignedByte(s, (Byte) v));
            }
            return new ValueCodec(i -> i.readByte(s), (o, v) -> o.writeByte(s, (Byte) v));
        }
        if (type == short.class) {
            if (bits == null) {
                return new ValueCodec(BitInput::readShort16, (o, v) -> o.writeShort16((Short) v));
            }
            final boolean u = bits.unsigned();
            final int s = requireIntegralSize(bits, Short.SIZE, u, where);
            if (u) {
                return new ValueCodec(i -> i.readUnsignedShort(s), (o, v) -> o.writeUnsignedShort(s, (Short) v));
            }
            return new ValueCodec(i -> i.readShort(s), (o, v) -> o.writeShort(s, (Short) v));
        }
        if (type == int.class) {
            if (bits == null) {
                return new ValueCodec(BitInput::readInt32, (o, v) -> o.writeInt32((Integer) v));
            }
            final boolean u = bits.unsigned();
            final int s = requireIntegralSize(bits, Integer.SIZE, u, where);
            if (u) {
                return new ValueCodec(i -> i.readUnsignedInt(s), (o, v) -> o.writeUnsignedInt(s, (Integer) v));
            }
            return new ValueCodec(i -> i.readInt(s), (o, v) -> o.writeInt(s, (Integer) v));
        }
        if (type == long.class) {
            if (bits == null) {
                return new ValueCodec(BitInput::readLong64, (o, v) -> o.writeLong64((Long) v));
            }
            final boolean u = bits.unsigned();
            final int s = requireIntegralSize(bits, Long.SIZE, u, where);
            if (u) {
                return new ValueCodec(i -> i.readUnsignedLong(s), (o, v) -> o.writeUnsignedLong(s, (Long) v));
            }
            return new ValueCodec(i -> i.readLong(s), (o, v) -> o.writeLong(s, (Long) v));
        }
        if (type == char.class) {
            if (bits == null) {
                return new ValueCodec(BitInput::readChar16, (o, v) -> o.writeChar16((Character) v));
            }
            // unsigned is ignored; a char is always unsigned
            final int s = requireIntegralSize(bits, Character.SIZE, false, where);
            return new ValueCodec(i -> i.readChar(s), (o, v) -> o.writeChar(s, (Character) v));
        }
        if (type == float.class) {
            if (bits == null) {
                return new ValueCodec(BitInput::readFloat32, (o, v) -> o.writeFloat32((Float) v));
            }
            requireFloatingSizes(bits, FLOAT_EXPONENT_SIZE_MAX, FLOAT_FRACTION_SIZE_MAX, where);
            final int e = bits.exponentSize();
            final int f = bits.fractionSize();
            return new ValueCodec(i -> i.readFloat(e, f), (o, v) -> o.writeFloat(e, f, (Float) v));
        }
        if (type == double.class) {
            if (bits == null) {
                return new ValueCodec(BitInput::readDouble64, (o, v) -> o.writeDouble64((Double) v));
            }
            requireFloatingSizes(bits, DOUBLE_EXPONENT_SIZE_MAX, DOUBLE_FRACTION_SIZE_MAX, where);
            final int e = bits.exponentSize();
            final int f = bits.fractionSize();
            return new ValueCodec(i -> i.readDouble(e, f), (o, v) -> o.writeDouble(e, f, (Double) v));
        }
        if (type.isRecord() || type.isAnnotationPresent(BitStruct.class)) {
            requireNoBits(bits, where);
            final Model<?> model = Model.of(type, lookup, models);
            return new ValueCodec(model::read, model::writeObject);
        }
        throw new IllegalArgumentException(where + ": unsupported type " + type.getName());
    }

    private static void requireNoBits(final Bits bits, final String where) {
        if (bits != null) {
            throw new IllegalArgumentException(where + ": @Bits is not applicable");
        }
    }

    // signed: 1..width; unsigned: 1..width-1; same as bit-io's
    private static int requireIntegralSize(final Bits bits, final int width, final boolean unsigned,
                                           final String where) {
        if (bits.exponentSize() != 0 || bits.fractionSize() != 0) {
            throw new IllegalArgumentException(
                    where + ": @Bits.exponentSize and @Bits.fractionSize are applicable only to float and double");
        }
        final int size = bits.size();
        final int max = unsigned ? width - 1 : width;
        if (size < 1 || size > max) {
            throw new IllegalArgumentException(
                    where + ": @Bits size must be in 1.." + max + (unsigned ? " (unsigned)" : "") + ", but was "
                    + size);
        }
        return size;
    }

    // same as bit-io's readFloat/readDouble(exponentSize, fractionSize)
    private static void requireFloatingSizes(final Bits bits, final int exponentMax, final int fractionMax,
                                             final String where) {
        if (bits.size() != 0 || bits.unsigned()) {
            throw new IllegalArgumentException(
                    where + ": @Bits.size and @Bits.unsigned are not applicable to float and double");
        }
        final int e = bits.exponentSize();
        if (e < FLOATING_SIZE_MIN || e > exponentMax) {
            throw new IllegalArgumentException(
                    where + ": @Bits.exponentSize must be in " + FLOATING_SIZE_MIN + ".." + exponentMax + ", but was "
                    + e);
        }
        final int f = bits.fractionSize();
        if (f < FLOATING_SIZE_MIN || f > fractionMax) {
            throw new IllegalArgumentException(
                    where + ": @Bits.fractionSize must be in " + FLOATING_SIZE_MIN + ".." + fractionMax + ", but was "
                    + f);
        }
    }

    // -----------------------------------------------------------------------------------------------------------------

    private static final int FLOATING_SIZE_MIN = 2;

    private static final int FLOAT_EXPONENT_SIZE_MAX = 8;

    private static final int FLOAT_FRACTION_SIZE_MAX = 23;

    private static final int DOUBLE_EXPONENT_SIZE_MAX = 11;

    private static final int DOUBLE_FRACTION_SIZE_MAX = 52;
}
