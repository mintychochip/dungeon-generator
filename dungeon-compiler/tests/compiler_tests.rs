use std::path::Path;

use dungeon_compiler::{compile, model::Mode, vocab::Vocab};

fn vocab() -> Vocab {
    Vocab::load(Path::new("../vocab.json"))
        .expect("vocab.json present at repo root (crate-relative: ../vocab.json)")
}

const PARAM: &str = r#"{"spec":1,"mode":"parameter","tileset":"debug","config":{"seed":1,"width":256,"length":256,"floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}},"tuning":{"nodeBudget":12,"maxLoops":2,"maxShortcuts":1}}"#;

const EXPLICIT: &str = r#"{"spec":1,"mode":"explicit","tileset":"debug","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"hub","floor":0},{"id":2,"role":"miniboss","floor":0,"keyId":"key_miniboss"},{"id":3,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"},{"from":1,"to":2,"type":"path"},{"from":2,"to":3,"type":"locked","requiredKey":"key_miniboss"}]}"#;

#[test]
fn loads_vocab() {
    let v = vocab();
    assert!(v.has_block("stone"));
    assert!(v.has_role("boss"));
    assert!(v.has_archetype("boss_arena"));
    assert!(v.has_edge_type("locked"));
    assert!(v.has_entity("wither_skeleton"));
}

#[test]
fn parameter_mode_roundtrip() {
    let doc = compile(PARAM, &vocab()).expect("valid parameter doc compiles");
    assert_eq!(doc.mode, Mode::Parameter);
    assert_eq!(doc.tileset.as_deref(), Some("debug"));
    assert!(doc.config.is_some());
    assert!(doc.nodes.is_none());
}

#[test]
fn explicit_mode_roundtrip() {
    let doc = compile(EXPLICIT, &vocab()).expect("valid explicit doc compiles");
    assert_eq!(doc.mode, Mode::Explicit);
    assert_eq!(doc.tileset.as_deref(), Some("debug"));
    let nodes = doc.nodes.as_ref().unwrap();
    assert_eq!(nodes.len(), 4);
    let edges = doc.edges.as_ref().unwrap();
    assert_eq!(edges.len(), 3);
    // normalize folds layout into config
    let config = doc.config.as_ref().unwrap();
    assert_eq!(config.width, 192);
    assert_eq!(config.floors, 1);
}

#[test]
fn rejects_unknown_archetype() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0,"archetype":"not_a_real_archetype"}],"edges":[{"from":0,"to":1,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("archetype")),
        "should mention archetype, got {err:?}"
    );
}

#[test]
fn rejects_unsupported_spec_version() {
    let json = r#"{"spec":2,"mode":"parameter","config":{"seed":1,"width":256,"length":256,"floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("spec version")),
        "got {err:?}"
    );
}

#[test]
fn rejects_dangling_edge_ref() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":9,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("unknown node 9")),
        "got {err:?}"
    );
}

#[test]
fn rejects_locked_edge_without_key() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"locked"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("requires requiredKey")),
        "got {err:?}"
    );
}

#[test]
fn rejects_non_locked_edge_with_required_key() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path","requiredKey":"k"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("must not set")),
        "got {err:?}"
    );
}

#[test]
fn rejects_duplicate_node_id() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":0,"role":"boss","floor":0}],"edges":[{"from":0,"to":0,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("duplicate node id")),
        "got {err:?}"
    );
    assert!(err.iter().any(|m| m.contains("self-edge")), "got {err:?}");
}

#[test]
fn rejects_missing_boss() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"hub","floor":0}],"edges":[{"from":0,"to":1,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("exactly one boss")),
        "got {err:?}"
    );
}

#[test]
fn rejects_key_id_on_non_key_role() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"combat","floor":0,"keyId":"k"},{"id":2,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"},{"from":1,"to":2,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter()
            .any(|m| m.contains("only allowed on miniboss/puzzle")),
        "got {err:?}"
    );
}

