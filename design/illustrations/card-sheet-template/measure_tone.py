#!/usr/bin/env python3
"""Measure tone and colour on Hebrew Learning illustrations, excluding captions."""

import argparse
import subprocess
from pathlib import Path


def dimensions(path):
    output = subprocess.check_output(
        ["magick", "identify", "-ping", "-format", "%w %h\n", str(path)], text=True
    ).splitlines()
    if len(output) != 1:
        raise ValueError("Expected a single still image")
    return tuple(map(int, output[0].split()))


def illustration_regions(width, height):
    if (width, height) == (1800, 1600):
        return [(42, 40, 840, 630), (918, 40, 840, 630),
                (42, 820, 840, 630), (918, 820, 840, 630)]
    if (width, height) == (840, 720):
        return [(0, 0, 840, 630)]
    if width * 3 == height * 4:
        return [(0, 0, width, height)]
    raise ValueError(f"Unsupported dimensions: {width}x{height}")


def percentile(ordered, fraction):
    index = fraction * (len(ordered) - 1)
    low = int(index)
    high = min(low + 1, len(ordered) - 1)
    return ordered[low] + (ordered[high] - ordered[low]) * (index - low)


def measure(path, region):
    x, y, width, height = region
    inset = max(1, round(width * 12 / 840))
    if 2 * inset >= min(width, height):
        raise ValueError("Image is too small to measure after excluding its edges")
    crop = f"{width - 2 * inset}x{height - 2 * inset}+{x + inset}+{y + inset}"
    pixels = subprocess.check_output(
        ["magick", str(path), "-colorspace", "sRGB", "-crop", crop,
         "+repage", "-alpha", "off", "-depth", "8", "rgb:-"]
    )
    luminance = []
    chroma = []
    for r, g, b in zip(pixels[::3], pixels[1::3], pixels[2::3]):
        luminance.append(2126 * r + 7152 * g + 722 * b)
        chroma.append(max(r, g, b) - min(r, g, b))
    luminance.sort()
    chroma.sort()
    brightness = percentile(luminance, 0.5) / 25500
    contrast = (percentile(luminance, 0.9) - percentile(luminance, 0.1)) / 25500
    colour = percentile(chroma, 0.5) / 2.55
    return brightness, contrast, colour


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("image", type=Path, help="4:3 illustration, 840x720 card or 1800x1600 sheet")
    parser.add_argument("--skip", type=int, nargs="+", default=[], metavar="PANEL",
                        help="Exclude text-only panels (1 to 4, left to right, top to bottom)")
    args = parser.parse_args()
    try:
        path = args.image.resolve()
        regions = illustration_regions(*dimensions(path))
        if any(i < 1 or i > len(regions) for i in args.skip):
            raise ValueError("Panel to skip is outside the image")
        print("panel\tbrightness\tcontrast\tcolour")
        for number, region in enumerate(regions, 1):
            if number not in args.skip:
                print(f"{number}\t" + "\t".join(f"{value:.1f}" for value in measure(path, region)))
    except (OSError, ValueError, subprocess.CalledProcessError) as exc:
        parser.exit(1, f"Error: {exc}\n")


if __name__ == "__main__":
    main()
