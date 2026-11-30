#!/usr/bin/env python3
"""
Generates static Gen 3 abilities and items TSV tables from official pret pokeemerald decomps.

Outputs:
  app/src/main/resources/data/gen3_abilities.tsv
  app/src/main/resources/data/gen3_items.tsv
"""

from __future__ import annotations

import re
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT_DIR = ROOT / "app" / "src" / "main" / "resources" / "data"

BASE_URL = "https://raw.githubusercontent.com/pret/pokeemerald/master"
URLS = {
    "species_h": f"{BASE_URL}/include/constants/species.h",
    "abilities_h": f"{BASE_URL}/include/constants/abilities.h",
    "species_info": f"{BASE_URL}/src/data/pokemon/species_info.h",
    "items_h": f"{BASE_URL}/include/constants/items.h",
    "items_c": f"{BASE_URL}/src/data/items.h",
}

ABILITY_NAME_OVERRIDES = {
    "ABILITY_COMPOUNDEYES": "Compound Eyes",
    "ABILITY_COMPOUND_EYES": "Compound Eyes",
    "ABILITY_LIGHTNINGROD": "Lightning Rod",
    "ABILITY_LIGHTNING_ROD": "Lightning Rod",
}

ITEM_NAME_OVERRIDES = {
    "ITEM_POKE_BALL": "Poké Ball",
    "ITEM_POKE_DOLL": "Poké Doll",
    "ITEM_POKEBLOCK_CASE": "Pokéblock Case",
    "ITEM_POKE_FLUTE": "Poké Flute",
    "ITEM_EXP_SHARE": "Exp. Share",
    "ITEM_KINGS_ROCK": "King's Rock",
    "ITEM_BRIGHT_POWDER": "BrightPowder",
    "ITEM_NEVER_MELT_ICE": "Never-Melt Ice",
    "ITEM_BLACK_GLASSES": "BlackGlasses",
    "ITEM_SILVER_POWDER": "SilverPowder",
    "ITEM_DEEP_SEA_TOOTH": "DeepSeaTooth",
    "ITEM_DEEP_SEA_SCALE": "DeepSeaScale",
    "ITEM_TWISTED_SPOON": "TwistedSpoon",
    "ITEM_UP_GRADE": "Up-Grade",
    "ITEM_SS_TICKET": "S.S. Ticket",
    "ITEM_DEVON_GOODS": "Devon Goods",
    "ITEM_HP_UP": "HP Up",
    "ITEM_PP_UP": "PP Up",
    "ITEM_PP_MAX": "PP Max",
    "ITEM_GUARD_SPEC": "Guard Spec.",
    "ITEM_MIRACLE_SEED": "Miracle Seed",
}

UPPERCASE_TOKENS = {"HP", "PP", "TM", "HM", "VS", "TV"}


