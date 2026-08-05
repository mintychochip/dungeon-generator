package dev.dungeonlab.dungeoneer.core.model;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * A server-independent 3D grid of blocks. Storage is chunked into
 * {@code SECTION}^3 sections allocated lazily on first write, so a sparse
 * dungeon never allocates a dense whole-volume array. Kind ids come from
 * {@link BlockKindRegistry#intern(BlockKind)}; id 0 is air, so unwritten
 * cells read as air. Compound data is stored only where set.
 *
 * <p>This class is not thread-safe; generate one dungeon on one thread.
 */
public final class Blueprint {

    public static final int SECTION = 16;
    private static final int SECTION_CELLS = SECTION * SECTION * SECTION;

    private final int width;
    private final int height;
    private final int length;
    private final Map<Long, Section> sections = new HashMap<>();
    private int nonAir;

    public Blueprint(int width, int height, int length) {
        if (width <= 0 || height <= 0 || length <= 0) {
            throw new IllegalArgumentException(
                    "blueprint dimensions must be positive: " + width + "x" + height + "x" + length);
        }
        this.width = width;
        this.height = height;
        this.length = length;
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    public int length() {
        return length;
    }

    public int nonAirCount() {
        return nonAir;
    }

    public int sectionCount() {
        return sections.size();
    }

    public void set(int x, int y, int z, BlockKind kind) {
        set(x, y, z, kind, null);
    }

    public void set(int x, int y, int z, BlockKind kind, CompoundData data) {
        Objects.requireNonNull(kind, "kind");
        checkBounds(x, y, z);
        short id = BlockKindRegistry.intern(kind);
        boolean wasAir = isAirInternal(x, y, z);
        boolean nowAir = id == BlockKindRegistry.airId();
        Section section = sectionForWrite(x, y, z);
        int index = localIndex(x, y, z);
        section.kinds[index] = id;
        section.setData(index, data);
        if (wasAir && !nowAir) nonAir++;
        else if (!wasAir && nowAir) nonAir--;
    }

    public boolean isAir(int x, int y, int z) {
        checkBounds(x, y, z);
        return isAirInternal(x, y, z);
    }

    public BlueprintCell cell(int x, int y, int z) {
        checkBounds(x, y, z);
        Section section = sectionForRead(x, y, z);
        if (section == null) {
            return new BlueprintCell(BlockKindRegistry.kindOf(BlockKindRegistry.airId()));
        }
        int index = localIndex(x, y, z);
        short id = section.kinds[index];
        if (id == BlockKindRegistry.airId()) {
            return new BlueprintCell(BlockKindRegistry.kindOf(id));
        }
        return new BlueprintCell(BlockKindRegistry.kindOf(id), section.getData(index));
    }

    /** Visits every non-air cell in a deterministic order. */
    public void forEachNonAir(CellVisitor visitor) {
        // Sort section keys so iteration order is stable across runs.
        TreeMap<Long, Section> ordered = new TreeMap<>(sections);
        for (Map.Entry<Long, Section> entry : ordered.entrySet()) {
            long key = entry.getKey();
            Section section = entry.getValue();
            int sx = (int) (key & 0xFFFF);
            int sy = (int) ((key >>> 16) & 0xFFFF);
            int sz = (int) ((key >>> 32) & 0xFFFF);
            int baseX = sx * SECTION, baseY = sy * SECTION, baseZ = sz * SECTION;
            for (int lz = 0; lz < SECTION; lz++) {
                for (int ly = 0; ly < SECTION; ly++) {
                    for (int lx = 0; lx < SECTION; lx++) {
                        int index = (lz * SECTION + ly) * SECTION + lx;
                        short id = section.kinds[index];
                        if (id == BlockKindRegistry.airId()) continue;
                        int gx = baseX + lx, gy = baseY + ly, gz = baseZ + lz;
                        if (gx >= width || gy >= height || gz >= length) continue;
                        visitor.visit(gx, gy, gz,
                                new BlueprintCell(BlockKindRegistry.kindOf(id), section.getData(index)));
                    }
                }
            }
        }
    }

    /** Deterministic hash of all non-air content, order-independent of section creation. */
    public long contentHash() {
        long h = 1469598103934665603L; // FNV-1a 64
        final long[] acc = {h};
        forEachNonAir((x, y, z, cell) -> {
            long v = acc[0];
            v ^= x; v *= 1099511628211L;
            v ^= y; v *= 1099511628211L;
            v ^= z; v *= 1099511628211L;
            String s = cell.kind().asString();
            for (int i = 0; i < s.length(); i++) {
                v ^= s.charAt(i);
                v *= 1099511628211L;
            }
            if (cell.data() != null) {
                String d = cell.data().toString();
                for (int i = 0; i < d.length(); i++) {
                    v ^= d.charAt(i);
                    v *= 1099511628211L;
                }
            }
            acc[0] = v;
        });
        return acc[0];
    }

    @FunctionalInterface
    public interface CellVisitor {
        void visit(int x, int y, int z, BlueprintCell cell);
    }

    private boolean isAirInternal(int x, int y, int z) {
        Section section = sectionForRead(x, y, z);
        if (section == null) return true;
        return section.kinds[localIndex(x, y, z)] == BlockKindRegistry.airId();
    }

    private Section sectionForWrite(int x, int y, int z) {
        long key = sectionKey(x, y, z);
        return sections.computeIfAbsent(key, k -> new Section());
    }

    private Section sectionForRead(int x, int y, int z) {
        return sections.get(sectionKey(x, y, z));
    }

    private static long sectionKey(int x, int y, int z) {
        long sx = x / SECTION, sy = y / SECTION, sz = z / SECTION;
        return (sx & 0xFFFF) | ((sy & 0xFFFF) << 16) | ((sz & 0xFFFF) << 32);
    }

    private static int localIndex(int x, int y, int z) {
        int lx = x % SECTION, ly = y % SECTION, lz = z % SECTION;
        return (lz * SECTION + ly) * SECTION + lx;
    }

    private void checkBounds(int x, int y, int z) {
        if (x < 0 || x >= width || y < 0 || y >= height || z < 0 || z >= length) {
            throw new IndexOutOfBoundsException(
                    "(" + x + "," + y + "," + z + ") outside " + width + "x" + height + "x" + length);
        }
    }

    private static final class Section {
        final short[] kinds = new short[SECTION_CELLS];
        CompoundData[] data; // lazy: allocated only when compound data is written

        void setData(int index, CompoundData value) {
            if (value == null) {
                if (data != null) data[index] = null;
                return;
            }
            if (data == null) data = new CompoundData[SECTION_CELLS];
            data[index] = value;
        }

        CompoundData getData(int index) {
            return data == null ? null : data[index];
        }
    }
}
