use std::fs;
use std::path::Path;

/// The shared vocabulary consumed by both the Rust compiler and the Java
/// runtime backstop. Single checked-in source of truth (repo-root vocab.json);
/// values are the authoritative Java enums lowercased.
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
        let text = fs::read_to_string(path)
            .map_err(|e| format!("failed to read {}: {e}", path.display()))?;
        serde_json::from_str(&text)
            .map_err(|e| format!("failed to parse {}: {e}", path.display()))
    }

    pub fn has_block(&self, id: &str) -> bool {
        self.blocks.iter().any(|s| s == id)
    }
    pub fn has_archetype(&self, id: &str) -> bool {
        self.archetypes.iter().any(|s| s == id)
    }
    pub fn has_role(&self, id: &str) -> bool {
        self.roles.iter().any(|s| s == id)
    }
    pub fn has_edge_type(&self, id: &str) -> bool {
        self.edge_types.iter().any(|s| s == id)
    }
    pub fn has_decoration_type(&self, id: &str) -> bool {
        self.decoration_types.iter().any(|s| s == id)
    }
    pub fn has_entity(&self, id: &str) -> bool {
        self.entities.iter().any(|s| s == id)
    }
}
