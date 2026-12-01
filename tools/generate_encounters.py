#!/usr/bin/env python3
"""
Generates static Gen 3 wild encounter TSV databases from official pret decomps
(pokeemerald, pokeruby, pokefirered) for Ruby, Sapphire, Emerald, FireRed, and LeafGreen.

Outputs:
  app/src/main/resources/encounters/{emerald,ruby,sapphire,firered,leafgreen}.tsv
"""

from __future__ import annotations

import json
import os
import re
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "app" / "src" / "main" / "resources" / "encounters"

URLS = {
    "emerald_enc": "https://raw.githubusercontent.com/pret/pokeemerald/master/src/data/wild_encounters.json",
    "emerald_maps": "https://raw.githubusercontent.com/pret/pokeemerald/master/data/maps/map_groups.json",
    "emerald_species": "https://raw.githubusercontent.com/pret/pokeemerald/master/include/constants/species.h",
    "ruby_enc": "https://raw.githubusercontent.com/pret/pokeruby/master/src/data/wild_encounters.json",
    "ruby_maps": "https://raw.githubusercontent.com/pret/pokeruby/master/data/maps/map_groups.json",
    "ruby_species": "https://raw.githubusercontent.com/pret/pokeruby/master/include/constants/species.h",
    "frlg_enc": "https://raw.githubusercontent.com/pret/pokefirered/master/src/data/wild_encounters.json",
    "frlg_maps": "https://raw.githubusercontent.com/pret/pokefirered/master/data/maps/map_groups.json",
    "frlg_species": "https://raw.githubusercontent.com/pret/pokefirered/master/include/constants/species.h",
}

SPECIAL_NOTES: dict[str, dict[str, str]] = {
    "emerald": {
        "MAP_ROUTE119": "Feebas: 6 random water tiles (Old/Good/Super Rod)",
        "MAP_SHOAL_CAVE_LOW_TIDE_ENTRANCE_ROOM": "Shoal Cave tide: Low Tide (03:00-08:59 / 15:00-20:59)",
        "MAP_SHOAL_CAVE_LOW_TIDE_INNER_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_STAIRS_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_LOWER_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_ICE_ROOM": "Snorunt room (Low Tide)",
        "MAP_SHOAL_CAVE_HIGH_TIDE_ENTRANCE_ROOM": "Shoal Cave tide: High Tide (09:00-14:59 / 21:00-02:59)",
        "MAP_SHOAL_CAVE_HIGH_TIDE_INNER_ROOM": "Shoal Cave tide: High Tide",
        "MAP_ALTERING_CAVE": "Default pool: Zubat (Mystery Gift changes pool)",
        "MAP_MIRAGE_TOWER_1F": "Mirage Tower crumbles after taking a fossil",
        "MAP_MIRAGE_TOWER_2F": "Mirage Tower crumbles after taking a fossil",
        "MAP_MIRAGE_TOWER_3F": "Mirage Tower crumbles after taking a fossil",
        "MAP_MIRAGE_TOWER_4F": "Mirage Tower crumbles after taking a fossil",
    },
    "ruby": {
        "MAP_ROUTE119": "Feebas: 6 random water tiles (Old/Good/Super Rod)",
        "MAP_SHOAL_CAVE_LOW_TIDE_ENTRANCE_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_INNER_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_STAIRS_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_LOWER_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_ICE_ROOM": "Snorunt room (Low Tide)",
        "MAP_SHOAL_CAVE_HIGH_TIDE_ENTRANCE_ROOM": "Shoal Cave tide: High Tide",
        "MAP_SHOAL_CAVE_HIGH_TIDE_INNER_ROOM": "Shoal Cave tide: High Tide",
    },
    "sapphire": {
        "MAP_ROUTE119": "Feebas: 6 random water tiles (Old/Good/Super Rod)",
        "MAP_SHOAL_CAVE_LOW_TIDE_ENTRANCE_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_INNER_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_STAIRS_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_LOWER_ROOM": "Shoal Cave tide: Low Tide",
        "MAP_SHOAL_CAVE_LOW_TIDE_ICE_ROOM": "Snorunt room (Low Tide)",
        "MAP_SHOAL_CAVE_HIGH_TIDE_ENTRANCE_ROOM": "Shoal Cave tide: High Tide",
        "MAP_SHOAL_CAVE_HIGH_TIDE_INNER_ROOM": "Shoal Cave tide: High Tide",
    },
    "firered": {
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_MONEAN_CHAMBER": "Unown: A (99%) / ? (1%)",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_LIPTOO_CHAMBER": "Unown: C, D, H, U, O",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_WEEPTH_CHAMBER": "Unown: N, S, I, E",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_DILFORD_CHAMBER": "Unown: P, J, L, R, Q",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_SCUFIB_CHAMBER": "Unown: Y, T, G, F, K",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_RIXY_CHAMBER": "Unown: V, W, X, M, B",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_VIAPOIS_CHAMBER": "Unown: Z (99%) / ! (1%)",
        "MAP_SIX_ISLAND_ALTERING_CAVE": "Default pool: Zubat (Mystery Gift changes pool)",
    },
    "leafgreen": {
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_MONEAN_CHAMBER": "Unown: A (99%) / ? (1%)",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_LIPTOO_CHAMBER": "Unown: C, D, H, U, O",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_WEEPTH_CHAMBER": "Unown: N, S, I, E",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_DILFORD_CHAMBER": "Unown: P, J, L, R, Q",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_SCUFIB_CHAMBER": "Unown: Y, T, G, F, K",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_RIXY_CHAMBER": "Unown: V, W, X, M, B",
        "MAP_SEVEN_ISLAND_TANOBY_RUINS_VIAPOIS_CHAMBER": "Unown: Z (99%) / ! (1%)",
        "MAP_SIX_ISLAND_ALTERING_CAVE": "Default pool: Zubat (Mystery Gift changes pool)",
    },
}

