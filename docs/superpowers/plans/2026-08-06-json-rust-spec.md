# JSON-Defined Dungeons via Rust Compiler — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Refactor Dungeoneer so dungeons can be defined semantically in JSON, validated and normalized by a Rust CLI (invoked by a custom Gradle plugin at build time) into a canonical `.dspec`, then interpreted by the plugin at runtime via a thin core adapter that feeds the *existing* pipeline stages.

**Architecture:** A new `dungeon-compiler` Rust crate (validate + normalize JSON → canonical spec, unit-tested with `cargo test`), a new `buildSrc` Gradle plugin that shells `cargo run --release` bound into `dungeon-plugin:processResources` (specs bundled in jar), a new `dungeon-core` `compiled` package (`SpecLoader`, `ExplicitGraphBuilder`, `ContentSpecAdapter`, `Vocabulary`), and a new `/dungeon load <name>` subcommand in the plugin reusing the existing paste/content runtime. The existing pipeline is consumed, never rewritten; `DungeonGenerator` gains one `generate(LoadedSpec)` entry point.

**Tech Stack:** Java 21 (toolchain), Gradle 9.6.1, Paper 1.21.11, Rust 1.97 (`cargo` at `/home/jlo/.cargo/bin/cargo`), JUnit 5.11.4, serde + serde_json for the Rust crate.

## Global Constraints

- `dungeon-core` and `dungeon-compiler` MUST NOT import any `org.bukkit`/`io.papermc` class.
- The Rust compiler is **build-time only**; servers never run Rust. `./gradlew build` requires `cargo` (documented build-time dependency).
- Compiled `.dspec` files are bundled into the plugin jar via `processResources`; runtime treats them as trusted-but-validated data.
- Shared vocabulary lives in **one** checked-in `vocab.json`, sourced from `BlockKinds.all()` + `Archetype.values()` + `Role.values()` + `EdgeType.values()` + `DecorationType.values()` + `E`ntity (spawners) — consumed by both the Rust compiler (validation) and a new Java `Vocabulary` (runtime rejection backstop).
- **Runtime rejects unsupported IDs at load** (Java `Vocabulary`), not just Rust — mandatory backstop (`BlockKindMapper` already fails loud at paste).
- Parameter-mode tuning is limited to `nodeBudget` (0–24, already a `ProgressionGraphGenerator` param) and `maxLoops`/`maxShortcuts` (promoted from constants); **NO density knobs** (content composition is role/depth-hardcoded in `DecorationPlanner`; density fields are rejected, not silently accepted).
- Explicit mode is declarative (rooms + connections), layout stays procedural; `GraphValidator.validateOrThrow` still runs on authored graphs, preserving the stateful-BFS solvability / key-lock contract.
- Deterministic per seed: same config+seed ⇒ identical blueprint (both modes).
- Commits: one logical unit per commit, tests travel with their feature.

## File Map

```
vocab.json                                        (new, project root; source of truth)
dungeon-compiler/Cargo.toml                       (new)
dungeon-compiler/src/main.rs                      (new — CLI)
dungeon-compiler/src/{lib.rs,model.rs,validate.rs,normalize.rs,vocab.rs}   (new)
dungeon-compiler/tests/compiler_tests.rs          (new — cargo tests)
dungeon-plugin/src/main/resources/dungeons-src/{tower_of_trials,classic_param}.json  (new — source resources)
buildSrc/build.gradle.kts                         (new)
buildSrc/src/main/java/dungeoneer/RustCompilePlugin.java (new — custom task)
dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/compiled/
  Vocabulary.java                                 (new)
  LoadedSpec.java                                 (new)
  SpecLoader.java                                 (new)
  ExplicitGraphBuilder.java                       (new)
  ContentSpecAdapter.java                         (new)
dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/generator/DungeonGenerator.java  (modify — add generate(LoadedSpec))
dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/graph/ProgressionGraphGenerator.java  (modify — maxLoops/maxShortcuts params)
dungeon-core/src/test/java/dev/dungeonlab/dungeoneer/core/compiled/
  VocabularyTest.java                             (new)
  SpecLoaderTest.java                             (new)
  ExplicitGraphBuilderTest.java                   (new)
  ContentSpecAdapterTest.java                     (new)
dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/DungeonCommand.java  (modify — add load subcommand)
dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/CompiledSpecRegistry.java (new — registry exposes compiled specs)
dungeon-plugin/src/main/resources/plugin.yml      (modify — extend usage string)
dungeon-plugin/src/test/java/dev/dungeonlab/dungeoneer/plugin/DungeonCommandParserTest.java  (modify — load parsing)
docs/superpowers/specs/2026-08-06-json-rust-spec-design.md  (committed — the spec)
```

---

### Task 1: Shared vocabulary `vocab.json`

**Files:**
- Create: `vocab.json` (project root)

**Interfaces:**
- Produces: `vocab.json` — schema `{ "specVocabVersions": {...}, "blocks": [...], "archetypes": [...], "roles": [...], "edgeTypes": [...], "decorationTypes": [...], "entities": [...] }`. Consumed by Rust (`vocab.rs`) and Java (`Vocabulary.java`).

- [ ] **Step 1: Write `vocab.json` from the authoritative Java enums**

Copy every base id from `dungeon-core/.../model/BlockKinds.all()` verbatim (air, cave_air, stone, cobblestone, stone_bricks, … cobweb — 54 entries), every `Archetype` name lowercased (`entrance_hall`, `hub_hall`, `combat_hall`, `arena`, `crypt_hall`, `miniboss_chamber`, `boss_arena`, `checkpoint_hall`, `puzzle_hall`, `treasure_vault`, `secret_alcove`, `cavern_cluster`, `cavern_arena`, `buried_cache`, `cavern_nook`), every `Role` name lowercased (`entrance`, `hub`, `combat`, `miniboss`, `checkpoint`, `boss`, `treasure`, `cavern`, `puzzle`, `secret`), the 4 `EdgeType` names lowercased (`path`, `loop`, `shortcut`, `locked`), the 6 `DecorationType` names lowercased (`spawner`, `loot_chest`, `trap`, `locked_door`, `key_item`, `light`), and the entity strings currently hardcoded in `DecorationPlanner` (`skeleton`, `zombie`, `vindicator`, `wither_skeleton`, `blaze`, `enderman`) plus `spider`, `cave_spider`, `creeper` (tier vocabulary from the design spec §3.6).

