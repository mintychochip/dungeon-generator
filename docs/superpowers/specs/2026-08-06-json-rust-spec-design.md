# JSON-Defined Dungeons → Rust Compiler → Plugin Runtime — Design Spec

**Date:** 2026-08-06
**Status:** Draft
**Product name:** Dungeoneer (Paper plugin, group `dev.dungeonlab`, package root `dev.dungeonlab.dungeoneer`)

## 0. Status of the current plugin (baseline, verified)

Dungeoneer is implemented and unit-tested through all pipeline stages. **Live integration on a Paper server is unverified** — the plan's Task 15 (runServer smoke test) has not been run. This refactor ships that smoke test as part of its own verification.

- `dungeon-core`: pure Java 21, zero Bukkit imports. Stages: `DungeonConfig` (validated, caps 64–512 / 1–4 floors / 16–64 height / ≤16M cells) → `ProgressionGraphGenerator` (spine entrance→hub→combat→miniboss→checkpoint→boss, branches, ≤2 loops, ≤1 shortcut, miniboss keys LOCKED edge to boss, puzzle keys treasure lock; `GraphValidator` enforces stateful-BFS solvability) → `ArchetypeAssigner` (role → weighted candidates, style-mix aware) → `FloorPlanner` (collision-free axis-aligned `RoomVolume`s, margin 3, shaft columns reserved) → `ConnectorRouter` (L/straight corridors 3×4, shaft-chained vertical connectors) → `BlueprintBuilder` (chunked 16³ lazy sections, draw order corridors→shells→shafts→door openings) → `DecorationPlanner` (spawners depth-tiered, loot chests tiered, traps, lights, banners, locked doors with key ids).
- `dungeon-plugin`: **adapter + runtime logic only** (not zero logic). Command surface, async generation off-thread, main-thread bounded batch paste (2048 blocks/tick, physics off), `BlockKindMapper` (kind → Material/BlockData, fails loud on unknown), spawner/chest/trap/banner writers, PDC-key `KeyItemFactory` + `LockedDoorListener`, `DungeonRegistry` per-world latest dungeon.
- 11 commits; worktree clean. Tests: core (graph solvability across seeds, no-overlap layout, routing coverage, blueprint invariants, determinism) and plugin (parser, batching math, mapper completeness).

## 1. Goal

Refactor Dungeoneer so dungeons can be **defined semantically in JSON** — a dungeon definition's *parameters*, authored declaratively, are consumed by a **Rust compiler** at build time, and the compiled output is **interpreted by the plugin at runtime** to generate and paste the dungeon.

The pipeline becomes:

```
dungeon-plugin/src/main/resources/dungeons-src/*.json  authored definitions (resources)
   │ Rust compiler CLI (invoked by a custom Gradle plugin, build-time)
   ▼
*.dspec                   canonical normalized spec (JSON)
   │ Java adapter (SpecLoader / ExplicitGraphBuilder / ContentSpecAdapter)
   ▼
existing pipeline stages (placement / routing / build / decoration) → DungeonSpec
   ▼
dungeon-plugin paste + content application (existing runtime)
```

"Interpreted at runtime" means the compiled canonical spec is data that drives the existing pure pipeline — **no bytecode/IR interpreter, no native library, no runtime Rust toolchain**. The Rust compiler is a **build-time** tool; servers never run Rust.

## 2. Locked decisions

| Question | Decision |
|---|---|
| What the Rust compiler produces | A **validated, normalized canonical spec** (`.dspec`) that the plugin consumes as data |
| How much the JSON defines | **Hybrid**: full explicit dungeon definitions OR parameters for procedural generation; compiler detects mode |
| Where JSON lives / when compiler runs | **JSON in resources; Rust runs as a CLI invoked by a Gradle plugin** (build-time; specs bundled in jar) |
| Explicit-mode layout detail | **Declarative rooms + connections** (id, role, floor, archetype, depth; named edges, types, locks/keys). No exact coordinates — layout stays procedural |
| Plugin runtime surface | **New `/dungeon load <name>`** for compiled specs; existing `/dungeon generate`, `/dungeon info` unchanged |
| Runtime "interpreter" scope | **Spec drives existing stages** — a thin adapter maps canonical spec data into the existing internal objects; no new engine |
| Toolchain | Rust 1.97 present on the build machine; `cargo` is a **build-time** dependency |

## 3. Architecture

Three build units, each independently testable:

```
dungeon-plugin/src/main/resources/dungeons-src/  JSON dungeon definitions (resource source set)
dungeon-compiler/    Rust crate — validate + normalize JSON → canonical spec
dungeon-core/        Java — existing pipeline + new compiled-spec adapter
dungeon-plugin/      Paper adapter — /dungeon load <name>, paste, content
buildSrc/            custom Gradle plugin: cargo-run task wired into processResources
```

