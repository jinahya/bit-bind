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

class BitBindClassTest {

    @BitStruct(order = {"kind"})
    static class Base {

        @BitCreator
        Base(final int kind) {
            this.kind = kind;
        }

        @Bits(value = 4, unsigned = true)
        private final int kind;

        int kind() {
            return kind;
        }
    }

    // declared in an order different from the wire order
    @BitStruct(order = {"high", "low"})
    static class Pair extends Base {

        @BitCreator
        Pair(final int low, final int kind, final int high) {
            super(kind);
            this.low = low;
            this.high = high;
        }

        @Bits(value = 2, unsigned = true)
        private final int low;

        @Bits(value = 2, unsigned = true)
        private final int high;

        private transient int cached = -1; // not bound
    }

    @BitStruct(order = {"a"})
    static class MissingField {

        @BitCreator
        MissingField(final byte a, final byte b) {
            this.a = a;
            this.b = b;
        }

        private final byte a;

        private final byte b;
    }

    @BitStruct(order = {"a", "z"})
    static class UnknownName {

        @BitCreator
        UnknownName(final byte a) {
            this.a = a;
        }

        private final byte a;
    }

    @BitStruct(order = {"a"})
    static class NoCreator {

        NoCreator(final byte a) {
            this.a = a;
        }

        private final byte a;
    }

    static class NotAnnotated {

        private byte a;
    }

    static class Plain {

        private byte a;
    }

    @BitStruct(order = {"b"})
    static class UnannotatedSuperWithFields extends Plain {

        @BitCreator
        UnannotatedSuperWithFields(final byte b) {
            this.b = b;
        }

        private final byte b;
    }

    @Test
    void pair_writesInDeclaredOrder_superclassFirst() throws IOException {
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        final BitOutput output = BitOutputs.from(baos);
        BitBind.writer(Pair.class, MethodHandles.lookup()).write(output, new Pair(0b01, 0b1010, 0b11));
        output.align(1);
        // kind(1010) high(11) low(01)
        assertArrayEquals(new byte[]{(byte) 0b1010_11_01}, baos.toByteArray());

        final Pair read = BitBind.reader(Pair.class, MethodHandles.lookup())
                .read(BitInputs.from(baos.toByteArray()));
        assertEquals(0b1010, read.kind());
        assertEquals(0b11, read.high);
        assertEquals(0b01, read.low);
        assertEquals(-1, read.cached); // created via the constructor, so field initializers run
    }

    @Test
    void invalidBindings_areRejectedEagerly() {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        for (final Class<?> type : new Class<?>[]{MissingField.class, UnknownName.class, NoCreator.class,
                NotAnnotated.class, UnannotatedSuperWithFields.class}) {
            assertThrows(IllegalArgumentException.class, () -> BitBind.reader(type, lookup), type::getName);
        }
    }
}
