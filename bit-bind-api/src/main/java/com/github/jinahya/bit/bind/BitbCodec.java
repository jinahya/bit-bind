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

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Specifies a {@link BitCodec} class which reads and writes the value of a property as a whole, in place of the
 * built-in binding. The property may be of any type, including those not otherwise supported, such as
 * {@link String} or enums.
 *
 * <pre>{@code
 * public final class Ascii8 implements BitCodec<String> {
 *
 *     public String read(BitInput input) throws IOException { ... }
 *
 *     public void write(BitOutput output, String value) throws IOException { ... }
 * }
 *
 * record Named(@BitbIntegral(size = 4, unsigned = true) int id, @BitbCodec(Ascii8.class) String name) {
 * }
 * }</pre>
 *
 * <p>The {@link #value() class}</p>
 * <ul>
 *   <li>must implement {@link BitCodec BitCodec&lt;T&gt;}, directly or via a generic superclass, with {@code T}
 *   being exactly the property's type; the wrapper type, for a primitive property; e.g.
 *   {@code BitCodec<Integer>} for an {@code int} property.</li>
 *   <li>must be a concrete, non-inner class with a no-arg constructor, which is accessed with the lookup given to
 *   {@link Bitb#reader(Class, java.lang.invoke.MethodHandles.Lookup)} or
 *   {@link Bitb#writer(Class, java.lang.invoke.MethodHandles.Lookup)}, if any.</li>
 * </ul>
 *
 * <p>A single instance is created per property when a reader or a writer is created, and is shared by every use of
 * it, possibly concurrently; hence it must be safe for concurrent use, e.g. stateless. It's handed values as they
 * are, including {@code null}.</p>
 *
 * <p>For an array property, the class reads and writes the whole array; {@link BitbCount} is not applicable. Nor
 * are {@link BitbIntegral} and {@link BitbFloating}. A property annotated with this annotation may be named by a
 * {@link BitbCount} if its type is integral.</p>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD})
public @interface BitbCodec {

    /**
     * Returns the class reading and writing the value of the property.
     *
     * @return the class reading and writing the value of the property.
     */
    Class<? extends BitCodec<?>> value();
}