No Bukkit/Paper classes ever enter `dungeon-core` or `dungeon-compiler`.

## 4. The Rust compiler (`dungeon-compiler`)

A Rust CLI binary. Input: one or more `*.json` dungeon definitions. Output: one canonical `*.dspec` per input, written alongside (or to `-o`).

**Responsibilities**

- **Schema validation** — strict parse of the JSON surface (rooms, edges, content, config); type errors rejected with source-span messages.
- **Semantic validation** — duplicate/dangling ids, unknown archetypes/roles/edge types/block ids, style weights summing to 1.0, edge cycles, lock/key reference integrity, node role↔keyId legality (only miniboss/puzzle produce keys; only LOCKED edges carry `requiredKey`).
- **Normalization** — apply defaults, resolve references, emit a canonical spec with every field explicit.
- **Determinism** — same input ⇒ byte-identical output.
- **Unit tests via `cargo test`** — schema rejection, semantic rejection, normalization, mode detection, determinism.

**Boundary — NOT responsible**

- No geometry: no coordinates, no placement, no corridor routing (declarative rooms+connections; layout stays procedural in Java).
- No content generation — content is authored in explicit mode, defaulted in parameter mode, generated by the existing Java `DecorationPlanner` in both.
- Nothing Bukkit/Paper.

### 4.1 Shared vocabulary and drift (advisory incorporated)

Rust cannot reliably validate *unknown archetypes/blocks* against Java enums by itself — enum values live in Java and would drift from Rust's copies. Fix:

- A **single checked-in `vocab.json`** is the authoritative source for: block base ids (from `BlockKinds.all()` + `BlockKindRegistry`), archetype ids, roles, edge types, decoration types, style categories.
- The Rust compiler validates JSON identifiers **against `vocab.json`**.
- A new Java `Vocabulary` class loads the **same `vocab.json`** at runtime and **rejects unsupported IDs at load** — Rust is the first gate, Java the backstop. Runtime rejection is mandatory, not optional.

## 5. The canonical spec (`.dspec`)

Versioned JSON (`"spec": 1`). Two modes, encoded at the top level, detected by the compiler:

### 5.1 Parameter mode — procedural generation

Normalized `DungeonConfig` + tuning:

```json
{
  "spec": 1, "mode": "parameter",
  "config": { "seed": 0, "width": 256, "length": 256, "floors": 1,
              "floorHeight": 48,
              "style": { "structured": 0.7, "vertical": 0.2, "cavern": 0.1 } },
  "tuning": { "nodeBudget": 12, "maxLoops": 2, "maxShortcuts": 1 }
}
```

`tuning` maps to **real, existing generator behavior**:
- `nodeBudget` — already a `ProgressionGraphGenerator` constructor parameter (today derived from footprint in `DungeonGenerator.nodeBudget`; in parameter mode the spec may override it).
- `maxLoops` (0–2) and `maxShortcuts` (0–1) — currently internal constants (`addLoops` allows up to 2, `addShortcut` up to 1); this refactor promotes them to constructor parameters so the JSON is meaningful.

Feeds the **existing full pipeline** (graph → archetype → layout → route → build → decorate).

> **Honesty note (what is NOT in parameter mode):** content composition (spawner entities/counts, chest tiers, trap frequency, light density) is driven by role + depth in `DecorationPlanner` (combat→skeleton+zombie, boss→wither_skeleton+blaze+enderman) and is **not density-configurable** today. Density knobs are deliberately **out of scope** — the compiler REJECTS unknown tuning fields rather than silently accepting dead ones (via the shared `vocab.json` schema).

### 5.2 Explicit mode — authored graph + content

```json
{
  "spec": 1, "mode": "explicit",
  "layout": { "floors": 1, "floorHeight": 48, "width": 192, "length": 192 },
  "nodes": [
    { "id": 0, "role": "entrance", "floor": 0 },
    { "id": 1, "role": "hub", "floor": 0 },
    { "id": 2, "role": "miniboss", "floor": 0, "keyId": "key_miniboss" },
    { "id": 3, "role": "boss", "floor": 0 }
  ],
  "edges": [
    { "from": 0, "to": 1, "type": "path" },
    { "from": 1, "to": 2, "type": "path" },
    { "from": 2, "to": 3, "type": "locked", "requiredKey": "key_miniboss" }
  ],
  "content": {
    "rooms": {
      "2": { "spawners": [{ "entity": "wither_skeleton", "count": 2 }],
             "chests": [{ "lootTable": "dungeoneer/boss" }] }
    }
  }
}
```

