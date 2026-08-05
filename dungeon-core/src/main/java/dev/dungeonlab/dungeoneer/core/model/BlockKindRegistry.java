package dev.dungeonlab.dungeoneer.core.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Parses and validates {@link BlockKind} strings of the form
 * {@code base} or {@code base[key=value,...]}, and interns kinds to stable
 * {@code short} ids used by chunked blueprint storage. Minecraft
 * namespaced-id style: lowercase [a-z0-9_] tokens, max 64 chars.
 *
 * <p>Interning is single-threaded in practice (one dungeon generates on one
 * thread) but synchronized for safety. Id 0 is reserved for air so unset
 * cells read as air.
 */
public final class BlockKindRegistry {

    private static final int MAX_LEN = 64;
    private static final Map<BlockKind, Short> IDS = new HashMap<>();
    private static final List<BlockKind> BY_ID = new ArrayList<>();

    static {
        intern(new BlockKind("air")); // id 0
    }

    private BlockKindRegistry() {
    }

    public static BlockKind parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("block kind text must not be null");
        }
        String s = text.trim();
        if (s.isEmpty()) {
            throw new IllegalArgumentException("block kind text must not be blank");
        }
        int open = s.indexOf('[');
        if (open < 0) {
            return new BlockKind(requireToken(s, s));
        }
        if (!s.endsWith("]")) {
            throw new IllegalArgumentException("unterminated '[' in block kind: " + text);
        }
        String base = requireToken(s.substring(0, open), text);
        String body = s.substring(open + 1, s.length() - 1).trim();
        if (body.isEmpty()) {
            throw new IllegalArgumentException("empty state list in block kind: " + text);
        }
        Map<String, String> states = new LinkedHashMap<>();
        for (String pair : body.split(",")) {
            int eq = pair.indexOf('=');
            if (eq <= 0 || eq == pair.length() - 1) {
                throw new IllegalArgumentException("malformed state '" + pair + "' in: " + text);
            }
            String key = requireToken(pair.substring(0, eq), text);
            String value = requireToken(pair.substring(eq + 1), text);
            states.put(key, value);
        }
        return new BlockKind(base, states);
    }

    /** Returns a stable id for the kind, assigning a new one on first sight. */
    public static synchronized short intern(BlockKind kind) {
        if (kind == null) {
            throw new IllegalArgumentException("kind must not be null");
        }
        Short existing = IDS.get(kind);
        if (existing != null) {
            return existing;
        }
        if (BY_ID.size() >= Short.MAX_VALUE) {
            throw new IllegalStateException("block kind id space exhausted");
        }
        short id = (short) BY_ID.size();
        BY_ID.add(kind);
        IDS.put(kind, id);
        return id;
    }

    public static synchronized BlockKind kindOf(short id) {
        int index = id & 0xFFFF;
        if (index >= BY_ID.size()) {
            throw new IllegalArgumentException("unknown block kind id: " + id);
        }
        return BY_ID.get(index);
    }

    public static short airId() {
        return 0;
    }

    public static synchronized int size() {
        return BY_ID.size();
    }

    private static String requireToken(String raw, String context) {
        String token = raw.trim().toLowerCase(Locale.ROOT);
        if (token.isEmpty() || token.length() > MAX_LEN) {
            throw new IllegalArgumentException("invalid token length in block kind: " + context);
        }
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_';
            if (!ok) {
                throw new IllegalArgumentException(
                        "illegal character '" + c + "' in block kind: " + context);
            }
        }
        return token;
    }
}
