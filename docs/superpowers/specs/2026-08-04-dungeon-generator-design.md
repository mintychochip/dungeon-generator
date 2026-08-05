# SAO-Style 3D Dungeon Generator — Design Spec

**Date:** 2026-08-04
**Status:** Approved
**Product name:** Dungeoneer (Paper plugin, group `dev.dungeonlab`, package root `dev.dungeonlab.dungeoneer`)

## 1. Goal

A Paper (Minecraft) plugin that procedurally generates 3D dungeons in the style of
Sword Art Online's designed labyrinths: an intentional progression graph
(entrance → branches → miniboss/key rooms → checkpoint → boss) embedded into
large architectural rooms, corridors, and vertical districts — with working
mobs, loot, traps, and locked doors.

## 2. Decisions locked with the user

| Question | Decision |
|---|---|
| Deliverable | Paper plugin, Java (command-driven generation) |
| Trigger | Command: `/dungeon generate [...]` (no worldgen integration) |
| Layout style | Graph-first modular labyrinth: ~70% structured labyrinth, ~20% vertical set-pieces, ~10% organic ruins/cavern variation |
| Content scope | Structure + full content: real spawners, leveled loot, redstone traps, functional keys/locks |
| Scale | Configurable: footprint width/length, floor count, floor height; defaults 256×256, 1 floor, 48 tall; hard caps width/length 512, floors 4, height 64, and total volume ≤ 16,777,216 cells (16M, i.e. 256×256×256) |
| Placement | Command supplies region center (defaults to player position); dungeon carved into a bounded volume starting at a configurable base Y |
| Tilesets | Rooms/corridors/vertical connectors are modular archetype generators on a block grid |

## 3. Architecture

Two Gradle subprojects. **The core must contain zero Bukkit/Paper classes** so the
entire generation pipeline is unit-testable without a server.

```
dungeon-core    pure Java 21 library — graph, layout, blueprint, decoration
dungeon-plugin  Paper adapter — command, threading, block paste, keys/locks
```

### 3.1 Pipeline (each stage a pure function, independently testable)

```
DungeonConfig(seed, size, style)
   → ProgressionGraph            nodes with roles, typed edges (path/loop/shortcut/locked)
   → ArchetypeAssignment         archetype picked per node (role + depth weighted)
   → FloorLayout                 collision-free axis-aligned RoomVolumes per floor
   → ConnectionRouting           corridor & vertical connector routes for every edge
   → BlockBlueprint              server-independent 3D grid of BlockKind
   → DecorationPlan              spawners, chests, traps, locked doors, lights, banners
   → DungeonBlueprint            blueprint + graph + plan; pasteable
   [adapter] ChunkPasteScheduler main-thread bounded batch paste, no async world calls
```

### 3.2 Progression graph

- Spine: `entrance → hub → combat → miniboss → checkpoint → boss`.
- Branches off spine nodes: `treasure`, `cavern`, `puzzle` (puzzle gates a key),
  `secret` rooms hang off corridor edges.
- Miniboss drops the key for the locked edge between checkpoint and boss.
- Controlled loops: up to 2 extra edges among unlocked spine/branch nodes;
  0-1 shortcuts back toward entrance. Loops never bypass locks.
- **Solvability contract:** a stateful BFS from entrance to boss, collecting keys
  from miniboss/puzzle nodes, must always succeed. Enforced by `GraphValidator`
  and asserted in tests.

### 3.3 Archetypes

Role → archetype candidates (weighted):
- combat: `combat_hall`, `arena`, `crypt_hall`
- hub: `hub_hall`
- miniboss: `miniboss_chamber`
- boss: `boss_arena`
- checkpoint: `checkpoint_hall`
- puzzle: `puzzle_hall`
- treasure: `treasure_vault`
- cavern: `cavern_cluster` (organic district, irregular walls)
- secret: `secret_alcove`
- entrance: `entrance_hall`

Each archetype is a procedural room generator emitting `BlueprintCell` writes into
the blueprint for its volume. Room interior height scales with room importance
(depth). Style mix (70/20/10) is enforced at the floor plan level: structured
archetypes dominate node assignment; one cavern district and vertical districts
(stair towers, bridges, drop shafts) are placed per floor where floors > 1 or
the style mix allows.

