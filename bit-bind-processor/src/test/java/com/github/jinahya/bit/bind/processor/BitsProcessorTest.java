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

import com.github.jinahya.bit.bind.Bits;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BitsProcessorTest {

    @Test
    void compilation_acceptsValidSizes() throws Exception {
        final var diagnostics = new DiagnosticCollector<JavaFileObject>();
        assertTrue(compile("""
                record Packet(@Bits(size = 7, unsigned = true) byte flags,
                              @Bits(size = 64) long value,
                              @Bits(size = 16, unsigned = true) char tag,
                              @Count("flags") @Bits(size = 4) byte[] data,
                              @Bits(exponentSize = 5, fractionSize = 10) float half,
                              @Bits(exponentSize = 11, fractionSize = 52) double full) {}
                """, diagnostics), () -> diagnostics.getDiagnostics().toString());
    }

    @Test
    void compilation_rejectsInvalidSizesOnFieldsAndRecordComponents() throws Exception {
        final var diagnostics = new DiagnosticCollector<JavaFileObject>();
        assertFalse(compile("""
                record Packet(@Bits(size = 2323) int size) {}
                class Header {
                    @Bits(size = 8, unsigned = true) byte flags;
                    @Bits(size = 3) boolean ready;
                    @Bits(unsigned = true) int missing;
                    @Bits(size = 4, exponentSize = 2) int exponent;
                    @Bits(size = 16) float sized;
                    @Bits(exponentSize = 9, fractionSize = 1) float narrow;
                    @Bits(exponentSize = 11, fractionSize = 53) double wide;
                    @BitTransient @Bits(size = 4) int excluded;
                }
                record Excluding(@BitTransient @Bits(size = 4) int value) {}
                """, diagnostics));
        final var errors = diagnostics.getDiagnostics().stream()
                .filter(diagnostic -> diagnostic.getKind() == Diagnostic.Kind.ERROR)
                .map(diagnostic -> diagnostic.getMessage(Locale.ROOT))
                .toList();
        assertEquals(List.of(
                "@Bits size for int must be in 1..32, but was 2323",
                "@Bits size for byte must be in 1..7 (unsigned), but was 8",
                "@Bits is not applicable to boolean",
                "@Bits size for int must be in 1..31 (unsigned), but was 0",
                "@Bits.exponentSize and @Bits.fractionSize are applicable only to float and double",
                "@Bits.size and @Bits.unsigned are not applicable to float and double",
                "@Bits.exponentSize must be in 2..8, but was 9",
                "@Bits.fractionSize must be in 2..23, but was 1",
                "@Bits.fractionSize must be in 2..52, but was 53",
                "@Bits and @Count are not applicable to a @BitTransient",
                "@Bits and @Count are not applicable to a @BitTransient"), errors);
    }

    private boolean compile(final String source, final DiagnosticCollector<JavaFileObject> diagnostics)
            throws Exception {
        final Path file = Files.writeString(directory.resolve("Packet.java"),
                                            """
                                            import com.github.jinahya.bit.bind.BitTransient;
                                            import com.github.jinahya.bit.bind.Bits;
                                            import com.github.jinahya.bit.bind.Count;
                                            """ + source);
        final var compiler = ToolProvider.getSystemJavaCompiler();
        final Path library = Path.of(Bits.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (var files = compiler.getStandardFileManager(diagnostics, Locale.ROOT, null)) {
            final var task = compiler.getTask(null, files, diagnostics,
                                              List.of("-classpath", library.toString(), "-d", directory.toString()),
                                              null, files.getJavaFileObjects(file));
            task.setProcessors(List.of(new BitsProcessor()));
            return task.call();
        }
    }

    @TempDir
    Path directory;
}
