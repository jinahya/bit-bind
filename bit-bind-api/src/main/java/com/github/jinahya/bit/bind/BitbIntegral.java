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
 * Specifies how many bits an integral ({@code byte}, {@code short}, {@code int}, {@code long}) or a {@code char}
 * property takes. For an array property, it applies to each element.
 *
 * <table>
 *   <caption>Valid sizes</caption>
 *   <tr><th>Type</th><th>Valid sizes</th></tr>
 *   <tr><td>{@code byte}, {@code short}, {@code int}, {@code long}</td>
 *       <td>signed {@code 1..width}; unsigned {@code 1..width-1}</td></tr>
 *   <tr><td>{@code char}</td><td>{@code 1..16}; always unsigned</td></tr>
 * </table>
 *
 * <p>Without this annotation, a property takes the full width of its type; e.g. {@code 32} bits for {@code int}.
 * This annotation is rejected on any other type; use {@link BitbFloating} for {@code float} and
 * {@code double}.</p>
 *
 * <pre>{@code
 * record Header(@BitbIntegral(size = 4, unsigned = true) int version,
 *               @BitbIntegral(size = 5) int offset,              // signed
 *               @BitbIntegral(size = 7) char letter) {
 * }
 * }</pre>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 * @see BitbFloating
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD})
public @interface BitbIntegral {

    /**
     * Returns the number of bits of the property.
     *
     * @return the number of bits of the property.
     */
    int size();

    /**
     * Returns whether the property is unsigned. Ignored for {@code char} properties, which are always unsigned.
     *
     * @return {@code true} if the value is unsigned; {@code false} otherwise.
     */
    boolean unsigned() default false;
}
