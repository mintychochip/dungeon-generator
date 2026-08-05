package dev.dungeonlab.dungeoneer.core.decoration;

import java.util.List;
import java.util.Objects;

/** Immutable placements produced by the pure generator and consumed by adapters. */
public final class DecorationPlan {

    private final List<DecorationEntry> entries;

    public DecorationPlan(List<DecorationEntry> entries) {
        this.entries = List.copyOf(entries);
    }

    public List<DecorationEntry> entries() {
        return entries;
    }

    public List<DecorationEntry> ofType(DecorationType type) {
        return entries.stream().filter(entry -> entry.type() == type).toList();
    }

    public long count(DecorationType type) {
        return entries.stream().filter(entry -> entry.type() == type).count();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof DecorationPlan plan && entries.equals(plan.entries);
    }

    @Override
    public int hashCode() {
        return Objects.hash(entries);
    }
}
