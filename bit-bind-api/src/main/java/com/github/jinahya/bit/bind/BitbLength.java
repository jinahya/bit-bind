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

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Specifies the size, in bits, of the unsigned length prefixed, inline, to an array or a {@link String} property. For
 * an array, it is the number of elements; for a {@link String}, the number of its (encoded) bytes. Use
 * {@link BitbCount} instead, for the number of elements held by an earlier property.
 *
 * <p>The basic types {@code byte[]} and {@link String} have an implicit {@code @BitbLength(size = 31)}, the maximum
 * of bit-io's {@code lengthSize}; i.e. up to {@link Integer#MAX_VALUE}. Any other array requires either this
 * annotation or {@link BitbCount}.</p>
 *
 * <table>
 *   <caption>Wire format</caption>
 *   <tr><th>Type</th><th>Bits</th></tr>
 *   <tr><td>{@code byte[]}</td><td>bit-io's {@code ByteArrayReader}/{@code ByteArrayWriter(size, unsigned,
 *       elementSize)}; the element size and signedness from {@link BitbIntegral}, if any</td></tr>
 *   <tr><td>{@link String}</td><td>bit-io's {@code StringReader}/{@code StringWriter(size, UTF_8)}</td></tr>
 *   <tr><td>any other array</td><td>{@code size} bits of the (unsigned) length, followed by each element</td></tr>
 * </table>
 *
 * <p>When {@link #nullable()} is {@code true}, the property takes a {@code 1}-bit presence flag first, the same as
 * bit-io's {@code BitReaders.nullable}/{@code BitWriters.nullable}, and the length and the value only when present.
 * </p>
 *
 * <pre>{@code
 * record Packet(byte[] payload,                          // implicit @BitbLength(size = 31)
 *               @BitbLength(size = 8) String name,       // 8-bit length + UTF-8 bytes
 *               @BitbLength(size = 4) int[] values,      // 4-bit length + 32 bits each
 *               @BitbLength(size = 16, nullable = true) byte[] extra) {
 * }
 * }</pre>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 * @see BitbCount
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD})
public @interface BitbLength {

    /**
     * Returns the number of bits of the length; between {@code 1} and {@code 31}, both inclusive.
     *
     * @return the number of bits of the length.
     */
    int size();

    /**
     * Returns whether the property may be {@code null}.
     *
     * @return {@code true} if the value may be {@code null}; {@code false} otherwise.
     */
    boolean nullable() default false;
}
