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
 * Specifies the number of bits of an integral ({@code byte}, {@code short}, {@code int}, {@code long}) or a
 * {@code char} property. For an array property, it applies to each element.
 *
 * <p>Without this annotation, a property takes the full width of its type; e.g. {@code 32} bits for {@code int}.</p>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD, ElementType.ANNOTATION_TYPE})
public @interface Bits {

    /**
     * Returns the number of bits.
     *
     * @return the number of bits.
     */
    int value();

    /**
     * Returns whether the value is unsigned. Ignored for {@code char} properties, which are always unsigned.
     *
     * @return {@code true} if the value is unsigned; {@code false} otherwise.
     */
    boolean unsigned() default false;
}
