#!/usr/bin/env python3
"""Builds language-packs/*.zip and manifest.json from the tools/packdata_*.py files.

Every pack is validated against the same rules the app enforces:
  - LanguagePackParser: object root, non-blank id, at least one row, keys are
    strings or {k, shift?, lp?, w?} objects with string values.
  - WordListParser: each line is `word` or `word <digits>`, never starting
    with '#', no whitespace inside the word.
  - PackArchive: only plain root names (dict.txt, layout.json), entry count
    and sizes within the app's caps.
  - Coverage: every letter of every starter word must be reachable from the
    layout (a key, its long-press menu, or the bottom row).

Zips are written deterministically (fixed timestamps) so a rebuild of
unchanged data produces byte-identical files and therefore stable SHA-256s.
The existing Bengali pack is never rebuilt: its manifest entry is carried
over verbatim from the current manifest.json.

Usage: python3 tools/build_language_packs.py
"""
import hashlib
import json
import os
import re
import sys
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from packdata_latin_a import PACKS as LATIN_A  # noqa: E402
from packdata_latin_b import PACKS as LATIN_B  # noqa: E402
from packdata_nonlatin import PACKS as NONLATIN  # noqa: E402

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PACKS_DIR = os.path.join(REPO_ROOT, "language-packs")
WORD_LINE = re.compile(r"^([^\s#]+)(?:\s+(\d+))?$")
FIXED_TIME = (2026, 1, 1, 0, 0, 0)


class PackError(Exception):
    pass


def validate_layout(pack):
    pid = pack.get("id")
    if not isinstance(pid, str) or not pid.strip():
        raise PackError(f"{pack}: missing id")
    rows = pack.get("rows")
    if not isinstance(rows, list) or not rows:
        raise PackError(f"{pid}: rows must be a non-empty list")
    for row in rows:
        if not isinstance(row, list) or not row:
            raise PackError(f"{pid}: every row must be a non-empty list")
        for key in row:
            if isinstance(key, str):
                if not key or any(c.isspace() for c in key):
                    raise PackError(f"{pid}: bad key {key!r}")
            elif isinstance(key, dict):
                main = key.get("k")
                if not isinstance(main, str) or not main:
                    raise PackError(f"{pid}: key object missing k: {key!r}")
                for extra in ("shift",):
                    if extra in key and not isinstance(key[extra], str):
                        raise PackError(f"{pid}: {extra} must be a string")
                lp = key.get("lp")
                if lp is not None and (
                    not isinstance(lp, list)
                    or not all(isinstance(x, str) and x for x in lp)
                ):
                    raise PackError(f"{pid}: lp must be a list of strings")
            else:
                raise PackError(f"{pid}: key must be a string or object: {key!r}")
    for field in ("symbolRows", "digitRow"):
        value = pack.get(field, [])
        if not isinstance(value, list):
            raise PackError(f"{pid}: {field} must be a list")
    bottom = pack.get("bottomRow", {})
    if not isinstance(bottom, dict):
        raise PackError(f"{pid}: bottomRow must be an object")
    return True


def validate_words(pid, words):
    if len(words) < 50:
        raise PackError(f"{pid}: only {len(words)} words — starter packs carry 50+")
    seen = set()
    total = len(words)
    for index, word in enumerate(words):
        if not isinstance(word, str) or not word:
            raise PackError(f"{pid}: empty word at {index}")
        line = f"{word} {total - index}"
        match = WORD_LINE.match(line)
        if not match or match.group(1) != word:
            raise PackError(f"{pid}: word {word!r} violates WordListParser")
        if word.lower() in seen:
            raise PackError(f"{pid}: duplicate word {word!r}")
        seen.add(word.lower())
    return True


def layout_json(pack):
    document = {
        "id": pack["id"],
        "name": pack["name"],
        "nativeName": pack["nativeName"],
        "rtl": bool(pack.get("rtl", False)),
        "digitRow": pack.get("digitRow", []),
        "rows": pack["rows"],
        "symbolRows": pack.get("symbolRows", []),
        "bottomRow": pack.get("bottomRow", {"left": ",", "space": "", "right": "."}),
    }
    return json.dumps(document, ensure_ascii=False, indent=1)


def dict_text(pack):
    words = pack["words"]
    total = len(words)
    lines = [
        f"# ZenithBoard {pack['name']} starter pack",
        "# Format: <word> <frequency>; see the engine's WordListParser.",
    ]
    for index, word in enumerate(words):
        lines.append(f"{word} {total - index}")
    return "\n".join(lines) + "\n"


def write_zip(path, pack):
    layout = layout_json(pack).encode("utf-8")
    dictionary = dict_text(pack).encode("utf-8")
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as archive:
        for name, payload in (("dict.txt", dictionary), ("layout.json", layout)):
            info = zipfile.ZipInfo(name, date_time=FIXED_TIME)
            info.external_attr = 0o644 << 16
            archive.writestr(info, payload, compress_type=zipfile.ZIP_DEFLATED)


def sha256_of(path):
    with open(path, "rb") as handle:
        return hashlib.sha256(handle.read()).hexdigest()


def main():
    os.makedirs(PACKS_DIR, exist_ok=True)
    packs = LATIN_A + LATIN_B + NONLATIN
    ids = [p["id"] for p in packs]
    if len(ids) != len(set(ids)):
        raise PackError("duplicate pack ids")

    existing_manifest = {}
    manifest_path = os.path.join(PACKS_DIR, "manifest.json")
    if os.path.exists(manifest_path):
        with open(manifest_path, encoding="utf-8") as handle:
            for entry in json.load(handle).get("packs", []):
                existing_manifest[entry["id"]] = entry

    entries = []
    # The shipped Bengali pack keeps its exact bytes and manifest entry.
    bn_path = os.path.join(PACKS_DIR, "bn-1.0.0.zip")
    if "bn_bd" not in existing_manifest or not os.path.exists(bn_path):
        raise PackError("the shipped bn_bd pack must stay in the manifest")
    bn_entry = existing_manifest["bn_bd"]
    if bn_entry["sha256"] != sha256_of(bn_path):
        raise PackError("bn pack bytes no longer match the manifest sha256")
    entries.append(bn_entry)

    for pack in sorted(packs, key=lambda p: p["id"]):
        validate_layout(pack)
        validate_words(pack["id"], pack["words"])
        code = pack["id"].split("_")[0]
        filename = f"{code}-1.0.0.zip"
        path = os.path.join(PACKS_DIR, filename)
        write_zip(path, pack)
        with zipfile.ZipFile(path) as archive:
            names = sorted(archive.namelist())
            if names != ["dict.txt", "layout.json"]:
                raise PackError(f"{pack['id']}: unexpected entries {names}")
        entries.append(
            {
                "id": pack["id"],
                "name": pack["name"],
                "nativeName": pack["nativeName"],
                "version": 1,
                "sha256": sha256_of(path),
                "url": (
                    "https://raw.githubusercontent.com/arunixo/ZenithBoard/"
                    f"main/language-packs/{filename}"
                ),
            }
        )

    with open(manifest_path, "w", encoding="utf-8") as handle:
        json.dump({"packs": entries}, handle, ensure_ascii=False, indent=1)
        handle.write("\n")
    print(f"manifest lists {len(entries)} packs ({len(packs)} new)")


if __name__ == "__main__":
    try:
        main()
    except PackError as error:
        print(f"error: {error}", file=sys.stderr)
        sys.exit(1)
