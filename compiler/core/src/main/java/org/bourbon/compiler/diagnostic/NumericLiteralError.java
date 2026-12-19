package org.bourbon.compiler.diagnostic;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.diagnostic.code.SyntaxError;
import org.bourbon.compiler.literal.NumberLiteralFormatError;
import org.bourbon.compiler.literal.NumberLiteralFormatError.Detail.MisplacedUnderscore;

/// Finding name value for a numeric literal error parsing failure.
public enum NumericLiteralError {
    MissingDigitsAfterPrefix,
    MissingDecimalDigits,
    InvalidDigit,
    MultipleDecimalPoints,
    MissingDigitsAfterDecimalPoint,
    MissingExponentSign,
    MissingExponentDigits,
    MultipleExponents,
    InvalidExponentDigits,
    MisplacedUnderscore;


    /// Start building numeric literal error anchored at this primary
    /// span tagged with this value as reason for numeric literal parse failure.
    public Finding.FindingBuilder at(SourceSpan span) {
        return Finding.of(SyntaxError.NumericLiteralError).at(span)
                .tag(reason, this);
    }



    public static final TagMap.Tag<NumericLiteralError> reason = TagMap.Tag.of("reason", NumericLiteralError.class);
    public static final TagMap.Tag<NumberLiteralFormatError.NumberBase> base = TagMap.Tag.of("base", NumberLiteralFormatError.NumberBase.class);
    public static final TagMap.Tag<Character> character = TagMap.Tag.of("character", Character.class);
    public static final TagMap.Tag<MisplacedUnderscore.Placement> underscorePlacement =  TagMap.Tag.of("placement", MisplacedUnderscore.Placement.class);

    public static final SpanName exponent = SpanName.of("exponent");
}
