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

class BitbRecordTest {

    record Header(@BitbIntegral(size = 4, unsigned = true) int version,
                  @BitbIntegral(size = 4, unsigned = true) int ihl,
                  @BitbIntegral(size = 3, unsigned = true) byte flags,
                  @BitbIntegral(size = 5) int offset,           // signed
                  boolean last,
                  @BitbIntegral(size = 7, unsigned = true) int length,
                  @BitbCount("length") byte[] payload) {
    }

    record Point(@BitbIntegral(size = 4, unsigned = true) int x, @BitbIntegral(size = 4, unsigned = true) int y) {
    }

    record Shape(@BitbIntegral(size = 8, unsigned = true) short size, @BitbCount("size") Point[] points, char tag,
                 float ratio, double scale, long id) {
    }

    @BitbStruct(order = {"a", "b"})
    record Ordered(byte a, byte b) {
    }

    @BitbStruct(order = {"b", "a"})
    record Misordered(byte a, byte b) {
    }

    record UncountedArray(int[] values) {
    }

    record LaterCount(@BitbCount("length") byte[] payload, int length) {
    }

    record CountOnScalar(int length, @BitbCount("length") int value) {
    }

    record TooWide(@BitbIntegral(size = 32, unsigned = true) int value) {
    }

    record Unsupported(Object value) {
    }

    record Sized(@BitbIntegral(size = 4, unsigned = true) int a, @BitbIntegral(size = 4) int b,
                 @BitbIntegral(size = 7) char c) {
    }

    record Reduced(@BitbFloating(exponentSize = 5, fractionSize = 10) float half,
                   @BitbFloating(exponentSize = 8, fractionSize = 7) double brain,
                   byte length,
                   @BitbCount("length") @BitbFloating(exponentSize = 3, fractionSize = 4) float[] tiny) {
    }

    record ZeroSize(@BitbIntegral(size = 0, unsigned = true) int value) {
    }

    record FloatingOnIntegral(@BitbFloating(exponentSize = 5, fractionSize = 10) int value) {
    }

    record IntegralOnFloat(@BitbIntegral(size = 16) float value) {
    }

    record FractionTooNarrow(@BitbFloating(exponentSize = 5, fractionSize = 1) float value) {
    }

    record FloatExponentTooWide(@BitbFloating(exponentSize = 9, fractionSize = 10) float value) {
    }

    record DoubleFractionTooWide(@BitbFloating(exponentSize = 11, fractionSize = 53) double value) {
    }

    record IntegralOnBoolean(@BitbIntegral(size = 1) boolean value) {
    }

    record FloatingOnBoolean(@BitbFloating(exponentSize = 2, fractionSize = 2) boolean value) {
    }

    record IntegralOnNested(@BitbIntegral(size = 4) Point value) {
    }

    @BitbStruct(order = {"a", "b"})
    record Excluding(@BitbIntegral(size = 4, unsigned = true) int a, @BitbTransient String note,
                     @BitbTransient long cache, @BitbTransient int[] array,
                     @BitbIntegral(size = 4, unsigned = true) int b) {
    }

    record Derived(byte value, @BitbTransient int doubled) {

        Derived {
            doubled = value * 2;
        }
    }

    record BitbTransientWithIntegral(@BitbTransient @BitbIntegral(size = 4) int value) {
    }

    record BitbTransientWithFloating(
            @BitbTransient @BitbFloating(exponentSize = 5, fractionSize = 10) float value) {
    }

    record BitbTransientWithCount(byte length, @BitbTransient @BitbCount("length") byte[] value) {
    }

    record CountOfBitbTransient(@BitbTransient byte length, @BitbCount("length") byte[] value) {
    }

    @BitbStruct(order = {"a", "note", "b"})
    record ListedBitbTransient(byte a, @BitbTransient byte note, byte b) {
    }

    record Cyclic(Cyclic next) {
    }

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
                ZeroSize.class, "@BitbIntegral.size must be in 1..31 (unsigned), but was 0",
                FloatingOnIntegral.class, "@BitbFloating is not applicable to int",
                IntegralOnFloat.class, "@BitbIntegral is not applicable to float",
                FractionTooNarrow.class, "@BitbFloating.fractionSize must be in 2..23, but was 1",
                FloatExponentTooWide.class, "@BitbFloating.exponentSize must be in 2..8, but was 9",
                DoubleFractionTooWide.class, "@BitbFloating.fractionSize must be in 2..52, but was 53",
                IntegralOnBoolean.class, "@BitbIntegral is not applicable to boolean",
                FloatingOnBoolean.class, "@BitbFloating is not applicable to boolean",
                IntegralOnNested.class, "@BitbIntegral is not applicable to " + Point.class.getName()).entrySet()) {
            final IllegalArgumentException iae = assertThrows(
                    IllegalArgumentException.class, () -> Bitb.reader(entry.getKey(), lookup),
                    entry.getKey()::getName);
            assertTrue(iae.getMessage().startsWith(entry.getKey().getName() + ".value: "), iae::getMessage);
            assertTrue(iae.getMessage().contains(entry.getValue()), iae::getMessage);
        }
    }

    @Test
    void bitbTransient_isNeitherWrittenNorRead_andDefaults() throws IOException {
        final byte[] bytes = write(Excluding.class, new Excluding(0b1001, "note", 7L, new int[]{1}, 0b0110));
        assertArrayEquals(new byte[]{(byte) 0b1001_0110}, bytes);
        assertEquals(new Excluding(0b1001, null, 0L, null, 0b0110), read(Excluding.class, bytes));
    }

    @Test
    void bitbTransient_canBeDerivedByCompactConstructor() throws IOException {
        final byte[] bytes = write(Derived.class, new Derived((byte) 21, -1));
        assertArrayEquals(new byte[]{21}, bytes);
        assertEquals(42, read(Derived.class, bytes).doubled());
    }

    @Test
    void bitbTransient_invalidBindings_areRejectedDescriptively() {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        for (final var entry : Map.of(
                BitbTransientWithIntegral.class, ".value: " + TRANSIENT_MESSAGE,
                BitbTransientWithFloating.class, ".value: " + TRANSIENT_MESSAGE,
                BitbTransientWithCount.class, ".value: " + TRANSIENT_MESSAGE,
                CountOfBitbTransient.class, ".value: @BitbCount(\"length\") must name an earlier property",
                ListedBitbTransient.class, "doesn't match the declaration order [a, b]").entrySet()) {
            final IllegalArgumentException iae = assertThrows(
                    IllegalArgumentException.class, () -> Bitb.reader(entry.getKey(), lookup),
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
        Bitb.reader(Ordered.class, MethodHandles.lookup());
    }

    @Test
    void invalidBindings_areRejectedEagerly() {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        for (final Class<?> type : new Class<?>[]{Misordered.class, UncountedArray.class, LaterCount.class,
                CountOnScalar.class, TooWide.class, Unsupported.class, Cyclic.class}) {
            assertThrows(IllegalArgumentException.class, () -> Bitb.reader(type, lookup), type::getName);
        }
    }

    @Test
    void privateType_requiresLookup() {
        assertThrows(IllegalArgumentException.class, () -> Bitb.reader(Point.class));
    }

    // -----------------------------------------------------------------------------------------------------------------

    private static final String TRANSIENT_MESSAGE =
            "@BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, @BitbCodec, and @BitbCount are not applicable"
            + " to a @BitbTransient";
}
