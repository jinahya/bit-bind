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
            final int s = requireValidSize(bits, Byte.SIZE, where);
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
            final int s = requireValidSize(bits, Short.SIZE, where);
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
            final int s = requireValidSize(bits, Integer.SIZE, where);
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
            final int s = requireValidSize(bits, Long.SIZE, where);
            if (u) {
                return new ValueCodec(i -> i.readUnsignedLong(s), (o, v) -> o.writeUnsignedLong(s, (Long) v));
            }
            return new ValueCodec(i -> i.readLong(s), (o, v) -> o.writeLong(s, (Long) v));
        }
        if (type == char.class) {
            if (bits == null) {
                return new ValueCodec(BitInput::readChar16, (o, v) -> o.writeChar16((Character) v));
            }
            final int s = bits.value();
            if (s <= 0 || s > Character.SIZE) {
                throw new IllegalArgumentException(where + ": invalid @Bits(" + s + ") for char");
            }
            return new ValueCodec(i -> i.readChar(s), (o, v) -> o.writeChar(s, (Character) v));
        }
        if (type == float.class) {
            requireNoBits(bits, where);
            return new ValueCodec(BitInput::readFloat32, (o, v) -> o.writeFloat32((Float) v));
        }
        if (type == double.class) {
            requireNoBits(bits, where);
            return new ValueCodec(BitInput::readDouble64, (o, v) -> o.writeDouble64((Double) v));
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
    private static int requireValidSize(final Bits bits, final int width, final String where) {
        final int size = bits.value();
        final int max = bits.unsigned() ? width - 1 : width;
        if (size <= 0 || size > max) {
            throw new IllegalArgumentException(
                    where + ": invalid @Bits(value = " + size + ", unsigned = " + bits.unsigned() + ")");
        }
        return size;
    }
}
