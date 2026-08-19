# Dungeon Generation — Living Spec

> Status: active
> Last updated: 2026-08-19

## Intent

Generated dungeons should feel like designed labyrinths: a readable critical path, real lock-and-key, rooms that look like their role, and walkable corridors. Solvability and determinism stay non-negotiable.

## Boundaries

### In scope
- Procedural graph grammar, tile placement, corridor geometry, decoration, bundled tileset and showcase specs

### Out of scope / non-goals
- Wave-function collapse or voxel CA rooms
- Matchmaking / party extras
- Hand-authored exact coordinates

## Invariants

- Exactly one entrance and one boss; key-aware BFS from entrance reaches the boss
- Procedural graphs have two required big-keys: `key_gate` then `key_miniboss`
- Loops and shortcuts never make a locked destination reachable without its key
- Extra loops stay inside one key-level (Metazelda graphify) when `maxLoops >= 1`
- When a puzzle and a treasure both exist, at least one treasure is gated by the puzzle key
- Critical-path length (PATH+LOCKED hops, ignoring loops/shortcuts) grows with node budget
- Authored tiles never overlap on a floor; corridors do not require walking through unrelated rooms
- Corridor interiors are carved (`cave_air`) and walled; unused world blocks cannot block the hall
- Used ports open; rooms are distinct per role/archetype, not one cube for everything

## Implementation guidance

- Graph first, then tiles, then routes, then decorations. Do not invent room voxels in `BlueprintBuilder`.
- Prefer port-aligned neighbor placement over scanline packing.
- One stacked stair/ladder shaft per dungeon, reused across floors.
- Tests must fail for boring output (path length, lock integrity, corridor walls, distinct tile ids), not only for crashes.

## Current

- [x] Graph-first pipeline, solvability validator, authored-tile planner
- [x] Neighbor-first placement and stacked shafts
- [x] Corridor walls + carved interiors
- [x] Spine that grows with budget; puzzle-then-lock; no lock-bypassing chords
- [x] Distinct tileset (not one 16³ cube)
- [x] Lights in every occupied room; doors that stay open and face the hall
- [x] Showcase `tower_of_trials` as a multi-floor keyed run
- [x] Second required gate key (`addKeyLock`) and same-key-level designed cycles
- [x] Named major-cycle grammars (gauntlet / hub-and-wings / split-merge)
- [x] Style mix drives grammar, not only labels
- [x] VERTICAL archetypes (`atrium`, `stair_well`)
- [x] Real loot tables and dispenser traps

## Next

- [ ] Live Paper walkthrough of tower_of_trials
- [ ] One-way return valves
- [ ] Intensity-based key placement (Metazelda)

## Future

- [ ] Small keys; switch puzzles
- [ ] Corridor tiles / edge bundling

## Decisions log

| Date | Decision | Why |
|------|----------|-----|
| 2026-08-19 | Keep graph-first + NBT tiles; fix policy and catalog | Engine is sound; quality is starved of tiles and placement/lock policy |
| 2026-08-19 | Apply Metazelda key-levels + GraphDungeonGenerator `addKeyLock` + same-key-level graphify loops | Ingested sources; second required lock is the smallest observable mission-graph change |
| 2026-08-19 | Named grammars (gauntlet / hub-and-wings / split-merge) selected from style mix | Unexplored major cycles; structured/vertical/cavern now change topology |
| 2026-08-19 | VERTICAL archetypes plus classpath loot tables and dispenser traps | Remaining Next items the user asked to implement |
