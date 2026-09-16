package org.bourbon.compiler.testengine.output;

import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

public interface StackTraceFormatter extends Function<Throwable, String> {
    String CAUSE_CAPTION = "Caused by: ";
    String SUPPRESSED_CAPTION = "Suppressed: ";

    default String apply(Throwable throwable) {
        return format(throwable);
    }

    String format(Throwable throwable);

    static Predicate<StackTraceElement> classNameMatches(String regex) {
        var predicate = Pattern.compile(regex).asMatchPredicate();
        return element -> predicate.test(element.getClassName());
    }

    static Predicate<StackTraceElement> keepAll() {
        return _ -> true;
    }

    static Predicate<StackTraceElement> moduleMatches(String regex) {
        var predicate = Pattern.compile(regex).asMatchPredicate();
        return element -> predicate.test(element.getModuleName());
    }
}
