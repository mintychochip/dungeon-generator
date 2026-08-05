# SAO-Style 3D Dungeon Generator — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps are checkbox (`- [ ]`) tracked.

**Goal:** Build a Paper plugin ("Dungeoneer") whose server-independent core generates
SAO-style progression-graph dungeons and pastes them into the world in bounded
main-thread batches.

**Architecture:** Two Gradle modules — `dungeon-core` (pure Java 21, zero Bukkit
classes: graph → archetypes → spatial layout → routing → BlockKind blueprint →
decoration plan) and `dungeon-plugin` (Paper adapter: command, async generation,
batched main-thread paste, spawners/loot/traps/keys).

**Tech Stack:** Java 21 toolchain, Gradle 9.6.1, Paper API `1.21.11-R0.1-SNAPSHOT`
(verify resolution; fall back to nearest resolvable), JUnit 5, shadowJar, run-paper.

**Spec:** `docs/superpowers/specs/2026-08-04-dungeon-generator-design.md`

## Global Constraints

- Core module MUST NOT import any `org.bukkit`/`io.papermc` class. `BlockKind`
  is a string identifier; Material mapping lives only in the plugin adapter.
- Layout computation is pure + thread-safe data only; world/block APIs are touched
  only on the main thread during paste, in batches of ≤ `paste-batch-size` blocks/tick.
- Every graph produced MUST be solvable (stateful BFS collecting keys reaches boss).
- Deterministic per seed: same config+seed ⇒ identical blueprint.
- Caps: width/length ≤ 512 (≥ 64), floors 1..4, floor height 16..64, and
  total volume ≤ 16,777,216 cells (16M) — the volume cap limits the per-axis
  caps so no dense whole-volume array is ever needed. Defaults 256/256/1/48.
- Style mix default 70% structured / 20% vertical / 10% cavern, configurable.
- Commits: one logical unit per commit, tests travel with their feature.

## File Map

```
settings.gradle.kts, build.gradle.kts, gradle.properties, .gitignore, README.md
dungeon-core/build.gradle.kts
dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/
  model/{BlockKind,BlockKindRegistry,CompoundData,BlueprintCell,Blueprint,
         DungeonConfig,StyleMix,DungeonSpec}.java
  graph/{Role,EdgeType,GraphNode,GraphEdge,ProgressionGraph,
         ProgressionGraphGenerator,GraphValidator}.java
  archetype/{Archetype,ArchetypeAssigner}.java
  spatial/{Rect,RoomVolume,FloorPlan,FloorPlanner,SpatialGrid}.java
  route/{DoorPort,Corridor,VerticalConnector,ConnectorRouter}.java
  build/{RoomBuilder,ConnectorBuilder,BlueprintBuilder}.java
  decorate/{DecorationPlan,SpawnerPlacer,ChestPlacer,TrapPlacer,
            LightPlacer,LockPlacer}.java
  DungeonGenerator.java
dungeon-core/src/test/java/... (mirror packages)
dungeon-plugin/build.gradle.kts
dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/
  DungeoneerPlugin.java
  config/DungeoneerConfig.java
  command/DungeonCommand.java
  paste/{BlueprintPaster,ChunkPreloader,GenerationTask}.java
  adapt/{BlockKindMapper,SpawnerWriter,ChestWriter,TrapWriter,
         BannerWriter}.java
  lock/{KeyItemFactory,LockedDoorListener}.java
  registry/DungeonRegistry.java
dungeon-plugin/src/main/resources/{plugin.yml,config.yml,loot/loot_tier_1..3.json}
dungeon-plugin/src/test/java/... (mapper completeness, batching math)
```

## Tasks

### Task 1 — Gradle scaffold (commit: scaffold)
Create wrapper (9.6.1), settings, root build (java toolchain 21, UTF-8),
core build (junit5 only), plugin build (paper repo, compileOnly paper-api,
shadow, run-paper), `.gitignore`. Acceptance: `./gradlew build` green;
paper-api coordinate resolves (pins the version claim).

### Task 2 — Core model (commit: feat core model)
`BlockKind` (id + optional state map), `BlockKindRegistry` (parse
`name[k=v,...]`, validation, intern to `short` ids via concurrent registry),
`CompoundData` (immutable string→string map), `BlueprintCell`, `Blueprint`
(chunked 16×16×16 sections allocated lazily; dense whole-volume arrays are
forbidden), `DungeonConfig` + `StyleMix` (validated caps incl. 16M cell cap).
Tests: registry parsing/errors/interning, blueprint set/get/bounds/lazy
sections, config cap validation incl. volume-cap interaction.

