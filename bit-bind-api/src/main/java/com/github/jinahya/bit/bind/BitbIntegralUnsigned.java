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

@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD})
@interface BitbIntegralUnsigned {

    /**
     * Returns the number of bits of the property.
     *
     * @return the number of bits of the property.
     */
    int size();

    /**
     * Returns whether the property, of a wrapper type, may be {@code null}. Ignored for primitive properties.
     *
     * @return {@code true} if the value may be {@code null}; {@code false} otherwise.
     */
    boolean nullable() default false;
}