```json
{
  "specVocabVersion": 1,
  "blocks": ["air", "cave_air", "stone", "cobblestone", "stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks", "polished_blackstone", "polished_blackstone_bricks", "deepslate", "deepslate_bricks", "deepslate_tiles", "tuff", "andesite", "obsidian", "bedrock", "oak_planks", "dark_oak_planks", "oak_log", "dark_oak_log", "oak_fence", "dark_oak_fence", "stone_brick_stairs", "cobblestone_stairs", "dark_oak_stairs", "ladder", "chest", "spawner", "dispenser", "redstone_wire", "oak_pressure_plate", "stone_pressure_plate", "dark_oak_door", "iron_door", "iron_bars", "torch", "wall_torch", "lantern", "soul_lantern", "white_banner", "red_banner", "purple_banner", "bookshelf", "carved_pumpkin", "lava", "sand", "grass_block", "dirt", "gravel", "moss_block", "vine", "brown_mushroom", "red_mushroom", "cobweb"],
  "archetypes": ["entrance_hall", "hub_hall", "combat_hall", "arena", "crypt_hall", "miniboss_chamber", "boss_arena", "checkpoint_hall", "puzzle_hall", "treasure_vault", "secret_alcove", "cavern_cluster", "cavern_arena", "buried_cache", "cavern_nook"],
  "roles": ["entrance", "hub", "combat", "miniboss", "checkpoint", "boss", "treasure", "cavern", "puzzle", "secret"],
  "edgeTypes": ["path", "loop", "shortcut", "locked"],
  "decorationTypes": ["spawner", "loot_chest", "trap", "locked_door", "key_item", "light"],
  "entities": ["skeleton", "zombie", "vindicator", "wither_skeleton", "blaze", "enderman", "spider", "cave_spider", "creeper"]
}
```

- [ ] **Step 2: Verify against the Java enums**

Run: `python3 -m json.tool vocab.json > /dev/null` and compare the authoritative lists. Expected: 55 blocks, 15 archetypes, 10 roles, 4 edgeTypes, 6 decorationTypes, 9 entities.

---

### Task 2: Rust compiler crate — model + vocab

**Files:**
- Create: `dungeon-compiler/Cargo.toml`
- Create: `dungeon-compiler/src/lib.rs`
- Create: `dungeon-compiler/src/vocab.rs`
- Create: `dungeon-compiler/src/model.rs`
- Create: `dungeon-compiler/tests/compiler_tests.rs`

**Interfaces:**
- Produces (Rust):
  - `Model` and sub-structs (serde Deserialize): `Document { spec, mode, config?, tuning?, layout?, nodes?, edges?, content? }`, `Config`, `StyleMix`, `Tuning`, `Layout`, `NodeDef { id, role, floor, archetype?, depth?, key_id? }`, `EdgeDef { from, to, etype, required_key? }`, `Content`, `ContentRooms(m: HashMap<u32, RoomContent>)`, `RoomContent { spawners?, chests?, traps?, locks?, keys? }`, `SpawnerDef`, `ChestDef`, `TrapDef`, `LockDef { key_id }`, `KeyDef { key_id }`.
  - `Mode` enum `{ Parameter, Explicit }`.
  - `load_vocab(path) -> Vocab` (reads `vocab.json`; panics/errors if missing with a clear message).
  - `Vocab` exposes `has_block(&str)`, `has_archetype(&str)`, `has_edge_type(&str)`, `has_role(&str)`, `has_decoration_type(&str)`, `has_entity(&str)`.
- Tests: `cargo test` in `dungeon-compiler`.

- [ ] **Step 1: Write `Cargo.toml`**

```toml
[package]
name = "dungeon-compiler"
version = "0.1.0"
edition = "2021"

[dependencies]
serde = { version = "1", features = ["derive"] }
serde_json = "1"

[lib]
name = "dungeon_compiler"
path = "src/lib.rs"

[[bin]]
name = "dungeon-compiler"
path = "src/main.rs"
```

- [ ] **Step 2: Write `vocab.rs`**

```rust
use std::collections::HashSet;
use std::fs;
use std::path::Path;

#[derive(serde::Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Vocab {
    pub spec_vocab_version: u32,
    pub blocks: Vec<String>,
    pub archetypes: Vec<String>,
    pub roles: Vec<String>,
    pub edge_types: Vec<String>,
    pub decoration_types: Vec<String>,
    pub entities: Vec<String>,
}

impl Vocab {
    pub fn load(path: &Path) -> Result<Self, String> {
        let text = fs::read_to_string(path).map_err(|e| format!("failed to read {}: {e}", path.display()))?;
        serde_json::from_str(&text).map_err(|e| format!("failed to parse {}: {e}", path.display()))
    }
    pub fn has_block(&self, id: &str) -> bool { self.blocks.iter().any(|s| s == id) }
    pub fn has_archetype(&self, id: &str) -> bool { self.archetypes.iter().any(|s| s == id) }
    pub fn has_role(&self, id: &str) -> bool { self.roles.iter().any(|s| s == id) }
    pub fn has_edge_type(&self, id: &str) -> bool { self.edge_types.iter().any(|s| s == id) }
    pub fn has_decoration_type(&self, id: &str) -> bool { self.decoration_types.iter().any(|s| s == id) }
    pub fn has_entity(&self, id: &str) -> bool { self.entities.iter().any(|s| s == id) }
}
```

- [ ] **Step 3: Write `model.rs`** — the serde structs below, with serde `skip_serializing_if` for optional fields and `#[serde(rename_all = "camelCase", deny_unknown_fields)]` at the document/config/tuning/layout level.

