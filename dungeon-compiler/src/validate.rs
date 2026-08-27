use std::collections::{HashMap, HashSet};

use crate::model::{Document, EdgeDef, Mode, NodeDef, StyleMix};
use crate::vocab::Vocab;

/// Semantic validation of a parsed document. Mirrors the Java-side caps and
/// the GraphValidator solvability contract structurally: every LOCKED edge's
/// required key must be produced by some node's keyId.
pub fn validate(doc: &Document, vocab: &Vocab) -> Result<(), Vec<String>> {
    let mut errors: Vec<String> = Vec::new();

    if doc.spec != 1 {
        errors.push(format!(
            "unsupported spec version: {}, expected 1",
            doc.spec
        ));
    }
    if let Some(tileset) = doc.tileset.as_deref() {
        if tileset.trim().is_empty() {
            errors.push("tileset must not be blank".to_string());
        }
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
                    errors.push(format!(
                        "tuning.nodeBudget must be 0 or in [8,24], got {}",
                        tuning.node_budget
                    ));
                }
                if tuning.max_loops > 2 {
                    errors.push(format!(
                        "tuning.maxLoops must be in [0,2], got {}",
                        tuning.max_loops
                    ));
                }
                if tuning.max_shortcuts > 1 {
                    errors.push(format!(
                        "tuning.maxShortcuts must be in [0,1], got {}",
                        tuning.max_shortcuts
                    ));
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
            let max_floor = doc
                .config
                .as_ref()
                .map(|c| c.floors)
                .or_else(|| doc.layout.as_ref().map(|l| l.floors));
            validate_nodes(nodes, vocab, max_floor, &mut errors);
            let node_ids: HashSet<u32> = nodes.iter().map(|n| n.id).collect();
            validate_edges(edges, &node_ids, vocab, &mut errors);
            validate_key_pairing(nodes, edges, &mut errors);
            validate_graph_semantics(nodes, edges, &mut errors);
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
    validate_dimensions(
        "config",
        config.width,
        config.length,
        config.floors,
        config.floor_height,
        errors,
    );
    validate_style("config.style", &config.style, errors);
}

fn validate_layout(layout: &crate::model::Layout, errors: &mut Vec<String>) {
    validate_dimensions(
        "layout",
        layout.width,
        layout.length,
        layout.floors,
        layout.floor_height,
        errors,
    );
}

fn validate_dimensions(
    prefix: &str,
    width: u32,
    length: u32,
    floors: u32,
    floor_height: u32,
    errors: &mut Vec<String>,
) {
    if !(64..=512).contains(&width) {
        errors.push(format!("{prefix}.width must be in [64,512], got {width}"));
    }
    if !(64..=512).contains(&length) {
        errors.push(format!("{prefix}.length must be in [64,512], got {length}"));
    }
    if !(1..=4).contains(&floors) {
        errors.push(format!("{prefix}.floors must be in [1,4], got {floors}"));
    }
    if !(16..=64).contains(&floor_height) {
        errors.push(format!(
            "{prefix}.floorHeight must be in [16,64], got {floor_height}"
        ));
    }
    let volume = width as u64 * length as u64 * floors as u64 * floor_height as u64;
    if volume > 16_777_216 {
        errors.push(format!(
            "{prefix} volume {volume} exceeds max 16777216 cells"
        ));
    }
}

fn validate_style(prefix: &str, style: &StyleMix, errors: &mut Vec<String>) {
    for (name, weight) in [
        ("structured", style.structured),
        ("vertical", style.vertical),
        ("cavern", style.cavern),
    ] {
        if !(0.0..=1.0).contains(&weight) {
            errors.push(format!("{prefix}.{name} weight out of range: {weight}"));
        }
    }
    let sum = style.structured + style.vertical + style.cavern;
    if !sum.is_finite() || (sum - 1.0).abs() > 1e-6 {
        errors.push(format!("{prefix} weights must sum to 1.0, got {sum}"));
    }
}

fn validate_nodes(
    nodes: &[NodeDef],
    vocab: &Vocab,
    max_floor: Option<u32>,
    errors: &mut Vec<String>,
) {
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
        errors.push(format!(
            "exactly one entrance node required, found {entrances}"
        ));
    }
    if bosses != 1 {
        errors.push(format!("exactly one boss node required, found {bosses}"));
    }
}

