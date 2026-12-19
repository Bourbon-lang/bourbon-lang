package org.bourbon.compiler.diagnostic;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.diagnostic.TagMap.Tag;
import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.bourbon.compiler.effects.Effect;
import org.bourbon.compiler.effects.Effects;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.NoSuchElementException;

/// Low-level finding of the compiler pipeline.
///
/// Findings represent raw compilation facts (syntax violations, type mismatches, or broken invariants).
/// They are reported up the compiler stack via the {@link Finding.Handler} effect,
/// passed through a {@link DiagnosticPipeline}, and ultimately enriched into user-facing {@link Advisory advisories}.
///
/// ## Finding vs. Advisory
/// - A **Finding** is a factual event encountered in the compiler pipeline.
/// - An **Advisory** is actionable presentation content surfaced to the developer or tools.
///
/// Advisories have user-friendly messages, severity, suggestions, auto-fixes, and explanatory notes.
/// All of those are geared towards end user facing language tooling and output.
///
/// Findings on other hand are barely more than error code with a set of named source spans.
///
@Effect
public record Finding(
        DiagnosticCode code,
        SpanName primarySpanName,
        Map<SpanName, SourceSpan> spans,
        TagMap tags) {

    @Override
    public String toString() {
        var primary = requirePrimary();
        return "%s @ %d:%d %s".formatted(code, primary.line(), primary.column(), tags);
    }

    /// Returns primary span
    /// @throws NoSuchElementException if this finding does not have a primary span
    ///         It is a compiler bug to produce a finding without a primary span.
    public SourceSpan requirePrimary() {
        var primary = spans.get(primarySpanName);
        if (primary == null) {
            throw new NoSuchElementException("No primary span found");
        }
        return primary;
    }

    public SourceSpan require(SpanName spanName) {
        var span = spans.get(spanName);
        if (span == null) {
            throw new NoSuchElementException("No span found: " + spanName);
        }
        return span;
    }

    public <T> T require(Tag<T> tag) {
        var value = tags.get(tag);
        if (value == null) {
            throw new NoSuchElementException("No name found: " + tag);
        }
        return value;
    }

    public <T> @Nullable T get(Tag<T> tag) {
        return tags.get(tag);
    }

    @Effect.Handler
    public interface Handler {
        /// Reports a diagnostic fact to the active compiler diagnostic pipeline.
        ///
        /// @param diagnostic the diagnostic to report
        void report(Finding diagnostic);
    }

    /// Performs the {@link Finding.Handler} effect to report a diagnostic fact up the compiler pipeline.
    ///
    /// @param diagnostic the diagnostic to report
    public static void report(Finding diagnostic) {
        Effects.get(Finding.Handler.class).report(diagnostic);
    }

    public static FindingCode of(DiagnosticCode code) {
        return new FindingCode(code);
    }

    public static final class FindingCode {
        private final DiagnosticCode code;

        private FindingCode(DiagnosticCode code) {
            this.code = code;
        }

        public DiagnosticCode code() {
            return code;
        }

        public FindingBuilder at(SourceSpan span) {
            return at(SpanName.primary,  span);
        }
        public FindingBuilder at(SpanName name, SourceSpan span) {
            return new FindingBuilder(code, name, span);
        }
    }

    public static class FindingBuilder {
        private final DiagnosticCode code;
        private final SpanName primarySpanName;

        private final Map<SpanName, SourceSpan> spans = new HashMap<>();
        private final TagMap tags = new TagMap();

        private FindingBuilder(DiagnosticCode code, SpanName primarySpanName, SourceSpan primarySpan) {
            this.code = code;
            this.primarySpanName = primarySpanName;
            this.spans.put(primarySpanName, primarySpan);
        }

        public FindingBuilder at(SpanName name, SourceSpan span) {
            spans.put(name, span);
            return this;
        }

        public <T> FindingBuilder tag(Tag<T> tag, T value) {
            tags.put(tag, value);
            return this;
        }

        /// Return a finding without registering it
        public Finding build() {
            return new Finding(code, primarySpanName, Map.copyOf(spans), tags.freeze());
        }

        /// Return a finding and register it using ambient Finding effect registration.
        public Finding register() {
            var finding = build();
            Finding.report(finding);
            return finding;
        }
    }
}
