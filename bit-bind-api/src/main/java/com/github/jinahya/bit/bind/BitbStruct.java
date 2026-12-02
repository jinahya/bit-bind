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
 * Marks a type as bindable and declares the order of its properties on the wire.
 *
 * <p>For an ordinary class, this annotation is required, and {@link #order()} must list every non-static,
 * non-{@code transient}, non-{@link BitbTransient} field declared by the class exactly once. Fields of a superclass,
 * which must be annotated itself, precede those of the class.</p>
 *
 * <p>For a record, this annotation is optional; record components are bound in declaration order. When
 * {@link #order()} is not empty, it must equal the declaration order of the components not annotated with
 * {@link BitbTransient}, which guards the wire format against an accidental reordering of the components.</p>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 * @see BitbCreator
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface BitbStruct {

    /**
     * Returns the names of the properties in their order on the wire.
     *
     * @return the names of the properties in their order on the wire.
     */
    String[] order() default {};
}
