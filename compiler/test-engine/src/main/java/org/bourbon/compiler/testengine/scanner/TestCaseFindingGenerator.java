package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.Sources;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.SpanName;
import org.bourbon.compiler.diagnostic.TagMap;

import java.util.Comparator;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.function.Function;

public final class TestCaseFindingGenerator implements Function<Finding, String> {

    @Override
    public String apply(Finding finding) {
        var out = new StringJoiner("\n");
        out.add(headerLine(finding));

        var maxLineNumber = finding.spans().values().stream().mapToInt(SourceSpan::line).max().orElse(0);
        int gutterWidth = String.valueOf(maxLineNumber).length() + 2;
        var gutter = " ".repeat(gutterWidth);

        out.add(sourcePath(finding, gutter));
        out.add(gutter + "| ");

        var orderedEntries = finding.spans().entrySet().stream()
                .sorted(Comparator.comparingInt(entry -> entry.getValue().startOffset()))
                .toList();

        var primarySpanName = finding.primarySpanName();
        for (var entry : orderedEntries) {
            var span = entry.getValue();
            out.add(sourceLine(span, gutter));
            out.add(spanLine(span, entry.getKey(), primarySpanName == entry.getKey(), gutter));
            out.add(gutter + "| ");
        }

        if (!finding.tags().isEmpty()) {
            out.add(tagsLine(finding.tags(), gutter));
        }

        return out.toString();
    }

    private CharSequence tagsLine(TagMap tags, String gutter) {
        var out = new StringJoiner("; ", gutter + "= ", "");
        tags.forEach((tag, value) -> out.add(tag.name() + ": " + value));
        return out.toString();
    }

    private CharSequence spanLine(SourceSpan span, SpanName spanName, boolean primary, String gutter) {
        var out = "";
        if (primary) {
            out += gutter.substring(2) + "! |";
        } else {
            out += gutter + "|";
        }
        out += " ".repeat(span.column());
        out += "^".repeat(span.length());
        out += " " + spanName.name();
        return out;
    }

    private CharSequence sourceLine(SourceSpan span, String gutter) {
        var line = (gutter + span.line());

        var out = line.substring(line.length() - gutter.length() + 1);
        out += " | ";

        var source = Objects.requireNonNull(Sources.get(span.name().name()));
        out += source.line(span.line());

        return out;
    }

    private CharSequence sourcePath(Finding finding, String gutter) {
        var out = gutter.substring(0, gutter.length() - 2);
        out += "--> ";
        out += finding.requirePrimary().name().name();
        out += ":" + Helper.of(finding).sourceLocation();

        return out;
    }

    private CharSequence headerLine(Finding finding) {
        return "finding[" + finding.code().id() + "]: " + finding.code().title();
    }
}