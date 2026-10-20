package org.bourbon.compiler.testengine.scanner;

import org.bourbon.compiler.Token;
import org.bourbon.compiler.diagnostic.Finding;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Gatherer;

public class TestCaseAssertionGenerator {

    public static String generateAssertions(List<Actual> actuals) {
        var generator = new TestCaseAssertionGenerator();
        return actuals.stream()
                .gather(generator.gatherAssertions())
                .collect(Collectors.joining("\n"));
    }

    private Gatherer<Actual, ?, String> gatherAssertions() {
        var findingGenerator = new TestCaseFindingGenerator();
        class State {
            int line = 1;
            TestCaseTokenGenerator cluster = new TestCaseTokenGenerator();

            boolean flushCluster(Gatherer.Downstream<? super String> downstream) {
                if (cluster.isEmpty()) return true;

                var it = cluster.generate().iterator();
                cluster = new TestCaseTokenGenerator();
                while (it.hasNext()) {
                    if (!downstream.push(it.next())) return false;
                }

                downstream.push("");
                return true;
            }

            boolean advanceToLine(int targetLine, Gatherer.Downstream<? super String> downstream) {
                if (line < targetLine) {
                    if (!flushCluster(downstream)) return false;
                    while (line < targetLine) {
                        if (!downstream.push("---")) return false;
                        line++;
                    }
                }
                return true;
            }

            boolean onToken(Token token, Gatherer.Downstream<? super String> downstream) {
                if (!cluster.canAccept(token) && !flushCluster(downstream)) return false;
                cluster.add(token);
                return true;
            }

            boolean onFinding(Finding finding, Gatherer.Downstream<? super String> downstream) {
                if (!flushCluster(downstream)) return false;
                return downstream.push(findingGenerator.apply(finding));
            }
        }

        return Gatherer.ofSequential(
                State::new,
                Gatherer.Integrator.ofGreedy((state, actual, downstream) -> {
                    if (!state.advanceToLine(actual.line(), downstream)) return false;

                    return switch (actual) {
                        case Actual.ActualToken(var token) -> state.onToken(token, downstream);
                        case Actual.ActualFinding(var finding) -> state.onFinding(finding, downstream);
                    };
                }),

                (state, downstream) -> {
                    if (!downstream.isRejecting()) state.flushCluster(downstream);
                }
        );
    }
}