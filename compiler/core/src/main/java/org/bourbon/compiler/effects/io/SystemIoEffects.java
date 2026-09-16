package org.bourbon.compiler.effects.io;

import org.bourbon.compiler.effects.EffectRegistry;
import org.bourbon.compiler.effects.EffectsProvider;

public class SystemIoEffects implements EffectsProvider {
    @Override
    public void provide(EffectRegistry registry) {
        registry.register(Stdout.Handler.class, Stdout::system);
        registry.register(Stderr.Handler.class, Stderr::system);
    }
}
