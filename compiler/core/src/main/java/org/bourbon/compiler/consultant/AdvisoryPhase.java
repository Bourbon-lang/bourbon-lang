package org.bourbon.compiler.consultant;

import org.bourbon.compiler.advisory.Advisory;
import org.bourbon.compiler.diagnostic.Finding;
import org.bourbon.compiler.effects.Effect;

import java.util.List;
import java.util.function.Consumer;

/// Phase in the {@link Consultant} that consumes {@link Finding Findings}
/// from the findings pool, submitting consumed findings as advisories.
///
/// It takes a list of findings as an input and returns list of findings not consumed.
/// No stage of the advisory phase is guaranteed to consume all findings.
///
/// It is responsibility of the Consultant to make sure all findings are consumed
/// before it completes the
@Effect.Performs({Advisory.class})
public interface AdvisoryPhase extends Consumer<List<Finding>> {

}
