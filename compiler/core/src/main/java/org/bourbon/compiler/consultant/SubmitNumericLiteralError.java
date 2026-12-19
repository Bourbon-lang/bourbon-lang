package org.bourbon.compiler.consultant;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.advisory.SourceAnnotation;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.NumericLiteralError;
import org.bourbon.compiler.diagnostic.SpanName;
import org.bourbon.compiler.literal.NumberLiteralFormatError.Detail.MisplacedUnderscore;
import org.bourbon.compiler.literal.NumberLiteralFormatError.NumberBase;

import java.util.function.Function;

/// Function to convert and submit numeric literal error findings as advisories.
public class SubmitNumericLiteralError implements Function<Finding, Advisory> {

    @Override
    public Advisory apply(Finding finding) {
        var reason = finding.require(NumericLiteralError.reason);

        return switch (reason) {
            case MissingDigitsAfterPrefix -> submitMissingDigitsAfterPrefix(finding);
            case MissingDecimalDigits -> submitMissingDecimalDigits(finding);
            case InvalidDigit -> submitInvalidDigit(finding);
            case MultipleDecimalPoints -> submitMultipleDecimalPoints(finding);
            case MissingDigitsAfterDecimalPoint -> submitMissingDigitsAfterDecimalPoint(finding);
            case MissingExponentSign -> submitMissingExponentSign(finding);
            case MissingExponentDigits -> submitMissingExponentDigits(finding);
            case MultipleExponents -> submitMultipleExponents(finding);
            case InvalidExponentDigits -> submitInvalidExponentDigits(finding);
            case MisplacedUnderscore -> submitMisplacedUnderscore(finding);
        };
    }

    private Advisory submitMissingDigitsAfterPrefix(Finding finding) {
        var base = finding.require(NumericLiteralError.base);
        var prefix = finding.require(SpanName.prefix);
        var prefixValue = finding.require(NumericLiteralError.character);

        var primary = finding.requirePrimary();
        return failedToParseLiteralValue(finding, base)
                .with(oneOrMoreDigitsExpected(primary, base))
                .with(missingDigitsAfterPrefix(prefix, base, prefixValue))
                .submit();
    }

    private Advisory submitMissingDecimalDigits(Finding finding) {
        var base = finding.require(NumericLiteralError.base);
        var primary = finding.requirePrimary();
        var enclosing = finding.require(SpanName.enclosing);
        return failedToParseLiteralValue(finding, base)
                .with(SourceAnnotation.of(primary, "Missing decimal digits"))
                .with(invalidLiteral(enclosing, NumberBase.DECIMAL))
                .submit();
    }

    private Advisory submitInvalidDigit(Finding finding) {
        var base = finding.require(NumericLiteralError.base);
        var primary = finding.requirePrimary();
        var enclosing = finding.require(SpanName.enclosing);
        var character = finding.require(NumericLiteralError.character);
        return failedToParseLiteralValue(finding, base)
                .with(invalidDigit(primary, character, base))
                .with(invalidLiteral(enclosing, base))
                .submit();
    }

    private Advisory submitMultipleDecimalPoints(Finding finding) {
        var digit = finding.requirePrimary();
        var literal = finding.require(SpanName.enclosing);
        return Advisory.error(finding.code(), "Multiple decimal points in numeric literal")
                .with(SourceAnnotation.of(digit, "Second decimal point '.' is not allowed"))
                .with(invalidLiteral(literal, NumberBase.DECIMAL))
                .submit();
    }

    private Advisory submitMissingDigitsAfterDecimalPoint(Finding finding) {
        var digit = finding.requirePrimary();
        var literal = finding.require(SpanName.enclosing);
        return Advisory.error(finding.code(), "Missing digits after decimal point")
                .with(SourceAnnotation.of(digit, "Expected digits after decimal point"))
                .with(invalidLiteral(literal, NumberBase.DECIMAL))
                .submit();
    }

    private Advisory submitMissingExponentSign(Finding finding) {
        var missing = finding.requirePrimary();
        var exponent = finding.require(NumericLiteralError.exponent);
        var literal = finding.require(SpanName.enclosing);
        return Advisory.error(finding.code(), "Missing sign in decimal exponent")
                .with(SourceAnnotation.of(missing, "Missing exponent sign"))
                .with(malformedDecimalExponent(exponent))
                .with(invalidLiteral(literal, NumberBase.DECIMAL))
                .submit();
    }

