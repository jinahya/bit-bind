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
 * Specifies, for an array property, the name of an <em>earlier</em> integral property which holds the number of
 * elements.
 *
 * <pre>{@code
 * record Packet(@BitbIntegral(size = 8, unsigned = true) int length,
 *               @BitbCount("length") byte[] payload) {
 * }
 * }</pre>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 * @see BitbLength
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD})
public @interface BitbCount {

    /**
     * Returns the name of the earlier property which holds the number of elements.
     *
     * @return the name of the property holding the number of elements.
     */
    String value();
}
