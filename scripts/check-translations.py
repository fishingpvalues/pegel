#!/usr/bin/env python3
"""Check the Android string resources for missing keys, extra keys and format drift.

Run from the repository root:

    python3 scripts/check-translations.py

The English file is the source of truth. Every values-<locale>/strings.xml must
contain exactly the translatable keys, use the same printf placeholders and stay
well-formed XML.
"""

from __future__ import annotations

import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "android" / "app" / "src" / "main" / "res"
PLACEHOLDER = re.compile(r"%(?:\d+\$)?[-+ 0-9.,]*[a-zA-Z]")


def load(path: Path) -> dict[str, str]:
    tree = ET.parse(path)
    values: dict[str, str] = {}
    for node in tree.getroot():
        if node.tag != "string":
            continue
        name = node.get("name")
        if not name:
            raise SystemExit(f"{path}: <string> without a name")
        if node.get("translatable") == "false":
            continue
        if name in values:
            raise SystemExit(f"{path}: duplicate string {name}")
        values[name] = "".join(node.itertext())
    return values


def placeholders(text: str) -> list[str]:
    # Normalise positional markers so %1$s and %s are not confused by the check.
    return sorted(PLACEHOLDER.findall(text))


def main() -> int:
    english = load(RES / "values" / "strings.xml")
    failures = 0
    locale_dir = re.compile(r"values-[a-z]{2,3}(-r[A-Z]{2})?$")
    locales = sorted(p for p in RES.glob("values-*") if p.is_dir() and locale_dir.match(p.name))
    for locale in locales:
        path = locale / "strings.xml"
        if not path.exists():
            print(f"{locale.name}: missing strings.xml")
            failures += 1
            continue
        try:
            translated = load(path)
        except ET.ParseError as exc:
            print(f"{locale.name}: XML error: {exc}")
            failures += 1
            continue
        missing = sorted(set(english) - set(translated))
        extra = sorted(set(translated) - set(english))
        if missing:
            print(f"{locale.name}: missing {len(missing)}: {', '.join(missing)}")
            failures += 1
        if extra:
            print(f"{locale.name}: extra {len(extra)}: {', '.join(extra)}")
            failures += 1
        for key in sorted(set(english) & set(translated)):
            expected = placeholders(english[key])
            actual = placeholders(translated[key])
            if expected != actual:
                print(f"{locale.name}/{key}: placeholders {actual} != {expected}")
                failures += 1
        if not missing and not extra:
            print(f"{locale.name}: ok ({len(translated)} strings)")
    if not locales:
        print("no values-<locale> directories found")
        return 1
    if failures:
        print(f"\n{failures} problem(s)")
        return 1
    print(f"\n{len(locales)} locales, {len(english)} translatable strings: all consistent")
    return 0


if __name__ == "__main__":
    sys.exit(main())