#[test]
fn rejects_content_unknown_node() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"}],"content":{"rooms":{"9":{"spawners":[{"entity":"zombie","count":2}]}}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("unknown node 9")),
        "got {err:?}"
    );
}

#[test]
fn rejects_unknown_entity() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"}],"content":{"rooms":{"1":{"spawners":[{"entity":"dragon","count":2}]}}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("unknown spawner entity")),
        "got {err:?}"
    );
}

#[test]
fn rejects_style_sum_not_one() {
    let json = r#"{"spec":1,"mode":"parameter","config":{"seed":1,"width":256,"length":256,"floors":1,"floorHeight":48,"style":{"structured":0.5,"vertical":0.2,"cavern":0.1}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("sum to 1.0")), "got {err:?}");
}

#[test]
fn rejects_width_out_of_range() {
    let json = r#"{"spec":1,"mode":"parameter","config":{"seed":1,"width":32,"length":256,"floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("width")), "got {err:?}");
}

#[test]
fn rejects_style_weight_out_of_range() {
    let json = r#"{"spec":1,"mode":"parameter","config":{"seed":1,"width":256,"length":256,"floors":1,"floorHeight":48,"style":{"structured":1.2,"vertical":-0.1,"cavern":-0.1}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("weight out of range")),
        "got {err:?}"
    );
}

#[test]
fn rejects_volume_above_runtime_cap() {
    let json = r#"{"spec":1,"mode":"parameter","config":{"seed":1,"width":512,"length":512,"floors":4,"floorHeight":64,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("volume")), "got {err:?}");
}

#[test]
fn rejects_unknown_field() {
    let json = r#"{"spec":1,"mode":"parameter","config":{"seed":1,"width":256,"length":256,"floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}},"bogus":true}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter()
            .any(|m| m.contains("unknown field") || m.contains("bogus")),
        "got {err:?}"
    );
}

#[test]
fn determinism_same_input_same_output() {
    let v = vocab();
    let a = compile(EXPLICIT, &v).unwrap();
    let b = compile(EXPLICIT, &v).unwrap();
    assert_eq!(
        serde_json::to_string(&a).unwrap(),
        serde_json::to_string(&b).unwrap()
    );
}

#[test]
fn rejects_sparse_ids_and_invalid_node_budget() {
    let sparse = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":1,"role":"entrance","floor":0},{"id":2,"role":"boss","floor":0}],"edges":[{"from":1,"to":2,"type":"path"}]}"#;
    let err = compile(sparse, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("dense")), "got {err:?}");

    let budget = PARAM.replace("\"nodeBudget\":12", "\"nodeBudget\":7");
    let err = compile(&budget, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("nodeBudget")), "got {err:?}");
}

#[test]
fn rejects_node_outside_layout_floor_count() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":1}],"edges":[{"from":0,"to":1,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("outside configured floors")),
        "got {err:?}"
    );
}

#[test]
fn rejects_blank_tileset_selector() {
    let json = PARAM.replace("\"debug\"", "\"  \"");
    let err = compile(&json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("tileset")), "got {err:?}");
}

#[test]
fn normalizes_vocabulary_values_before_validation() {
    let json = r#"{"spec":1,"mode":"explicit","tileset":" debug ","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":" ENTRANCE ","floor":0},{"id":1,"role":" BOSS ","floor":0}],"edges":[{"from":0,"to":1,"type":" PATH "}]}"#;
    let doc = compile(json, &vocab()).expect("noncanonical vocabulary values should normalize");
    assert_eq!(doc.tileset.as_deref(), Some("debug"));
    assert_eq!(doc.nodes.as_ref().unwrap()[0].role, "entrance");
    assert_eq!(doc.nodes.as_ref().unwrap()[1].role, "boss");
    assert_eq!(doc.edges.as_ref().unwrap()[0].etype, "path");
}

#[test]
fn rejects_key_trapped_behind_its_own_lock() {
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"miniboss","floor":0,"keyId":"key_k"},{"id":2,"role":"boss","floor":0}],"edges":[{"from":0,"to":2,"type":"locked","requiredKey":"key_k"},{"from":2,"to":1,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter()
            .any(|m| m.contains("solvable") || m.contains("reachable")),
        "should report unsolvable graph, got {err:?}"
    );
}

