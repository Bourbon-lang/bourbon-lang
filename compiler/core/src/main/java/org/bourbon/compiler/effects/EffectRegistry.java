package org.bourbon.compiler.effects;

import java.util.function.Supplier;

public interface EffectRegistry {
    <H> void register(Class<H> handlerType, Supplier<H> supplier);
}
