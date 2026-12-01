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

class BitBindClassTest {

    @BitStruct(order = {"kind"})
    static class Base {

        @BitCreator
        Base(final int kind) {
            this.kind = kind;
        }

        @Bits(size = 4, unsigned = true)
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

        @Bits(size = 2, unsigned = true)
        private final int low;

        @Bits(size = 2, unsigned = true)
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

    // no @BitCreator; instantiated with the (private) no-arg constructor, then each field is set
    @BitStruct(order = {"tag"})
    static class MutableBase {

        @Bits(size = 3, unsigned = true)
        int tag;
    }

    @BitStruct(order = {"length", "values"})
    static class Mutable extends MutableBase {

        private Mutable() {
            super();
        }

        @Bits(size = 5, unsigned = true)
        private int length;

        @Bits(size = 4)
        @Count("length")
        private byte[] values;

        private transient int cached = -1; // not bound
    }

    @BitStruct(order = {"a"})
    static class FinalWithoutCreator {

        FinalWithoutCreator() {
            this.a = 0;
        }

        private final byte a;
    }

    @BitStruct(order = {"a"})
    static class TwoCreators {

        @BitCreator
        TwoCreators(final byte a) {
            this.a = a;
        }

        @BitCreator
        TwoCreators(final byte a, final int ignored) {
            this(a);
        }

        private final byte a;
    }

    @BitStruct(order = {"a"})
    abstract static class Abstract {

        private byte a;
    }

    @BitStruct(order = {"a", "tag"})
    static class ShadowingListed extends MutableBase {

        private byte a;

        private byte tag; // shadows MutableBase.tag
    }

    @BitStruct(order = {"a"})
    static class ShadowingTransient extends MutableBase {

        private byte a;

        private transient byte tag; // shadows MutableBase.tag
    }

    @BitStruct(order = {"a"})
    static class Excluding {

        @Bits(size = 4, unsigned = true)
        int a;

        @BitTransient
        String note = "initial"; // any type

        @BitTransient
        int cache = -1;
    }

    @BitStruct(order = {"a"})
    static class ExcludingWithCreator {

        @BitCreator
        ExcludingWithCreator(final byte a) { // doesn't take label
            this.a = a;
        }

        private final byte a;

        @BitTransient
        private final String label = "fixed";
    }

    @BitStruct(order = {"a", "note"})
    static class ListedBitTransient {

        byte a;

        @BitTransient
        byte note;
    }

    @BitStruct(order = {"a"})
    static class StaticBitTransient {

        byte a;

        @BitTransient
        static byte shared;
    }

    @BitStruct(order = {"a"})
    static class ShadowingBitTransient extends MutableBase {

        private byte a;

        @BitTransient
        private byte tag; // shadows MutableBase.tag
    }

    @BitStruct(order = {"a"})
    static class BitTransientWithBits {

        byte a;

        @BitTransient
        @Bits(size = 4)
        int b;
    }

    @Test
    void bitTransient_isNeitherWrittenNorRead() throws IOException {
        final Excluding value = new Excluding();
        value.a = 0b1001;
        value.note = "changed";
        value.cache = 7;
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        final BitOutput output = BitOutputs.from(baos);
        BitBind.writer(Excluding.class, MethodHandles.lookup()).write(output, value);
        output.align(1);
        assertArrayEquals(new byte[]{(byte) 0b1001_0000}, baos.toByteArray());

        final Excluding read = BitBind.reader(Excluding.class, MethodHandles.lookup())
                .read(BitInputs.from(baos.toByteArray()));
        assertEquals(0b1001, read.a);
        assertEquals("initial", read.note); // left as the constructor initialized it
        assertEquals(-1, read.cache);
    }

    @Test
    void bitTransient_isNotTakenByCreator() throws IOException {
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        final BitOutput output = BitOutputs.from(baos);
        BitBind.writer(ExcludingWithCreator.class, MethodHandles.lookup())
                .write(output, new ExcludingWithCreator((byte) 3));
        output.align(1);
        assertArrayEquals(new byte[]{3}, baos.toByteArray());
        final ExcludingWithCreator read = BitBind.reader(ExcludingWithCreator.class, MethodHandles.lookup())
                .read(BitInputs.from(baos.toByteArray()));
        assertEquals(3, read.a);
        assertEquals("fixed", read.label);
    }

    @Test
    void mutable_roundTrips_withNoArgConstructor() throws IOException {
        final Mutable value = new Mutable();
        value.tag = 0b101;
        value.length = 2;
        value.values = new byte[]{-1, 7};
        final ByteArrayOutputStream baos = new ByteArrayOutputStream();
        final BitOutput output = BitOutputs.from(baos);
        BitBind.writer(Mutable.class, MethodHandles.lookup()).write(output, value);
        output.align(1);
        // tag(101) length(00010) values(1111 0111) padding(0000)
        assertArrayEquals(new byte[]{(byte) 0b101_00010, (byte) 0b1111_0111}, baos.toByteArray());

        final Mutable read = BitBind.reader(Mutable.class, MethodHandles.lookup())
                .read(BitInputs.from(baos.toByteArray()));
        assertEquals(0b101, read.tag);
        assertEquals(2, read.length);
        assertArrayEquals(new byte[]{-1, 7}, read.values);
        assertEquals(-1, read.cached); // created via the constructor, so field initializers run
    }

    @Test
    void invalidBindings_areRejectedDescriptively() {
        final MethodHandles.Lookup lookup = MethodHandles.lookup();
        final Map<Class<?>, String> expected = Map.of(
                NoCreator.class, "no-arg constructor or a @BitCreator",
                FinalWithoutCreator.class, ".a: a final field can't be set",
                TwoCreators.class, "at most one constructor",
                Abstract.class, "an abstract class",
                ShadowingListed.class, ".tag: shadows a property of a superclass",
                ShadowingTransient.class, ".tag: shadows a property of a superclass",
                ListedBitTransient.class, "must list each of [a] exactly once",
                StaticBitTransient.class, ".shared: a static field is never bound",
                ShadowingBitTransient.class, ".tag: shadows a property of a superclass",
                BitTransientWithBits.class, ".b: @Bits and @Count are not applicable to a @BitTransient");
        expected.forEach((type, fragment) -> {
            final IllegalArgumentException iae = assertThrows(
                    IllegalArgumentException.class, () -> BitBind.reader(type, lookup), type::getName);
            assertTrue(iae.getMessage().contains(fragment), iae::getMessage);
        });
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
                NotAnnotated.class, UnannotatedSuperWithFields.class, FinalWithoutCreator.class, TwoCreators.class,
                Abstract.class, ShadowingListed.class, ShadowingTransient.class}) {
            assertThrows(IllegalArgumentException.class, () -> BitBind.reader(type, lookup), type::getName);
        }
    }
}
