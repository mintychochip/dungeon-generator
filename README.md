# Dungeoneer

Dungeoneer is a Paper plugin that generates deterministic, graph-first 3D dungeons. Dungeon definitions are authored semantically in JSON, compiled by a Rust CLI during the Gradle build, and interpreted by the Java plugin at runtime.

## Architecture

```text
dungeon-plugin/src/main/resources/dungeons-src/*.json
        │
        │ Gradle task: cargo run --locked --release
        ▼
dungeon-compiler (Rust) ── validate + normalize ──> *.dspec
        │                                             bundled under /dungeons/
        ▼
SpecLoader → ExplicitGraphBuilder / procedural generator
        ▼
FloorPlanner → ConnectorRouter → BlueprintBuilder → DecorationPlanner
        ▼
async generation → preflight → bounded main-thread Paper paste
```

The Rust compiler validates schema, graph references, key/lock pairing, connectivity, key-aware solvability, bounds, and identifiers against the shared root `vocab.json`. It does not place geometry. Java validates the compiled spec again at load time, rejects unsupported vocabulary IDs before generation, and re-checks the same solvability contract before any world mutation.

The canonical `.dspec` always carries one complete `config` block; the authoring-only `layout` shorthand is folded in and never serialized. `seed` is a signed 64-bit integer end to end. Source definitions remain under `dungeons-src/`; only canonical specs are bundled under `dungeons/` in the jar.

The existing procedural pipeline remains available. Explicit JSON definitions replace only the progression graph and authored room content; room placement, routing, block construction, and runtime content application are reused. Room style (`structured`/`vertical`/`cavern` weights) and authored node `archetype` values select the room profile that tile placement must satisfy.

## Build requirements

- Java 25
- Gradle wrapper (`./gradlew`)
- Rust/cargo 1.97 or compatible stable Rust (build-time only; Rust is not required on the Paper server)

Build and test everything:

```bash
cargo test --manifest-path dungeon-compiler/Cargo.toml
./gradlew clean build
```

`dungeon-plugin:processResources` invokes the Rust compiler through the in-repo Gradle plugin (with `--locked`, so the checked-in `Cargo.lock` is authoritative). The jar contains only canonical specs under `dungeons/`; source definitions remain under `dungeons-src/` in the repository.

## Commands

```text
/dungeon generate [width] [length] [floors] [seed]
/dungeon load <name>
/dungeon info
```

`/dungeon load tower_of_trials` loads `dungeons/tower_of_trials.dspec` from the plugin jar. Tab completion discovers all bundled `.dspec` resources. One dungeon may be generating or pasting at a time; a second request is rejected without starting work, and plugin disable cancels any in-flight paste.

## Definition modes

### Parameter mode

Uses the normal procedural generator with explicit configuration and graph tuning:

```json
{
  "spec": 1,
  "mode": "parameter",
  "config": {
    "seed": 42,
    "width": 256,
    "length": 256,
    "floors": 1,
    "floorHeight": 48,
    "style": { "structured": 0.7, "vertical": 0.2, "cavern": 0.1 }
  },
  "tuning": { "nodeBudget": 12, "maxLoops": 2, "maxShortcuts": 1 }
}
```

`nodeBudget` may be `0` to retain footprint-derived sizing, or `8..24`. `maxLoops` is `0..2`; `maxShortcuts` is `0..1`. `style` weights now drive the archetype selection for flexible rooms, and the selected archetype constrains which tiles may be placed. Content defaults remain role/depth-driven by the existing decoration planner; density knobs are not silently accepted.

### Explicit mode

Declares rooms and connections without coordinates. Java computes collision-free room placement (respecting each role/archetype's compatible tiles) and corridor routes:

```json
{
  "spec": 1,
  "mode": "explicit",
  "layout": { "floors": 1, "floorHeight": 48, "width": 192, "length": 192 },
  "nodes": [
    { "id": 0, "role": "entrance", "floor": 0, "archetype": "entrance_hall" },
    { "id": 1, "role": "hub", "floor": 0 },
    { "id": 2, "role": "miniboss", "floor": 0, "keyId": "key_miniboss" },
    { "id": 3, "role": "boss", "floor": 0, "archetype": "boss_arena" }
  ],
  "edges": [
    { "from": 0, "to": 1, "type": "path" },
    { "from": 1, "to": 2, "type": "path" },
    { "from": 2, "to": 3, "type": "locked", "requiredKey": "key_miniboss" }
  ],
  "content": {
    "rooms": {
      "2": {
        "spawners": [{ "entity": "wither_skeleton", "count": 2 }],
        "chests": [{ "lootTable": "dungeoneer/boss" }]
      }
    }
  }
}
```

Node IDs are dense (`0..n-1`). An optional `archetype` on a node is validated against the shared vocabulary and must be supported by a tile of the configured tileset for that role. Explicit content replaces generated content of the same type in that room; unspecified room/type content retains the role default. The graph must have exactly one entrance and boss; every locked edge must have a key-producing node that is reachable before its lock. Both the Rust compiler and the Java `GraphValidator` enforce physical reachability and key-aware solvability; an unsolvable graph is rejected before any world mutation.

## Verification status

Automated verification is complete:

- Rust compiler: 28 tests pass (schema, mode rules, signed-seed bounds, connectivity, key-aware solvability, normalization determinism).
- Java core and plugin suites pass (106 tests, including graph invariants, the constrained archetype catalog, canonical loader contracts, and lifecycle serialization).
- Compiled parameter and explicit specs generate deterministic non-empty blueprints.
- The final jar contains `dungeons/classic_param.dspec`, `dungeons/tower_of_trials.dspec`, and `vocab.json`; raw `dungeons-src` files are excluded.

A live Paper-server walkthrough has **not** been run yet. The remaining integration check is:

```bash
./gradlew dungeon-plugin:runServer
```

Then execute `/dungeon load tower_of_trials`, walk entrance → miniboss → boss, verify the key/locked door, inspect the authored spawners/chest, and trigger a trap.