fn validate_edges(
    edges: &[EdgeDef],
    node_ids: &HashSet<u32>,
    vocab: &Vocab,
    errors: &mut Vec<String>,
) {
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
    let produced: HashSet<&str> = nodes.iter().filter_map(|n| n.key_id.as_deref()).collect();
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

/// Physical connectivity (ignoring locks) plus key-aware solvability: the
/// boss must be reachable with only keys obtainable before their locks.
fn validate_graph_semantics(nodes: &[NodeDef], edges: &[EdgeDef], errors: &mut Vec<String>) {
    let by_id: HashMap<u32, &NodeDef> = nodes.iter().map(|n| (n.id, n)).collect();
    let entrance = nodes.iter().find(|n| n.role == "entrance");
    let boss = nodes.iter().find(|n| n.role == "boss");
    let (Some(entrance), Some(boss)) = (entrance, boss) else {
        return; // cardinality errors are reported by validate_nodes
    };

    let mut adjacency: HashMap<u32, Vec<(u32, &EdgeDef)>> = HashMap::new();
    for edge in edges {
        adjacency
            .entry(edge.from)
            .or_default()
            .push((edge.to, edge));
        adjacency
            .entry(edge.to)
            .or_default()
            .push((edge.from, edge));
    }

    // Physical connectivity ignoring locks. The entrance is always included
    // (a graph with only the entrance and the boss, plus no edges, must
    // report the boss as unreachable).
    let reachable_ignoring_locks = {
        let mut seen = HashSet::new();
        let mut stack = vec![entrance.id];
        while let Some(current) = stack.pop() {
            if !seen.insert(current) {
                continue;
            }
            if let Some(neighbors) = adjacency.get(&current) {
                stack.extend(neighbors.iter().map(|(next, _)| *next));
            }
        }
        seen
    };
    for node in nodes {
        if !reachable_ignoring_locks.contains(&node.id) {
            errors.push(format!(
                "node {} is not reachable from the entrance",
                node.id
            ));
        }
    }

    // Key-aware solvability: adjacency stores directed (neighbor, edge)
    // pairs so a free parallel path between two nodes remains traversable
    // even when a locked sibling requires a key. Restart sweeps until no new
    // key is gained, so edges locked behind a newly acquired key are
    // revisited.
    let mut keys: HashSet<String> = HashSet::new();
    let mut gained_key = true;
    while gained_key {
        gained_key = false;
        let mut visited: HashSet<u32> = HashSet::new();
        let mut stack: Vec<u32> = vec![entrance.id];
        while let Some(current) = stack.pop() {
            if !visited.insert(current) {
                continue;
            }
            if current == boss.id {
                return; // solvable
            }
            if let Some(key) = by_id.get(&current).and_then(|n| n.key_id.as_deref()) {
                if keys.insert(key.to_string()) {
                    gained_key = true;
                }
            }
            if let Some(neighbors) = adjacency.get(&current) {
                for &(next, edge) in neighbors {
                    if edge.etype == "locked"
                        && !keys.contains(edge.required_key.as_deref().unwrap_or_default())
                    {
                        continue; // this edge is locked without the key
                    }
                    stack.push(next);
                }
            }
        }
    }
    errors.push(format!(
        "graph is not solvable: boss node {} is unreachable with the obtainable keys",
        boss.id
    ));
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
                errors.push(format!(
                    "unknown spawner entity '{}' in room {id}",
                    s.entity
                ));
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
