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
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BitbWrapperTest {

    record Ints(@BitbIntegral(size = 4, unsigned = true, nullable = true) Integer a,
                @BitbIntegral(size = 3, unsigned = true) Short b,
                @BitbIntegral(size = 3, unsigned = true, nullable = true) int c) { // ignored
    }

    record Mixed(@BitbIntegral(size = 8, nullable = true) Byte b, @BitbIntegral(size = 7, nullable = true) Character c,
                 @BitbIntegral(size = 64, nullable = true) Long l,
                 @BitbFloating(exponentSize = 5, fractionSize = 10, nullable = true) Float f,
                 @BitbFloating(exponentSize = 11, fractionSize = 52) Double d,
                 @BitbFloating(exponentSize = 8, fractionSize = 23, nullable = true) float p) { // ignored
    }

    record Elements(byte count,
                    @BitbCount("count") @BitbIntegral(size = 16, nullable = true) Long[] longs,
                    @BitbCount("count") @BitbFloating(exponentSize = 8, fractionSize = 23) Float[] floats) {
    }

    record Unannotated(Byte b, Short s, Integer i, Long l, Character c, Float f, Double d) {
    }

    record FloatingOnInteger(@BitbFloating(exponentSize = 5, fractionSize = 10) Integer value) {
    }

    record IntegralOnDouble(@BitbIntegral(size = 8) Double value) {
    }

    record TooWide(@BitbIntegral(size = 32, unsigned = true) Integer value) {
    }

    record FractionTooWide(@BitbFloating(exponentSize = 8, fractionSize = 24) Float value) {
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
    void nullable_writesPresenceFlag() throws IOException {
        // 0 | 101 | 010
        final byte[] absent = write(Ints.class, new Ints(null, (short) 5, 2));
        assertArrayEquals(new byte[]{(byte) 0b0101_0100}, absent);
        assertEquals(new Ints(null, (short) 5, 2), read(Ints.class, absent));
        // 1 1001 | 101 | 010
        final byte[] present = write(Ints.class, new Ints(9, (short) 5, 2));
        assertArrayEquals(new byte[]{(byte) 0b1100_1101, (byte) 0b0100_0000}, present);
        assertEquals(new Ints(9, (short) 5, 2), read(Ints.class, present));
    }

    @Test
    void nullable_roundTripsEachWrapper() throws IOException {
        final Mixed absent = new Mixed(null, null, null, null, -2.5d, 1.5f);
        assertEquals(absent, read(Mixed.class, write(Mixed.class, absent)));
        final Mixed present = new Mixed((byte) -128, 'A', Long.MIN_VALUE, 0.5f, -2.5d, 1.5f);
        assertEquals(present, read(Mixed.class, write(Mixed.class, present)));
    }

    @Test
    void nullable_appliesPerElement() throws IOException {
        final Elements elements = new Elements((byte) 3, new Long[]{1L, null, -1L}, new Float[]{1f, 2f, 3f});
        final Elements read = read(Elements.class, write(Elements.class, elements));
        assertArrayEquals(elements.longs(), read.longs());
        assertArrayEquals(elements.floats(), read.floats());
    }

    @Test
    void write_rejectsNullOfNonNullable() {
        final NullPointerException scalar = assertThrows(
                NullPointerException.class, () -> write(Ints.class, new Ints(1, null, 2)));
        assertEquals("b is null", scalar.getMessage());
        final NullPointerException element = assertThrows(
                NullPointerException.class,
                () -> write(Elements.class, new Elements((byte) 1, new Long[]{null}, new Float[]{null})));
        assertEquals("floats[0] is null", element.getMessage());
    }

    @Test
    void unannotated_takesFullWidthAndIsNonNullable() throws IOException {
        final Unannotated value = new Unannotated((byte) 1, (short) 2, 3, 4L, 'E', 6f, 7d);
        final byte[] bytes = write(Unannotated.class, value);
        assertEquals((8 + 16 + 32 + 64 + 16 + 32 + 64) / 8, bytes.length);
        assertArrayEquals(new byte[]{1, 0, 2, 0, 0, 0, 3}, Arrays.copyOf(bytes, 7));
        assertEquals(value, read(Unannotated.class, bytes));
        final NullPointerException thrown = assertThrows(
                NullPointerException.class, () -> write(Unannotated.class, new Unannotated(null, (short) 2, 3, 4L,
                                                                                         'E', 6f, 7d)));
        assertEquals("b is null", thrown.getMessage());
    }

    @Test
    void invalidBindings_areRejectedEagerly() {
        final Map<Class<?>, String> expected = Map.of(
                FloatingOnInteger.class, ".value: @BitbFloating is not applicable to java.lang.Integer",
                IntegralOnDouble.class, ".value: @BitbIntegral is not applicable to java.lang.Double",
                TooWide.class, ".value: @BitbIntegral.size must be in 1..31 (unsigned), but was 32",
                FractionTooWide.class, ".value: @BitbFloating.fractionSize must be in 2..23, but was 24");
        expected.forEach((type, suffix) -> {
            final IllegalArgumentException iae = assertThrows(
                    IllegalArgumentException.class, () -> Bitb.reader(type, MethodHandles.lookup()), type::getName);
            assertEquals(type.getName() + suffix, iae.getMessage());
        });
    }
}
