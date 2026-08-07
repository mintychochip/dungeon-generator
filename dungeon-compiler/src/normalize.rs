use crate::model::Document;
use crate::vocab::Vocab;

/// Applies defaults and canonical casing. Calls [`validate`] first so the
/// emitted document is always valid. Deterministic: same input, same output.
pub fn normalize(doc: &mut Document, vocab: &Vocab) -> Result<(), Vec<String>> {
    crate::validate::validate(doc, vocab)?;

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

    // Explicit mode: if a layout block is present, fold it into config so the
    // Java runtime always sees a complete DungeonConfig.
    if doc.mode == crate::model::Mode::Explicit {
        if let (Some(layout), None) = (&doc.layout, &doc.config) {
            doc.config = Some(crate::model::Config {
                seed: 0,
                width: layout.width,
                length: layout.length,
                floors: layout.floors,
                floor_height: layout.floor_height,
                style: crate::model::StyleMix {
                    structured: 0.7,
                    vertical: 0.2,
                    cavern: 0.1,
                },
            });
        }
    }

    Ok(())
}
