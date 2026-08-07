use std::path::Path;

use dungeon_compiler::{compile, model::Mode, vocab::Vocab};

fn vocab() -> Vocab {
    Vocab::load(Path::new("../vocab.json")).expect(
        "vocab.json present at repo root (crate-relative: ../vocab.json)",
    )
}

const PARAM: &str = r#"{"spec":1,"mode":"parameter","config":{"seed":1,"width":256,"length":256,"floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}},"tuning":{"nodeBudget":12,"maxLoops":2,"maxShortcuts":1}}"#;

const EXPLICIT: &str = r#"{"spec":1,"mode":"explicit","layout":{"floors":1,"floorHeight":48,"width":192,"length":192},"nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"hub","floor":0},{"id":2,"role":"miniboss","floor":0,"keyId":"key_miniboss"},{"id":3,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"},{"from":1,"to":2,"type":"path"},{"from":2,"to":3,"type":"locked","requiredKey":"key_miniboss"}]}"#;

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
    assert!(doc.config.is_some());
    assert!(doc.nodes.is_none());
}

#[test]
fn explicit_mode_roundtrip() {
    let doc = compile(EXPLICIT, &vocab()).expect("valid explicit doc compiles");
    assert_eq!(doc.mode, Mode::Explicit);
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
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0,"archetype":"not_a_real_archetype"}],"edges":[{"from":0,"to":1,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("archetype")), "should mention archetype, got {err:?}");
}

#[test]
fn rejects_unsupported_spec_version() {
    let json = r#"{"spec":2,"mode":"parameter","config":{"seed":1,"width":256,"length":256,"floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("spec version")), "got {err:?}");
}

#[test]
fn rejects_dangling_edge_ref() {
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":9,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("unknown node 9")), "got {err:?}");
}

#[test]
fn rejects_locked_edge_without_key() {
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"locked"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("requires requiredKey")), "got {err:?}");
}

#[test]
fn rejects_non_locked_edge_with_required_key() {
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path","requiredKey":"k"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("must not set")), "got {err:?}");
}

#[test]
fn rejects_duplicate_node_id() {
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":0,"role":"boss","floor":0}],"edges":[{"from":0,"to":0,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("duplicate node id")), "got {err:?}");
    assert!(err.iter().any(|m| m.contains("self-edge")), "got {err:?}");
}

#[test]
fn rejects_missing_boss() {
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"hub","floor":0}],"edges":[{"from":0,"to":1,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("exactly one boss")), "got {err:?}");
}

#[test]
fn rejects_key_id_on_non_key_role() {
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"combat","floor":0,"keyId":"k"},{"id":2,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"},{"from":1,"to":2,"type":"path"}]}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("only allowed on miniboss/puzzle")), "got {err:?}");
}

#[test]
fn rejects_content_unknown_node() {
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"}],"content":{"rooms":{"9":{"spawners":[{"entity":"zombie","count":2}]}}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("unknown node 9")), "got {err:?}");
}

#[test]
fn rejects_unknown_entity() {
    let json = r#"{"spec":1,"mode":"explicit","nodes":[{"id":0,"role":"entrance","floor":0},{"id":1,"role":"boss","floor":0}],"edges":[{"from":0,"to":1,"type":"path"}],"content":{"rooms":{"1":{"spawners":[{"entity":"dragon","count":2}]}}}}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("unknown spawner entity")), "got {err:?}");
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
fn rejects_unknown_field() {
    let json = r#"{"spec":1,"mode":"parameter","config":{"seed":1,"width":256,"length":256,"floors":1,"floorHeight":48,"style":{"structured":0.7,"vertical":0.2,"cavern":0.1}},"bogus":true}"#;
    let err = compile(json, &vocab()).unwrap_err();
    assert!(err.iter().any(|m| m.contains("unknown field") || m.contains("bogus")), "got {err:?}");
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
    let sparse = r#"{"spec":1,"mode":"explicit","nodes":[{"id":1,"role":"entrance","floor":0},{"id":2,"role":"boss","floor":0}],"edges":[{"from":1,"to":2,"type":"path"}]}"#;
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
    assert!(err.iter().any(|m| m.contains("outside configured floors")), "got {err:?}");
}