def fetch_text(url: str) -> str:
    req = urllib.request.Request(url, headers={"User-Agent": "PokeStatsGen3-MetaGen/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.read().decode("utf-8")


def eval_c_int(expr: str, env: dict[str, int]) -> int | None:
    expr = re.sub(r"/\*.*?\*/", "", expr).strip()
    if re.fullmatch(r"0x[0-9a-fA-F]+", expr):
        return int(expr, 16)
    if re.fullmatch(r"\d+", expr):
        return int(expr)
    if expr in env:
        return env[expr]
    m = re.fullmatch(r"\(?\s*([A-Z0-9_]+)\s*\+\s*(\d+)\s*\)?", expr)
    if m and m.group(1) in env:
        return env[m.group(1)] + int(m.group(2))
    return None


def parse_constants(text: str, prefix: str) -> dict[str, int]:
    cleaned = re.sub(r"/\*.*?\*/", "", text, flags=re.DOTALL)
    out: dict[str, int] = {}
    in_enum = False
    enum_val = 0
    for raw_line in cleaned.splitlines():
        line = re.sub(r"//.*", "", raw_line).strip()
        if not line:
            continue
        m = re.match(rf"^#define\s+({re.escape(prefix)}[A-Z0-9_]+)\s+(.+)$", line)
        if m:
            name, raw_val = m.group(1), m.group(2)
            val = eval_c_int(raw_val, out)
            if val is not None:
                out[name] = val
            continue
        if re.match(r"^enum\s*\{?$", line) or line.startswith("enum {"):
            in_enum = True
            enum_val = 0
            continue
        if in_enum:
            if "}" in line:
                in_enum = False
                continue
            for entry in line.split(","):
                entry = entry.strip()
                if not entry:
                    continue
                if "=" in entry:
                    ename, eval_expr = (p.strip() for p in entry.split("=", 1))
                    parsed = eval_c_int(eval_expr, out)
                    if parsed is not None:
                        enum_val = parsed
                    if ename.startswith(prefix):
                        out[ename] = enum_val
                    enum_val += 1
                else:
                    if entry.startswith(prefix):
                        out[entry] = enum_val
                    enum_val += 1
    return out


def format_ability_name(ability_const: str) -> str:
    if ability_const in ABILITY_NAME_OVERRIDES:
        return ABILITY_NAME_OVERRIDES[ability_const]
    raw = ability_const.removeprefix("ABILITY_")
    return " ".join(part.capitalize() for part in raw.split("_") if part)


def format_item_name(item_const: str, raw_c_name: str | None) -> str:
    if item_const in ITEM_NAME_OVERRIDES:
        return ITEM_NAME_OVERRIDES[item_const]
    if raw_c_name:
        cleaned = raw_c_name.replace("{POKE}", "Poké").strip()
        if re.fullmatch(r"(TM|HM)\d+", cleaned):
            return cleaned
        words = []
        for token in cleaned.split():
            if token in UPPERCASE_TOKENS or re.fullmatch(r"(TM|HM)\d+", token):
                words.append(token)
            elif "'" in token:
                head, tail = token.split("'", 1)
                words.append(head.capitalize() + "'" + tail.lower())
            elif "-" in token:
                words.append("-".join(p.capitalize() for p in token.split("-")))
            else:
                words.append(token.capitalize())
        res = " ".join(words)
        res = res.replace("Poke ", "Poké ").replace("Poke'", "Poké'")
        if res == "Pokeball":
            res = "Poké Ball"
        return res
    raw = item_const.removeprefix("ITEM_")
    return " ".join(t if t in UPPERCASE_TOKENS else t.capitalize() for t in raw.split("_") if t)


def build_abilities(species_h: str, species_info: str) -> list[tuple[int, str, str]]:
    species_consts = parse_constants(species_h, "SPECIES_")
    valid_ids = set(range(1, 252)) | set(range(277, 412))
    id_to_const: dict[int, str] = {}
    for name, sid in species_consts.items():
        if sid in valid_ids and not name.startswith("SPECIES_OLD_UNOWN"):
            id_to_const.setdefault(sid, name)

    const_to_abilities: dict[str, tuple[str, str]] = {}
    entry_re = re.compile(r"\[(SPECIES_[A-Z0-9_]+)\]\s*=")
    ab_re = re.compile(r"\.abilities\s*=\s*\{\s*(ABILITY_[A-Z0-9_]+)\s*,\s*(ABILITY_[A-Z0-9_]+)\s*\}")
    matches = list(entry_re.finditer(species_info))
    for i, m in enumerate(matches):
        sp_const = m.group(1)
        start = m.end()
        end = matches[i + 1].start() if i + 1 < len(matches) else len(species_info)
        ab_m = ab_re.search(species_info[start:end])
        if not ab_m:
            continue
        ab0_c, ab1_c = ab_m.group(1), ab_m.group(2)
        if ab0_c == "ABILITY_NONE":
            continue
        ab0 = format_ability_name(ab0_c)
        ab1 = ab0 if ab1_c == "ABILITY_NONE" else format_ability_name(ab1_c)
        const_to_abilities[sp_const] = (ab0, ab1)

    rows: list[tuple[int, str, str]] = []
    for sid in sorted(valid_ids):
        sp_const = id_to_const.get(sid)
        assert sp_const and sp_const in const_to_abilities, f"Missing ability info for species {sid} ({sp_const})"
        ab0, ab1 = const_to_abilities[sp_const]
        rows.append((sid, ab0, ab1))

    assert len(rows) == 386, f"Expected 386 species, got {len(rows)}"
    return rows


def build_items(items_h: str, items_c: str) -> list[tuple[int, str]]:
    item_consts = parse_constants(items_h, "ITEM_")
    raw_names: dict[str, str] = {}
    entry_re = re.compile(r"\[(ITEM_[A-Z0-9_]+)\]\s*=")
    name_re = re.compile(r'\.name\s*=\s*_\("([^"]*)"\)')
    matches = list(entry_re.finditer(items_c))
    for i, m in enumerate(matches):
        iconst = m.group(1)
        start = m.end()
        end = matches[i + 1].start() if i + 1 < len(matches) else len(items_c)
        nm = name_re.search(items_c[start:end])
        if nm:
            raw_names[iconst] = nm.group(1)

    by_id: dict[int, tuple[str, str]] = {}
    q_skipped = 0
    missing_raw = 0
    for iconst, iid in item_consts.items():
        if iid <= 0 or iconst in ("ITEM_NONE", "ITEMS_COUNT", "ITEM_USE_MAIL", "ITEM_USE_FIELD", "ITEM_USE_PCASE", "ITEM_USE_BAG_MENU", "ITEM_USE_PARTY_MENU"):
            continue
        if iconst not in raw_names:
            if re.fullmatch(r"ITEM_(TM|HM)\d{2}", iconst):
                by_id.setdefault(iid, (iconst, iconst.removeprefix("ITEM_")))
            else:
                missing_raw += 1
            continue
        disp = format_item_name(iconst, raw_names.get(iconst))
        if disp == "????????":
            q_skipped += 1
            continue
        by_id.setdefault(iid, (iconst, disp))

    rows = [(iid, disp) for iid, (_, disp) in sorted(by_id.items())]
    print(f"Items debug: consts={len(item_consts)} raw_names={len(raw_names)} q_skipped={q_skipped} missing_raw={missing_raw} final={len(rows)}")
    assert len(rows) >= 300, f"Expected >= 300 real items, got {len(rows)}"

    expected = {
        110: "Nugget",
        111: "Heart Scale",
        139: "Oran Berry",
        142: "Sitrus Berry",
        190: "Cleanse Tag",
        197: "Lucky Egg",
        199: "Metal Coat",
        200: "Leftovers",
        201: "Dragon Scale",
        202: "Light Ball",
        219: "Shell Bell",
    }
    row_map = dict(rows)
    for k, v in expected.items():
        actual = row_map.get(k)
        assert actual == v, f"Item {k} mismatch: got {actual!r}, expected {v!r}"
    return rows


def main() -> None:
    species_h = fetch_text(URLS["species_h"])
    species_info = fetch_text(URLS["species_info"])
    items_h = fetch_text(URLS["items_h"])
    items_c = fetch_text(URLS["items_c"])

    ability_rows = build_abilities(species_h, species_info)
    item_rows = build_items(items_h, items_c)

    OUT_DIR.mkdir(parents=True, exist_ok=True)
    ab_path = OUT_DIR / "gen3_abilities.tsv"
    with ab_path.open("w", encoding="utf-8", newline="\n") as f:
        f.write("# speciesId\tability0\tability1\n")
        for sid, a0, a1 in ability_rows:
            f.write(f"{sid}\t{a0}\t{a1}\n")

    it_path = OUT_DIR / "gen3_items.tsv"
    with it_path.open("w", encoding="utf-8", newline="\n") as f:
        f.write("# itemId\tname\n")
        for iid, name in item_rows:
            f.write(f"{iid}\t{name}\n")

    print(f"Wrote {len(ability_rows)} species abilities to {ab_path}")
    print(f"Wrote {len(item_rows)} items to {it_path}")


if __name__ == "__main__":
    main()