- `nodes`: id, role, floor, optional keyId; optional archetype and depth (else derived deterministically from role/floor by the Java pipeline).
- `edges`: from, to, type (`path`/`loop`/`shortcut`/`locked`), requiredKey for LOCKED.
- `content`: explicit spawners/chests/traps/locks/keys per room id; **optional** — where absent, default density content is generated by the existing `DecorationPlanner` (`addRoomContent` role/depth logic). Authored content overrides defaults per placement.
- Layout fields optional; defaults from config.

## 6. Runtime (Java) changes — `dungeon-core`

New `compiled` package (pure, zero Bukkit):

- `SpecLoader` — reads a canonical `.dspec` (classpath resource bundled in jar), parses + validates version, returns `LoadedSpec` (parameter or explicit). Rejects malformed/unsupported content via `Vocabulary`.
- `ExplicitGraphBuilder` — maps authored nodes/edges into `ProgressionGraph` (GraphNode/GraphEdge with Role/EdgeType). **Runs `GraphValidator.validateOrThrow`** — authored dungeons inherit the same stateful-BFS solvability / key-lock contract as procedural dungeons for free.
- `ContentSpecAdapter` — maps authored content into `DecorationEntry`/`DecorationPlan` entries; merges with procedural defaults where unspecified; validates every referenced block id against `BlockKindRegistry` + `Vocabulary`.
- `Vocabulary` — loads `vocab.json`, exposes accepted block ids / archetypes / roles / edge types / decoration types; runtime rejection backstop.
- `DungeonGenerator` gains an entry point: `generate(LoadedSpec)` — parameter mode routes to the existing pipeline; explicit mode substitutes the graph (and merges content) before the existing placement/routing/build/decorate stages. **No existing stage is rewritten.**

## 7. Runtime (Java) changes — `dungeon-plugin`

- New command subcommand: `/dungeon load <name>` — resolves a compiled `.dspec` from the jar by name, runs `DungeonGenerator.generate(LoadedSpec)`, pastes via existing `BlueprintPaster` in bounded batches, applies content via existing `DungeonContentApplier`. Reports graph summary on completion.
- `PluginSettings` unchanged; `DungeonCommandParser` unchanged; existing `generate`/`info` untouched.

## 8. Gradle integration

- New `buildSrc` plugin (or convention) exposing a task that shells the Rust CLI: `cargo run --release -- <defs-dir> -o <specs-dir>`.
- Wired into `dungeon-plugin` `processResources` so compiled `.dspec` files are bundled in the jar.
- `./gradlew build` now requires `cargo` (documented build-time dependency; Rust 1.97 present). Rust unit tests are bound as a Gradle task (`cargo test`) and/or run standalone.

## 9. Security & robustness

- Spec files are trusted build-time artifacts (authored in-repo, validated by the compiler, bundled in jar) — but runtime still treats them as hostile input: `SpecLoader` rejects unknown version/fields, `Vocabulary` rejects unsupported ids, `BlockKindMapper` fails loud at paste on any unmapped kind (existing behavior).
- No reflection, no dynamic class loading, no `eval` — data only.

## 10. Testing strategy

| Layer | Tests |
|---|---|
| Rust (`cargo test`) | schema reject (bad types, missing fields), semantic reject (duplicate/dangling ids, unknown archetype/role/edge/block ids vs vocab, style sums, lock/key refs), normalization (defaults resolved, canonical), mode detection, determinism (same input ⇒ same output) |
| Java core | `SpecLoader` parse + reject (unknown version, malformed, unsupported ids); `ExplicitGraphBuilder` → `ProgressionGraph` solvability via `GraphValidator`; `ContentSpecAdapter` merge + rejection; determinism for explicit specs; **full pipeline invariant suite for explicit specs** (placement no-overlap, routing coverage, blueprint bounds) |
| Java plugin | `/dungeon load <name>` parsing; load flow integration (parse → generate → paste → content) with mocks; mapper rejects ids not in vocab |
| Live smoke | **Task 15 runServer**: `/dungeon load <sample>` walkthrough — spawn, walk entrance→boss, key on locked door, inspect spawner/chest, trigger a trap. Closes the baseline integration gap |

## 11. Out of scope (this iteration)

- Bytecode/IR interpreter; native `.so`/JNI; runtime Rust toolchain on servers.
- Authored exact coordinates (declarative only).
- GUI editor, multi-world management, persistence/regeneration of existing dungeons.
- Changing the existing procedural generation behavior (parameter mode passes through untouched).
