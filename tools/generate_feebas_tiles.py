#!/usr/bin/env python3
"""
Generates exact Route 119 surfable water spot tables (447 spots) for Emerald and Ruby/Sapphire
from official pret/pokeemerald and pret/pokeruby map.bin + tileset metatile_attributes.bin.

Outputs:
  app/src/main/resources/encounters/feebas_route119_emerald.tsv
  app/src/main/resources/encounters/feebas_route119_rs.tsv
"""

from __future__ import annotations

import re
import struct
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "app" / "src" / "main" / "resources" / "encounters"

ROUTE119_WIDTH = 40
ROUTE119_HEIGHT = 140
NUM_PRIMARY_METATILES = 512


def fetch_bytes(url: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": "PokeStatsGen3-FeebasGen/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.read()


def fetch_text(url: str) -> str:
    return fetch_bytes(url).decode("utf-8")


def parse_behaviors(repo: str) -> dict[str, int]:
    beh_h = fetch_text(f"https://raw.githubusercontent.com/pret/{repo}/master/include/constants/metatile_behaviors.h")
    beh_map: dict[str, int] = {}
    for line in beh_h.splitlines():
        m = re.match(r"^\s*#define\s+(MB_[A-Z0-9_]+)\s+(0x[0-9A-Fa-f]+|\d+)", line)
        if m:
            val_str = m.group(2)
            beh_map[m.group(1)] = int(val_str, 16) if val_str.lower().startswith("0x") else int(val_str)
    if beh_map:
        return beh_map

    # Enum-based (pokeemerald)
    idx = 0
    in_enum = False
    for line in beh_h.splitlines():
        line_nc = re.sub(r"//.*", "", line).strip()
        if line_nc.startswith("enum"):
            in_enum = True
            continue
        if in_enum:
            if line_nc.startswith("};"):
                break
            m = re.match(r"^(MB_[A-Z0-9_]+)\s*(?:=\s*(0x[0-9A-Fa-f]+|\d+))?\s*,?", line_nc)
            if m:
                if m.group(2) is not None:
                    v = m.group(2)
                    idx = int(v, 16) if v.lower().startswith("0x") else int(v)
                beh_map[m.group(1)] = idx
                idx += 1
    return beh_map


def parse_surfable_not_waterfall_behaviors(repo: str) -> set[int]:
    beh_map = parse_behaviors(repo)
    beh_c = fetch_text(f"https://raw.githubusercontent.com/pret/{repo}/master/src/metatile_behavior.c")
    waterfall = beh_map.get("MB_WATERFALL", 0x13)

    surfable: set[int] = set()
    # Emerald style: [MB_...] = ... | TILE_FLAG_SURFABLE
    for mb_name, mb_val in beh_map.items():
        if re.search(rf"\[{mb_name}\]\s*=\s*[^,\n]*TILE_FLAG_SURFABLE", beh_c):
            surfable.add(mb_val)

    # Ruby style: TILE_ATTRIBUTES(unused, surfable, hasEncounters)
    if not surfable:
        m_tbl = re.search(r"sTileBitAttributes\[\]\s*=\s*\{(.*?)\};", beh_c, re.S)
        if m_tbl:
            for idx, m_row in enumerate(re.finditer(r"TILE_ATTRIBUTES\s*\(\s*(TRUE|FALSE)\s*,\s*(TRUE|FALSE)\s*,\s*(TRUE|FALSE)\s*\)", m_tbl.group(1))):
                if m_row.group(2) == "TRUE":
                    surfable.add(idx)

    surfable.discard(waterfall)
    return surfable


def generate_for_repo(repo: str, out_name: str) -> None:
    base = f"https://raw.githubusercontent.com/pret/{repo}/master"
    surfable_behaviors = parse_surfable_not_waterfall_behaviors(repo)
    print(f"[{repo}] Surfable non-waterfall behaviors: {sorted(surfable_behaviors)}")

    map_bin = fetch_bytes(f"{base}/data/layouts/Route119/map.bin")
    expected_map_bytes = ROUTE119_WIDTH * ROUTE119_HEIGHT * 2
    if len(map_bin) != expected_map_bytes:
        raise RuntimeError(f"[{repo}] Unexpected Route119 map.bin size {len(map_bin)} != {expected_map_bytes}")

    prim_attr = fetch_bytes(f"{base}/data/tilesets/primary/general/metatile_attributes.bin")
    sec_attr = fetch_bytes(f"{base}/data/tilesets/secondary/fortree/metatile_attributes.bin")

    attr_size = 2 if len(prim_attr) == NUM_PRIMARY_METATILES * 2 else 4
    fmt = "<H" if attr_size == 2 else "<I"

    def get_behavior(metatile_id: int) -> int:
        if metatile_id < NUM_PRIMARY_METATILES:
            off = metatile_id * attr_size
            val = struct.unpack_from(fmt, prim_attr, off)[0]
        else:
            off = (metatile_id - NUM_PRIMARY_METATILES) * attr_size
            val = struct.unpack_from(fmt, sec_attr, off)[0]
        return val & 0x00FF

    spots: list[tuple[int, int, int]] = []
    sec_counts = [0, 0, 0]
    spot_id = 0
    for y in range(ROUTE119_HEIGHT):
        for x in range(ROUTE119_WIDTH):
            raw_entry = struct.unpack_from("<H", map_bin, (y * ROUTE119_WIDTH + x) * 2)[0]
            metatile_id = raw_entry & 0x03FF
            behavior = get_behavior(metatile_id)
            if behavior in surfable_behaviors:
                spot_id += 1
                spots.append((spot_id, x, y))
                if y <= 45:
                    sec_counts[0] += 1
                elif y <= 91:
                    sec_counts[1] += 1
                else:
                    sec_counts[2] += 1

    print(f"[{repo}] Total spots={len(spots)}, sections={sec_counts}")
    if sec_counts != [131, 167, 149] or len(spots) != 447:
        raise RuntimeError(f"[{repo}] Expected [131, 167, 149] (447), got {sec_counts} ({len(spots)})")

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    out_path = OUT_DIR / out_name
    lines = [f"# Route 119 Feebas surfable spots ({repo})"]
    for sid, x, y in spots:
        lines.append(f"{sid}\t{x}\t{y}")
    out_path.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    print(f"Wrote {out_path}")


def main() -> None:
    generate_for_repo("pokeemerald", "feebas_route119_emerald.tsv")
    generate_for_repo("pokeruby", "feebas_route119_rs.tsv")


if __name__ == "__main__":
    main()
