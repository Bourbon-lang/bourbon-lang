package org.bourbon.compiler;

/// A sequence of tokens that can be iterated over.
public interface TokenSequence {

    /// Returns the number of tokens in the sequence.
    int count();

    /// Type of the token at the given index.
    TokenType type(int index);

    /// Length of the token at the given index.
    int length(int index);

    /// Start offset of the token at given index.
    int start(int index);

    /// End offset of the token at given index.
    default int end(int index) { return start(index) + length(index); }

    /// The subsequence of characters in the original source that the token captures.
    ///
    /// @deprecated This is kept for backward compatibility until lossless scanner refactoring has been fully completed.
    @Deprecated
    CharSequence lexeme(int index);
}
