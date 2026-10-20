package org.bourbon.compiler.consultant;

import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.advisory.SourceAnnotation;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.SpanName;
import org.bourbon.compiler.diagnostic.code.SyntaxError;

import java.util.List;
import java.util.Optional;

/// Advisory Phase that translates all syntax errors directly to advisories.
///
/// Internally, this advisory phase consumes every syntax error
/// (still remaining in the findings pool), converting them to an appropriate advisory.
public class SyntaxErrorAdvisoryPhase implements AdvisoryPhase {
    private final SubmitNumericLiteralError numericLiteralError = new SubmitNumericLiteralError();

    @Override
    public void accept(List<Finding> findings) {
        findings.removeIf(this::submitAdvisory);
    }

    private boolean submitAdvisory(Finding finding) {
        if (finding.code() instanceof SyntaxError syntaxError) {
            return submitAsAdvisory(syntaxError, finding).isPresent();
        }

        return false;
    }

    public Optional<Advisory> submitAsAdvisory(SyntaxError code, Finding finding) {
        return switch (code) {
            case SyntaxError.UnexpectedCharacter -> Optional.of(unexpectedCharacter(finding));
            case SyntaxError.UnbalancedMultilineComment -> Optional.of(unbalancedMultilineComment(finding));
            case SyntaxError.NumericLiteralError -> Optional.of(numericLiteralError(finding));
        };
    }

    private Advisory unexpectedCharacter(Finding finding) {
        return Advisory.error(finding.code())
                .with(SourceAnnotation.of(finding.requirePrimary(), "Unexpected symbol"))
                .submit();
    }

    private Advisory unbalancedMultilineComment(Finding finding) {
        return Advisory.error(finding.code())
                .with(SourceAnnotation.of(finding.require(SpanName.start), "Multi-line comment starts here"))
                .with(SourceAnnotation.of(finding.require(SpanName.end), "Still no end of comment"))

                //TODO: End of comment suggestion 1: before first inner comment
                //TODO: End of comment suggestion 2: before the beginning of longest trailing stream of tokens
                //TODO: End of comment suggestion n: just before EOF

                //TODO: Add a note to close the comment
                .submit();
    }

    private Advisory numericLiteralError(Finding finding) {
        return numericLiteralError.apply(finding);
    }
}
