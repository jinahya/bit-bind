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
 * Specifies whether a {@link Boolean} property may be {@code null}. For an array property, it applies to each
 * element.
 *
 * <table>
 *   <caption>Wire format</caption>
 *   <tr><th>Type</th><th>{@code nullable}</th><th>Bits</th></tr>
 *   <tr><td>{@link Boolean}</td><td>{@code false}</td>
 *       <td>{@code 1}; the value; {@code null} is rejected when written</td></tr>
 *   <tr><td>{@link Boolean}</td><td>{@code true}</td>
 *       <td>{@code 1} presence flag, followed by {@code 1} for the value only when present; same as bit-io's
 *       {@code BitReaders.nullable}/{@code BitWriters.nullable}</td></tr>
 *   <tr><td>{@code boolean}</td><td>ignored</td><td>{@code 1}; the value</td></tr>
 * </table>
 *
 * <p>This annotation is optional. Without it, a {@link Boolean} property is non-{@code null} (1 bit, exactly as
 * {@code nullable = false}), for those who prefer {@link Boolean} and validate it as non-{@code null} elsewhere (e.g.
 * with {@code @NotNull}). On a {@code boolean} property, which is never {@code null}, it is allowed but ignored; the
 * annotation processor warns when {@code nullable} is {@code true} there. It is rejected on any other type.</p>
 *
 * <pre>{@code
 * record Flags(@BitbBoolean Boolean ready,                     // 1 bit
 *              @BitbBoolean(nullable = true) Boolean dirty,    // 1 bit, or 2 bits when non-null
 *              boolean last) {                                 // 1 bit
 * }
 * }</pre>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD})
public @interface BitbBoolean {

    /**
     * Returns whether the property may be {@code null}. Ignored for a {@code boolean} property. The default is
     * {@code false}.
     *
     * @return {@code true} if the value may be {@code null}; {@code false} otherwise.
     */
    boolean nullable() default false;
}
