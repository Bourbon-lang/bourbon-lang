package org.bourbon.compiler.effects.compiler;

import org.bourbon.compiler.effects.Effect;
import org.bourbon.compiler.effects.Effects;

@Effect
public final class CompilerOptions {
    private CompilerOptions() {
        throw new IllegalStateException("Do not instantiate!");
    }

    @Effect.Handler
    public interface Handler {
        boolean stackTraceEnabled();
    }

    public static boolean stackTraceEnabled() {
        return Effects.get(CompilerOptions.Handler.class).stackTraceEnabled();
    }
}