### Task 3 — Progression graph (commit: feat progression graph)
`Role`, `EdgeType` (PATH/LOOP/SHORTCUT/LOCKED), nodes, edges, generator
(spine entrance→hub→combat→miniboss→checkpoint→boss; treasure/cavern/puzzle
branches; secrets on edges; miniboss keys the LOCKED edge to boss; ≤2 loops),
`GraphValidator` (unique entrance/boss, connectivity, key sources precede
locks, solvability BFS with key state). Tests: validity+solvability across
200 seeds; determinism; lock ordering.

### Task 4 — Archetype assignment (commit: feat archetypes)
`Archetype` enum + `ArchetypeAssigner` (role→weighted candidates, depth bias,
style-mix aware, deterministic). Tests: only legal role→archetype pairs,
determinism, style weights shift distribution.

### Task 5 — Spatial placement (commit: feat spatial planner)
`Rect`, `RoomVolume` (rect + floor level + interior height), `SpatialGrid`
(occupancy), `FloorPlanner` (place all nodes per floor with margins, jittered
retry, vertical shaft columns when floors > 1). Tests: no overlaps, all nodes
placed, inside footprint, deterministic.

### Task 6 — Connector routing (commit: feat routing)
`DoorPort` on room borders, `Corridor` (L/straight cell runs 3×4),
`VerticalConnector` (stair/ladder column between floors), `ConnectorRouter`
(routes every graph edge, including inter-floor). Tests: every edge routed;
route endpoints match ports; cells within footprint.

### Task 7 — Blueprint build (commit: feat blueprint builder)
`RoomBuilder` (per archetype: floor/walls/ceiling/door openings/pillars/
platforms for vertical rooms), `ConnectorBuilder` (corridor shells),
`BlueprintBuilder` (assembles everything into one `Blueprint` with origin).
Tests: non-empty, within bounds, door openings present, seed determinism
(blueprint content hash equal).

### Task 8 — Decoration plan (commit: feat decoration)
`DecorationPlan` (typed placement list), placers for spawners (depth tiers),
chests (loot tiers), traps (pressure-plate/arrow + pit variants), lights,
`LockPlacer` (door cells + key ids; every lock has matching key source).
Tests: density config honored, key/lock pairing complete, boss room has
boss-tier spawner + chest.

### Task 9 — Generator facade (commit: feat generator facade)
`DungeonGenerator.generate(DungeonConfig) → DungeonSpec` (blueprint + graph +
decoration + meta); config validation (caps). Tests: end-to-end determinism
over 50 seeds, caps reject out-of-range input, full pipeline invariant suite
(solvability after placement).

### Task 10 — Plugin scaffold (commit: feat plugin scaffold)
plugin.yml (api-version, commands), config.yml defaults, `DungeoneerPlugin`
(config load, loot table registration hook), `DungeoneerConfig` typed wrapper.
Acceptance: build green; `run-paper` can download a server (version pinned).

### Task 11 — Block mapping (commit: feat block mapping)
`BlockKindMapper`: every core kind → `Material` + state string → `BlockData`.
Tests (paper-api on test classpath, no server): 100% coverage of registry
kinds, parseable BlockData.

### Task 12 — Threading & paste (commit: feat paste pipeline)
`GenerationTask` (async gen via Paper async scheduler, then chunk preload,
then main-thread paste), `BlueprintPaster` (bounded batches, physics off,
progress messages), `ChunkPreloader` (async chunk access only). Unit tests:
batching math only. Thread-contract comment headers.

### Task 13 — Commands (commit: feat commands)
`DungeonCommand`: `generate [--seed --width --length --floors --style
--here/--at]`, `info`; validation messages; `DungeonRegistry` keeps last
dungeon per world. Tab completion.

### Task 14 — Content wiring (commit: feat content wiring)
`SpawnerWriter`, `ChestWriter` (+ bundled loot JSON registration at enable),
`TrapWriter`, `BannerWriter`, `KeyItemFactory` (PDC key id), `LockedDoorListener`
(interact guard; matching key unlocks permanently). Listener tests where
feasible without server; rest verified in smoke test.

### Task 15 — Live smoke test (commit: docs+fixes from smoke)
`./gradlew dungeon-plugin:runServer`, accept EULA, op tester, generate a
dungeon, walk entrance→boss, use key on locked door, break/inspect spawner &
chest, trigger a trap. Capture log + screenshot evidence; fix anything broken.

### Task 16 — README & polish (commit: docs readme)
README: install, commands, config reference, architecture diagram, seed
gallery note. Final `./gradlew build` + full test suite green.
