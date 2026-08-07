use std::collections::HashSet;

use crate::model::{Document, EdgeDef, Mode, NodeDef};
use crate::vocab::Vocab;

/// Semantic validation of a parsed document. Mirrors the Java-side caps and
/// the GraphValidator solvability contract structurally: every LOCKED edge's
/// required key must be produced by some node's keyId.
pub fn validate(doc: &Document, vocab: &Vocab) -> Result<(), Vec<String>> {
    let mut errors: Vec<String> = Vec::new();

    if doc.spec != 1 {
        errors.push(format!("unsupported spec version: {}, expected 1", doc.spec));
    }

    match doc.mode {
        Mode::Parameter => {
            let Some(config) = &doc.config else {
                errors.push("parameter mode requires a 'config' block".to_string());
                return Err(errors);
            };
            validate_config(config, &mut errors);
            if let Some(tuning) = &doc.tuning {
                if tuning.node_budget != 0 && !(8..=24).contains(&tuning.node_budget) {
                    errors.push(format!("tuning.nodeBudget must be 0 or in [8,24], got {}", tuning.node_budget));
                }
                if tuning.max_loops > 2 {
                    errors.push(format!("tuning.maxLoops must be in [0,2], got {}", tuning.max_loops));
                }
                if tuning.max_shortcuts > 1 {
                    errors.push(format!("tuning.maxShortcuts must be in [0,1], got {}", tuning.max_shortcuts));
                }
            }
        }
        Mode::Explicit => {
            let Some(nodes) = &doc.nodes else {
                errors.push("explicit mode requires a 'nodes' list".to_string());
                return Err(errors);
            };
            let Some(edges) = &doc.edges else {
                errors.push("explicit mode requires an 'edges' list".to_string());
                return Err(errors);
            };
            if nodes.is_empty() {
                errors.push("explicit mode requires at least one node".to_string());
            }
            if edges.is_empty() {
                errors.push("explicit mode requires at least one edge".to_string());
            }
            if let Some(layout) = &doc.layout {
                validate_layout(layout, &mut errors);
            }
            if let Some(config) = &doc.config {
                validate_config(config, &mut errors);
            }
            let max_floor = doc.config.as_ref().map(|c| c.floors)
                .or_else(|| doc.layout.as_ref().map(|l| l.floors));
            validate_nodes(nodes, vocab, max_floor, &mut errors);
            let node_ids: HashSet<u32> = nodes.iter().map(|n| n.id).collect();
            validate_edges(edges, &node_ids, vocab, &mut errors);
            validate_key_pairing(nodes, edges, &mut errors);
            if let Some(content) = &doc.content {
                validate_content(content, &node_ids, vocab, &mut errors);
            }
        }
    }

    if errors.is_empty() {
        Ok(())
    } else {
        Err(errors)
    }
}

fn validate_config(config: &crate::model::Config, errors: &mut Vec<String>) {
    if !(64..=512).contains(&config.width) {
        errors.push(format!("config.width must be in [64,512], got {}", config.width));
    }
    if !(64..=512).contains(&config.length) {
        errors.push(format!("config.length must be in [64,512], got {}", config.length));
    }
    if !(1..=4).contains(&config.floors) {
        errors.push(format!("config.floors must be in [1,4], got {}", config.floors));
    }
    if !(16..=64).contains(&config.floor_height) {
        errors.push(format!("config.floorHeight must be in [16,64], got {}", config.floor_height));
    }
    let s = config.style.structured + config.style.vertical + config.style.cavern;
    if (s - 1.0).abs() > 1e-6 {
        errors.push(format!("config.style weights must sum to 1.0, got {s}"));
    }
}

fn validate_layout(layout: &crate::model::Layout, errors: &mut Vec<String>) {
    if !(64..=512).contains(&layout.width) {
        errors.push(format!("layout.width must be in [64,512], got {}", layout.width));
    }
    if !(64..=512).contains(&layout.length) {
        errors.push(format!("layout.length must be in [64,512], got {}", layout.length));
    }
    if !(1..=4).contains(&layout.floors) {
        errors.push(format!("layout.floors must be in [1,4], got {}", layout.floors));
    }
    if !(16..=64).contains(&layout.floor_height) {
        errors.push(format!("layout.floorHeight must be in [16,64], got {}", layout.floor_height));
    }
}

