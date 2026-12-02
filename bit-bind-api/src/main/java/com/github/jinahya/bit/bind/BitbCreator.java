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
 * Marks the constructor with which an ordinary {@link BitbStruct} class is instantiated. The constructor must take
 * every property, including those of superclasses, as parameters named after the properties; hence the class must be
 * compiled with the {@code -parameters} option of {@code javac}.
 *
 * <p>At most one constructor of a class may be annotated. Without one, the class is instantiated with its no-arg
 * constructor, of any access, and then each bound field, which must not be {@code final}, is set directly. Use this
 * annotation for immutable classes, or for classes whose constructor enforces invariants.</p>
 *
 * <p>Records don't need this annotation; their canonical constructor is used.</p>
 *
 * @author Jin Kwon &lt;onacit_at_gmail.com&gt;
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.CONSTRUCTOR)
public @interface BitbCreator {

}