### 3.4 Spatial placement

- Floor footprint is a `width × length` grid; rooms are axis-aligned volumes with
  a 2-block wall margin; placement retries with jittered sizes until no overlap
  (spatial hash of occupied rects). Vertical shafts (stair towers) are reserved
  columns shared across floors.
- Corridors: grid-aligned L-shaped or straight runs between room door ports,
  3 wide × 4 tall; may include a vertical connector (stairs/ladder) when the
  connected rooms are on different floors.

### 3.5 Blueprint (server-independent)

- Storage is **chunked into 16×16×16 sections**, allocated lazily on first
  write (`HashMap<sectionIndex, Section>`). Each section holds a dense
  `short[]` of interned kind ids plus a `CompoundData[]` overlay. No
  whole-volume dense array is ever allocated, so worst-case configs allocate
  only the sections actually written.
- `DungeonConfig` additionally enforces a hard total-volume cap of
  16,777,216 cells (width × length × floors × floorHeight ≤ 16M), keeping the
  dense footprint of touched sections bounded regardless of the per-axis caps.
- `BlockKind` — string identifier (Minecraft namespaced-id style, e.g.
  `stone_bricks`, `oak_stairs`); `BlockKindRegistry` validates ids and
  parses `name[key=value,...]` block-state suffixes, interning kinds to
  `short` ids via a concurrent registry.
- `BlueprintCell` = `BlockKind` + optional `CompoundData` (spawner type, loot
  tier, banner, lock id). Compound handling stays in core as plain data;
  the adapter interprets it.
- The adapter maps `BlockKind` → `Material`/`BlockData` at paste time. Unknown
  kinds fail loudly at paste, not silently.

### 3.6 Decoration & content

- Spawners: `EntityType` per depth tier (tier 1 zombie/skeleton/spider,
  tier 2 +creeper/cave_spider, tier 3 +blaze/wither_skeleton). Density
  configurable; boss/miniboss rooms use boss-tier spawners.
- Loot chests: three keyed loot tables injected at enable (`loot_tier_1/2/3`)
  from bundled JSON; chest tier by room depth.
- Traps: dispensers-with-arrows on pressure plates (redstone), pit traps with
  lava/sand floor variants; frequency configurable.
- Locked doors: door pair with an `InteractionGuard` — right-click with a key
  item whose `PersistentDataContainer` tag matches the lock id opens it
  permanently; otherwise denied with a message. Key items are named
  `Key of <Room>` with the lock id in PDC.
- Lights & banners: torch/lantern density configurable; boss/miniboss rooms get
  banners.

### 3.7 Threading contract (advisory, mandatory)

- Layout computation + blueprint building run off-thread; they never touch
  Bukkit world/block APIs and use only thread-safe plain data.
- Paste runs on the main thread in bounded batches (default 4096 blocks/tick,
  physics off), scheduled after async chunk pre-loading. Progress messages are
  throttled. No world/block API call ever happens on the generation thread.

### 3.8 Command & config

- `/dungeon generate [--seed N] [--width N] [--length N] [--floors N]
  [--style mixed|structured|cavern] [--here|--at X Y Z]` — validates bounds,
  runs async generation, pastes in batches, reports completion + graph summary.
- `/dungeon info` — describes the last generated dungeon (seed, room/edge
  counts, locked doors, floors).
- `config.yml`: defaults for size caps, batch size, spawner/chest/trap/torch
  densities, style mix weights.

## 4. Testing strategy

- Core unit tests (JUnit 5, no server): graph shape/solvability across seeds,
  room overlap absence, corridor coverage of all graph edges, blueprint
  invariants (bounds, non-empty, kind validity), decoration counts, key/lock
  pairing, deterministic reproducibility per seed.
- Plugin tests: paste batching math, kind→material mapping completeness.
- Live smoke test on a local Paper server: generate via command, walk the
  dungeon, verify doors/keys/spawners/chests function.

## 5. Out of scope (this iteration)

- Natural worldgen spawning, mob AI/behavior tweaks beyond spawners,
  dungeon persistence/regeneration of existing dungeons, GUI editor,
  multi-world management beyond the player's current world.
