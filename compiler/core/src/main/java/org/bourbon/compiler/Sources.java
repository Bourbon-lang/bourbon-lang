package org.bourbon.compiler;

import org.bourbon.compiler.effects.Effect;
import org.bourbon.compiler.effects.Effects;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Effect
public final class Sources {

    @Effect.Handler
    public interface Handler {
        void put(Source source);
        @Nullable Source get(String name);
    }

    public static @Nullable Source get(String sourceName) {
        return Effects.get(Sources.Handler.class).get(sourceName);
    }

    public static Source require(String sourceName) {
        var source = Effects.get(Handler.class).get(sourceName);
        if (source == null) {
            throw new SourceNotFoundException(sourceName);
        }
        return source;
    }

    public static final class SourceNotFoundException extends RuntimeException {
        public SourceNotFoundException(String sourceName) {
            super("Source not found: " + sourceName);
        }
    }

    public static Sources.Handler of(Source source) {
        return new SourcesHandler(Map.of(source.name(), source));
    }

    public static Sources.Handler of() {
        return new SourcesHandler();
    }

    private record SourcesHandler(Map<String, Source> sources) implements Sources.Handler {
        public SourcesHandler() {
            this(new ConcurrentHashMap<>());
        }

        @Override
        public void put(Source source) {
            sources.put(source.name(), source);
        }

        @Override
        public @Nullable Source get(String name) {
            return sources.get(name);
        }
    }
}
