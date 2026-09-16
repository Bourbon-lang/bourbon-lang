package org.bourbon.compiler.effects;

@FunctionalInterface
public interface EffectsProvider {
    void provide(EffectRegistry registry);
}
