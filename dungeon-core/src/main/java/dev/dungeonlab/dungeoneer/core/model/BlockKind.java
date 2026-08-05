package dev.dungeonlab.dungeoneer.core.model;

import java.util.Map;
import java.util.Objects;

/**
 * Server-independent block identifier: a base id plus an optional immutable
 * block-state map. Never references Bukkit; the paste adapter maps this to
 * {@code Material}/{@code BlockData} at world-write time.
 */
public record BlockKind(String base, Map<String, String> states) {

    public BlockKind {
        base = Objects.requireNonNull(base, "base");
        states = states == null || states.isEmpty()
                ? Map.of()
                : Map.copyOf(states);
    }

    public BlockKind(String base) {
        this(base, Map.of());
    }

    public boolean hasStates() {
        return !states.isEmpty();
    }

    /** Canonical {@code base[k=v,...]} string; states sorted by key. */
    public String asString() {
        if (states.isEmpty()) {
            return base;
        }
        StringBuilder sb = new StringBuilder(base).append('[');
        boolean first = true;
        for (Map.Entry<String, String> e : new java.util.TreeMap<>(states).entrySet()) {
            if (!first) sb.append(',');
            sb.append(e.getKey()).append('=').append(e.getValue());
            first = false;
        }
        return sb.append(']').toString();
    }

    @Override
    public String toString() {
        return asString();
    }
}
