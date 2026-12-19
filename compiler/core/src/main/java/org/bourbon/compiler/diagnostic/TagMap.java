package org.bourbon.compiler.diagnostic;

import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import static java.util.Map.Entry.comparingByKey;

/// Map of type safe key-value pairs.
///
/// Type of the value.
public class TagMap {

    /// Type of the key
    public record Tag<T>(String name, Class<T> type) {
        public static final Tag<String> message = Tag.of("message", String.class);
        public static final Tag<Throwable> cause = Tag.of("cause", Throwable.class);

        public static <T> Tag<T> of(String tag, Class<T> type) {
            return new Tag<>(tag, type);
        }

        public static <T> String format(Tag<?> tag, T value) {
            return "%s=%s".formatted(tag.name(), value);
        }
    }

    private final Map<Tag<?>, Object> map;

    public TagMap() {
        this.map = new HashMap<>();
    }

    public TagMap(int initialCapacity) {
        this.map = new HashMap<>(initialCapacity);
    }

    public TagMap(int initialCapacity, float loadFactor) {
        this.map = new HashMap<>(initialCapacity, loadFactor);
    }

    private TagMap(Map<Tag<?>, Object> map) {
        this.map = map;
    }

    public <T> boolean put(Tag<T> key, T value) {
        return map.put(key, value) == null;
    }

    public <T> @Nullable T get(Tag<T> key) {
        var object = map.get(key);
        return object == null ? null : key.type.cast(object);
    }

    public TagMap freeze() {
        return new TagMap(Map.copyOf(map));
    }

    public void forEach(BiConsumer<Tag<?>, Object> action) {
        map.entrySet().stream()
                .sorted(comparingByKey(Comparator.comparing(Tag::name)))
                .forEach(e -> action.accept(e.getKey(), e.getValue()));
    }

    public boolean isEmpty() {
        return this.map.isEmpty();
    }

    public String toString() {
        return map.entrySet().stream()
                .map(e -> Tag.format(e.getKey(), e.getValue()))
                .collect(Collectors.joining(" "));
    }
}