WORD_OVERRIDES = {
    "Mt": "Mt.",
    "Ss": "S.S.",
    "SSAnne": "S.S. Anne",
    "Pokemon": "Pokémon",
    "Poke": "Poké",
    "B1f": "B1F",
    "B2f": "B2F",
    "B3f": "B3F",
    "B4f": "B4F",
    "1f": "1F",
    "2f": "2F",
    "3f": "3F",
    "4f": "4F",
    "5f": "5F",
    "6f": "6F",
    "7f": "7F",
    "8f": "8F",
    "9f": "9F",
    "10f": "10F",
    "11f": "11F",
    "Mr": "Mr.",
    "Deoxys": "Deoxys",
    "NavelRock": "Navel Rock",
    "Route110": "Route 110",
    "Sevii": "Sevii",
}


def fetch_text(url: str) -> str:
    req = urllib.request.Request(url, headers={"User-Agent": "PokeStatsGen3-EncounterGen/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.read().decode("utf-8")


def parse_species(header_text: str) -> dict[str, int]:
    species: dict[str, int] = {}
    for line in header_text.splitlines():
        m = re.match(r"^\s*#define\s+(SPECIES_[A-Z0-9_]+)\s+(0x[0-9A-Fa-f]+|\d+)", line)
        if not m:
            continue
        name, val_str = m.group(1), m.group(2)
        val = int(val_str, 16) if val_str.lower().startswith("0x") else int(val_str)
        if (1 <= val <= 251) or (277 <= val <= 411):
            species[name] = val
    return species


def normalize_key(name: str) -> str:
    s = name.upper()
    if s.startswith("MAP_"):
        s = s[4:]
    return re.sub(r"[^A-Z0-9]", "", s)


def format_map_name(folder_name: str) -> str:
    # Split underscores into parts, then CamelCase + digits cleanly
    tokens: list[str] = []
    for chunk in folder_name.split("_"):
        if not chunk:
            continue
        if chunk in ("1F", "2F", "3F", "4F", "5F", "6F", "7F", "8F", "9F", "10F", "11F", "B1F", "B2F", "B3F", "B4F"):
            tokens.append(chunk)
            continue
        # Handle SSAnne -> S.S. Anne, MtPyre -> Mt. Pyre, Route101 -> Route 101
        chunk = chunk.replace("SSAnne", "S.S._Anne_").replace("Pokemon", "Pokémon_").replace("Poke", "Poké_")
        for sub in chunk.split("_"):
            if not sub:
                continue
            parts = re.findall(r"[A-ZÉ]+(?=[A-ZÉ][a-zé]|\d|$)|[A-ZÉ]?[a-zé]+|\d+|[^\w\s]+", sub)
            for p in parts:
                if p == "Mt":
                    tokens.append("Mt.")
                elif p == "Mr":
                    tokens.append("Mr.")
                elif p == "S" and tokens and tokens[-1] == "S.":
                    tokens[-1] = "S.S."
                elif re.fullmatch(r"B?\d+[Ff]", p):
                    tokens.append(p.upper())
                else:
                    tokens.append(p)
    # Collapse e.g. "1" "F" -> "1F" if split, and clean Route 101
    out = " ".join(tokens)
    out = re.sub(r"\bMt\. Pyre\b", "Mt. Pyre", out)
    out = re.sub(r"\bPoké Mon\b", "Pokémon", out)
    out = re.sub(r"\bS\.S\. Anne\b", "S.S. Anne", out)
    out = re.sub(r"\b([A-Z]) (\d+[Ff])\b", lambda m: m.group(1) + m.group(2).upper(), out)
    out = re.sub(r"\s+", " ", out).strip()
    return out


def build_map_lookup(map_groups_json: dict) -> tuple[list[tuple[int, int, str, str]], dict[str, tuple[int, int]]]:
    group_order = map_groups_json["group_order"]
    all_maps: list[tuple[int, int, str, str]] = []
    by_norm: dict[str, tuple[int, int]] = {}
    for mg, group_name in enumerate(group_order):
        entries = map_groups_json[group_name]
        for mn, folder in enumerate(entries):
            display = format_map_name(folder)
            all_maps.append((mg, mn, folder, display))
            norm = normalize_key(folder)
            by_norm.setdefault(norm, (mg, mn))
    return all_maps, by_norm


def encode_slots(mons: list[dict], species_map: dict[str, int], expected_len: int) -> str:
    if len(mons) != expected_len:
        raise ValueError(f"Expected {expected_len} slots, got {len(mons)}")
    encoded: list[str] = []
    for entry in mons:
        sp_name = entry["species"]
        sp_id = species_map.get(sp_name)
        if sp_id is None:
            raise ValueError(f"Unknown species {sp_name}")
        min_lv = int(entry["min_level"])
        max_lv = int(entry["max_level"])
        if min_lv > max_lv:
            min_lv, max_lv = max_lv, min_lv
        encoded.append(f"{sp_id}:{min_lv}-{max_lv}")
    return ",".join(encoded)


def write_version_tsv(
    version: str,
    all_maps: list[tuple[int, int, str, str]],
    by_norm: dict[str, tuple[int, int]],
    enc_entries: list[dict],
    species_map: dict[str, int],
    label_filter: str | None = None,
) -> Path:
    enc_by_key: dict[tuple[int, int], tuple[str, dict]] = {}
    unmatched: list[str] = []

    for item in enc_entries:
        map_const = item.get("map")
        if not map_const:
            continue
        base_label = item.get("base_label", "")
        if label_filter and not base_label.endswith(label_filter):
            continue
        norm = normalize_key(map_const)
        coords = by_norm.get(norm)
        if coords is None:
            unmatched.append(map_const)
            continue
        enc_by_key[coords] = (map_const, item)

    if unmatched:
        raise RuntimeError(f"[{version}] Unmatched encounter maps: {unmatched}")

    lines: list[str] = [f"# Gen 3 encounter table for {version}"]
    notes_map = SPECIAL_NOTES.get(version, {})

    maps_with_enc = 0
    for mg, mn, folder, display in all_maps:
        lines.append(f"M\t{mg}\t{mn}\t{display}")
        enc_pair = enc_by_key.get((mg, mn))
        map_const_guess = enc_pair[0] if enc_pair else f"MAP_{re.sub(r'([a-z0-9])([A-Z])', r'\\1_\\2', folder).upper()}"
        note = notes_map.get(map_const_guess)
        if note:
            lines.append(f"N\t{note}")
        if enc_pair is None:
            continue

        _, item = enc_pair
        has_any = False
        land = item.get("land_mons", {}).get("mons")
        if land:
            lines.append("L\t" + encode_slots(land, species_map, 12))
            has_any = True
        water = item.get("water_mons", {}).get("mons")
        if water:
            lines.append("W\t" + encode_slots(water, species_map, 5))
            has_any = True
        rock = item.get("rock_smash_mons", {}).get("mons")
        if rock:
            lines.append("R\t" + encode_slots(rock, species_map, 5))
            has_any = True
        fish = item.get("fishing_mons", {}).get("mons")
        if fish:
            lines.append("F\t" + encode_slots(fish, species_map, 10))
            has_any = True
        if has_any:
            maps_with_enc += 1

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    out_path = OUT_DIR / f"{version}.tsv"
    out_path.write_text("\n".join(lines) + "\n", encoding="utf-8", newline="\n")
    print(f"Wrote {out_path} ({len(all_maps)} maps, {maps_with_enc} with wild encounters)")
    return out_path


def main() -> None:
    print("Downloading pret encounter & map data...")
    emerald_enc = json.loads(fetch_text(URLS["emerald_enc"]))
    emerald_maps = json.loads(fetch_text(URLS["emerald_maps"]))
    emerald_species = parse_species(fetch_text(URLS["emerald_species"]))

    ruby_enc = json.loads(fetch_text(URLS["ruby_enc"]))
    ruby_maps = json.loads(fetch_text(URLS["ruby_maps"]))
    ruby_species = parse_species(fetch_text(URLS["ruby_species"]))

    frlg_enc = json.loads(fetch_text(URLS["frlg_enc"]))
    frlg_maps = json.loads(fetch_text(URLS["frlg_maps"]))
    frlg_species = parse_species(fetch_text(URLS["frlg_species"]))

    em_all, em_norm = build_map_lookup(emerald_maps)
    write_version_tsv(
        "emerald",
        em_all,
        em_norm,
        emerald_enc["wild_encounter_groups"][0]["encounters"],
        emerald_species,
    )

    rs_all, rs_norm = build_map_lookup(ruby_maps)
    rs_enc_list = ruby_enc["wild_encounter_groups"][0]["encounters"]
    write_version_tsv("ruby", rs_all, rs_norm, rs_enc_list, ruby_species, label_filter="_Ruby")
    write_version_tsv("sapphire", rs_all, rs_norm, rs_enc_list, ruby_species, label_filter="_Sapphire")

    fr_all, fr_norm = build_map_lookup(frlg_maps)
    fr_enc_list = frlg_enc["wild_encounter_groups"][0]["encounters"]
    write_version_tsv("firered", fr_all, fr_norm, fr_enc_list, frlg_species, label_filter="_FireRed")
    write_version_tsv("leafgreen", fr_all, fr_norm, fr_enc_list, frlg_species, label_filter="_LeafGreen")


if __name__ == "__main__":
    main()
