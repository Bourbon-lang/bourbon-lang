package org.bourbon.compiler.testengine;

import org.bourbon.compiler.testengine.output.StackTraceFormatter;
import org.bourbon.compiler.testengine.output.TapTestOutputListener;
import org.bourbon.compiler.testengine.output.TeamcityTestOutputListener;
import org.bourbon.compiler.testengine.scanner.ScannerTestCaseStackTraceFormatter;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;
import org.jspecify.annotations.Nullable;
import org.junit.platform.engine.DiscoverySelector;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.EngineFilter;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.reporting.legacy.xml.LegacyXmlReportGeneratingListener;
import org.junit.platform.reporting.open.xml.OpenTestReportGeneratingListener;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;

import static org.bourbon.compiler.testengine.BourbonEngineTestDescriptor.ENGINE_ID;
import static org.junit.platform.commons.util.StringUtils.isNotBlank;

public class BourbonTestLauncher {
    private static final String ARG_SELECT_UNIQUE_ID = "--select-unique-id";
    private static final String ARG_SELECT_DIRECTORY = "--select-directory";
    private static final String ARG_SELECT_FILE = "--select-file";
    private static final String ARG_REPORTS_DIR = "--reports-dir";
    private static final String ARG_OUTPUT_LONG = "--output";
    private static final String ARG_OUTPUT_SHORT = "-o";
    private static final String XML_OUTPUT_FILE = "XML_OUTPUT_FILE";
    private static final String TEST_PREMATURE_EXIT_FILE = "TEST_PREMATURE_EXIT_FILE";
    private static final String NO_COLOR = "NO_COLOR";

    private static final class Env {
        public static final String JB_SPACE_JOB_ID = "JB_SPACE_JOB_ID";
        public static final String INTELLIJ_IDEA_RUN_TESTS = "INTELLIJ_IDEA_RUN_TESTS";
        public static final String TEAMCITY_VERSION = "TEAMCITY_VERSION";
        public static final String IDEA_INITIAL_DIRECTORY = "IDEA_INITIAL_DIRECTORY";
        public static final String TERM_PROGRAM = "TERM_PROGRAM";
        public static final String TERMINAL_EMULATOR = "TERMINAL_EMULATOR";
    }

    private static final class SystemProperty {
        public static final String IDEA_ACTIVE = "idea.active";
        public static final String IDEA_VERSION = "idea.version";
    }

    static void main(String... args) {
        var configuration = Configuration.parse(args);

        var request = LauncherDiscoveryRequestBuilder.request()
                .filters(EngineFilter.includeEngines(ENGINE_ID))
                .selectors(List.copyOf(configuration.selectors()));

        var reportsDir = configuration.reportsDir();
        if (reportsDir != null) {
            request.configurationParameter("junit.platform.reporting.open.xml.output.dir", reportsDir.toString());
        }

        var summaryListener = new SummaryGeneratingListener();
        var execution = request.forExecution().listeners(
                configuration.outputFormat(),
                summaryListener);

        if (reportsDir != null) {
            execution.listeners(
                    new LegacyXmlReportGeneratingListener(reportsDir, new PrintWriter(System.err)),
                    new OpenTestReportGeneratingListener()
            );
        }

        var launcher = LauncherFactory.create();
        launcher.execute(execution.build());


        var bazelXmlOutputFile = configuration.bazelXmlOutputFile();
        if (bazelXmlOutputFile != null && reportsDir != null) {
            writeBazelXmlReport(reportsDir, bazelXmlOutputFile);
        }

        if (configuration.launcherSentinelFile() != null) {
            try {
                Files.deleteIfExists(configuration.launcherSentinelFile());
            } catch (IOException e) {
                // Failed to delete sentinel file
            }
        }

        var summary = summaryListener.getSummary();
        var hasFailures = summary.getTotalFailureCount() > 0;
        summary.printTo(new PrintWriter(System.out));

        if (hasFailures) {
            System.exit(1);
        }

    }

