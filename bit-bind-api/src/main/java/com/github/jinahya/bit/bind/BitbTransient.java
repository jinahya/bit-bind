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
 * Excludes a field or a record component from binding; it is neither read nor written.
 *
 * <p>An excluded property may be of any type, and may not be annotated with {@link BitbIntegral},
 * {@link BitbFloating}, or {@link BitbCount}, nor be named by a {@link BitbCount} or by
 * {@link BitbStruct#order()}.</p>
 *
 * <ul>
 *   <li>For an ordinary class, an excluded field is treated as if it were {@code transient}: a {@link BitbCreator}
 *   constructor doesn't take it, and without one, it's left as the no-arg constructor initialized it.</li>
 *   <li>For a record, the canonical constructor takes the default value of an excluded component's type, i.e.
 *   {@code 0}, {@code false}, or {@code null}; a compact constructor may replace it.</li>
 * </ul>
 *
 * <p>The {@code transient} modifier excludes a field of a class, too, but also from Java serialization. Use this
 * annotation when only binding should exclude the field, and for record components, which can't be
 * {@code transient}.</p>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD})
public @interface BitbTransient {

}
