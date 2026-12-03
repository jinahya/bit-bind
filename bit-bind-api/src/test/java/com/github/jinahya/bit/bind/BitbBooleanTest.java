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
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BitbBooleanTest {

    record Flags(@BitbBoolean(nullable = false) Boolean ready,
                 @BitbBoolean(nullable = true) Boolean dirty,
                 @BitbBoolean(nullable = true) boolean last) { // ignored
    }

    record Defaulted(@BitbBoolean Boolean value) {
    }

    record Unannotated(Boolean value) {
    }

    record Values(byte count, @BitbCount("count") @BitbBoolean(nullable = true) Boolean[] nullables,
                  @BitbCount("count") @BitbBoolean(nullable = false) Boolean[] values) {
    }

    @BitbStruct(order = {"ready", "dirty"})
    static class Holder {

        @BitbBoolean(nullable = false)
        Boolean ready;

        @BitbBoolean(nullable = true)
        Boolean dirty;
    }

    record OnInt(@BitbBoolean(nullable = false) int value) {
    }

    record OnNested(@BitbBoolean(nullable = true) Flags value) {
    }

    record WithIntegral(@BitbBoolean(nullable = false) @BitbIntegral(size = 1) Boolean value) {
    }

    record WithCodec(@BitbBoolean(nullable = true) @BitbCodec(BooleanCodec.class) Boolean value) {
    }

    record OnTransient(@BitbTransient @BitbBoolean(nullable = true) Boolean value) {
    }

    public static final class BooleanCodec implements BitCodec<Boolean> {

        @Override
        public Boolean read(final BitInput input) throws IOException {
            return input.readBoolean();
        }

        @Override
        public void write(final BitOutput output, final Boolean value) throws IOException {
            output.writeBoolean(value);
        }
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
        // 1 | 0 | 1
        final byte[] absent = write(Flags.class, new Flags(true, null, true));
        assertArrayEquals(new byte[]{(byte) 0b1010_0000}, absent);
        assertEquals(new Flags(true, null, true), read(Flags.class, absent));
        // 0 | 1 0 | 0
        final byte[] present = write(Flags.class, new Flags(false, false, false));
        assertArrayEquals(new byte[]{(byte) 0b0100_0000}, present);
        assertEquals(new Flags(false, false, false), read(Flags.class, present));
    }

    @Test
    void nullable_defaultsToFalse() throws IOException {
        // 1
        final byte[] bytes = write(Defaulted.class, new Defaulted(true));
        assertArrayEquals(new byte[]{(byte) 0b1000_0000}, bytes);
        assertEquals(new Defaulted(true), read(Defaulted.class, bytes));
        final NullPointerException thrown = assertThrows(
                NullPointerException.class, () -> write(Defaulted.class, new Defaulted(null)));
        assertTrue(thrown.getMessage().endsWith("value is null"), thrown.getMessage());
    }

    @Test
    void unannotated_isNonNullable() throws IOException {
        // 0
        final byte[] bytes = write(Unannotated.class, new Unannotated(false));
        assertArrayEquals(new byte[]{0b0000_0000}, bytes);
        assertEquals(new Unannotated(false), read(Unannotated.class, bytes));
        final byte[] one = write(Unannotated.class, new Unannotated(true));
        assertArrayEquals(new byte[]{(byte) 0b1000_0000}, one);
        final NullPointerException thrown = assertThrows(
                NullPointerException.class, () -> write(Unannotated.class, new Unannotated(null)));
        assertEquals("value is null", thrown.getMessage());
    }

    @Test
    void nullable_appliesPerElement() throws IOException {
        final Values values = new Values((byte) 3, new Boolean[]{true, null, false}, new Boolean[]{true, false, true});
        final byte[] bytes = write(Values.class, values);
        // 00000011 | 11 0 10 | 1 0 1
        assertArrayEquals(new byte[]{0b0000_0011, (byte) 0b1101_0101}, bytes);
        final Values read = read(Values.class, bytes);
        assertArrayEquals(values.nullables(), read.nullables());
        assertArrayEquals(values.values(), read.values());
    }

    @Test
    void nullable_bindsClassFields() throws IOException {
        final Holder holder = new Holder();
        holder.ready = true;
        final Holder read = read(Holder.class, write(Holder.class, holder));
        assertEquals(true, read.ready);
        assertNull(read.dirty);
    }

    @Test
    void write_rejectsNullOfNonNullable() {
        final NullPointerException scalar = assertThrows(
                NullPointerException.class, () -> write(Flags.class, new Flags(null, true, true)));
        assertEquals("ready is null", scalar.getMessage());
        final NullPointerException element = assertThrows(
                NullPointerException.class,
                () -> write(Values.class, new Values((byte) 2, new Boolean[]{null, null}, new Boolean[]{true, null})));
        assertEquals("values[1] is null", element.getMessage());
    }

    @Test
    void invalidBindings_areRejectedEagerly() {
        final Map<Class<?>, String> expected = Map.of(
                OnInt.class, ".value: @BitbBoolean is not applicable to int",
                OnNested.class, ".value: @BitbBoolean is not applicable to " + Flags.class.getName(),
                WithIntegral.class, ".value: @BitbIntegral is not applicable to java.lang.Boolean",
                WithCodec.class,
                ".value: @BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, and @BitbCount are not applicable"
                + " to a @BitbCodec",
                OnTransient.class,
                ".value: @BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, @BitbCodec, and @BitbCount are not"
                + " applicable to a @BitbTransient");
        expected.forEach((type, suffix) -> {
            final IllegalArgumentException iae = assertThrows(
                    IllegalArgumentException.class, () -> Bitb.reader(type, MethodHandles.lookup()), type::getName);
            assertEquals(type.getName() + suffix, iae.getMessage());
        });
    }
}
