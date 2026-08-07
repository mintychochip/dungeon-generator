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
    let out = match args.iter().position(|a| a == "-o") {
        Some(i) => PathBuf::from(&args[i + 1]),
        None => PathBuf::from("build/compiled-specs"),
    };

    // Vocab lives at the repo root, relative to the invocation cwd (the
    // Gradle task runs with workingDir = repo root).
    let vocab = match Vocab::load(Path::new("vocab.json")) {
        Ok(v) => v,
        Err(e) => {
            eprintln!("{e}");
            std::process::exit(1);
        }
    };

    if let Err(e) = fs::create_dir_all(&out) {
        eprintln!("failed to create output dir {}: {e}", out.display());
        std::process::exit(1);
    }

    let mut failed = false;
    let entries = match fs::read_dir(&defs) {
        Ok(entries) => entries,
        Err(e) => {
            eprintln!("failed to read defs dir {}: {e}", defs.display());
            std::process::exit(1);
        }
    };

    for entry in entries {
        let path = entry.expect("read dir entry").path();
        if path.extension().and_then(|e| e.to_str()) != Some("json") {
            continue;
        }
        let input = match fs::read_to_string(&path) {
            Ok(text) => text,
            Err(e) => {
                eprintln!("failed to read {}: {e}", path.display());
                failed = true;
                continue;
            }
        };
        match compile(&input, &vocab) {
            Ok(doc) => {
                let name = path.file_stem().unwrap().to_string_lossy();
                let out_path = out.join(format!("{name}.dspec"));
                let text =
                    serde_json::to_string_pretty(&doc).expect("serialize canonical spec");
                if let Err(e) = fs::write(&out_path, text) {
                    eprintln!("failed to write {}: {e}", out_path.display());
                    failed = true;
                    continue;
                }
                println!("compiled {name}");
            }
            Err(errors) => {
                failed = true;
                eprintln!("{}:", path.display());
                for error in errors {
                    eprintln!("  - {error}");
                }
            }
        }
    }

    if failed {
        std::process::exit(1);
    }
}
