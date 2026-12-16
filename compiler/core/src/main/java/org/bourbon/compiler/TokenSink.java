package org.bourbon.compiler;

/// A target for a lossless scanner to emit a continuous stream tokens into
/// without requiring the Stream to be aware of the intermediate storage format
/// of the tokens buffer.
public interface TokenSink {

    /// Accepts a token of the given type and length.
    ///
    /// Because the scanner recognizes a contiguous stream of tokens,
    /// It only needs to pass on token type and its length.
    void accept(TokenType type, int length);
}