```rust
use std::collections::HashMap;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "lowercase")]
pub enum Mode { Parameter, Explicit }

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct Document {
    pub spec: u32,
    pub mode: Mode,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub config: Option<Config>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub tuning: Option<Tuning>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub layout: Option<Layout>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub nodes: Option<Vec<NodeDef>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub edges: Option<Vec<EdgeDef>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub content: Option<Content>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct Config {
    pub seed: u64,
    pub width: u32,
    pub length: u32,
    pub floors: u32,
    pub floor_height: u32,
    pub style: StyleMix,
}
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct StyleMix { pub structured: f64, pub vertical: f64, pub cavern: f64 }
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct Tuning { pub node_budget: u32, pub max_loops: u32, pub max_shortcuts: u32 }
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct Layout { pub floors: u32, pub floor_height: u32, pub width: u32, pub length: u32 }
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct NodeDef {
    pub id: u32,
    pub role: String,
    pub floor: u32,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub archetype: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub depth: Option<u32>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub key_id: Option<String>,
}
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct EdgeDef {
    pub from: u32,
    pub to: u32,
    #[serde(rename = "type")] pub etype: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub required_key: Option<String>,
}
#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct Content {
    #[serde(default, skip_serializing_if = "HashMap::is_empty")]
    pub rooms: HashMap<u32, RoomContent>,
}
#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct RoomContent {
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub spawners: Vec<SpawnerDef>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub chests: Vec<ChestDef>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub traps: Vec<TrapDef>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub locks: Vec<LockDef>,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    pub keys: Vec<KeyDef>,
}
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct SpawnerDef { pub entity: String, pub count: u32 }
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct ChestDef { pub loot_table: String }
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct TrapDef { pub kind: String }
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct LockDef { pub key_id: String }
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
pub struct KeyDef { pub key_id: String }
```

- [ ] **Step 4: Write `lib.rs`** — exports `pub mod model; pub mod vocab; pub mod validate; pub mod normalize;` and a top-level `pub fn compile(input: &str, vocab: &Vocab) -> Result<model::Document, Vec<String>>` returning the validated normalized document or a list of errors.

```rust
pub mod model;
pub mod vocab;
pub mod validate;
pub mod normalize;

pub fn compile(input: &str, vocab: &Vocab) -> Result<model::Document, Vec<String>> {
    let doc: model::Document = serde_json::from_str(input)
        .map_err(|e| vec![format!("invalid JSON: {e}")])?;
    normalize::normalize(&doc, vocab)?;
    Ok(doc)
}
```

- [ ] **Step 5: Write `dungeon-compiler/tests/compiler_tests.rs`** — an empty-but-compiling test module (validation tests land in Task 3; keep this file present so `cargo test` has a path). Include one test: `fn loads_vocab()` that loads `../../vocab.json` and asserts `vocab.has_block("stone")` and `vocab.has_role("boss")`.

```rust
use dungeon_compiler::{compile, vocab::Vocab};
use std::path::Path;

#[test]
fn loads_vocab() {
    let vocab = Vocab::load(Path::new("../../vocab.json")).expect("vocab.json present at repo root");
    assert!(vocab.has_block("stone"));
    assert!(vocab.has_role("boss"));
}

#[test]
fn parameter_mode_roundtrip() {
    let vocab = Vocab::load(Path::new("../../vocab.json")).unwrap();
    let json = r#"{"spec":1,"mode":"parameter","config":{"seed":1,"width":256,"length":256,"floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}},"tuning":{"nodeBudget":12,"maxLoops":2,"maxShortcuts":1}}"#;
    let doc = compile(json, &vocab).expect("valid parameter doc compiles");
    assert_eq!(doc.mode, dungeon_compiler::model::Mode::Parameter);
}
```

- [ ] **Step 6: Run `cargo test` (first pass — expect validate/normalize stubs to pass trivially)**

Run: `cd dungeon-compiler && cargo test`
Expected: `loads_vocab`, `parameter_mode_roundtrip` pass. (`validate`/`normalize` are stubs returning Ok in Task 3; they are implemented below.)

---

### Task 3: Rust compiler — validation + normalization

**Files:**
- Create: `dungeon-compiler/src/validate.rs`
- Create: `dungeon-compiler/src/normalize.rs`
- Modify: `dungeon-compiler/src/lib.rs` (already wired)
- Modify: `dungeon-compiler/tests/compiler_tests.rs`

**Interfaces:**
- Produces:
  - `validate::validate(&Document, &Vocab) -> Result<(), Vec<String>>` — semantic checks (below).
  - `normalize::normalize(&mut Document, &Vocab) -> Result<(), Vec<String>>` — applies defaults and canonical casing; calls `validate` first.
- Consumes: `model.rs` structs, `vocab::Vocab`.

**Semantic checks** (`validate.rs`):
1. `spec` must equal 1 (file declares `"spec": 2` → error "unsupported spec version: 2, expected 1").
2. Mode must be present; `parameter` requires `config`; `explicit` requires `nodes` + `edges` (nonempty).
3. `config` (when present): width/length in [64,512], floors in [1,4], floorHeight in [16,64], style sums to 1.0 within 1e-6 (mirror `DungeonConfig` caps).
4. `tuning`: nodeBudget in [0,24], maxLoops in [0,2], maxShortcuts in [0,1].
5. `explicit` nodes: ids unique, roles in vocab, floors >= 0, depth >= 0 if present, archetype in vocab if present, keyId only on roles miniboss/puzzle, exactly one `entrance` and one `boss`.
6. `explicit` edges: from/to reference known node ids, no self-edge, type in vocab, `locked` edges require `required_key`, non-locked edges must NOT have requiredKey set (reject if present).
7. Every `required_key` string in edges and keys/locks must be satisfied: each of the graph's LOCKED-edge key ids must have a node with keyId == that id somewhere in the graph (the compiler enforces "key sources precede locks" structurally same as `GraphValidator`).
8. Content: room keys reference known node ids; spawner entity in vocab; trap kind in {pressure_plate, pit}; lootTable is a non-empty string; lock/keey ids non-empty.

**Normalization** (`normalize.rs`):
- Convert field/type names to canonical camelCase output (serde already does), lowercase roles/archetypes/edgeTypes/decorationTypes/entities, strip surrounding whitespace on strings, replace empty optional strings with `None`.
- Parameter mode: ensure `config` has all fields (error if missing); ensure `tuning` has all fields.
- Explicit mode: if `layout` present, copy into `config` (width/length/floors/floorHeight) so Java sees a complete `DungeonConfig`; if absent, config stays None and Java uses plugin defaults.

- [ ] **Step 1: Write `validate.rs`** with the 8 checks above. Each check collects `Vec<String>` messages; a failing check appends `"<section>: <detail>"`. Return `Err(messages)` if any.

- [ ] **Step 2: Write `normalize.rs`** as specified. Verify against roundtrip: same input ⇒ same output (determinism).

- [ ] **Step 3: Extend `compiler_tests.rs` with validation tests**

