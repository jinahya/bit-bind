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
 * Specifies how many exponent and fraction bits a {@code float} or a {@code double} property takes; i.e.
 * {@code 1 + exponentSize + fractionSize} bits in total, as {@code bit-io}'s {@code readFloat}/{@code readDouble}
 * {@code (exponentSize, fractionSize)}. For an array property, it applies to each element.
 *
 * <table>
 *   <caption>Valid sizes</caption>
 *   <tr><th>Type</th><th>{@link #exponentSize()}</th><th>{@link #fractionSize()}</th></tr>
 *   <tr><td>{@code float}</td><td>{@code 2..8}</td><td>{@code 2..23}</td></tr>
 *   <tr><td>{@code double}</td><td>{@code 2..11}</td><td>{@code 2..52}</td></tr>
 * </table>
 *
 * <p>Without this annotation, a property takes the full width of its type; e.g. {@code 32} bits for {@code float}.
 * This annotation is rejected on any other type; use {@link BitbIntegral} for integral and {@code char}
 * types.</p>
 *
 * <pre>{@code
 * record Sample(@BitbFloating(exponentSize = 5, fractionSize = 10) float half,     // 16 bits
 *               @BitbFloating(exponentSize = 8, fractionSize = 7) double brain) {  // 16 bits
 * }
 * }</pre>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 * @see BitbIntegral
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD})
public @interface BitbFloating {

    /**
     * Returns the number of exponent bits of the property.
     *
     * @return the number of exponent bits of the property.
     */
    int exponentSize();

    /**
     * Returns the number of fraction (significand) bits of the property.
     *
     * @return the number of fraction bits of the property.
     */
    int fractionSize();
}
