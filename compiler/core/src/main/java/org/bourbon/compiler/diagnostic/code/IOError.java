package org.bourbon.compiler.diagnostic.code;

import org.bourbon.compiler.SourceSpan;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.diagnostic.TagMap;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Path;

/// Internal compiler error codes.
public enum IOError implements DiagnosticCode {

    /// Generic IO error occurred.
    ///
    /// An unexpected IO exception occurred while trying to access IO-bound resources.
    /// This is a compiler internal error, signifying inability to complete the compilation process due to unexpected IO issues.
    IoError("INT0001", "I/O Error"),

    /// File not found.
    ///
    /// Returned by whenever the compiler tries to access a file and fails to open it at an expected location.
    /// This is a compiler internal error, signifying inability to complete the compilation process due to a missing or unreachable file.
    IoFileNotFound("INT0002", "File not found");

    public static final TagMap.Tag<Path> path = TagMap.Tag.of("path", Path.class);

    private final String id;
    private final String title;

    IOError(String id, String title) {
        this.id = id;
        this.title = title;
    }

    @Override public String id() {
        return id;
    }

    @Override public String title() {
        return title;
    }

    public static Finding ioError(Path path, IOException exception) {
        var sourceSpan = new SourceSpan(SourceSpan.SourceName.of(path), 0, 0, 0, 0);
        return ioError(path, sourceSpan, exception);
    }

    public static Finding ioError(Path path, SourceSpan sourceSpan, IOException exception) {
        return switch (exception) {
            case FileNotFoundException fileNotFound -> fileNotFound(path, sourceSpan, fileNotFound);
            default -> unknownIoError(path, sourceSpan, exception);
        };
    }

    public static Finding fileNotFound(Path path, SourceSpan sourceSpan, FileNotFoundException exception) {
        return Finding.of(IoFileNotFound)
                .at(sourceSpan)
                .tag(IOError.path, path)
                .tag(TagMap.Tag.cause, exception)
                .register();
    }

    public static Finding unknownIoError(Path path, SourceSpan sourceSpan, IOException exception) {
        return Finding.of(IoError)
                .at(sourceSpan)
                .tag(TagMap.Tag.cause, exception)
                .register();
    }
}
