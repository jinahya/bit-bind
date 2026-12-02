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
import com.github.jinahya.bit.io.BitInputs;
import com.github.jinahya.bit.io.BitOutput;
import com.github.jinahya.bit.io.BitOutputs;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BitbCodecTest {

    // ----------------------------------------------------------------------------------------------------- codecs

    // an 8-bit unsigned length followed by 7-bit characters; private, so instantiated via the given lookup
    private static final class Ascii8 implements BitCodec<String> {

        private Ascii8() {
            super();
        }

        @Override
        public String read(final BitInput input) throws IOException {
            final byte[] bytes = new byte[input.readUnsignedInt(8)];
            for (int i = 0; i < bytes.length; i++) {
                bytes[i] = input.readUnsignedByte(7);
            }
            return new String(bytes, StandardCharsets.US_ASCII);
        }

        @Override
        public void write(final BitOutput output, final String value) throws IOException {
            final byte[] bytes = value.getBytes(StandardCharsets.US_ASCII);
            output.writeUnsignedInt(8, bytes.length);
            for (final byte b : bytes) {
                output.writeUnsignedByte(7, b);
            }
        }
    }

    // a presence flag followed by an Ascii8
    static final class NullableAscii8 implements BitCodec<String> {

        @Override
        public String read(final BitInput input) throws IOException {
            return input.readBoolean() ? ASCII8.read(input) : null;
        }

        @Override
        public void write(final BitOutput output, final String value) throws IOException {
            output.writeBoolean(value != null);
            if (value != null) {
                ASCII8.write(output, value);
            }
        }

        private static final Ascii8 ASCII8 = new Ascii8();
    }

    enum Color {
        RED, GREEN, BLUE
    }

    static final class Color2 implements BitCodec<Color> {

        @Override
        public Color read(final BitInput input) throws IOException {
            return Color.values()[input.readUnsignedInt(2)];
        }

        @Override
        public void write(final BitOutput output, final Color value) throws IOException {
            output.writeUnsignedInt(2, value.ordinal());
        }
    }

    // zigzag-encoded in 8 bits
    static final class ZigZag8 implements BitCodec<Integer> {

        @Override
        public Integer read(final BitInput input) throws IOException {
            final int v = input.readUnsignedInt(8);
            return (v >>> 1) ^ -(v & 1);
        }

        @Override
        public void write(final BitOutput output, final Integer value) throws IOException {
            final int v = value;
            output.writeUnsignedInt(8, (v << 1) ^ (v >> 31));
        }
    }

    static final class Int8 implements BitCodec<Integer> {

        @Override
        public Integer read(final BitInput input) throws IOException {
            return (int) input.readByte8();
        }

        @Override
        public void write(final BitOutput output, final Integer value) throws IOException {
            output.writeByte8(value.byteValue());
        }
    }

    abstract static class Delegating<T> implements BitCodec<T> {

    }

    // the type argument is resolved through the generic superclass
    static final class UpperAscii8 extends Delegating<String> {

        @Override
        public String read(final BitInput input) throws IOException {
            return new Ascii8().read(input);
        }

        @Override
        public void write(final BitOutput output, final String value) throws IOException {
            new Ascii8().write(output, value.toUpperCase());
        }
    }

    // the whole array; a 4-bit length followed by 8-bit elements
    static final class Bytes4 implements BitCodec<byte[]> {

        @Override
        public byte[] read(final BitInput input) throws IOException {
            final byte[] bytes = new byte[input.readUnsignedInt(4)];
            for (int i = 0; i < bytes.length; i++) {
                bytes[i] = input.readByte8();
            }
            return bytes;
        }

        @Override
        public void write(final BitOutput output, final byte[] value) throws IOException {
            output.writeUnsignedInt(4, value.length);
            for (final byte b : value) {
                output.writeByte8(b);
            }
        }
    }

    abstract static class AbstractAscii8 implements BitCodec<String> {

    }

    static final class NoNoArg extends Delegating<String> {

        NoNoArg(final int ignored) {
            super();
        }

        @Override
        public String read(final BitInput input) {
            return null;
        }

        @Override
        public void write(final BitOutput output, final String value) {
        }
    }

    static final class Failing extends Delegating<String> {

        Failing() {
            throw new IllegalStateException("failing");
        }

        @Override
        public String read(final BitInput input) {
            return null;
        }

        @Override
        public void write(final BitOutput output, final String value) {
        }
    }

    // ---------------------------------------------------------------------------------------------------- types

    record Named(@BitbIntegral(size = 4, unsigned = true) int id, @BitbCodec(Ascii8.class) String name) {
    }

    record Nullable(@BitbCodec(NullableAscii8.class) String name, boolean flag) {
    }

    record Mixed(@BitbCodec(Color2.class) Color color, @BitbCodec(ZigZag8.class) int delta,
                 @BitbCodec(UpperAscii8.class) String upper, @BitbCodec(Bytes4.class) byte[] bytes) {
    }

    record CodedCount(@BitbCodec(ZigZag8.class) int length, @BitbCount("length") byte[] data) {
    }

    @BitbStruct(order = {"color", "name"})
    static class Mutable {

        @BitbCodec(Color2.class)
        Color color;

        @BitbCodec(Ascii8.class)
        String name;
    }

    record TypeMismatch(@BitbCodec(Ascii8.class) int value) {
    }

    record SupertypeMismatch(@BitbCodec(Int8.class) Number value) {
    }

    record PrimitiveMismatch(@BitbCodec(Int8.class) long value) {
    }

    record AbstractCodec(@BitbCodec(AbstractAscii8.class) String value) {
    }

    record NoNoArgCodec(@BitbCodec(NoNoArg.class) String value) {
    }

    record FailingCodec(@BitbCodec(Failing.class) String value) {
    }

    record CodecWithIntegral(@BitbCodec(ZigZag8.class) @BitbIntegral(size = 4) int value) {
    }

    record CodecWithCount(byte length, @BitbCodec(Bytes4.class) @BitbCount("length") byte[] value) {
    }

    record CodecOnTransient(@BitbTransient @BitbCodec(Ascii8.class) String value) {
    }

    // ---------------------------------------------------------------------------------------------------- tests

    private static <T> byte[] write(final Class<T> type, final T value) throws IOException {
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        final BitOutput output = BitOutputs.from(baos);
        Bitb.writer(type, MethodHandles.lookup()).write(output, value);
        output.align(1);
        return baos.toByteArray();
    }

    private static <T> T read(final Class<T> type, final byte[] bytes) throws IOException {
        return Bitb.reader(type, MethodHandles.lookup()).read(BitInputs.from(bytes));
    }

    @Test
    void codec_writesItsOwnBits() throws IOException {
        final byte[] bytes = write(Named.class, new Named(0b1010, "Hi"));
        // id(1010) length(00000010) H(1001000) i(1101001) padding(0)
        assertArrayEquals(new byte[]{(byte) 0b1010_0000, (byte) 0b0010_1001, (byte) 0b000_11010, (byte) 0b01_000000},
                          bytes);
        assertEquals(new Named(10, "Hi"), read(Named.class, bytes));
    }

    @Test
    void codec_isHandedNull() throws IOException {
        final byte[] bytes = write(Nullable.class, new Nullable(null, true));
        assertArrayEquals(new byte[]{(byte) 0b01_000000}, bytes);
        final Nullable read = read(Nullable.class, bytes);
        assertNull(read.name());
        assertTrue(read.flag());
        assertEquals(new Nullable("x", false), read(Nullable.class, write(Nullable.class, new Nullable("x", false))));
    }

    @Test
    void codec_roundTripsEnumsPrimitivesInheritedAndArrays() throws IOException {
        final Mixed mixed = new Mixed(Color.BLUE, -3, "abc", new byte[]{1, -1});
        final Mixed read = read(Mixed.class, write(Mixed.class, mixed));
        assertEquals(Color.BLUE, read.color());
        assertEquals(-3, read.delta());
        assertEquals("ABC", read.upper());
        assertArrayEquals(new byte[]{1, -1}, read.bytes());
    }

    @Test
    void codedProperty_canBeCounted() throws IOException {
        final byte[] bytes = write(CodedCount.class, new CodedCount(2, new byte[]{7, 8}));
        assertArrayEquals(new byte[]{4, 7, 8}, bytes); // zigzag(2) = 4
        assertArrayEquals(new byte[]{7, 8}, read(CodedCount.class, bytes).data());
    }

    @Test
    void codec_worksWithNoArgConstructedClass() throws IOException {
        final Mutable value = new Mutable();
        value.color = Color.GREEN;
        value.name = "ok";
        final Mutable read = read(Mutable.class, write(Mutable.class, value));
        assertEquals(Color.GREEN, read.color);
        assertEquals("ok", read.name);
    }

    @Test
    void invalidCodecs_areRejectedDescriptively() {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final Map<Class<?>, String> expected = Map.ofEntries(
                Map.entry(TypeMismatch.class, " is a BitCodec<java.lang.String>, but the property is of int"),
                Map.entry(SupertypeMismatch.class,
                          " is a BitCodec<java.lang.Integer>, but the property is of java.lang.Number"),
                Map.entry(PrimitiveMismatch.class,
                          " is a BitCodec<java.lang.Integer>, but the property is of long (use java.lang.Long)"),
                Map.entry(AbstractCodec.class, " must be a concrete class"),
                Map.entry(NoNoArgCodec.class, " requires an accessible no-arg constructor"),
                Map.entry(FailingCodec.class, " failed to be instantiated"),
                Map.entry(CodecWithIntegral.class,
                          ": @BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, and @BitbCount are not"
                          + " applicable to a @BitbCodec"),
                Map.entry(CodecWithCount.class,
                          ": @BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, and @BitbCount are not"
                          + " applicable to a @BitbCodec"),
                Map.entry(CodecOnTransient.class,
                          ": @BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, @BitbCodec, and @BitbCount are"
                          + " not applicable to a @BitbTransient"));
        expected.forEach((type, fragment) -> {
            final IllegalArgumentException iae = assertThrows(
                    IllegalArgumentException.class, () -> Bitb.reader(type, lookup), type::getName);
            assertTrue(iae.getMessage().startsWith(type.getName() + ".value"), iae::getMessage);
            assertTrue(iae.getMessage().contains(fragment), iae::getMessage);
        });
    }
}
