package org.bourbon.compiler.testengine;

import java.util.Locale;

public final class Env {
    public static final String JB_SPACE_JOB_ID = "JB_SPACE_JOB_ID";
    public static final String INTELLIJ_IDEA_RUN_TESTS = "INTELLIJ_IDEA_RUN_TESTS";
    public static final String TEAMCITY_VERSION = "TEAMCITY_VERSION";
    public static final String IDEA_INITIAL_DIRECTORY = "IDEA_INITIAL_DIRECTORY";
    public static final String TERM_PROGRAM = "TERM_PROGRAM";
    public static final String TERMINAL_EMULATOR = "TERMINAL_EMULATOR";

    public static final String BOURBON_GENERATE_ASSERTIONS = "BOURBON_GENERATE_ASSERTIONS";
    static final String NO_COLOR = "NO_COLOR";
    static final String TEST_PREMATURE_EXIT_FILE = "TEST_PREMATURE_EXIT_FILE";
    static final String XML_OUTPUT_FILE = "XML_OUTPUT_FILE";

    public static boolean isTeamCityOrIdeaEnvironment() {
        return System.getenv(Env.TEAMCITY_VERSION) != null
                || System.getenv(Env.INTELLIJ_IDEA_RUN_TESTS) != null
                || System.getenv(Env.IDEA_INITIAL_DIRECTORY) != null
                || "IDEA".equalsIgnoreCase(System.getenv(Env.TERM_PROGRAM))
                || "JetBrains".equalsIgnoreCase(System.getenv(Env.TERMINAL_EMULATOR))
                || System.getProperty(SystemProperty.IDEA_ACTIVE) != null
                || System.getProperty(SystemProperty.IDEA_VERSION) != null;
    }

    public static boolean isGenerateAssertionsEnabled() {
        var systemProperty = System.getProperty(SystemProperty.BOURBON_TEST_GENERATE_ASSERTIONS);
        if (systemProperty != null && !systemProperty.isEmpty()) {
            return parseBoolean(systemProperty);
        }

        var envProperty = System.getenv(BOURBON_GENERATE_ASSERTIONS);
        if (envProperty != null && !envProperty.isEmpty()) {
            return parseBoolean(envProperty);
        }

        return false;
    }

    static boolean parseBoolean(String value) {
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "1", "true", "yes", "on" -> true;
            default -> false;
        };
    }
}
