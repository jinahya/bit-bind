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

import com.github.jinahya.bit.io.BitReader;
import com.github.jinahya.bit.io.BitWriter;

import java.lang.invoke.MethodHandles;
import java.util.Objects;

/**
 * Creates {@link BitReader readers} and {@link BitWriter writers} of bound types.
 *
 * <pre>{@code
 * record Header(@BitbIntegral(size = 4, unsigned = true) int version,
 *               @BitbIntegral(size = 4, unsigned = true) int ihl,
 *               @BitbIntegral(size = 16, unsigned = true) int length,
 *               @BitbCount("length") byte[] payload) {
 * }
 *
 * BitReader<Header> reader = Bitb.reader(Header.class, MethodHandles.lookup());
 * Header header = reader.read(input);  // or input.readObject(reader)
 * }</pre>
 *
 * <p>A record is bound in its declaration order. An ordinary class must be annotated with {@link BitbStruct}, which
 * declares the order, and is instantiated either with a constructor annotated with {@link BitbCreator} or, without
 * one, with its no-arg constructor followed by setting each field.</p>
 *
 * <p>Readers and writers neither {@link com.github.jinahya.bit.io.BitInput#align(int) align} nor close anything;
 * that's the caller's business. They are immutable and safe for concurrent use; create once and reuse them.</p>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
public final class Bitb {

    /**
     * Returns a reader of specified type, which must be public and in a package exported to this module.
     *
     * @param type the type to read.
     * @param <T>  type parameter
     * @return a reader of {@code type}.
     * @throws IllegalArgumentException if {@code type} can't be bound or accessed.
     * @see #reader(Class, MethodHandles.Lookup)
     */
    public static <T> BitReader<T> reader(final Class<T> type) {
        return Model.of(type, null);
    }

    /**
     * Returns a reader of specified type whose members are accessed with specified lookup; pass
     * {@link MethodHandles#lookup()} from the code which owns {@code type}.
     *
     * @param type   the type to read.
     * @param lookup a lookup with access to {@code type}.
     * @param <T>    type parameter
     * @return a reader of {@code type}.
     * @throws IllegalArgumentException if {@code type} can't be bound or accessed.
     */
    public static <T> BitReader<T> reader(final Class<T> type, final MethodHandles.Lookup lookup) {
        return Model.of(type, Objects.requireNonNull(lookup, "lookup is null"));
    }

    /**
     * Returns a writer of specified type, which must be public and in a package exported to this module.
     *
     * @param type the type to write.
     * @param <T>  type parameter
     * @return a writer of {@code type}.
     * @throws IllegalArgumentException if {@code type} can't be bound or accessed.
     * @see #writer(Class, MethodHandles.Lookup)
     */
    public static <T> BitWriter<T> writer(final Class<T> type) {
        return Model.of(type, null);
    }

    /**
     * Returns a writer of specified type whose members are accessed with specified lookup; pass
     * {@link MethodHandles#lookup()} from the code which owns {@code type}.
     *
     * @param type   the type to write.
     * @param lookup a lookup with access to {@code type}.
     * @param <T>    type parameter
     * @return a writer of {@code type}.
     * @throws IllegalArgumentException if {@code type} can't be bound or accessed.
     */
    public static <T> BitWriter<T> writer(final Class<T> type, final MethodHandles.Lookup lookup) {
        return Model.of(type, Objects.requireNonNull(lookup, "lookup is null"));
    }

    private Bitb() {
        throw new AssertionError("instantiation is not allowed");
    }
}