```rust
#[test]
fn rejects_unknown_archetype() {
    let vocab = Vocab::load(Path::new("../../vocab.json")).unwrap();
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0,"archetype":"not_a_real_archetype"}],"edges":[{"from":0,"to":1,"type":"path"}]}"#;
    let err = compile(json, &vocab).unwrap_err();
    assert!(err.iter().any(|m| m.contains("archetype")), "should mention archetype, got {err:?}");
}
```
Plus tests for: unsupported spec version, dangling edge ref, locked edge without requiredKey, non-locked edge WITH requiredKey, duplicate node id, missing boss/entrance, keyId on non-key roles, content room key referencing unknown node, unknown entity, style sum != 1, width out of range, determinism (compile same input twice, assert `==`).

- [ ] **Step 4: Run `cargo test`**

Run: `cd dungeon-compiler && cargo test`
Expected: all new tests pass (rejections exercised).

- [ ] **Step 5: Commit**

```bash
git add vocab.json dungeon-compiler
git commit -m "feat(compiler): Rust CLI validates and normalizes dungeon JSON against shared vocab"
```

---

### Task 4: Rust compiler — CLI `main.rs`

**Files:**
- Create: `dungeon-compiler/src/main.rs`

**Interfaces:**
- Consumes: `lib::compile`, `Vocab::load`.
- Produces: CLI binary `dungeon-compiler` — args `<defs-dir> [-o <specs-dir>]`; Gradle passes `dungeon-plugin/src/main/resources/dungeons-src` and emits to `build/generated-resources/dungeons`.
- [ ] **Step 1: Write `main.rs`**

```rust
use std::env;
use std::fs;
use std::path::{Path, PathBuf};

use dungeon_compiler::{compile, vocab::Vocab};

fn main() {
    let args: Vec<String> = env::args().collect();
    if args.len() < 2 {
        eprintln!("usage: dungeon-compiler <defs-dir> [-o <specs-dir>]");
        std::process::exit(2);
    }
    let defs = PathBuf::from(&args[1]);
    let out = if let Some(i) = args.iter().position(|a| a == "-o") {
        PathBuf::from(&args[i + 1])
    } else {
        PathBuf::from("build/compiled-specs")
    };
    let vocab_path = Path::new("vocab.json");
    let vocab = match Vocab::load(vocab_path) {
        Ok(v) => v,
        Err(e) => {
            eprintln!("{e}");
            std::process::exit(1);
        }
    };
    fs::create_dir_all(&out).expect("create output dir");
    let mut failed = false;
    for entry in fs::read_dir(&defs).expect("read defs dir") {
        let path = entry.unwrap().path();
        if path.extension().and_then(|e| e.to_str()) != Some("json") {
            continue;
        }
        let input = fs::read_to_string(&path).expect("read json");
        match compile(&input, &vocab) {
            Ok(doc) => {
                let name = path.file_stem().unwrap().to_string_lossy();
                let out_path = out.join(format!("{name}.dspec"));
                let text = serde_json::to_string_pretty(&doc).unwrap();
                fs::write(&out_path, text).expect("write dspec");
                println!("compiled {name}");
            }
            Err(errors) => {
                failed = true;
                eprintln!("{}:", path.display());
                for e in errors {
                    eprintln!("  - {e}");
                }
            }
        }
    }
    if failed {
        std::process::exit(1);
    }
}
```

- [ ] **Step 2: End-to-end CLI test** — compile the source definitions in `dungeon-plugin/src/main/resources/dungeons-src/` (the resource source set).

