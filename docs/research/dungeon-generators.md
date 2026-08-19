# Ingested dungeon-generator notes

Notes from external code and articles. Ideas only — this repo does not vendor those engines.

## Sources

1. **Tom Coxon, Metazelda** — [github.com/tcoxon/metazelda](https://github.com/tcoxon/metazelda)  
   Java library used for Lenna's Inception. Algorithm documented in the README (`DungeonGenerator.generate()`).

2. **Joris Dormans / Unexplored — cyclic dungeon generation**  
   - Boris the Brave, *Dungeon Generation in Unexplored* (2021-04-10): https://www.boristhebrave.com/2021/04/10/dungeon-generation-in-unexplored/  
   - Boris the Brave, *Lock and Key Dungeons* (2021-02-27): https://www.boristhebrave.com/2021/02/27/lock-and-key-dungeons/  
   - Dormans & Bakkes, *Generating Missions and Spaces for Adaptable Play Experiences* (PDF cited from the lock-and-key article)

3. **Ahmed Khalifa, GraphDungeonGenerator** — [github.com/amidos2006/GraphDungeonGenerator](https://github.com/amidos2006/GraphDungeonGenerator)  
   Mission-graph grammar (`addKeyLock`, `addLever`, access levels) + 2D layout, based on Dormans.

4. **The Shaggy Dev, *An introduction to procedural lock and key dungeon generation*** (2021-12-17): https://shaggydev.com/2021/12/17/lock-key-dungeon-generation/  
   Big-key vs small-key vs stateful locks; tree construction that places each key on an earlier node.

## Techniques (mapped to this pipeline)

| Technique | Where it lives here | This iteration? |
|-----------|---------------------|-----------------|
| **Mission graph first, layout second** (Dormans, GraphDungeonGenerator, Boris) | Already: `ProgressionGraphGenerator` → `FloorPlanner` → `ConnectorRouter` | Keep |
| **Key-levels / access levels** (Metazelda, GraphDungeonGenerator) | Implicit one-level spine; only the boss door is a *required* lock | **Apply:** insert a second required lock so key-level 1 exists before the boss |
| **`addKeyLock` grammar** (GraphDungeonGenerator): lock on the path, key on a branch from the node before the lock | Spine is a free PATH until checkpoint→boss | **Apply:** `hub --PATH--> gate-key combat`, first combat `--LOCKED(key_gate)-->` rest of spine |
| **Keys always before locks by construction** (Metazelda, Shaggy Dev big-keys) | Already true for miniboss/puzzle | Keep; gate key is a hub leaf so it cannot sit behind its own lock |
| **Graphify only same-precondition rooms** (Metazelda): unconditional extra edges only inside one key-level | Loops are random pairs among non-boss nodes | **Apply:** when `maxLoops >= 1`, always add at least one LOOP whose endpoints share a key-level and have tree distance ≥ 2 |
| **Major cycle types** (Dormans/Unexplored: 24 cycle templates on two arcs) | `MissionGrammar` gauntlet / hub-and-wings / split-merge | **Applied** (3 templates, style-weighted) |
| **One-way valves / Door To Before** (Unexplored) | Edges are bidirectional | **Defer:** needs a one-way edge type so a return path does not bypass a lock |
| **Small keys consumed on use** (Shaggy Dev, Zelda) | Keys are reusable booleans | **Defer:** `GraphValidator` would need inventory counts |
| **Switch/stateful locks** (Metazelda `-switches`) | No switch symbol | **Defer** |
| **Intensity / tension curve then place keys in hottest room** (Metazelda, Ashmore) | Difficulty is `1 + depth/3` on spawners | **Defer** |
| **Linearity optimization** (Metazelda LinearDungeonGenerator) | Not measured | **Defer** |
| **Style mix drives grammar** | StyleMix only flavored tiles | **Applied:** structured→gauntlet, vertical→split-merge, cavern→hub-and-wings |
| **Lever linking high access-level back to low** (GraphDungeonGenerator `addLever`) | Would bypass locks unless one-way | **Defer** (same as valves) |

## Chosen for this iteration

1. **Second required big-key** (`addKeyLock` + Metazelda key-level 1).  
   Every procedural graph has `key_gate` on a combat leaf off the hub, and the first spine combat's forward edge is `LOCKED` with that key. The miniboss key still locks the boss. Reaching the boss requires two keys in order.

2. **Designed same-key-level cycle** (Metazelda graphify, Dormans minor cycle).  
   If `maxLoops >= 1`, place at least one `LOOP` between two rooms that are reachable with the same keys and are not already adjacent. Random chords that cross a lock remain forbidden.

## Deferred (Next / Future)

- Named major-cycle grammars and style-mix → grammar
- One-way return edges
- Small keys, switches, intensity-based key placement
- Full Ludoscope-style graph rewriting
