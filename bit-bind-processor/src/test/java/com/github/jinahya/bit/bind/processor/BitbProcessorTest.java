package com.github.jinahya.bit.bind.processor;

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

import com.github.jinahya.bit.bind.Bitb;
import com.github.jinahya.bit.io.BitCodec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BitbProcessorTest {

    @Test
    void compilation_acceptsValidSizes() throws Exception {
        final var diagnostics = new DiagnosticCollector<JavaFileObject>();
        assertTrue(compile("""
                record Packet(@BitbIntegral(size = 7, unsigned = true) byte flags,
                              @BitbIntegral(size = 64) long value,
                              @BitbIntegral(size = 16, unsigned = true) char tag,
                              @BitbCount("flags") @BitbIntegral(size = 4) byte[] data,
                              @BitbFloating(exponentSize = 5, fractionSize = 10) float half,
                              @BitbFloating(exponentSize = 11, fractionSize = 52) double full,
                              @BitbIntegral(size = 31, unsigned = true, nullable = true) Integer port,
                              @BitbIntegral(size = 16, nullable = false) Character letter,
                              @BitbFloating(exponentSize = 8, fractionSize = 23, nullable = true) Float gain) {}
                """, diagnostics), () -> diagnostics.getDiagnostics().toString());
        assertTrue(diagnostics.getDiagnostics().isEmpty(), () -> diagnostics.getDiagnostics().toString());
    }

    @Test
    void compilation_rejectsInvalidSizesOnFieldsAndRecordComponents() throws Exception {
        final var diagnostics = new DiagnosticCollector<JavaFileObject>();
        assertFalse(compile("""
                record Packet(@BitbIntegral(size = 2323) int size) {}
                class Header {
                    @BitbIntegral(size = 8, unsigned = true) byte flags;
                    @BitbIntegral(size = 3) boolean ready;
                    @BitbIntegral(size = 0, unsigned = true) int zero;
                    @BitbFloating(exponentSize = 5, fractionSize = 10) int floating;
                    @BitbIntegral(size = 16) float sized;
                    @BitbFloating(exponentSize = 9, fractionSize = 1) float narrow;
                    @BitbFloating(exponentSize = 11, fractionSize = 53) double wide;
                    @BitbFloating(exponentSize = 2, fractionSize = 2) Packet nested;
                    @BitbTransient @BitbIntegral(size = 4) int excluded;
                    @BitbCodec(Int8.class) @BitbIntegral(size = 4) int coded;
                }
                abstract class Int8 implements BitCodec<Integer> {}
                record Excluding(@BitbTransient @BitbFloating(exponentSize = 5, fractionSize = 10) float value) {}
                record Booleans(@BitbBoolean(nullable = false) int integral,
                                @BitbBoolean(nullable = true) Packet nested,
                                @BitbTransient @BitbBoolean(nullable = true) Boolean excluded) {}
                record Wrappers(@BitbIntegral(size = 32, unsigned = true) Integer wide,
                                @BitbFloating(exponentSize = 5, fractionSize = 10) Long floating,
                                @BitbIntegral(size = 8) Double integral,
                                @BitbFloating(exponentSize = 12, fractionSize = 52, nullable = true) Double exponent) {}
                """, diagnostics));
        final var errors = diagnostics.getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                .map(diagnostic -> diagnostic.getMessage(Locale.ROOT))
                .toList();
        assertEquals(List.of(
                "@BitbIntegral.size for int must be in 1..32, but was 2323",
                "@BitbIntegral.size for byte must be in 1..7 (unsigned), but was 8",
                "@BitbIntegral is not applicable to boolean",
                "@BitbIntegral.size for int must be in 1..31 (unsigned), but was 0",
                "@BitbFloating is not applicable to int",
                "@BitbIntegral is not applicable to float",
                "@BitbFloating.exponentSize must be in 2..8, but was 9",
                "@BitbFloating.fractionSize must be in 2..23, but was 1",
                "@BitbFloating.fractionSize must be in 2..52, but was 53",
                "@BitbFloating is not applicable to Packet",
                TRANSIENT_MESSAGE,
                "@BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, and @BitbCount"
                + " are not applicable to a @BitbCodec",
                TRANSIENT_MESSAGE,
                "@BitbBoolean is not applicable to int",
                "@BitbBoolean is not applicable to Packet",
                TRANSIENT_MESSAGE,
                "@BitbIntegral.size for java.lang.Integer must be in 1..31 (unsigned), but was 32",
                "@BitbFloating is not applicable to java.lang.Long",
                "@BitbIntegral is not applicable to java.lang.Double",
                "@BitbFloating.exponentSize must be in 2..11, but was 12"),
                     errors);
    }

    @Test
    void compilation_warnsOnIgnoredNullable() throws Exception {
        final var diagnostics = new DiagnosticCollector<JavaFileObject>();
        assertTrue(compile("""
                record Packet(@BitbBoolean(nullable = false) Boolean ready,
                              @BitbBoolean(nullable = true) java.lang.Boolean dirty,
                              byte count,
                              @BitbCount("count") @BitbBoolean(nullable = true) Boolean[] flags,
                              @BitbBoolean(nullable = false) boolean plain,
                              @BitbBoolean(nullable = true) boolean ignored,
                              @BitbIntegral(size = 4, nullable = true) int ignoredIntegral,
                              @BitbFloating(exponentSize = 5, fractionSize = 10, nullable = true) double ignoredF,
                              @BitbIntegral(size = 4, nullable = true) Short wrapped) {}
                """, diagnostics), () -> diagnostics.getDiagnostics().toString());
        final var warnings = diagnostics.getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.WARNING)
                .map(diagnostic -> diagnostic.getMessage(Locale.ROOT))
                .toList();
        assertEquals(List.of("@BitbBoolean(nullable = true) is ignored on boolean, which is never null",
                             "@BitbIntegral(nullable = true) is ignored on int, which is never null",
                             "@BitbFloating(nullable = true) is ignored on double, which is never null"),
                     warnings);
    }

    private boolean compile(final String source, final DiagnosticCollector<JavaFileObject> diagnostics)
            throws Exception {
        final Path file = Files.writeString(directory.resolve("Packet.java"),
                                            """
                                            import com.github.jinahya.bit.bind.BitbBoolean;
                                            import com.github.jinahya.bit.bind.BitbCodec;
                                            import com.github.jinahya.bit.io.BitCodec;
                                            import com.github.jinahya.bit.bind.BitbCount;
                                            import com.github.jinahya.bit.bind.BitbFloating;
                                            import com.github.jinahya.bit.bind.BitbIntegral;
                                            import com.github.jinahya.bit.bind.BitbTransient;
                                            """ + source);
        final var compiler = ToolProvider.getSystemJavaCompiler();
        final String classpath = Path.of(Bitb.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                                 + File.pathSeparator
                                 + Path.of(BitCodec.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (var files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
            final var task = compiler.getTask(null, files, diagnostics,
                                              List.of("-classpath", classpath, "-d", directory.toString()),
                                              null, files.getJavaFileObjects(file));
            task.setProcessors(List.of(new BitbProcessor()));
            return task.call();
        }
    }

    @TempDir
    Path directory;

    // -----------------------------------------------------------------------------------------------------------------

    private static final String TRANSIENT_MESSAGE =
            "@BitbIntegral, @BitbFloating, @BitbBoolean, @BitbLength, @BitbCodec, and @BitbCount are not applicable"
            + " to a @BitbTransient";
}
