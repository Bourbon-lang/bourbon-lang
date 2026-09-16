package org.bourbon.compiler.testengine;

import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

public final class ClasspathUtils {
    private ClasspathUtils() {
        throw new UnsupportedOperationException("Do not instantiate");
    }

    public static List<URI> getAllClasspathRoots() {
        return Arrays.stream(System.getProperty("java.class.path", "").split(Pattern.quote(File.pathSeparator)))
                .filter(entry -> !entry.isBlank())
                .map(Paths::get)
                .filter(Files::exists)
                .map(Path::toUri)
                .toList();
    }

}
