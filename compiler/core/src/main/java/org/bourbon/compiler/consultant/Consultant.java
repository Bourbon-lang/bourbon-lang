package org.bourbon.compiler.consultant;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.advisory.Note;
import org.bourbon.compiler.advisory.SourceAnnotation;
import org.bourbon.compiler.diagnostic.CompilerPhase;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.TagMap.Tag;
import org.bourbon.compiler.diagnostic.code.CompilerBug;
import org.bourbon.compiler.effects.compiler.CompilerOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;

/// Consultant is a {@link Finding Finding effect handler} that turns findings into advisories.
public class Consultant implements Finding.Handler, AutoCloseable {
    private final SyntaxErrorAdvisoryPhase syntaxErrorAdvisoryPhase = new SyntaxErrorAdvisoryPhase();

    private final List<Finding> findings = new ArrayList<>();

    @Override
    public void report(Finding finding) {
        switch (finding.code()) {
            case CompilerPhase phase -> {
                switch (phase) {
                    case ScannerFinished -> consumeScannerPhaseFindings(finding.requirePrimary().name());
                }
            }
            default -> findings.add(finding);
        }
    }

    private void consumeScannerPhaseFindings(SourceSpan.SourceName name) {
        if (findings.isEmpty()) return;
        consumeByPhases(List.of(syntaxErrorAdvisoryPhase));
    }

    private void consumeByPhases(List<AdvisoryPhase> phases) {
        if (phases.isEmpty()) return;
        for (var phase : phases) {
            if (findings.isEmpty()) break;
            phase.accept(findings);
        }
    }

    @Override
    public void close() {
        if (findings.isEmpty()) return;
        consumeByPhases(List.of(new ConsumeAllRemainingFindings()));
    }

    private static final class ConsumeAllRemainingFindings implements AdvisoryPhase {

        @Override
        public void accept(List<Finding> findings) {
            for (var finding : findings) {
                switch (finding.code()) {
                    case CompilerBug bug -> submitCompilerBugs(bug, finding);
                    default -> submitAsUnprocessed(finding);
                }
            }

            findings.clear();
        }

        private static void submitAsUnprocessed(Finding finding) {
            var code = finding.code().id();
            var title = finding.code().title();
            var primarySpanName = finding.primarySpanName();
            var advisory = Advisory.error(CompilerBug.CompilerBug, "Unprocessed compiler finding: [%s] %s".formatted(code, title))
                    .with(SourceAnnotation.of(finding.requirePrimary(), primarySpanName.name()));

            finding.spans().forEach((name, span) -> {
                if (name != primarySpanName) {
                    advisory.with(SourceAnnotation.of(span, name.name()));
                }
            });

            if (!finding.tags().isEmpty()) {
                var tags = new StringJoiner("; ", "Tags: ", "");
                finding.tags().forEach((tag, value) -> tags.add(Tag.format(tag, value)));
                advisory.note(Note.of(tags.toString()));
            }

            advisory.note(Note.of("This represents a bug in Bourbon compiler advisory pipeline."));
            advisory.note(Note.of("Please report at ${ISSUE_TRACKER_URL}..."));
            advisory.submit();
        }

        private static void submitCompilerBugs(CompilerBug code, Finding finding) {
            switch (finding.require(CompilerBug.reason)) {
                case NotImplemented -> Advisory.error(code,
                                "Compiler Bug: %s".formatted(code.title()))
                        .with(SourceAnnotation.of(
                                finding.requirePrimary(),
                                finding.require(Tag.message)))
                        .submit();

                case UnregisteredDiagnosticCode -> Advisory.error(code, "Compiler Bug: %s: %s".formatted(
                                code.title(), finding.require(CompilerBug.unregisteredDiagnosticCode)))
                        .with(SourceAnnotation.of(
                                finding.requirePrimary(),
                                finding.require(Tag.message)))
                        .submit();

                case UnexpectedError -> {
                    var cause = finding.get(Tag.cause);
                    var advisory = Advisory.error(code, "Compiler Bug: Unexpected compiler error")
                            .with(SourceAnnotation.of(
                                    finding.requirePrimary(),
                                    finding.require(Tag.message)));

                    advisory.note(Note.of("This is an internal bug in the Bourbon compiler."));
                    advisory.note(Note.of("Please report at ${ISSUE_TRACKER_URL}..."));

                    if (cause != null) {
                        if (CompilerOptions.stackTraceEnabled()) {
                            advisory.note(Note.of(Objects.requireNonNullElse(cause.getMessage(), cause.toString())));
                            //TODO: Print truncated stack trace here
                        } else  {
                            advisory.note(Note.of("Rerun with '--stacktrace' to see compiler backtrace"));
                        }
                    }

                    advisory.submit();
                }
            }
        }

    }
}
