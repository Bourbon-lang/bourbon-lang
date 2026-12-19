package org.bourbon.compiler.advisory;

import org.bourbon.compiler.advisory.AdvisoryConsole.Part;
import org.bourbon.compiler.diagnostic.code.CompilerBug;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.bourbon.compiler.diagnostic.code.IOError;
import org.bourbon.compiler.diagnostic.code.SyntaxError;
import org.bourbon.compiler.effects.Effects;
import org.bourbon.compiler.effects.io.Stderr;
import org.bourbon.compiler.util.Records;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.FieldSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.bourbon.compiler.advisory.AdvisoryConsole.Part.*;
import static org.bourbon.compiler.advisory.AdvisoryConsole.Part.Severity;
import static org.bourbon.compiler.advisory.Severity.*;

public class AsciiAdvisoryConsoleTest {

    static List<Arguments.ArgumentSet> asciiPartsOutput = List.of(
            argumentSet(ERROR),
            argumentSet(WARNING),
            argumentSet(INFO),
            argumentSet(NOTE),

            argumentSet(CompilerBug.CompilerBug),
            argumentSet(IOError.IoError),
            argumentSet(IOError.IoFileNotFound),

            argumentSet(SyntaxError.UnexpectedCharacter),
            argumentSet(SyntaxError.UnbalancedMultilineComment),
            argumentSet(SyntaxError.NumericLiteralError),

            argumentSet(parts(Pointer(5)), "   --> "),
            argumentSet(parts(Pointer(4)), "  --> "),
            argumentSet(parts(Pointer(3)), " --> "),
            argumentSet(parts(Pointer(2)), " --> "),
            argumentSet(parts(Pointer(1)), " --> "),
            argumentSet(parts(Pointer(0)), " --> "),

            argumentSet(parts(Gutter(5)), "     | "),
            argumentSet(parts(Gutter(5, 1)), "   1 | "),
            argumentSet(parts(Gutter(5, 12)), "  12 | "),
            argumentSet(parts(Gutter(5, 123)), " 123 | "),

            argumentSet(parts(Underline(0, 5)), "^^^^^ "),
            argumentSet(parts(Underline(1, 4)), " ^^^^ "),
            argumentSet(parts(Underline(2, 3)), "  ^^^ "),
            argumentSet(parts(Underline(3, 2)), "   ^^ "),
            argumentSet(parts(Underline(4, 1)), "    ^ "),
            argumentSet(parts(Underline(5, 0)), "     ^ "),

            // advisory header
            argumentSet(parts(Severity(ERROR), Code(CompilerBug.CompilerBug), Message("This is test message")), "error[INT0000]: This is test message"),
            argumentSet(parts(Pointer(4), Location("<test>", 12, 3)), "  --> <test>:12:3"),
            argumentSet(parts(Gutter(4, 12), Snippet("    value foo = 1.2M;")), " 12 |     value foo = 1.2M;"),
            argumentSet(parts(Gutter(4), Underline(10, 3)), "    |           ^^^ ")
    );


    @ParameterizedTest(name = "[index] {argumentSetName} should output {1}")
    @FieldSource
    void asciiPartsOutput(Part[] parts, String expectedOutput) {
        var actualOutput = withEffects(() -> AdvisoryConsole.println(parts));
        Assertions.assertEquals(expectedOutput + '\n', actualOutput);
    }


    @Test
    void completeAdvisoryOutput() {
        var expectedOutput = """
                error[SYN0003]: Multiple decimal points in numeric literal
                  --> <test>:12:4
                    |\s
                 12 | 1.2.3
                    | ^^^^^ Invalid decimal literal!
                    |\s
                 12 | 1.2.3
                    |    ^ Second decimal point '.' is not allowed
                    |\s
               
                """;

        var actualOutput = withEffects(() -> {
            AdvisoryConsole.println(Severity(ERROR), Code(SyntaxError.NumericLiteralError), Message("Multiple decimal points in numeric literal"));
            AdvisoryConsole.println(Pointer(4), Location("<test>", 12, 4));
            AdvisoryConsole.println(Gutter(4));
            AdvisoryConsole.println(Gutter(4, 12), Snippet("1.2.3"));
            AdvisoryConsole.println(Gutter(4), Underline(0, 5), Text("Invalid decimal literal!"));
            AdvisoryConsole.println(Gutter(4));
            AdvisoryConsole.println(Gutter(4, 12), Snippet("1.2.3"));
            AdvisoryConsole.println(Gutter(4), Underline(3, 1), Text("Second decimal point '.' is not allowed"));
            AdvisoryConsole.println(Gutter(4));
            AdvisoryConsole.println();
        });

        Assertions.assertEquals(expectedOutput, actualOutput);
    }

    private String withEffects(@NonNull Runnable runnable) {
        var stderr = new ByteArrayOutputStream();
        var stream = new PrintStream(stderr, true, StandardCharsets.UTF_8);
        Effects.handle(runnable)
                .with(AdvisoryConsole.Handler.class, new AsciiAdvisoryConsole())
                .with(Stderr.Handler.class, Stderr.of(new java.io.PrintStream(stream)))
                .call();

        stream.flush();
        return stderr.toString(StandardCharsets.UTF_8);
    }

    private static @NonNull Runnable getRunnable(Part[] parts) {
        return () -> AdvisoryConsole.println(parts);
    }

    private static Arguments.ArgumentSet argumentSet(org.bourbon.compiler.advisory.Severity severity) {
        var part = Severity(severity);
        return argumentSet(parts(part), severity.name().toLowerCase(Locale.ROOT));
    }

    private static Arguments.ArgumentSet argumentSet(DiagnosticCode code) {
        return argumentSet(parts(Code(code)), "[" + code.id() + "]");
    }

    private static Arguments.ArgumentSet argumentSet(Part[] parts, String expectedOutput) {
        var argumentSetName = Stream.of(parts).map(Records::format).collect(Collectors.joining(" + "));
        return Arguments.argumentSet(argumentSetName, parts, expectedOutput);
    }

    private static Part[] parts(Part... parts) {
        return parts;
    }

}
