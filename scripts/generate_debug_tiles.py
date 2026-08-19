#!/usr/bin/env python3
"""Emit hollow-box structure NBTs plus a debug tileset manifest."""

from __future__ import annotations

import gzip
import json
import struct
from pathlib import Path

DATA_VERSION = 4671
ROOT = Path(__file__).resolve().parents[1] / "dungeon-plugin/src/main/resources/tilesets"


def w_u8(buf: bytearray, value: int) -> None:
    buf.append(value & 0xFF)


def w_u16(buf: bytearray, value: int) -> None:
    buf.extend(struct.pack(">H", value))


def w_i32(buf: bytearray, value: int) -> None:
    buf.extend(struct.pack(">i", value))


def w_str(buf: bytearray, text: str) -> None:
    encoded = text.encode("utf-8")
    w_u16(buf, len(encoded))
    buf.extend(encoded)


def named(buf: bytearray, tag: int, name: str) -> None:
    w_u8(buf, tag)
    w_str(buf, name)


def write_structure(path: Path, width: int, height: int, length: int, wall: str, ports: list[dict]) -> None:
    palette = ["minecraft:air", f"minecraft:{wall}"]
    openings = set()
    for port in ports:
        half = port["width"] // 2
        for delta in range(-half, half + 1):
            for y in range(1, min(5, height - 1)):
                if port["facing"] in ("north", "south"):
                    openings.add((port["x"] + delta, y, port["z"]))
                else:
                    openings.add((port["x"], y, port["z"] + delta))

    blocks: list[tuple[int, int, int, int]] = []
    for x in range(width):
        for y in range(height):
            for z in range(length):
                on_floor = y == 0
                on_ceiling = y == height - 1
                on_wall = x in (0, width - 1) or z in (0, length - 1)
                solid = (on_floor or on_ceiling or on_wall) and (x, y, z) not in openings
                blocks.append((x, y, z, 1 if solid else 0))

    payload = bytearray()
    named(payload, 10, "")
    named(payload, 3, "DataVersion")
    w_i32(payload, DATA_VERSION)
    named(payload, 8, "author")
    w_str(payload, "dungeoneer-fixture")
    named(payload, 11, "size")
    w_i32(payload, 3)
    w_i32(payload, width)
    w_i32(payload, height)
    w_i32(payload, length)
    named(payload, 9, "palette")
    w_u8(payload, 10)
    w_i32(payload, len(palette))
    for name in palette:
        named(payload, 8, "Name")
        w_str(payload, name)
        w_u8(payload, 0)
    named(payload, 9, "blocks")
    w_u8(payload, 10)
    w_i32(payload, len(blocks))
    for x, y, z, state in blocks:
        named(payload, 11, "pos")
        w_i32(payload, 3)
        w_i32(payload, x)
        w_i32(payload, y)
        w_i32(payload, z)
        named(payload, 3, "state")
        w_i32(payload, state)
        w_u8(payload, 0)
    named(payload, 9, "entities")
    w_u8(payload, 10)
    w_i32(payload, 0)
    w_u8(payload, 0)
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(gzip.compress(bytes(payload), mtime=0))


def side_ports(width: int, length: int, per_side: int) -> list[dict]:
    ports = []
    xs = even_slots(width, per_side)
    zs = even_slots(length, per_side)
    for i, x in enumerate(xs):
        ports.append({"id": f"north-{i}", "x": x, "y": 1, "z": 0, "facing": "north", "width": 3})
        ports.append({"id": f"south-{i}", "x": x, "y": 1, "z": length - 1, "facing": "south", "width": 3})
    for i, z in enumerate(zs):
        ports.append({"id": f"east-{i}", "x": width - 1, "y": 1, "z": z, "facing": "east", "width": 3})
        ports.append({"id": f"west-{i}", "x": 0, "y": 1, "z": z, "facing": "west", "width": 3})
    return ports


