package org.bourbon.compiler;

import org.bourbon.compiler.effects.Effect;
import org.bourbon.compiler.effects.Effects;
import org.jspecify.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;

@Effect
public final class Sources {

    @Effect.Handler
    public interface Handler {
        void put(Source source);
        @Nullable Source get(String name);
        Stream<Source> all();
    }

    public static void put(Source source) {
        Effects.get(Handler.class).put(source);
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

    public static Sources.Handler of(Sources.Handler sources) {
        var map = sources.all().collect(toMap(Source::name, identity()));
        return new SourcesHandler(map);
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

        @Override
        public Stream<Source> all() {
            return sources.values().stream();
        }
    }
}