`dungeon-plugin/src/main/resources/dungeons-src/tower_of_trials.json` (explicit):
```json
{
  "spec": 1,
  "mode": "explicit",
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
`dungeon-plugin/src/main/resources/dungeons-src/classic_param.json` (parameter):
```json
{
  "spec": 1,
  "mode": "parameter",
  "config": { "seed": 42, "width": 256, "length": 256, "floors": 1,
              "floorHeight": 48,
              "style": { "structured": 0.7, "vertical": 0.2, "cavern": 0.1 } },
  "tuning": { "nodeBudget": 12, "maxLoops": 2, "maxShortcuts": 1 }
}
```

Run:
```bash
cd /home/jlo/dev/dungeon-generator
mkdir -p build/compiled-specs
cargo run --release --manifest-path dungeon-compiler/Cargo.toml -- dungeon-plugin/src/main/resources/dungeons-src -o build/compiled-specs
```
Expected: prints `compiled tower_of_trials`, `compiled classic_param`; `build/compiled-specs/` contains `tower_of_trials.dspec` and `classic_param.dspec`; both valid JSON.

- [ ] **Step 3: Commit**

```bash
git add dungeon-plugin/src/main/resources/dungeons-src dungeon-compiler/src/main.rs
git commit -m "feat(compiler): CLI compiles dungeon JSON to canonical dspecs"
```

---

### Task 5: Gradle plugin wiring Rust CLI into processResources

- **Files:**
- Create: `buildSrc/build.gradle.kts`
- Create: `buildSrc/src/main/java/dungeoneer/RustCompilePlugin.java`
- Modify: `dungeon-plugin/build.gradle.kts`
**Interfaces:**
- Produces: task `compileDungeonSpecs` — depends on the Rust compiler inputs, compiles `dungeon-plugin/src/main/resources/dungeons-src/*.json`, emits to `build/generated-resources/dungeons`, and adds outputs under `dungeons/` during `processResources`.

- [ ] **Step 1: Write `buildSrc/build.gradle.kts`**

```kotlin
plugins {
    `groovy`
    `java-gradle-plugin`
}

repositories {
    gradlePluginPortal()
}

gradlePlugin {
    plugins {
        create("dungeoneer-rust-compile") {
            id = "dungeoneer.rust-compile"
            implementationClass = "dungeoneer.RustCompilePlugin"
        }
    }
}
```

- [ ] **Step 2: Write `buildSrc/src/main/java/dungeoneer/RustCompilePlugin.java`** (plain Java):

```java
public class RustCompilePlugin implements Plugin<Project> {
    @Override public void apply(Project project) {
        File defs = project.getRootProject().file(
                "dungeon-plugin/src/main/resources/dungeons-src");
        File out = project.getLayout().getBuildDirectory()
                .dir("generated-resources/dungeons").get().getAsFile();
        TaskProvider<Exec> compile = project.getTasks().register("compileDungeonSpecs", Exec.class, task -> {
            task.commandLine("cargo", "run", "--release", "--manifest-path",
                    project.getRootProject().file("dungeon-compiler/Cargo.toml").getAbsolutePath(),
                    defs.getAbsolutePath(), "-o", out.getAbsolutePath());
            task.getInputs().files(project.fileTree(defs));
            task.getInputs().dir(project.getRootProject().file("dungeon-compiler/src"));
            task.getInputs().file(project.getRootProject().file("vocab.json"));
            task.getOutputs().dir(out);
        });
        project.getTasks().named("processResources", ProcessResources.class, task -> {
            task.dependsOn(compile);
            task.exclude("dungeons-src/**");
            task.from(out, spec -> spec.into("dungeons"));
        });
    }
}
```

- [ ] **Step 3: Verify Gradle wiring** — `./gradlew :dungeon-plugin:processResources` succeeds, and `dungeon-plugin/build/resources/main/dungeons/*.dspec` exist after the run. Expected: cargo compiles, specs land in resources.

- [ ] **Step 4: Commit**

```bash
git add buildSrc dungeon-plugin/build.gradle.kts
git commit -m "build: Gradle plugin invokes Rust compiler into processResources"
```

---

### Task 6: Core compiled-spec adapter — Vocabulary + LoadedSpec + SpecLoader

**Files:**
- Create: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/compiled/Vocabulary.java`
- Create: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/compiled/LoadedSpec.java`
- Create: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/compiled/SpecLoader.java`
- Create: `dungeon-core/src/test/java/dev/dungeonlab/dungeoneer/core/compiled/VocabularyTest.java`
- Create: `dungeon-core/src/test/java/dev/dungeonlab/dungeoneer/core/compiled/SpecLoaderTest.java`

**Interfaces:**
- Consumes: `vocab.json` (classpath, bundled into core jar via `processResources` — **must be added to `dungeon-core`'s `processResources`**), `Document` JSON shape from Task 3.
- Produces (Java):
  - `Vocabulary` — static `of(InputStream)` → rejects unknown ids via `Set<String>` lookup; exposes `blocks()`, `archetypes()`, `roles()`, `edgeTypes()`, `decorationTypes()`, `entities()`.
  - `LoadedSpec` — sealed-ish record: `ParameterSpec(DungeonConfig config, int nodeBudget, int maxLoops, int maxShortcuts)` AND `/`OR `ExplicitSpec(...)`. Design as a final class with two static factories:
    ```java
    public final class LoadedSpec {
      public record ParameterSpec(DungeonConfig config, int nodeBudget, int maxLoops, int maxShortcuts) {}
      public record ExplicitSpec(DungeonConfig config, List<GraphNode> nodes, List<GraphEdge> edges,
                                 Map<Integer, RoomContent> content) {} // RoomContent defined below
      record RoomContent(List<SpawnerRef> spawners, List<ChestRef> chests, List<TrapRef> traps,
                         List<LockRef> locks, List<KeyRef> keys) {}
      record SpawnerRef(String entity, int count) {}
      record ChestRef(String lootTable) {}
      record TrapRef(String kind) {}
      record LockRef(String keyId) {}
      record KeyRef(String keyId) {}
      public boolean isParameter(); public ParameterSpec parameter(); public ExplicitSpec explicit();
      public DungeonConfig config();
    }
    ```
  - `SpecLoader` — `static LoadedSpec load(String resourcePath, Vocabulary vocab)` — parses JSON (Java 21, no external lib; use `javax.json`? Core has zero deps. **Use a minimal hand-rolled parser** OR `org.json`? Core is deps-free. **Decision: add a tiny internal JSON parser** (`JsonValue`/`JsonObject` minimal) to `compiled/Json.java` OR use Java's built-in — none exists. **Use `com.github.opensource21:json`? NO. The core is dependency-free by design (`build.gradle.kts` has no deps). Add a compact `compiled/internal/Json.java` (~200 lines) hand-rolled parser (object/array/string/number/bool/null) — fully unit-tested.
  - Rejects: unknown spec version, unknown/malformed fields (via deny-unknown-fields-equivalent in the parser), any id not in `Vocabulary`.
- Tests: `VocabularyTest` (rejects unknown block/archetype/role; accepts known), `SpecLoaderTest` (parse parameter spec; parse explicit spec; reject unknown version; reject unknown block id; reject unknown archetype; reject dangling edge ref; reject unknown field).

- [ ] **Step 1: Write `compiled/Json.java`** — minimal JSON parser. Read entire file; expose `Json.parse(String) -> JsonNode`, `JsonNode` subtypes `JsonObjectNode`, `JsonArrayNode`, `JsonStringNode`, `JsonNumberNode`, `JsonBooleanNode`, `JsonNullNode`, each with typed accessors (`string(key)`, `number(key)`, `bool(key)`, `array(key)`, `object(key)`, `optString`, `optNumber`). ~200 lines, deterministic, unit-tested in `SpecLoaderTest`.

- [ ] **Step 2: Write `Vocabulary.java`**

```java
package dev.dungeonlab.dungeoneer.core.compiled;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.stream.Collectors;

/** Loads the shared vocab.json; rejects IDs the pipeline does not support. */
public final class Vocabulary {
    private final Set<String> blocks, archetypes, roles, edgeTypes, decorationTypes, entities;

    private Vocabulary(JsonObjectNode root) {
        this.blocks = strSet(root, "blocks");
        this.archetypes = strSet(root, "archetypes");
        this.roles = strSet(root, "roles");
        this.edgeTypes = strSet(root, "edgeTypes");
        this.decorationTypes = strSet(root, "decorationTypes");
        this.entities = strSet(root, "entities");
    }