def even_slots(span: int, count: int) -> list[int]:
    if count == 1:
        return [span // 2]
    start = 2
    end = span - 3
    if count == 2:
        return [start, end]
    return [start + round(i * (end - start) / (count - 1)) for i in range(count)]


def sockets(width: int, height: int, length: int) -> list[dict]:
    cx, cz = width // 2, length // 2
    return [
        {"id": "spawn-a", "x": max(2, cx - 3), "y": 1, "z": max(2, cz - 3), "tags": ["spawn"]},
        {"id": "spawn-b", "x": min(width - 3, cx + 3), "y": 1, "z": max(2, cz - 3), "tags": ["spawn"]},
        {"id": "spawn-c", "x": max(2, cx - 3), "y": 1, "z": min(length - 3, cz + 3), "tags": ["spawn"]},
        {"id": "loot-a", "x": min(width - 3, cx + 3), "y": 1, "z": min(length - 3, cz + 3), "tags": ["loot"]},
        {"id": "loot-b", "x": cx, "y": 1, "z": cz, "tags": ["loot"]},
        {"id": "key", "x": max(2, cx - 1), "y": 1, "z": cz, "tags": ["key"]},
        {"id": "light", "x": cx, "y": min(height - 2, 5), "z": cz, "tags": ["light"]},
        {"id": "trap", "x": 2, "y": 1, "z": cz, "tags": ["trap"]},
        {"id": "door", "x": width - 3, "y": 1, "z": cz, "tags": ["door"]},
    ]


def tile(tid, wall, size, roles, archetypes, per_side) -> dict:
    width, height, length = size
    ports = side_ports(width, length, per_side)
    write_structure(ROOT / "debug" / f"{tid}.nbt", width, height, length, wall, ports)
    return {
        "id": tid,
        "structure": f"tilesets/debug/{tid}.nbt",
        "size": {"width": width, "height": height, "length": length},
        "roles": roles,
        "archetypes": archetypes,
        "clearance": 2,
        "rotations": ["none", "clockwise_90", "clockwise_180", "counterclockwise_90"],
        "ports": ports,
        "sockets": sockets(width, height, length),
    }


def main() -> None:
    tiles = [
        tile("entrance_hall", "stone_bricks", (16, 8, 16), ["entrance"], ["entrance_hall"], 1),
        tile("hub_hall", "stone_bricks", (20, 8, 20), ["hub"], ["hub_hall"], 3),
        tile("combat_hall", "stone_bricks", (16, 8, 16), ["combat"], ["combat_hall"], 2),
        tile("arena", "polished_blackstone_bricks", (20, 10, 20), ["combat"], ["arena"], 2),
        tile("crypt_hall", "mossy_stone_bricks", (16, 8, 16), ["combat"], ["crypt_hall"], 2),
        tile("cavern_arena", "cobblestone", (18, 8, 18), ["combat", "cavern"], ["cavern_arena"], 2),
        tile("miniboss_chamber", "cracked_stone_bricks", (16, 10, 16), ["miniboss"], ["miniboss_chamber"], 1),
        tile("checkpoint_hall", "stone_bricks", (12, 8, 12), ["checkpoint"], ["checkpoint_hall"], 1),
        tile("boss_arena", "polished_blackstone", (24, 12, 24), ["boss"], ["boss_arena"], 1),
        tile("puzzle_hall", "oak_planks", (16, 8, 16), ["puzzle"], ["puzzle_hall"], 1),
        tile("treasure_vault", "dark_oak_planks", (12, 8, 12), ["treasure"], ["treasure_vault"], 1),
        tile("buried_cache", "cobblestone", (12, 8, 12), ["treasure"], ["buried_cache"], 1),
        tile("secret_alcove", "stone_bricks", (8, 8, 8), ["secret"], ["secret_alcove"], 1),
        tile("cavern_cluster", "mossy_stone_bricks", (18, 8, 18), ["cavern"], ["cavern_cluster"], 2),
        tile("cavern_nook", "moss_block", (8, 8, 8), ["secret"], ["cavern_nook"], 1),
        tile("atrium", "polished_andesite", (16, 16, 16), ["hub"], ["atrium"], 2),
        tile("stair_well", "deepslate_bricks", (12, 16, 12), ["combat", "checkpoint"], ["stair_well"], 1),
    ]
    # Keep the original cube last so it is a fallback, not the first pick.
    write_structure(
        ROOT / "debug" / "room.nbt",
        16, 8, 16,
        "stone_bricks",
        side_ports(16, 16, 3),
    )
    manifest = {"version": 1, "id": "debug", "tiles": tiles}
    (ROOT / "debug.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print(f"wrote {len(tiles)} tiles")


if __name__ == "__main__":
    main()
