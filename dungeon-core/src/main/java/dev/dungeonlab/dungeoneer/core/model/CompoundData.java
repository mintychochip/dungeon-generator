package dev.dungeonlab.dungeoneer.core.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Immutable string->string data attached to a blueprint cell (spawner entity,
 * loot tier, banner pattern, lock id, ...). Plain data; the paste adapter
 * interprets it.
 */
public final class CompoundData {

    public static final CompoundData EMPTY = new CompoundData(Map.of());

    private final Map<String, String> values;

    private CompoundData(Map<String, String> values) {
        this.values = values;
    }

    public static CompoundData of(String... keyValues) {
        if (keyValues.length % 2 != 0) {
            throw new IllegalArgumentException("CompoundData.of requires key/value pairs");
        }
        Map<String, String> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put(keyValues[i], keyValues[i + 1]);
        }
        return new CompoundData(Map.copyOf(map));
    }

    public CompoundData with(String key, String value) {
        Map<String, String> copy = new LinkedHashMap<>(values);
        copy.put(key, value);
        return new CompoundData(Map.copyOf(copy));
    }

    public boolean has(String key) {
        return values.containsKey(key);
    }

    public String get(String key) {
        return values.get(key);
    }

    public String getOrDefault(String key, String fallback) {
        return values.getOrDefault(key, fallback);
    }

    public int getInt(String key) {
        String v = values.get(key);
        if (v == null) {
            throw new IllegalArgumentException("no such compound key: " + key);
        }
        return Integer.parseInt(v);
    }

    public Map<String, String> asMap() {
        return values;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof CompoundData other && values.equals(other.values);
    }

    @Override
    public int hashCode() {
        return Objects.hash(values);
    }

    @Override
    public String toString() {
        return values.toString();
    }
}