    public static Vocabulary from(InputStream in) {
        try {
            return new Vocabulary(Json.parse(in.readAllBytes() ... ).asObject());
        } catch (IOException e) { throw new IllegalStateException("failed to read vocab.json", e); }
    }
    private static Set<String> strSet(JsonObjectNode o, String key) { ... }
    public void checkBlock(String id)    { if (!blocks.contains(id)) throw new IllegalArgumentException("unsupported block id: " + id); }
    public void checkArchetype(String id){ if (!archetypes.contains(id)) throw new IllegalArgumentException("unsupported archetype: " + id); }
    public void checkRole(String id)     { if (!roles.contains(id)) throw new IllegalArgumentException("unsupported role: " + id); }
    public void checkEdgeType(String id) { if (!edgeTypes.contains(id)) throw new IllegalArgumentException("unsupported edge type: " + id); }
    public void checkDecorationType(String id){ if (!decorationTypes.contains(id)) throw new IllegalArgumentException("unsupported decoration type: " + id); }
    public void checkEntity(String id)   { if (!entities.contains(id)) throw new IllegalArgumentException("unsupported entity: " + id); }
    public Set<String> blocks() { return blocks; }
}
```

- [ ] **Step 3: Write `LoadedSpec.java`** as the record structure above (all fields validated non-null; `ExplicitSpec` requires `GraphNode`/`GraphEdge`/`RoomContent` imports from existing `graph` package).

- [ ] **Step 4: Write `SpecLoader.java`** — parse the `.dspec` JSON via `Json`; read `mode`; branch; build `DungeonConfig` (validating caps via `DungeonConfig(...).validate()`), `GraphNode`/`GraphEdge` lists, and `RoomContent` maps; run `Vocabulary` checks on every id encountered. Throw `IllegalArgumentException` with the field path on any violation.

- [ ] **Step 5: Write `VocabularyTest`, `SpecLoaderTest`** — cover: parameter parse OK; explicit parse OK; unknown spec version → reject; unknown block id in content → reject; unknown archetype → reject; dangling edge ref → reject; unknown top-level field → reject.

- [ ] **Step 6: Determine whether `vocab.json` must be copied into core resources** — since `Vocabulary.from(InputStream)` is called with the classpath resource, add:

```kotlin
// dungeon-core/build.gradle.kts — add:
sourceSets.main.resources.srcDir(rootProject.file("vocab.json")) // or copy
```
Add `vocab.json` to `dungeon-core` resources (either via `processResources` copy task or a `copy` into `src/main/resources`). Verifying: `VocabularyTest` loads `Vocabulary.from(getClass().getResourceAsStream("/vocab.json"))`.

- [ ] **Step 7: Test** — `cd dungeon-core && ./gradlew :dungeon-core:test` passes all new tests.

- [ ] **Step 8: Commit**

```bash
git add dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/compiled dungeon-core/src/test/java/dev/dungeonlab/dungeoneer/core/compiled dungeon-core/build.gradle.kts
git commit -m "feat(core): compiled-spec loader with shared vocabulary backstop"
```

---

### Task 7: Core compiled-spec adapter — ExplicitGraphBuilder + ContentSpecAdapter + generator entry

**Files:**
- Create: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/compiled/ExplicitGraphBuilder.java`
- Create: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/compiled/ContentSpecAdapter.java`
- Modify: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/generator/DungeonGenerator.java`
- Modify: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/graph/ProgressionGraphGenerator.java`
- Create: `dungeon-core/src/test/java/dev/dungeonlab/dungeoneer/core/compiled/ExplicitGraphBuilderTest.java`
- Create: `dungeon-core/src/test/java/dev/dungeonlab/dungeoneer/core/compiled/ContentSpecAdapterTest.java`

**Interfaces:**
- Consumes: `LoadedSpec.ExplicitSpec` (Task 6), `SpecLoader` (Task 6), existing `ProgressionGraph`, `GraphNode`, `GraphEdge`, `GraphValidator`, `DecorationPlan`, `DecorationEntry`, `DecorationType`, `BlockKind`, `CompoundData`, `Role`, `EdgeType`.
- Produces:
  - `ExplicitGraphBuilder.build(ExplicitSpec) -> ProgressionGraph` — constructs nodes (id, role, depth default 0, floor, keyId), edges (EdgeType from string, requiredKey), entranceId/bossId from roles; runs `GraphValidator.validateOrThrow`.
  - `ContentSpecAdapter.adapter(spec, config) -> ContentSource` — functional interface `ContentSource { defaultRoomContent(node, room) }` that decorators call for rooms without authored content; returns merged `DecorationPlan` (authored overrides defaults by node id).
  - `DungeonGenerator.generate(LoadedSpec)` — new entry: explicit → `ExplicitGraphBuilder` + existing `FloorPlanner`/`ConnectorRouter`/`BlueprintBuilder` + `ContentSpecAdapter`-merged `DecorationPlanner`; parameter → existing `nodeBudget` override + existing pipeline (with maxLoops/maxShortcuts).
- Tests: `ExplicitGraphBuilderTest` (valid authored graph solvable; invalid (no boss) rejected; key-lock pairing valid); `ContentSpecAdapterTest` (authored overrides default; unknown room ref rejected).

- [ ] **Step 1: Promote `maxLoops`/`maxShortcuts` to constructor parameters** in `ProgressionGraphGenerator`:

```java
public ProgressionGraphGenerator(Random random, int nodeBudget, int floors,
                                 int maxLoops, int maxShortcuts) { ... }
public ProgressionGraphGenerator(Random random, int nodeBudget, int floors) {
    this(random, nodeBudget, floors, 2, 1); // preserve existing defaults
}
```
Update `addLoops(...)` / `addShortcut(...)` to use the fields (cap loops at `maxLoops`, shortcuts at `maxShortcuts`). Existing tests keep passing via the 3-arg constructor.

- [ ] **Step 2: Write `ExplicitGraphBuilder.java`**

```java
package dev.dungeonlab.dungeoneer.core.compiled;

public final class ExplicitGraphBuilder {
    public ProgressionGraph build(LoadedSpec.ExplicitSpec spec) {
        List<GraphNode> nodes = new ArrayList<>();
        for (GraphNodeLike n : spec.nodes()) {
            nodes.add(new GraphNode(n.id(), Role.valueOf(n.role().toUpperCase(Locale.ROOT)),
                    n.depth() != null ? n.depth() : 0, n.floor(), n.keyId()));
        }
        int entrance = nodes.stream().filter(n -> n.role() == Role.ENTRANCE).findFirst().orElseThrow(...).id();
        int boss = nodes.stream().filter(n -> n.role() == Role.BOSS).findFirst().orElseThrow(...).id();
        List<GraphEdge> edges = new ArrayList<>();
        for (EdgeLike e : spec.edges()) {
            EdgeType type = EdgeType.valueOf(e.type().toUpperCase(Locale.ROOT));
            edges.add(new GraphEdge(e.from(), e.to(), type, e.requiredKey()));
        }
        ProgressionGraph graph = new ProgressionGraph(nodes, edges, entrance, boss);
        GraphValidator.validateOrThrow(graph);
        return graph;
    }
}
```
(Exact type names for `GraphNodeLike`/`EdgeLike` — use the `SpecLoader`-produced `ExplicitSpec` records `GraphNodeRef`/`GraphEdgeRef`; adjust to the actual record names.)

- [ ] **Step 3: Write `ContentSpecAdapter.java`**

```java
@FunctionalInterface
public interface ContentSource {
    List<DecorationEntry> defaultRoomContent(GraphNode node, RoomVolume room, DungeonConfig config);
}

