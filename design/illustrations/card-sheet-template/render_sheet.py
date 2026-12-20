#!/usr/bin/env python3
"""Assemble approved artwork and vocabulary into reproducible PNG review sheets."""

import argparse
import base64
import json
import re
import shutil
import subprocess
import tempfile
import textwrap
from pathlib import Path
from xml.sax.saxutils import escape

CANVAS = (1800, 1600)
PANEL = (840, 630)
POSITIONS = ((42, 40), (918, 40), (42, 820), (918, 820))
TEXT_COLORS = {
    "communication": "#dcecf7",
    "relations": "#e1ebf2",
    "verbs_basic": "#f8dedd",
    "verbs_daily": "#f6ebc3",
    "people_health": "#d5eddf",
    "home_objects": "#e3efce",
    "food_drink": "#cff0ec",
    "city_work_services": "#dce6fa",
    "time_numbers": "#d5edf9",
    "qualities_states": "#d8ebdc",
}
IMAGE_TYPES = {"PNG": "image/png", "WEBP": "image/webp", "JPEG": "image/jpeg"}


def artwork_uri(path):
    result = subprocess.check_output(
        ["magick", "identify", "-ping", "-format", "%m %w %h\n", str(path)],
        text=True,
    ).splitlines()
    if len(result) != 1:
        raise ValueError(f"{path}: expected one still image")
    kind, width, height = result[0].split()
    if kind not in IMAGE_TYPES:
        raise ValueError(f"{path}: expected PNG, WebP or JPEG")
    if int(width) * 3 != int(height) * 4 or not int(height):
        raise ValueError(f"{path}: artwork must be landscape 4:3, got {width}x{height}")
    # Use PNG when embedding so the SVG renders consistently with every Inkscape build.
    png = subprocess.check_output(["magick", str(path), "-auto-orient", "png:-"])
    oriented_width = int.from_bytes(png[16:20], "big")
    oriented_height = int.from_bytes(png[20:24], "big")
    if oriented_width * 3 != oriented_height * 4:
        raise ValueError(f"{path}: displayed orientation must be landscape 4:3")
    return "data:image/png;base64," + base64.b64encode(png).decode("ascii")


def caption(card, illustrated):
    translation = card["ru"]
    columns = 37 if illustrated else 46
    lines = textwrap.wrap(translation, width=columns, break_long_words=False)
    if len(lines) > 2 or any(len(line) > columns for line in lines):
        raise ValueError(f"{card['he']}: use a shorter dictionary caption")
    font_size = 34 if len(lines) == 1 and len(translation) <= 30 else 26
    first_baseline = 665 if len(lines) == 2 else 670
    label = "".join(
        f'<text x="5" y="{first_baseline + index * 29}" font-family="Noto Sans" '
        f'font-size="{font_size}" font-weight="600">{escape(line)}</text>'
        for index, line in enumerate(lines)
    )
    pronunciation_baseline = 725 if len(lines) == 2 else 702
    return label + (
        f'<text x="5" y="{pronunciation_baseline}" font-family="Noto Sans" '
        f'font-size="24" fill="#46566a">{escape(card["pronunciation_ru"])}</text>'
    )


def draw_card(card, position, directory):
    for key in ("he", "ru", "pronunciation_ru"):
        value = card.get(key)
        if not isinstance(value, str) or not value.strip():
            raise ValueError(f"Card requires a nonempty {key!r}")
    if re.search(r"[\u0591-\u05bd\u05bf-\u05c7]", card["he"]):
        raise ValueError(f"{card['he']}: use unpointed Hebrew")
    if card.get("category") not in TEXT_COLORS:
        raise ValueError(f"{card['he']}: unknown card category")
    x, y = position
    width, height = PANEL
    hebrew = escape(card["he"])
    image_path = card.get("image")
    if image_path is None:
        color = TEXT_COLORS[card["category"]]
        word_size = min(156, 1050 // len(card["he"]))
        visual = (
            f'<rect width="{width}" height="{height}" rx="12" fill="{color}"/>'
            f'<text x="420" y="369" text-anchor="middle" font-size="{word_size}" '
            f'font-family="Noto Sans Hebrew" font-weight="650">{hebrew}</text>'
        )
    else:
        if not isinstance(image_path, str) or not image_path.strip():
            raise ValueError(f"{card['he']}: image must be a path or null")
        source = artwork_uri((directory / image_path).resolve())
        visual = (
            f'<image width="{width}" height="{height}" clip-path="url(#art)" '
            f'xlink:href="{source}"/>'
            f'<text x="835" y="677" text-anchor="end" font-size="43" '
            f'font-family="Noto Sans Hebrew" font-weight="650">{hebrew}</text>'
        )
    return f'<g transform="translate({x} {y})">{visual}{caption(card, image_path is not None)}</g>'


def draw_sheet(cards, directory):
    width, height = CANVAS
    panel_width, panel_height = PANEL
    tiles = "".join(draw_card(card, position, directory) for card, position in zip(cards, POSITIONS))
    return (
        '<svg xmlns="http://www.w3.org/2000/svg" xmlns:xlink="http://www.w3.org/1999/xlink" '
        f'width="{width}" height="{height}" viewBox="0 0 {width} {height}">'
        f'<defs><clipPath id="art"><rect width="{panel_width}" height="{panel_height}" '
        'rx="12"/></clipPath></defs>'
        f'<rect width="{width}" height="{height}" fill="#eef0f2"/>'
        f'<g fill="#182837">{tiles}</g></svg>'
    )


def render(manifest, output):
    sheets = json.loads(manifest.read_text(encoding="utf-8"))["sheets"]
    if not isinstance(sheets, list) or not sheets:
        raise ValueError("Expected at least one sheet")
    names = set()
    for sheet in sheets:
        name = sheet["name"]
        if not isinstance(name, str) or not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_-]*", name):
            raise ValueError(f"Invalid sheet name: {name!r}")
        if name.casefold() in names:
            raise ValueError(f"Duplicate sheet name: {name}")
        names.add(name.casefold())
        if not isinstance(sheet["cards"], list) or len(sheet["cards"]) != 4:
            raise ValueError(f"{name}: expected exactly four cards")

    with tempfile.TemporaryDirectory(prefix="hebrew-sheets-") as workspace:
        stage = Path(workspace)
        for sheet in sheets:
            name = sheet["name"]
            svg = stage / f"{name}.svg"
            svg.write_text(draw_sheet(sheet["cards"], manifest.parent), encoding="utf-8")
            subprocess.run(
                ["inkscape", str(svg), f"--export-filename={stage / (name + '.png')}"],
                check=True,
            )
        output.mkdir(parents=True, exist_ok=True)
        for sheet in sheets:
            name = sheet["name"] + ".png"
            shutil.copyfile(stage / name, output / name)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("output_directory", type=Path)
    args = parser.parse_args()
    try:
        render(args.manifest.resolve(), args.output_directory)
    except (OSError, TypeError, ValueError, AttributeError, KeyError, subprocess.CalledProcessError) as exc:
        parser.exit(1, f"Error: {exc}\n")


if __name__ == "__main__":
    main()
