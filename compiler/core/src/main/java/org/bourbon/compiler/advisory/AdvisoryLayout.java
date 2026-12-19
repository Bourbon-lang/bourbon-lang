package org.bourbon.compiler.advisory;

import org.bourbon.compiler.Sources;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import static org.bourbon.compiler.advisory.AdvisoryConsole.Part.*;
import static org.bourbon.compiler.advisory.AdvisoryConsole.Part.Severity;

/// An {@link Advisory.Handler} sink that formats advisories onto character-grid media via {@link AdvisoryConsole}.
///
/// `AdvisoryLayout` orchestrates the visual geometry of an advisory:
/// - Resolves source files referenced by diagnostic label spans using the provided {@code sources} function.
/// - Calculates line number gutter widths based on the span line numbers.
/// - Enforces 1:1 label pairing, ensuring every annotation is preceded directly by its corresponding source line.
public class AdvisoryLayout implements Advisory.Handler {

    @Override
    public void submit(Advisory advisory) {
        layout(advisory);
    }

    /// Coordinates the grid layout for {@code advisory} and renders it via {@link AdvisoryConsole}.
    private void layout(Advisory advisory) {
        var severity = advisory.severity();
        AdvisoryConsole.println(Severity(severity), Code(advisory.code()), Message(advisory.message()));

        var primary = advisory.annotations().getFirst();

        var groupedByName = advisory.annotations().stream()
                .collect(Collectors.groupingBy(SourceAnnotation::sourceName));

        groupedByName.entrySet().stream()
                .sorted(Comparator.comparing(hasPrimary(primary), Comparator.reverseOrder()).thenComparing(Map.Entry::getKey))
                .forEach(entry -> {
                    var sourceName = entry.getKey();
                    int gutterWidth = 3 + (int)Math.floor(Math.log10(maxLineNumber(entry.getValue())));
                    var annotations = sortedAnnotations(entry.getValue());

                    var source = Sources.require(sourceName);
                    AdvisoryConsole.println(Pointer(gutterWidth), Location(sourceName, primary.line(), primary.column()));
                    AdvisoryConsole.println(Gutter(gutterWidth));

                    for (SourceAnnotation annotation : annotations) {
                        AdvisoryConsole.println(Gutter(gutterWidth, annotation.line()), Snippet(source.line(annotation.line())));
                        int offset = annotation.column() - 1;
                        int width = annotation.span().length();
                        if (annotation == primary) {
                            AdvisoryConsole.println(Gutter(gutterWidth), Underline(offset, width, severity), Text(annotation.message(), severity));
                        } else {
                            AdvisoryConsole.println(Gutter(gutterWidth), Underline(offset, width), Text(annotation.message()));
                        }
                        AdvisoryConsole.println(Gutter(gutterWidth));
                    }
                });
        AdvisoryConsole.printNewLine();
    }

    private List<SourceAnnotation> sortedAnnotations(List<SourceAnnotation> annotations) {
        return annotations.stream()
                .sorted(comparing(SourceAnnotation::line, SourceAnnotation::column))
                .toList();
    }

    private static int maxLineNumber(List<SourceAnnotation> annotations) {
        return annotations.stream()
                .mapToInt(SourceAnnotation::line).max()
                .orElse(0);
    }

    private Function<Map.Entry<String, List<SourceAnnotation>>, Long> hasPrimary(SourceAnnotation primary) {
        return entry -> entry.getValue().stream().filter(it -> it == primary).count();
    }

    private <T> Comparator<T> comparing(ToIntFunction<T> first, ToIntFunction<T> second) {
        return Comparator.comparingInt(first).thenComparingInt(second);
    }

    public static class AdvisoryLayoutBuilder {
        public AdvisoryLayoutBuilder() {
        }
    }
}
