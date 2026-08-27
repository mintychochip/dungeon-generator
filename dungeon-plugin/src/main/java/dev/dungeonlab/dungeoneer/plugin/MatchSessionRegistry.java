package dev.dungeonlab.dungeoneer.plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class MatchSessionRegistry {
    private final Map<UUID, Entry> sessions = new HashMap<>();

    public synchronized void register(MatchSession session) {
        sessions.put(session.matchId(), new Entry(session, null));
    }

    public synchronized boolean attachJob(UUID matchId, DungeonPasteJob job) {
        Entry entry = sessions.get(matchId);
        if (entry == null) {
            job.cancel();
            return false;
        }
        sessions.put(matchId, new Entry(entry.session(), job));
        return true;
    }

    public synchronized Optional<MatchSession> byMatch(UUID matchId) {
        return Optional.ofNullable(sessions.get(matchId)).map(Entry::session);
    }

    public synchronized boolean remove(UUID matchId) {
        Entry entry = sessions.remove(matchId);
        if (entry == null) return false;
        if (entry.job() != null) entry.job().cancel();
        return true;
    }

    public synchronized int removePlayer(UUID playerId) {
        int removed = 0;
        var iterator = sessions.entrySet().iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next().getValue();
            if (!entry.session().playerIds().contains(playerId)) continue;
            if (entry.job() != null) entry.job().cancel();
            iterator.remove();
            removed++;
        }
        return removed;
    }

    public synchronized int clear() {
        int removed = sessions.size();
        sessions.values().stream().map(Entry::job).filter(java.util.Objects::nonNull).forEach(DungeonPasteJob::cancel);
        sessions.clear();
        return removed;
    }

    public synchronized int size() {
        return sessions.size();
    }

    private record Entry(MatchSession session, DungeonPasteJob job) { }
}