    private Advisory submitMissingExponentDigits(Finding finding) {
        var missing = finding.requirePrimary();
        var exponent = finding.require(NumericLiteralError.exponent);
        var literal = finding.require(SpanName.enclosing);
        return Advisory.error(finding.code(), "Missing digits in decimal exponent")
                .with(SourceAnnotation.of(missing, "Missing digits in decimal exponent"))
                .with(malformedDecimalExponent(exponent))
                .with(invalidLiteral(literal, NumberBase.DECIMAL))
                .submit();
    }

    private Advisory submitMultipleExponents(Finding finding) {
        var secondExponentStart = finding.requirePrimary();
        var exponent = finding.require(NumericLiteralError.exponent);
        var literal = finding.require(SpanName.enclosing);
        return Advisory.error(finding.code(), "Multiple exponents in decimal literal")
                .with(SourceAnnotation.of(secondExponentStart, "Second exponent 'e' is not allowed"))
                .with(malformedDecimalExponent(exponent))
                .with(invalidLiteral(literal, NumberBase.DECIMAL))
                .submit();
    }

    private Advisory submitInvalidExponentDigits(Finding finding) {
        var invalid = finding.requirePrimary();
        var exponent = finding.require(NumericLiteralError.exponent);
        var literal = finding.require(SpanName.enclosing);
        return Advisory.error(finding.code(), "Invalid exponent digits in decimal exponent")
                .with(SourceAnnotation.of(invalid, "Invalid exponent digits"))
                .with(malformedDecimalExponent(exponent))
                .with(invalidLiteral(literal, NumberBase.DECIMAL))
                .submit();
    }

    private Advisory submitMisplacedUnderscore(Finding finding) {
        var underscore = finding.requirePrimary();
        var placement = finding.require(NumericLiteralError.underscorePlacement);
        var base = finding.require(NumericLiteralError.base);
        var literal = finding.require(SpanName.enclosing);
        return Advisory.error(finding.code(), misplacedUnderscoreMessage(base, placement))
                .with(misplacedUnderscoreLabel(underscore, placement))
                .with(invalidLiteral(literal, base))
                .submit();
    }

    private String misplacedUnderscoreMessage(NumberBase base, MisplacedUnderscore.Placement placement) {
        return switch (placement) {
            case LEADING -> "Underscore is not allowed at the start of a " + base.toLowerCase() + " literal";
            case TRAILING -> "Underscore is not allowed at the end of a " + base.toLowerCase() + " literal";
            case DOUBLE -> "Double underscore is not allowed in a " + base.toLowerCase() + " literal";
            case BEFORE_DECIMAL_POINT -> "Underscore is not allowed immediately before decimal point '.'";
            case AFTER_DECIMAL_POINT -> "Underscore is not allowed immediately after decimal point '.'";
        };
    }

    private SourceAnnotation misplacedUnderscoreLabel(SourceSpan span, MisplacedUnderscore.Placement placement) {
        var message = switch (placement) {
            case BEFORE_DECIMAL_POINT -> "Invalid underscore before decimal point";
            case AFTER_DECIMAL_POINT -> "Invalid underscore after decimal point";
            default -> "Invalid " + placement.toLowerCase() + " underscore";
        };

        return SourceAnnotation.of(span, message);
    }

    private static SourceAnnotation malformedDecimalExponent(SourceSpan exponent) {
        return SourceAnnotation.of(exponent, "Malformed exponent");
    }

    private static SourceAnnotation invalidLiteral(SourceSpan span, NumberBase base) {
        return SourceAnnotation.of(span, "Invalid %s literal!".formatted(base.toLowerCase()));
    }

    private static SourceAnnotation invalidDigit(SourceSpan span, Character character, NumberBase base) {
        return SourceAnnotation.of(span, "'%s' is not a valid %s digit (%s)!".formatted(character, base.toLowerCase(), base.validDigits()));
    }

    private static SourceAnnotation missingDigitsAfterPrefix(SourceSpan span, NumberBase base, char prefixValue) {
        return SourceAnnotation.of(span, "Missing %s digits after '%s' prefix".formatted(base.toLowerCase(), prefixValue));
    }

    private static SourceAnnotation oneOrMoreDigitsExpected(SourceSpan span, NumberBase base) {
        return SourceAnnotation.of(span, "One or more %s digits (%s) expected!".formatted(base.toLowerCase(), base.validDigits()));
    }

    private static Advisory.AdvisoryBase failedToParseLiteralValue(Finding finding, NumberBase base) {
        return Advisory.error(finding.code(), "Failed to parse %s literal value".formatted(base.toLowerCase()));
    }

}
