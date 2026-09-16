package org.bourbon.compiler.effects;

import org.jspecify.annotations.Nullable;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

final class EffectContext implements EffectRegistry {
    private static final ScopedValue<Map<Class<?>, Object>> ACTIVE_HANDLERS = ScopedValue.newInstance();
    private static EffectContext INSTANCE = loadAmbientcontext();

    private static EffectContext loadAmbientcontext() {
        var context = new EffectContext();
        ServiceLoader.load(EffectsProvider.class).forEach(provider -> provider.provide(context));
        return context;
    }


    private final Map<Class<?>, MemoizedSupplier<?>> ambientEffects = new ConcurrentHashMap<>();

    static <H> H get(Class<H> handlerType) {
        if (ACTIVE_HANDLERS.isBound()) {
            Map<Class<?>, Object> handlers = ACTIVE_HANDLERS.get();
            Object handler = handlers.get(handlerType);

            if (handler != null) {
                return handlerType.cast(handler);
            }
        }

        return INSTANCE.getEffectHandler(handlerType);
    }

    private <H> H getEffectHandler(Class<H> handlerType) {
        var handler = ambientEffects.get(handlerType);
        if (handler != null) {
            return handlerType.cast(handler.get());
        }

        throw new IllegalStateException("No handler for " + handlerType);
    }

    static ScopedValue.Carrier with(Map<Class<?>, Object> handlers) {
        Map<Class<?>, Object> mergedHandlers = new LinkedHashMap<>();
        if (ACTIVE_HANDLERS.isBound()) {
            mergedHandlers.putAll(ACTIVE_HANDLERS.get());
        }
        mergedHandlers.putAll(handlers);
        Map<Class<?>, Object> deterministicMap = Collections.unmodifiableMap(mergedHandlers);

        return ScopedValue.where(ACTIVE_HANDLERS, deterministicMap);
    }

    @Override
    public <H> void register(Class<H> handlerType, Supplier<H> supplier) {
        ambientEffects.put(handlerType, new MemoizedSupplier<>(supplier));
    }

    private static final class MemoizedSupplier<T> implements Supplier<T> {
        private final Supplier<T> supplier;
        private volatile @Nullable T value = null;
        public MemoizedSupplier(Supplier<T> supplier) {
            this.supplier = Objects.requireNonNull(supplier);
        }

        @Override
        public T get() {
            var result = value;
            if (result == null) {
                synchronized (this) {
                    result = value;
                    if (result == null) {
                        value = result = supplier.get();
                    }
                }
            }
            return result;
        }
    }
}