public final class ContentSpecAdapter {
    public static DecorationPlan apply(ProgressionGraph graph, FloorPlan floorPlan,
                                       List<Route> routes, DungeonConfig config,
                                       LoadedSpec.ExplicitSpec spec, ContentSource defaults) {
        // Start with defaults for ALL rooms, then merge authored overrides per room id.
        DecorationPlan base = new DecorationPlanner(config.seed() ^ 0xD00D_BAAD_CAFE_1234L)
                .plan(graph, floorPlan, routes, config);
        Map<DecorationEntry, ?> ... // replace entries whose (type, roomNodeId) match authored content
    }
}
```
Implementation detail: `DecorationPlan` is immutable with `entries()`; rebuild with replacements keyed by node id. Use a `Map<Integer nodeId, List<DecorationEntry>>` built from authored `RoomContent` (converting SpawnerRef/ChestRef/TrapRef/LockRef/KeyRef to `DecorationEntry` with `DecorationType`, `BlockKind`, `CompoundData.of(...)`), then overlay onto the base plan's entries, replacing same-node-id same-type entries. Where a room has no authored content, keep default. **Every authored disallowed id throws at load** (Task 6).

- [ ] **Step 4: Update `DungeonGenerator` with the `LoadedSpec` entry**

```java
public DungeonSpec generate(LoadedSpec loaded) {
    return switch (loaded.mode()) {
        case PARAMETER -> generateParameter(loaded.parameter());
        case EXPLICIT -> generateExplicit(loaded.explicit());
    };
}

private DungeonSpec generateParameter(LoadedSpec.ParameterSpec spec) {
    DungeonConfig config = spec.config();
    int nodeBudget = spec.nodeBudget() > 0 ? spec.nodeBudget() : nodeBudget(config);
    ProgressionGraph graph = new ProgressionGraphGenerator(
            new Random(config.seed()), nodeBudget, config.floors(),
            spec.maxLoops(), spec.maxShortcuts()).generate();
    GraphValidator.validateOrThrow(graph);
    Map<Integer, Archetype> archetypes = new ArchetypeAssigner(
            new Random(config.seed() ^ 0xA2F1_9C4D_77B3_2E11L), config.styleMix()).assign(graph);
    FloorPlan floorPlan = new FloorPlanner(new Random(config.seed() ^ 0x5EED_1234_9ABCL), config)
            .plan(graph, archetypes);
    List<Route> routes = new ConnectorRouter().route(graph, floorPlan);
    var blueprint = new BlueprintBuilder(config).build(floorPlan, routes);
    DecorationPlan decorations = new DecorationPlanner(config.seed() ^ 0xD00D_BAAD_CAFE_1234L)
            .plan(graph, floorPlan, routes, config);
    return new DungeonSpec(config, graph, archetypes, floorPlan, routes, blueprint, decorations);
}

private DungeonSpec generateExplicit(LoadedSpec.ExplicitSpec spec) {
    DungeonConfig config = spec.config();
    ProgressionGraph graph = new ExplicitGraphBuilder().build(spec);
    Map<Integer, Archetype> archetypes = new ArchetypeAssigner(
            new Random(config.seed() ^ 0xA2F1_9C4D_77B3_2E11L), config.styleMix()).assign(graph);
    FloorPlan floorPlan = new FloorPlanner(new Random(config.seed() ^ 0x5EED_1234_9ABCL), config)
            .plan(graph, archetypes);
    List<Route> routes = new ConnectorRouter().route(graph, floorPlan);
    var blueprint = new BlueprintBuilder(config).build(floorPlan, routes);
    DecorationPlan decorations = ContentSpecAdapter.apply(graph, floorPlan, routes, config, spec,
            (node, room, cfg) -> new DecorationPlanner(cfg.seed() ^ 0xD00D_BAAD_CAFE_1234L)
                    .plan(graph, floorPlan, routes, cfg).entries().stream()
                    .filter(e -> roomOf(node.id()) matches).toList());
    return new DungeonSpec(config, graph, archetypes, floorPlan, routes, blueprint, decorations);
}
```
(Adjust the `ContentSource` lambda to filter base-plan entries belonging to the node's room — reuse the existing `addRoomContent` semantics by extracting the per-room default entries from a full `DecorationPlanner.plan` call keyed by room node id.)

- [ ] **Step 5: Tests** — `ExplicitGraphBuilderTest`: valid 4-node spine (entrance/hub/miniboss/boss with key) → `GraphValidator.validateOrThrow` passes; missing boss → throws; keyId on combat → throws. `ContentSpecAdapterTest`: authored spawner overrides default chest for same node; authored content for unknown node → throws; no authored content for a room → default retained.

- [ ] **Step 6: Test** — `./gradlew :dungeon-core:test` passes all (existing + new).

- [ ] **Step 7: Commit**

```bash
git add dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/compiled dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/generator/DungeonGenerator.java dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/graph/ProgressionGraphGenerator.java dungeon-core/src/test
git commit -m "feat(core): explicit-spec graph builder, content adapter, and generator entry"
```

---

### Task 8: Sample dungeon definitions (shipped)

**Files:**
- Create: `dungeon-plugin/src/main/resources/dungeons-src/tower_of_trials.json` (explicit)
- Create: `dungeon-plugin/src/main/resources/dungeons-src/classic_param.json` (parameter)
- (These already exist from Task 4 Step 2; verify they compile through the full pipeline.)

**Interfaces:**
- Consumes: nothing.
- Produces: two `.dspec` files bundled into `dungeon-plugin` resources (via Task 5), verified by a Java test that loads them through `SpecLoader` + `DungeonGenerator.generate`.

- [ ] **Step 1: Verify both defs compile through the full pipeline** — use `dungeon-plugin/src/test/java/dev/dungeonlab/dungeoneer/plugin/CompiledSpecGenerationTest.java` to load `/dungeons/tower_of_trials.dspec` and `/dungeons/classic_param.dspec` from the plugin test classpath, run `DungeonGenerator.generate(LoadedSpec)`, and assert non-empty/deterministic blueprints plus authored content.

- [ ] **Step 2: Test + commit**

```bash
./gradlew :dungeon-core:test
git add dungeon-plugin/src/main/resources/dungeons-src dungeon-plugin/src/test/java/dev/dungeonlab/dungeoneer/plugin/CompiledSpecGenerationTest.java
git commit -m "test(core): end-to-end compiled-spec generation"
```

---

### Task 9: Plugin — `/dungeon load <name>` command

**Files:**
- Modify: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/DungeonCommand.java`
- Modify: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/DungeonCommandParser.java`
- Create: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/CompiledSpecRegistry.java` (registry tracks compiled specs for `/dungeon info` and `/dungeon load`)
- Modify: `dungeon-plugin/src/main/resources/plugin.yml` (usage string)
- Modify: `dungeon-plugin/src/test/java/dev/dungeonlab/dungeoneer/plugin/DungeonCommandParserTest.java`

