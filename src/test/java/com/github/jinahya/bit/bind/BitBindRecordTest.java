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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BitBindRecordTest {

    record Header(@Bits(value = 4, unsigned = true) int version,
                  @Bits(value = 4, unsigned = true) int ihl,
                  @Bits(value = 3, unsigned = true) byte flags,
                  @Bits(5) int offset,           // signed
                  boolean last,
                  @Bits(value = 7, unsigned = true) int length,
                  @Count("length") byte[] payload) {
    }

    record Point(@Bits(value = 4, unsigned = true) int x, @Bits(value = 4, unsigned = true) int y) {
    }

    record Shape(@Bits(value = 8, unsigned = true) short size, @Count("size") Point[] points, char tag,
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

    record TooWide(@Bits(value = 32, unsigned = true) int value) {
    }

    record Unsupported(String value) {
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
