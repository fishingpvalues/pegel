#!/usr/bin/env python3
"""Render the adaptive launcher icon to a 512x512 Play Store PNG.

The icon is defined as Android vector drawables; this script turns the foreground
paths and the colour resources into an SVG and lets ImageMagick rasterise it.
"""

from __future__ import annotations

import subprocess
import xml.etree.ElementTree as ET
from pathlib import Path

A = "{http://schemas.android.com/apk/res/android}"
ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "android" / "app" / "src" / "main" / "res"


def load_colours() -> dict[str, str]:
    colours: dict[str, str] = {}
    for node in ET.parse(RES / "values" / "colors.xml").getroot():
        if node.tag == "color" and node.get("name") and node.text:
            colours[f"@color/{node.get('name')}"] = node.text.strip()
    return colours


def css_colour(value: str | None, colours: dict[str, str], default: str | None = None) -> str | None:
    if not value:
        return default
    value = colours.get(value, value).lstrip("#")
    if len(value) == 8:
        alpha = int(value[:2], 16) / 255
        red, green, blue = int(value[2:4], 16), int(value[4:6], 16), int(value[6:8], 16)
        return f"rgba({red},{green},{blue},{alpha:.3f})"
    if len(value) == 6:
        return "#" + value
    return default


def main() -> None:
    colours = load_colours()
    foreground = ET.parse(RES / "drawable" / "ic_launcher_foreground.xml").getroot()
    parts: list[str] = []
    for path in foreground.findall("path"):
        d = path.get(A + "pathData")
        stroke = css_colour(path.get(A + "strokeColor"), colours)
        fill = css_colour(path.get(A + "fillColor"), colours, "none")
        width = path.get(A + "strokeWidth", "0")
        cap = path.get(A + "strokeLineCap", "butt")
        join = path.get(A + "strokeLineJoin", "miter")
        attrs = [f'd="{d}"', f'fill="{fill}"']
        if stroke:
            attrs += [
                f'stroke="{stroke}"',
                f'stroke-width="{width}"',
                f'stroke-linecap="{cap}"',
                f'stroke-linejoin="{join}"',
            ]
        parts.append("<path " + " ".join(attrs) + "/>")

    svg = [
        '<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 108 108">',
        '<defs><clipPath id="r"><rect x="0" y="0" width="108" height="108" rx="24" ry="24"/></clipPath></defs>',
        '<g clip-path="url(#r)">',
        '<rect width="108" height="108" fill="#1F3A5F"/>',
        *parts,
        "</g>",
        "</svg>",
    ]
    svg_path = ROOT / "docs" / "play-icon.svg"
    png_path = ROOT / "docs" / "play-icon.png"
    svg_path.write_text("\n".join(svg), encoding="utf-8")
    subprocess.run(["rsvg-convert", "-w", "512", "-h", "512", str(svg_path), "-o", str(png_path)], check=True)
    print(f"wrote {png_path} ({len(parts)} paths)")


if __name__ == "__main__":
    main()
