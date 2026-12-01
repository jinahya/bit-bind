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

import java.lang.annotation.*;

/**
 * Specifies how many bits a numeric property takes. For an array property, it applies to each element.
 *
 * <p>Elements apply by the property's type; an element given for a type it doesn't apply to is rejected.</p>
 * <table>
 *   <caption>Applicable elements</caption>
 *   <tr><th>Type</th><th>Elements</th><th>Valid sizes</th></tr>
 *   <tr><td>{@code byte}, {@code short}, {@code int}, {@code long}</td>
 *       <td>{@link #size()}, {@link #unsigned()}</td>
 *       <td>signed {@code 1..width}; unsigned {@code 1..width-1}</td></tr>
 *   <tr><td>{@code char}</td>
 *       <td>{@link #size()}</td>
 *       <td>{@code 1..16}; always unsigned</td></tr>
 *   <tr><td>{@code float}</td>
 *       <td>{@link #exponentSize()}, {@link #fractionSize()}</td>
 *       <td>exponent {@code 2..8}; fraction {@code 2..23}</td></tr>
 *   <tr><td>{@code double}</td>
 *       <td>{@link #exponentSize()}, {@link #fractionSize()}</td>
 *       <td>exponent {@code 2..11}; fraction {@code 2..52}</td></tr>
 * </table>
 *
 * <p>A floating-point property takes {@code 1 + exponentSize + fractionSize} bits.</p>
 *
 * <p>Without this annotation, a property takes the full width of its type; e.g. {@code 32} bits for {@code int}
 * and {@code float}.</p>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD, ElementType.ANNOTATION_TYPE})
public @interface Bits {

    // -------------------------------------------------------------------------------------------------------- integral

    /**
     * Returns the number of bits of an integral or a {@code char} property. Required for those types.
     *
     * @return the number of bits of an integral or a {@code char} property; {@code 0} if not given.
     */
    int size() default 0;

    /**
     * Returns whether an integral property is unsigned. Ignored for {@code char} properties, which are always
     * unsigned.
     *
     * @return {@code true} if the value is unsigned; {@code false} otherwise.
     */
    boolean unsigned() default false;

    // -------------------------------------------------------------------------------------------------- floating-point

    /**
     * Returns the number of exponent bits of a {@code float} or a {@code double} property.
     *
     * @return the number of exponent bits; {@code 0} if not given.
     */
    int exponentSize() default 0;

    /**
     * Returns the number of fraction (significand) bits of a {@code float} or a {@code double} property.
     *
     * @return the number of fraction bits; {@code 0} if not given.
     */
    int fractionSize() default 0;
}
