# Extras Party Matchmaking Design

## Goal

Add full party matchmaking for Dungeoneer while using `extras-api` as the source of truth for persistent party membership.

## Context

Dungeoneer currently supports one globally active dungeon generation/paste flow and has no party or matchmaking state. The Extras API publishes `dev.mintychochip.api.PartyService`, `Party`, and related value types, but does not publish queue, match, teleport, or dungeon-session APIs.

The Extras repository has no stable release tags. Its API artifact is published as `dev.mintychochip:extras-api` to authenticated GitHub Packages. Dependency coordinates must be pinned only after authenticated package verification; matchmaking code must remain isolated behind the API boundary.

## Architecture

A Bukkit-free matchmaking state machine lives in `dungeon-core`. It stores immutable queue entries containing party ID, leader UUID, ordered member UUIDs, selected dungeon/spec, and enqueue time. It receives a `PartyDirectory` abstraction that returns a fresh party snapshot for validation.

The Paper plugin owns the adapter: service-manager lookup for `PartyService`, command parsing, scheduler ticks, player notifications, quit cleanup, plugin-disable cleanup, and handoff to dungeon generation. Extras remains the owner of party persistence and party lifecycle operations. Dungeoneer does not implement a `/party leave` command.

Dungeon launch uses an explicit match/session context carrying match ID and participant UUIDs. It must not infer ownership from the global latest-dungeon registry entry.

## Match rules

- Default `match-max-players` is 4 and is configurable.
- Default `match-timeout-seconds` is 60 and is configurable.
- Only a party leader may queue or cancel the party.
- A party may have at most one queue entry; no player may appear in two queue entries.
- Queue entries are FIFO and parties are indivisible.
- Matching greedily considers the queue head. It adds the next party only if the complete party fits the remaining capacity. It never skips a party to pull a later party forward.
- A party larger than `match-max-players` is rejected at queue time with an explicit error; it is never split.
- Before forming a match, every candidate is re-read from `PartyService`. Missing parties, changed membership, changed leader, or changed party IDs invalidate and remove the stale entry with notification.
- A full match launches immediately.
- When the oldest entry reaches timeout, launch the largest FIFO prefix that fits the configured capacity, even if it is below capacity. Retain every later party that cannot fit; do not silently drop or requeue it behind newer entries.
- `drainMatches()` returns formed matches once and removes them from the pending-match buffer; queue retention is observable through the queue-status API.
- Cancellation removes only the caller's party entry.
- Player quit removes any queue entry containing that UUID. Plugin disable clears the queue and cancels active match work.
- A party larger than `match-max-players` is rejected at queue time with an explicit error; it is never split and therefore cannot block the FIFO queue.
## User-facing surface

Dungeoneer adds:

- `/dungeon party queue <spec>` — queue the sender's current Extras party.
- `/dungeon party cancel` — cancel the sender's party queue entry.
- `/dungeon party status` — report queue/match state.

Party creation, invitation, acceptance, leaving, kicking, and disbanding remain Extras-owned operations. Dungeoneer only consumes `PartyService` snapshots and invalidates stale matchmaking entries before launch.

## Failure handling

- Missing Extras service: return a clear unavailable error and mutate no queue state.
- Invalid or oversized party: reject without queue mutation.
- Party mutation after queueing: remove the stale entry before launch and notify the leader.
- Dungeon generation or paste failure: remove the match/session and notify all members.
- Disconnect or shutdown: remove affected queue entries and cancel active work.
- All Bukkit API access remains on the server thread; pure matching transitions remain server-independent.

## Testing

Pure tests cover leader authorization, duplicate queue attempts, duplicate player ownership, FIFO grouping, exact capacity, oversized parties, stale snapshots, timeout prefix behavior, retention of parties that do not fit, cancellation, quit cleanup, and shutdown cleanup. Plugin tests cover command parsing/settings. A live Paper-server walkthrough is an optional integration check because the current repository has no server harness.