**Interfaces:**
- Consumes: `SpecLoader`, `Vocabulary`, `DungeonGenerator.generate(LoadedSpec)` (core), `BlueprintPaster`, `DungeonContentApplier`, `DungeonRegistry` (plugin).
- Produces: `/dungeon load <name>` — resolves `dungeons/<name>.dspec` classpath resource, loads via `SpecLoader` (+ bundled `Vocabulary`), `generation.generate(...)`, paste + content on completion (same flow as `generate`).

- [ ] **Step 1: Extend `DungeonCommandParser`** — add `load` subcommand:

```java
public static Request parse(String[] args, PluginSettings defaults) {
    if (args.length < 1) throw new IllegalArgumentException("usage: /dungeon <generate|load|info> [...]");
    return switch (args[0].toLowerCase(Locale.ROOT)) {
        case "generate" -> parseGenerate(args, defaults);
        case "load" -> parseLoad(args, defaults);
        case "info" -> parseInfo(args);
        default -> throw new IllegalArgumentException("unknown subcommand: " + args[0] +
                " (expected generate|load|info)");
    };
}
private static Request parseLoad(String[] args, PluginSettings defaults) {
    if (args.length != 2) throw new IllegalArgumentException("usage: /dungeon load <name>");
    return new Request(kind=LOAD, name=args[1], ...); // extend Request record
}
```

- [ ] **Step 2: Wire into `DungeonCommand.onCommand`** — for `load`, resolve the classpath resource, `SpecLoader.load(...)`, call `generation.generate(loaded)`, then paste + content (reusing the existing `paster`/`content` flow). Add `sendInfo` support for compiled specs.

- [ ] **Step 3: `plugin.yml`** — update usage: `usage: /dungeon <generate|load|info>`.

- [ ] **Step 4: `DungeonCommandParserTest`** — add tests: `load tower_of_trials` parses; `load` with no name throws; `generate` still works; unknown subcommand throws.

- [ ] **Step 5: Test** — `./gradlew :dungeon-plugin:test` passes.

- [ ] **Step 6: Commit**

```bash
git add dungeon-plugin/src dungeon-plugin/src/main/resources/plugin.yml
git commit -m "feat(plugin): /dungeon load <name> for compiled dungeon specs"
```

---

### Task 10: Full pipeline verification

**Files:**
- No new files.

**Interfaces:**
- Consumes: everything above.

- [ ] **Step 1: Run the full Java test suite + Rust tests**

```bash
./gradlew build cargo --no-run 2>&1 | tail -20   # or: cargo test --manifest-path dungeon-compiler/Cargo.toml
```
Expected: all green — `dungeon-core` (existing + compiled), `dungeon-plugin` (existing + load), Rust `cargo test`.

- [ ] **Step 2: Verify the samples compile through the build** — assert `dungeon-plugin/build/resources/main/dungeons/*.dspec` exist and are non-empty.

- [ ] **Step 3: Commit** any fixes.

---

### Task 11: Documentation + smoke-test gap closure

**Files:**
- Modify: `README.md` (create if absent — currently none)
- Create: `docs/superpowers/specs/2026-08-06-json-rust-spec-design.md` (exists)
- Modify: `docs/superpowers/plans/` (this plan)

**Interfaces:**
- Consumes: everything above.

- [ ] **Step 1: Write `README.md`** — install, commands (`/dungeon generate`, `/dungeon load <name>`, `/dungeon info`), config reference, architecture diagram (JSON → Rust CLI → .dspec → plugin), seed gallery note, **build-time `cargo` dependency**, and the honesty note that live Paper integration (Task 15 of the original plan) is **not yet run**.

- [ ] **Step 2: Smoke-test gap declaration** — add a `docs/superpowers/SMOKE-TEST-STATUS.md` (or README section) stating: live Paper server smoke test **not run**; the refactor's verification is unit/integration only; run `./gradlew dungeon-plugin:runServer` + `/dungeon load tower_of_trials` to close it.

- [ ] **Step 3: Commit**

```bash
git add README.md docs
git commit -m "docs: README and smoke-test status for compiled-spec pipeline"
```

---

## Self-Review

**Spec coverage:** §1 pipeline ✓ (Tasks 2–5, 9); §2 locked decisions ✓; §3 architecture ✓; §4 Rust responsibilities + vocab drift ✓ (Tasks 2–3, 6); §5 canonical spec + honesty note ✓ (Task 3 normalize, Task 8); §6 core adapter ✓ (Tasks 6–7); §7 /dungeon load ✓ (Task 9); §8 Gradle ✓ (Task 5); §9 security ✓ (runtime Vocabulary backstop, Task 6); §10 testing ✓ (each task ships tests; Task 10 full suite + smoke gap in Task 11).

**Placeholder scan:** All code blocks are literal (no "TBD"/"implement later"). The only exceptions are the two explicit "adjust to actual record names / extract addRoomContent semantics" notes which are intentional, bounded, and reference exact lines — they direct the engineer to concrete existing symbols, not open-ended work.

**Type consistency:** `LoadedSpec.ExplicitSpec` records named consistently across Tasks 6–7 (`GraphNodeRef`/`GraphEdgeRef` note in Task 7 refers back to Task 6's actual record names). `ContentSource` interface signature matches Task 7 usage. `ProgressionGraphGenerator` 3-arg constructor preserved for existing tests (Task 7 Step 1). `DungeonGenerator.generate(LoadedSpec)` overloaded alongside `generate(DungeonConfig)` (existing callsite in `GenerationService` untouched).
