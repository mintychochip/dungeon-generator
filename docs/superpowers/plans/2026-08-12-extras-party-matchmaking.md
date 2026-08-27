# Extras Party Matchmaking Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add tested FIFO whole-party matchmaking backed by Extras `PartyService` snapshots.

**Architecture:** Keep matchmaking rules in a Bukkit-free `dungeon-core` state machine. Add a Paper adapter that resolves the Extras party service, parses queue/cancel/status commands, removes entries on quit/disable, and launches matched rosters through an explicit plugin-side match context. Do not duplicate Extras party persistence or implement party lifecycle commands.

**Tech Stack:** Java 25, Gradle, JUnit 5, Paper API, Extras `PartyService` API boundary.

## Global Constraints

- Queue entries are immutable party ID/member snapshots.
- FIFO grouping is whole-party and never skips the queue head.
- `match-max-players` defaults to 4; oversized parties are rejected at enqueue.
- `match-timeout-seconds` defaults to 60; timeout launches the largest fitting FIFO prefix and retains later parties.
- Party state is read from Extras; Dungeoneer does not persist or mutate party membership.
- Existing unrelated dirty worktree changes must remain untouched.

---

### Task 1: Add pure matchmaking state machine

**Files:**
- Create: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/matchmaking/PartySnapshot.java`
- Create: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/matchmaking/MatchQueueEntry.java`
- Create: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/matchmaking/MatchGroup.java`
- Create: `dungeon-core/src/main/java/dev/dungeonlab/dungeoneer/core/matchmaking/Matchmaker.java`
- Test: `dungeon-core/src/test/java/dev/dungeonlab/dungeoneer/core/matchmaking/MatchmakerTest.java`

**Interfaces:**
- `PartySnapshot(UUID partyId, UUID leaderId, List<UUID> memberIds)` validates non-null IDs, non-empty members, leader membership, defensive immutable copy.
- `Matchmaker(int maxPlayers, Duration timeout, Clock clock)` exposes `enqueue(UUID actor, PartySnapshot party, String spec)`, `cancel(UUID actor)`, `removePlayer(UUID playerId)`, `tick()`, `queuedParty(UUID partyId)`, and `clear()`.
- `MatchGroup(UUID matchId, String spec, List<PartySnapshot> parties)` exposes immutable participants and total size.
- Results are explicit enums/records for success, unauthorized, duplicate, oversized, stale, absent, and formed match.

- [ ] **Step 1: Write failing tests** for leader-only enqueue/cancel, duplicate party/player rejection, oversized rejection, FIFO exact capacity, timeout prefix, retention of non-fitting parties, quit cleanup, and clear.
- [ ] **Step 2: Run `./gradlew :dungeon-core:test --tests '*MatchmakerTest'` and confirm failure because classes do not exist.**
- [ ] **Step 3: Implement the immutable records and synchronized queue transitions.**
- [ ] **Step 4: Run the focused test and confirm all matchmaking cases pass.**
- [ ] **Step 5: Commit the pure matchmaking unit with `feat(core): add FIFO party matchmaking state machine`.**

### Task 2: Add plugin matchmaking settings and command parsing

**Files:**
- Modify: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/PluginSettings.java`
- Modify: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/DungeonCommandParser.java`
- Test: `dungeon-plugin/src/test/java/dev/dungeonlab/dungeoneer/plugin/PluginSettingsTest.java`
- Test: `dungeon-plugin/src/test/java/dev/dungeonlab/dungeoneer/plugin/DungeonCommandParserTest.java`

**Interfaces:**
- Add `matchMaxPlayers()` and `matchTimeoutSeconds()` to `PluginSettings` with defaults `4` and `60`.
- Add pure party request variants for `queue <spec>`, `cancel`, and `status`.

- [ ] **Step 1: Add failing settings/parser tests for defaults, configured bounds, and malformed party commands.**
- [ ] **Step 2: Run focused plugin tests and confirm the new assertions fail.**
- [ ] **Step 3: Implement validation and parser variants without changing existing dungeon command behavior.**
- [ ] **Step 4: Run focused tests and confirm they pass.**
- [ ] **Step 5: Commit as `feat(plugin): parse party matchmaking settings and commands`.**

### Task 3: Add Extras party service boundary

**Files:**
- Create: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/PartyDirectory.java`
- Create: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/ExtrasPartyDirectory.java`
- Modify: `dungeon-plugin/build.gradle.kts`
- Modify: `dungeon-plugin/src/main/resources/plugin.yml`
- Modify: `dungeon-plugin/src/main/resources/config.yml`

**Interfaces:**
- `PartyDirectory` exposes `Optional<PartySnapshot> partyOf(UUID playerId)` and `boolean available()`.
- `ExtrasPartyDirectory` resolves `PartyService` from `Bukkit.getServicesManager()` and maps immutable Extras `Party` snapshots to core `PartySnapshot`.
- Dependency coordinates/repository must be configurable or pinned only after authenticated package verification; do not add an unresolvable anonymous repository dependency.

- [ ] **Step 1: Add boundary tests using a fake directory and verify no Bukkit calls occur in core tests.**
- [ ] **Step 2: Add the dependency/repository configuration only if a clean dependency resolution check succeeds; otherwise keep the adapter source isolated behind the documented compile-time contract and report the blocker.**
- [ ] **Step 3: Add config keys and command permissions/usage.**
- [ ] **Step 4: Run plugin compilation/resource processing.**
- [ ] **Step 5: Commit as `feat(plugin): expose Extras party service boundary`.**

### Task 4: Wire queue lifecycle into the Paper plugin

**Files:**
- Create: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/PartyMatchmakingService.java`
- Modify: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/DungeonCommand.java`
- Modify: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/DungeoneerPlugin.java`
- Create or modify: `dungeon-plugin/src/main/java/dev/dungeonlab/dungeoneer/plugin/PartyLifecycleListener.java`
- Test: focused adapter tests where existing conventions allow

**Interfaces:**
- Service owns `Matchmaker`, validates fresh party snapshots immediately before forming a match, schedules periodic ticks, and notifies leaders/members.
- Existing `/dungeon generate|load|info` behavior remains unchanged.
- Party queue commands delegate to the service; active dungeon generation remains serialized until session context integration is proven.

- [ ] **Step 1: Write failing adapter tests for unavailable service, queue/cancel/status dispatch, quit removal, and disable clear.**
- [ ] **Step 2: Run focused tests and confirm failure.**
- [ ] **Step 3: Implement lifecycle wiring with main-thread-only Bukkit operations.**
- [ ] **Step 4: Run focused plugin tests and a plugin compilation smoke check.**
- [ ] **Step 5: Commit as `feat(plugin): wire party matchmaking lifecycle`.**

### Task 5: Verify integration and review

**Files:**
- Modify: `README.md` only if the implemented command/config contract is complete and verified.

- [ ] **Step 1: Run `./gradlew :dungeon-core:test :dungeon-plugin:test`.**
- [ ] **Step 2: Run `./gradlew clean build` and record dependency/resource failures separately from code failures.**
- [ ] **Step 3: Request a code review against the implementation diff.**
- [ ] **Step 4: Fix critical/important findings with focused tests.**
- [ ] **Step 5: Audit every design requirement and only then complete the goal.**
- Test implementation corrections: capture `drainMatches()` once, assert timeout output, and assert retained queue state through `queuedParty`; `drainMatches()` is destructive.
