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

import com.github.jinahya.bit.io.BitInputs;
import com.github.jinahya.bit.io.BitOutput;
import com.github.jinahya.bit.io.BitOutputs;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.invoke.MethodHandles;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BitBindRecordTest {

    record Header(@Bits(size = 4, unsigned = true) int version,
                  @Bits(size = 4, unsigned = true) int ihl,
                  @Bits(size = 3, unsigned = true) byte flags,
                  @Bits(size = 5) int offset,           // signed
                  boolean last,
                  @Bits(size = 7, unsigned = true) int length,
                  @Count("length") byte[] payload) {
    }

    record Point(@Bits(size = 4, unsigned = true) int x, @Bits(size = 4, unsigned = true) int y) {
    }

    record Shape(@Bits(size = 8, unsigned = true) short size, @Count("size") Point[] points, char tag,
                 float ratio, double scale, long id) {
    }

    @BitStruct(order = {"a", "b"})
    record Ordered(byte a, byte b) {
    }

    @BitStruct(order = {"b", "a"})
    record Misordered(byte a, byte b) {
    }

    record UncountedArray(int[] values) {
    }

    record LaterCount(@Count("length") byte[] payload, int length) {
    }

    record CountOnScalar(int length, @Count("length") int value) {
    }

    record TooWide(@Bits(size = 32, unsigned = true) int value) {
    }

    record Unsupported(String value) {
    }

    record Sized(@Bits(size = 4, unsigned = true) int a, @Bits(size = 4) int b, @Bits(size = 7) char c) {
    }

    record Reduced(@Bits(exponentSize = 5, fractionSize = 10) float half,
                   @Bits(exponentSize = 8, fractionSize = 7) double brain,
                   byte length,
                   @Count("length") @Bits(exponentSize = 3, fractionSize = 4) float[] tiny) {
    }

    record MissingSize(@Bits(unsigned = true) int value) {
    }

    record ExponentOnIntegral(@Bits(size = 4, exponentSize = 2) int value) {
    }

    record SizeOnFloat(@Bits(size = 16) float value) {
    }

    record UnsignedFloat(@Bits(exponentSize = 5, fractionSize = 10, unsigned = true) float value) {
    }

    record MissingFraction(@Bits(exponentSize = 5) float value) {
    }

    record FloatExponentTooWide(@Bits(exponentSize = 9, fractionSize = 10) float value) {
    }

    record DoubleFractionTooWide(@Bits(exponentSize = 11, fractionSize = 53) double value) {
    }

    record BitsOnBoolean(@Bits(size = 1) boolean value) {
    }

    @BitStruct(order = {"a", "b"})
    record Excluding(@Bits(size = 4, unsigned = true) int a, @BitTransient String note, @BitTransient long cache,
                     @BitTransient int[] array, @Bits(size = 4, unsigned = true) int b) {
    }

    record Derived(byte value, @BitTransient int doubled) {

        Derived {
            doubled = value * 2;
        }
    }

    record BitTransientWithBits(@BitTransient @Bits(size = 4) int value) {
    }

    record BitTransientWithCount(byte length, @BitTransient @Count("length") byte[] value) {
    }

    record CountOfBitTransient(@BitTransient byte length, @Count("length") byte[] value) {
    }

    @BitStruct(order = {"a", "note", "b"})
    record ListedBitTransient(byte a, @BitTransient byte note, byte b) {
    }

    record Cyclic(Cyclic next) {
    }

    private static <T> byte[] write(final Class<T> type, final T value) throws IOException {
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        final BitOutput output = BitOutputs.from(baos);
        BitBind.writer(type, MethodHandles.lookup()).write(output, value);
        output.align(1);
        return baos.toByteArray();
    }

    private static <T> T read(final Class<T> type, final byte[] bytes) throws IOException {
        return BitBind.reader(type, MethodHandles.lookup()).read(BitInputs.from(bytes));
    }

    @Test
    void header_writesExpectedBits() throws IOException {
        final Header header = new Header(4, 5, (byte) 0b101, -3, true, 2, new byte[]{0x11, 0x22});
        final byte[] bytes = write(Header.class, header);
        // 0100 0101 | 101 11101 | 1 0000010 | 0x11 | 0x22
        assertArrayEquals(new byte[]{0x45, (byte) 0b1011_1101, (byte) 0b1000_0010, 0x11, 0x22}, bytes);

        final Header read = read(Header.class, bytes);
        assertEquals(4, read.version());
        assertEquals(5, read.ihl());
        assertEquals((byte) 0b101, read.flags());
        assertEquals(-3, read.offset());
        assertTrue(read.last());
        assertEquals(2, read.length());
        assertArrayEquals(new byte[]{0x11, 0x22}, read.payload());
    }

    @Test
    void nested_roundTrips() throws IOException {
        final Shape shape = new Shape((short) 2, new Point[]{new Point(1, 2), new Point(15, 0)}, 'Z', 0.5f, -2.25d,
                                      Long.MIN_VALUE);
        final Shape read = read(Shape.class, write(Shape.class, shape));
        assertEquals(shape.size(), read.size());
        assertArrayEquals(shape.points(), read.points());
        assertEquals(shape.tag(), read.tag());
        assertEquals(shape.ratio(), read.ratio());
        assertEquals(shape.scale(), read.scale());
        assertEquals(shape.id(), read.id());
    }

    @Test
    void size_appliesToIntegralsAndChar() throws IOException {
        // 1010 | 0101 | 1000001
        assertArrayEquals(new byte[]{(byte) 0b1010_0101, (byte) 0b1000_0010},
                          write(Sized.class, new Sized(0b1010, 0b0101, 'A')));
        assertEquals(new Sized(10, -6, 'A'), read(Sized.class, write(Sized.class, new Sized(10, -6, 'A'))));
    }

    @Test
    void floating_writesSameBitsAsBitIo() throws IOException {
        final Reduced reduced = new Reduced(1.5f, -0.25d, (byte) 2, new float[]{0.5f, -3.0f});
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        final BitOutput output = BitOutputs.from(baos);
        output.writeFloat(5, 10, reduced.half());
        output.writeDouble(8, 7, reduced.brain());
        output.writeByte8(reduced.length());
        for (final float f : reduced.tiny()) {
            output.writeFloat(3, 4, f);
        }
        output.align(1);
        final byte[] bytes = write(Reduced.class, reduced);
        assertArrayEquals(baos.toByteArray(), bytes);
        assertEquals(16 + 16 + 8 + 2 * 8, bytes.length * Byte.SIZE);

        final Reduced read = read(Reduced.class, bytes);
        assertEquals(reduced.half(), read.half());
        assertEquals(reduced.brain(), read.brain());
        assertArrayEquals(reduced.tiny(), read.tiny());
    }

    @Test
    void invalidBits_areRejectedDescriptively() {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        for (final var entry : Map.of(
                MissingSize.class, "must be in 1..31 (unsigned), but was 0",
                ExponentOnIntegral.class, "applicable only to float and double",
                SizeOnFloat.class, "not applicable to float and double",
                UnsignedFloat.class, "not applicable to float and double",
                MissingFraction.class, "@Bits.fractionSize must be in 2..23, but was 0",
                FloatExponentTooWide.class, "@Bits.exponentSize must be in 2..8, but was 9",
                DoubleFractionTooWide.class, "@Bits.fractionSize must be in 2..52, but was 53",
                BitsOnBoolean.class, "@Bits is not applicable").entrySet()) {
            final IllegalArgumentException iae = assertThrows(
                    IllegalArgumentException.class, () -> BitBind.reader(entry.getKey(), lookup),
                    entry.getKey()::getName);
            assertTrue(iae.getMessage().startsWith(entry.getKey().getName() + ".value: "), iae::getMessage);
            assertTrue(iae.getMessage().contains(entry.getValue()), iae::getMessage);
        }
    }

    @Test
    void bitTransient_isNeitherWrittenNorRead_andDefaults() throws IOException {
        final byte[] bytes = write(Excluding.class, new Excluding(0b1001, "note", 7L, new int[]{1}, 0b0110));
        assertArrayEquals(new byte[]{(byte) 0b1001_0110}, bytes);
        assertEquals(new Excluding(0b1001, null, 0L, null, 0b0110), read(Excluding.class, bytes));
    }

    @Test
    void bitTransient_canBeDerivedByCompactConstructor() throws IOException {
        final byte[] bytes = write(Derived.class, new Derived((byte) 21, -1));
        assertArrayEquals(new byte[]{21}, bytes);
        assertEquals(42, read(Derived.class, bytes).doubled());
    }

    @Test
    void bitTransient_invalidBindings_areRejectedDescriptively() {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        for (final var entry : Map.of(
                BitTransientWithBits.class, ".value: @Bits and @Count are not applicable to a @BitTransient",
                BitTransientWithCount.class, ".value: @Bits and @Count are not applicable to a @BitTransient",
                CountOfBitTransient.class, ".value: @Count(\"length\") must name an earlier property",
                ListedBitTransient.class, "doesn't match the declaration order [a, b]").entrySet()) {
            final IllegalArgumentException iae = assertThrows(
                    IllegalArgumentException.class, () -> BitBind.reader(entry.getKey(), lookup),
                    entry.getKey()::getName);
            assertTrue(iae.getMessage().contains(entry.getValue()), iae::getMessage);
        }
    }

    @Test
    void write_rejectsLengthMismatch() {
        final Header header = new Header(4, 5, (byte) 0, 0, false, 3, new byte[2]);
        assertThrows(IllegalArgumentException.class, () -> write(Header.class, header));
    }

    @Test
    void orderMatchingDeclaration_isAccepted() {
        BitBind.reader(Ordered.class, MethodHandles.lookup());
    }

    @Test
    void invalidBindings_areRejectedEagerly() {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        for (final Class<?> type : new Class<?>[]{Misordered.class, UncountedArray.class, LaterCount.class,
                CountOnScalar.class, TooWide.class, Unsupported.class, Cyclic.class}) {
            assertThrows(IllegalArgumentException.class, () -> BitBind.reader(type, lookup), type::getName);
        }
    }

    @Test
    void privateType_requiresLookup() {
        assertThrows(IllegalArgumentException.class, () -> BitBind.reader(Point.class));
    }
}
