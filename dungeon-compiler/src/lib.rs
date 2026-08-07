pub mod model;
pub mod normalize;
pub mod validate;
pub mod vocab;

use vocab::Vocab;

/// Compiles an authored JSON dungeon definition into a validated, normalized
/// canonical document, or returns a list of human-readable errors.
pub fn compile(input: &str, vocab: &Vocab) -> Result<model::Document, Vec<String>> {
    let mut doc: model::Document = serde_json::from_str(input)
        .map_err(|e| vec![format!("invalid JSON: {e}")])?;
    normalize::normalize(&mut doc, vocab)?;
    Ok(doc)
}