#[test]
fn rejects_disconnected_components() {
    // Boss is connected to hub, so the graph is physically reachable from
    // the entrance. Without an edge into the boss this must still be invalid:
    // the hub has an out-edge to itself. Use a genuinely disconnected node.
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"hub","floor":0},{"id":2,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"},{"from":1,"to":0,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("reachable")),
        "should report unreachable node, got {err:?}"
    );
}

#[test]
fn seed_bounds_roundtrip_without_layout() {
    for seed in [i64::MIN, -1, 0, 1, i64::MAX] {
        let json = format!(
            r#"{{"spec":1,"mode":"parameter","tileset":"debug","config":{{"seed":{seed},"width":64,"length":64,"floors":1,"floorHeight":16,"style":{{"structured":1.0,"vertical":0.0,"cavern":0.0}}}}}}"#
        );
        let doc = compile(&json, &vocab()).expect("signed seed must compile");
        let config = doc.config.as_ref().expect("config present");
        assert_eq!(
            config.seed as i128, seed as i128,
            "seed {seed} must round-trip"
        );
        assert!(
            doc.layout.is_none(),
            "canonical output must not carry layout"
        );
    }
}

#[test]
fn parallel_path_and_locked_edges_are_solvable_via_the_path() {
    // entrance -> hub has both a free path edge and a locked edge whose key
    // is reachable on the path; the locked edge must not gate the pair.
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"miniboss","floor":0,"keyId":"key_k"},{"id":2,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"},{"from":1,"to":2,"type":"path"},{"from":0,"to":2,"type":"locked","requiredKey":"key_k"},{"from":2,"to":1,"type":"path"}]}"#;
    let doc = compile(json, &vocab()).expect("parallel path must remain solvable");
    assert_eq!(doc.edges.as_ref().unwrap().len(), 4);
}

#[test]
fn multi_key_progression_requiring_a_later_sweep_is_solvable() {
    // Two branches out of the entrance: one reaches the key_k node, the
    // other gates the boss behind a locked edge. A later sweep must revisit
    // the locked branch once key_k is collected.
    let json = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"miniboss","floor":0,"keyId":"key_k"},{"id":2,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"},{"from":0,"to":2,"type":"locked","requiredKey":"key_k"}]}"#;
    let doc = compile(json, &vocab()).expect("key on a separate branch must be solvable");
    assert_eq!(doc.edges.as_ref().unwrap().len(), 2);
}

#[test]
fn rejects_ambiguous_layout_with_config() {
    let json = r#"{"spec":1,"mode":"explicit","config":{"seed":0,"width":192,"length":192,"floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}},"layout":{"floors":1,"floorHeight":48,"width":128,"length":128},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(
        err.iter()
            .any(|m| m.contains("config") && m.contains("layout")),
        "should report config/layout conflict, got {err:?}"
    );
}

#[test]
fn rejects_mode_irrelevant_fields() {
    let param_with_nodes = r#"{"spec":1,"mode":"parameter","tileset":"debug","config":{"seed":1,"width":64,"length":64,"floors":1,"floorHeight":16,"style":{"structured":1.0,"vertical":0.0,"cavern":0.0}},"nodes":[{"id":0,"role":"entrance","floor":0}]}"#;
    let err = compile(param_with_nodes, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("nodes")),
        "parameter mode must reject nodes, got {err:?}"
    );

    let explicit_with_tuning = r#"{"spec":1,"mode":"explicit","tileset":"debug","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"tuning":{"nodeBudget":8,"maxLoops":0,"maxShortcuts":0},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"}]}"#;
    let err = compile(explicit_with_tuning, &vocab()).unwrap_err();
    assert!(
        err.iter().any(|m| m.contains("tuning")),
        "explicit mode must reject tuning, got {err:?}"
    );
}
