package org.bourbon.compiler.advisory;

import org.bourbon.compiler.diagnostic.code.DiagnosticCode;
import org.bourbon.compiler.effects.Effect;
import org.bourbon.compiler.effects.Effects;

import java.util.ArrayList;
import java.util.List;

/// A user-facing compiler advisory comprising a diagnostic fact and actionable suggestions.
///
/// Suggestions may be as simple as explanations of the error so that the user can understand the problem and how to fix it.
/// Or in more complex cases, contain structured data to allow automated tools to apply fixes with minimal or no human oversight.
///
/// In more complicated cases, an advisory may group multiple compiler diagnostic messages under a single advisory message.
/// Or offer multiple advisories to the same diagnostic.
///
/// ## Advisory as an effect
///
/// An Advisory also acts as an algebraic effect to surface compiler feedback and suggestions to the consumer.
/// You perform Advisory effect by calling `Advisory.submit(Advisory)`.
///
/// Submission is meant to surface the advisory to the consumer of the compiler.
/// The typical way to surface advisories to the user is by printing formatted output to the terminal console.
/// Or surfacing them to LSP as problem markers, or use suggested fixes to autofix the source code, etc.
@Effect
public record Advisory(
        DiagnosticCode code,
        Severity severity,
        String message,
        List<SourceAnnotation> annotations,
        List<Suggestion> suggestions,
        List<Note> notes) {

    public static AdvisoryBase error(DiagnosticCode code) {
        return error(code, code.title());
    }

    public static AdvisoryBase warning(DiagnosticCode code) {
        return warning(code, code.title());
    }

    public static AdvisoryBase error(DiagnosticCode code, String message) {
        return new AdvisoryBase(Severity.ERROR, code, message);
    }
    public static AdvisoryBase warning(DiagnosticCode code, String message) {
        return new AdvisoryBase(Severity.WARNING, code, message);
    }

    @Effect.Handler
    public interface Handler {
        /// Handle advisory submission effect.
        ///
        /// What this means is up to the handler implementation.
        /// The presentation format and destination are determined by the handler implementation.
        /// In the case of a CLI or REPL command line, this means printing formatted advisory messages to the terminal console.
        /// In LSP, or IDE, it will be presented as a problem marker in the editor.
        void submit(Advisory advisory);
    }

    /// Performs the {@link Advisory.Handler} effect to submit a user-facing advisory for presentation.
    ///
    /// Surfaces the advisory to the active consumer (e.g. terminal character-grid renderer,
    /// language server problem markers, or autofix pipelines).
    ///
    /// @param advisory the advisory to submit
    static void submit(Advisory advisory) {
        Effects.get(Advisory.Handler.class).submit(advisory);
    }


    public static final class AdvisoryBase {
        private final Severity severity;
        private final DiagnosticCode code;
        private final String message;

        private AdvisoryBase(Severity severity, DiagnosticCode code, String message) {
            this.severity = severity;
            this.code = code;
            this.message = message;
        }

        public AdvisoryBuilder with(SourceAnnotation primaryAnnotation) {
            return new AdvisoryBuilder(this).with(primaryAnnotation);
        }

    }

    public static final class AdvisoryBuilder {
        private final AdvisoryBase base;
        private final List<SourceAnnotation> annotations = new ArrayList<>();
        private final List<Suggestion> suggestions = new ArrayList<>();
        private final List<Note> notes = new ArrayList<>();

        private AdvisoryBuilder(AdvisoryBase base) {
            this.base = base;
        }

        public AdvisoryBuilder with(SourceAnnotation annotation) {
            annotations.add(annotation);
            return this;
        }

        public AdvisoryBuilder note(Note note) {
            notes.add(note);
            return this;
        }

        public Advisory build() {
            return new Advisory(base.code, base.severity, base.message,
                    List.copyOf(annotations),
                    List.copyOf(suggestions),
                    List.copyOf(notes));
        }

        @SuppressWarnings("UnusedReturnValue")
        public Advisory submit() {
            var advisory = build();
            Advisory.submit(advisory);
            return advisory;
        }
    }
}