fn validate_nodes(nodes: &[NodeDef], vocab: &Vocab, max_floor: Option<u32>, errors: &mut Vec<String>) {
    let mut seen = HashSet::new();
    let mut sorted_ids: Vec<u32> = nodes.iter().map(|node| node.id).collect();
    sorted_ids.sort_unstable();
    for (expected, actual) in sorted_ids.iter().enumerate() {
        if *actual != expected as u32 {
            errors.push(format!(
                "node ids must be dense 0..n-1; expected {}, got {}",
                expected, actual
            ));
            break;
        }
    }
    let mut entrances = 0usize;
    let mut bosses = 0usize;
    for node in nodes {
        if !seen.insert(node.id) {
            errors.push(format!("duplicate node id: {}", node.id));
        }
        if let Some(floors) = max_floor {
            if node.floor >= floors {
                errors.push(format!(
                    "node {} floor {} is outside configured floors {}",
                    node.id, node.floor, floors
                ));
            }
        }
        if !vocab.has_role(&node.role) {
            errors.push(format!("unknown role '{}' on node {}", node.role, node.id));
        }
        if let Some(a) = &node.archetype {
            if !vocab.has_archetype(a) {
                errors.push(format!("unknown archetype '{a}' on node {}", node.id));
            }
        }
        if node.key_id.is_some() && node.role != "miniboss" && node.role != "puzzle" {
            errors.push(format!(
                "keyId is only allowed on miniboss/puzzle roles, node {} has role {}",
                node.id, node.role
            ));
        }
        match node.role.as_str() {
            "entrance" => entrances += 1,
            "boss" => bosses += 1,
            _ => {}
        }
    }
    if entrances != 1 {
        errors.push(format!("exactly one entrance node required, found {entrances}"));
    }
    if bosses != 1 {
        errors.push(format!("exactly one boss node required, found {bosses}"));
    }
}

fn validate_edges(edges: &[EdgeDef], node_ids: &HashSet<u32>, vocab: &Vocab, errors: &mut Vec<String>) {
    for edge in edges {
        if !vocab.has_edge_type(&edge.etype) {
            errors.push(format!("unknown edge type '{}'", edge.etype));
        }
        if !node_ids.contains(&edge.from) {
            errors.push(format!("edge from references unknown node {}", edge.from));
        }
        if !node_ids.contains(&edge.to) {
            errors.push(format!("edge to references unknown node {}", edge.to));
        }
        if edge.from == edge.to {
            errors.push(format!("self-edge not allowed: {}", edge.from));
        }
        if edge.etype == "locked" && edge.required_key.is_none() {
            errors.push(format!(
                "locked edge {}->{} requires requiredKey",
                edge.from, edge.to
            ));
        }
        if edge.etype != "locked" && edge.required_key.is_some() {
            errors.push(format!(
                "non-locked edge {}->{} must not set requiredKey",
                edge.from, edge.to
            ));
        }
    }
}

/// Every LOCKED edge's required key must be produced by some node's keyId.
fn validate_key_pairing(nodes: &[NodeDef], edges: &[EdgeDef], errors: &mut Vec<String>) {
    let produced: HashSet<&str> = nodes
        .iter()
        .filter_map(|n| n.key_id.as_deref())
        .collect();
    for edge in edges {
        if edge.etype == "locked" {
            let key = edge.required_key.as_deref().unwrap_or_default();
            if !produced.contains(key) {
                errors.push(format!(
                    "locked edge {}->{} requires key '{key}' which no node produces",
                    edge.from, edge.to
                ));
            }
        }
    }
}

fn validate_content(
    content: &crate::model::Content,
    node_ids: &HashSet<u32>,
    vocab: &Vocab,
    errors: &mut Vec<String>,
) {
    for (id, room) in &content.rooms {
        if !node_ids.contains(id) {
            errors.push(format!("content references unknown node {id}"));
        }
        for s in &room.spawners {
            if !vocab.has_entity(&s.entity) {
                errors.push(format!("unknown spawner entity '{}' in room {id}", s.entity));
            }
        }
        for c in &room.chests {
            if c.loot_table.trim().is_empty() {
                errors.push(format!("empty lootTable in room {id}"));
            }
        }
        for t in &room.traps {
            if t.kind != "pressure_plate" && t.kind != "pit" {
                errors.push(format!("unknown trap kind '{}' in room {id}", t.kind));
            }
        }
        for l in &room.locks {
            if l.key_id.trim().is_empty() {
                errors.push(format!("empty lock key_id in room {id}"));
            }
        }
        for k in &room.keys {
            if k.key_id.trim().is_empty() {
                errors.push(format!("empty key key_id in room {id}"));
            }
        }
    }
}
