use crate::model::Document;
use crate::vocab::Vocab;

/// Applies defaults and canonical casing, then validates the normalized
/// document. Deterministic: same input, same output.
pub fn normalize(doc: &mut Document, vocab: &Vocab) -> Result<(), Vec<String>> {
    if let Some(tileset) = &mut doc.tileset {
        *tileset = tileset.trim().to_string();
    }

    // Canonical lowercase for vocabulary-driven strings (roles, archetypes,
    // edge types, entities) and whitespace stripping on free-form strings.
    if let Some(nodes) = &mut doc.nodes {
        for node in nodes {
            node.role = node.role.trim().to_lowercase();
            if let Some(a) = &mut node.archetype {
                *a = a.trim().to_lowercase();
            }
            if let Some(k) = &mut node.key_id {
                *k = k.trim().to_string();
            }
        }
    }
    if let Some(edges) = &mut doc.edges {
        for edge in edges {
            edge.etype = edge.etype.trim().to_lowercase();
            if let Some(k) = &mut edge.required_key {
                *k = k.trim().to_string();
            }
        }
    }
    if let Some(content) = &mut doc.content {
        for room in content.rooms.values_mut() {
            for s in &mut room.spawners {
                s.entity = s.entity.trim().to_lowercase();
            }
            for c in &mut room.chests {
                c.loot_table = c.loot_table.trim().to_string();
            }
            for t in &mut room.traps {
                t.kind = t.kind.trim().to_lowercase();
            }
            for l in &mut room.locks {
                l.key_id = l.key_id.trim().to_string();
            }
            for k in &mut room.keys {
                k.key_id = k.key_id.trim().to_string();
            }
        }
    }

    // Drop optional fields that normalized to empty strings.
    if let Some(nodes) = &mut doc.nodes {
        for node in nodes {
            if node.archetype.as_deref().is_some_and(|s| s.is_empty()) {
                node.archetype = None;
            }
            if node.key_id.as_deref().is_some_and(|s| s.is_empty()) {
                node.key_id = None;
            }
        }
    }
    if let Some(edges) = &mut doc.edges {
        for edge in edges {
            if edge.required_key.as_deref().is_some_and(|s| s.is_empty()) {
                edge.required_key = None;
            }
        }
    }

    // Authoring syntax: one complete config always results. Explicit mode may
    // use `layout` instead of `config`; both together are ambiguous and
    // rejected before any other normalization. Mode-irrelevant fields are
    // rejected, never silently dropped from the canonical document.
    match doc.mode {
        crate::model::Mode::Parameter => {
            if doc.nodes.is_some()
                || doc.edges.is_some()
                || doc.content.is_some()
                || doc.layout.is_some()
            {
                let mut extra = Vec::new();
                if doc.nodes.is_some() {
                    extra.push("nodes");
                }
                if doc.edges.is_some() {
                    extra.push("edges");
                }
                if doc.content.is_some() {
                    extra.push("content");
                }
                if doc.layout.is_some() {
                    extra.push("layout");
                }
                return Err(vec![format!(
                    "parameter mode does not accept {}: {}",
                    extra.join(", "),
                    if extra.len() == 1 { "field" } else { "fields" }
                )]);
            }
            if doc.config.is_none() {
                return Err(vec!["parameter mode requires a 'config' block".to_string()]);
            }
        }
        crate::model::Mode::Explicit => {
            if doc.tuning.is_some() {
                return Err(vec!["explicit mode does not accept tuning".to_string()]);
            }
            match (doc.config.as_ref(), doc.layout.as_ref()) {
                (Some(_), Some(_)) => {
                    return Err(vec![
                        "explicit mode: config and layout are ambiguous; keep exactly one"
                            .to_string(),
                    ]);
                }
                (None, None) => {
                    return Err(vec![
                        "explicit mode requires a 'config' block or a 'layout' block".to_string(),
                    ]);
                }
                (config, layout) => {
                    if let (None, Some(l)) = (config, layout) {
                        doc.config = Some(crate::model::Config {
                            seed: 0,
                            width: l.width,
                            length: l.length,
                            floors: l.floors,
                            floor_height: l.floor_height,
                            style: crate::model::StyleMix {
                                structured: 0.7,
                                vertical: 0.2,
                                cavern: 0.1,
                            },
                        });
                    }
                }
            }
        }
    }
    doc.layout = None;

    crate::validate::validate(doc, vocab)?;

    Ok(())
}