    private static void writeBazelXmlReport(Path reportsDir, Path outputFile) {
        try {
            List<Path> testReports = new ArrayList<>();
            try (var files = Files.list(reportsDir)) {
                testReports = files
                        .filter(Files::isRegularFile)
                        .filter(BourbonTestLauncher::isLegacyJunitTestXML)
                        .toList();
            }

            if (testReports.isEmpty()) return;

            if (testReports.size() == 1) {
                Files.copy(testReports.getFirst(), outputFile, StandardCopyOption.REPLACE_EXISTING);
                return;
            }

            try (var writer = Files.newBufferedWriter(outputFile)) {
                writer.write("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
                writer.write("<testsuites>\n");
                for (Path testReport : testReports) {
                    try (var lines = Files.lines(testReport, StandardCharsets.UTF_8)) {
                        var it = lines.iterator();
                        while (it.hasNext()) {
                            var line = it.next();
                            if (line.strip().matches("^<\\?xml[^>]*\\?>$")) {
                                break;
                            }
                        }

                        while (it.hasNext()) {
                            var line = it.next();
                            writer.write(line);
                            writer.newLine();
                        }
                    }
                }
                writer.write("</testsuites>\n");
            }
        } catch (IOException e) {
            System.err.println("Warning: failed to write Bazel XML test report: " + e.getMessage());
        }
    }

    private static boolean isLegacyJunitTestXML(Path f) {
        var name = f.getFileName().toString();
        return name.startsWith("TEST-") && name.endsWith(".xml");
    }

    record Configuration(TestExecutionListener outputFormat, List<DiscoverySelector> selectors,
                         @Nullable Path reportsDir, @Nullable Path bazelXmlOutputFile,
                         @Nullable Path launcherSentinelFile) {

        static Configuration parse(String... args) {
            String outputFormat = null;
            Path reportsDir = null;

            var noColor = isNotBlank(System.getenv(NO_COLOR));
            var selectors = new ArrayList<DiscoverySelector>(args.length / 2);

            var it = Arrays.asList(args).iterator();
            while (it.hasNext()) {
                var arg = it.next();

                if (arg.equals(NO_COLOR)) {
                    noColor = true;
                    continue;
                }

                var value = checkOptionArgument(ARG_SELECT_UNIQUE_ID, arg, it);
                if (value != null) {
                    selectors.add(DiscoverySelectors.selectUniqueId(value));
                    continue;
                }
                value = checkOptionArgument(ARG_SELECT_DIRECTORY, arg, it);
                if (value != null) {
                    selectors.add(DiscoverySelectors.selectDirectory(value));
                    continue;
                }
                value = checkOptionArgument(ARG_SELECT_FILE, arg, it);
                if (value != null) {
                    selectors.add(DiscoverySelectors.selectFile(value));
                    continue;
                }

                value = checkOptionArgument(ARG_REPORTS_DIR, arg, it);
                if (value != null) {
                    reportsDir = Path.of(value);
                    continue;
                }

                value = checkOptionArgument(ARG_OUTPUT_LONG, ARG_OUTPUT_SHORT, arg, it);
                if (value != null) {
                    outputFormat = value;
                }
            }

            if (selectors.isEmpty()) {
                selectors.add(DiscoverySelectors.selectDirectory("."));
            }

            if (reportsDir == null) {
                String bazelXml = System.getenv(XML_OUTPUT_FILE);
                if (bazelXml != null) {
                    Path bazelXmlPath = Path.of(bazelXml);
                    reportsDir = bazelXmlPath.getParent();
                }
            }

            // 2. Check if Bazel/Aspect gave us an explicit destination file path
            var bazelXmlOutputFileValue = System.getenv(XML_OUTPUT_FILE);
            var bazelXmlOutputFile = isNotBlank(bazelXmlOutputFileValue) ? Path.of(bazelXmlOutputFileValue) : null;
            if (bazelXmlOutputFile != null) {
                reportsDir = bazelXmlOutputFile.getParent();
            }

            var outputListener = consoleOutputListener(outputFormat, noColor);

            var prematureExitFile = System.getenv(TEST_PREMATURE_EXIT_FILE);
            var launcherSentinelFile = prematureExitFile != null ? Path.of(prematureExitFile) : null;

            return new Configuration(outputListener, List.copyOf(selectors), reportsDir, bazelXmlOutputFile, launcherSentinelFile);
        }

        private static TestExecutionListener consoleOutputListener(@Nullable String value, boolean noColor) {
            var console = System.console();
            boolean isTerminal = console != null && console.isTerminal();
            var printWriter = isTerminal ? console.writer() : new PrintWriter(System.out, true, StandardCharsets.UTF_8);

            var stackTraceFormatter = createStackTraceFormatter();
            if (isTeamCityOrIdeaEnvironment()) {
                return teamCityTestOutputListener(printWriter, stackTraceFormatter);
            }

            return switch (toLowerCase(value)) {
                case null -> new TapTestOutputListener(consoleTerminal(isTerminal, noColor), stackTraceFormatter);
                case "tap" -> new TapTestOutputListener(consoleTerminal(isTerminal, noColor), stackTraceFormatter);
                case "teamcity" -> teamCityTestOutputListener(printWriter, stackTraceFormatter);
                //case "json" -> new JsonTestOutputListener(printWriter);
                default -> {
                    panic("Unknown output format: %s%n", toLowerCase(value));
                    throw new UnsupportedOperationException("Unknown output format: " + toLowerCase(value));
                }
            };
        }

        private static TeamcityTestOutputListener teamCityTestOutputListener(PrintWriter printWriter, StackTraceFormatter stackTraceFormatter) {
            return new TeamcityTestOutputListener(printWriter, stackTraceFormatter);
        }

        private static StackTraceFormatter createStackTraceFormatter() {
            return new ScannerTestCaseStackTraceFormatter();
        }

        private static boolean isTeamCityOrIdeaEnvironment() {
            return System.getenv(Env.TEAMCITY_VERSION) != null
                    || System.getenv(Env.INTELLIJ_IDEA_RUN_TESTS) != null
                    || System.getenv(Env.IDEA_INITIAL_DIRECTORY) != null
                    || "IDEA".equalsIgnoreCase(System.getenv(Env.TERM_PROGRAM))
                    || "JetBrains".equalsIgnoreCase(System.getenv(Env.TERMINAL_EMULATOR))
                    || System.getProperty(SystemProperty.IDEA_ACTIVE) != null
                    || System.getProperty(SystemProperty.IDEA_VERSION) != null;
        }

        @Override
        public @Nullable Path reportsDir() {
            return reportsDir == null
                    ? bazelXmlOutputDir()
                    : reportsDir.toAbsolutePath();
        }

        public @Nullable Path bazelXmlOutputDir() {
            return bazelXmlOutputFile == null ? null : bazelXmlOutputFile.getParent().toAbsolutePath();
        }
    }

    private static @Nullable String toLowerCase(@Nullable String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    private static @Nullable String checkOptionArgument(String selectorArgument, String arg, Iterator<String> it) {
        return checkOptionArgument(selectorArgument, null, arg, it);
    }

    private static @Nullable String checkOptionArgument(String longArgument, @Nullable String shortArgument,
                                                        String arg, Iterator<String> it) {
        if (longArgument.equals(arg) || Objects.equals(shortArgument, arg)) {
            if (!it.hasNext()) {
                panic("Expected '%s' argument%n", longArgument);
            }
            var value = it.next();
            if (value.startsWith("-")) {
                panic("Expected '%s' argument%n", longArgument);
            }
            return value;
        } else if (arg.startsWith(longArgument + "=")) {
            var value = arg.substring(longArgument.length() + 1);
            if (value.isBlank() || value.startsWith("-")) {
                panic("Expected '%s' argument%n", longArgument);
            }
            return value;
        } else if (shortArgument != null && arg.startsWith(shortArgument) && arg.length() > shortArgument.length()) {
            var value = arg.substring(shortArgument.length());
            if (value.isBlank() || value.startsWith("-")) {
                panic("Expected '%s' argument%n", longArgument);
            }
            return value;
        }
        return null;
    }

    private static Terminal consoleTerminal(boolean tty, boolean noColor) {
        try {
            return TerminalBuilder.builder()
                    .color(!noColor)
                    .dumb(!tty)
                    .build();
        } catch (IOException e) {
            panic("Failed to instantiate terminal: %s%n", e.getMessage());
            throw new RuntimeException(e);
        }
    }

    private static void panic(String format, Object... values) {
        System.err.printf(format, values);
        System.exit(1);
    }
}
