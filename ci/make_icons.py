#!/usr/bin/env python3
"""Build the AL-SALAH launcher resources from the owner's artwork.

The artwork is one square image. Android masks an adaptive icon with a shape
whose visible viewport is the central 72dp of the 108dp canvas, so artwork drawn
across the whole canvas loses its edges (the «المؤذن» word included). Here the
artwork is kept whole and placed inside the 72dp viewport, and the layers behind
it carry the artwork's own deep blue so there is no seam.

Run from the repository root:

    python3 ci/make_icons.py

Requires Pillow.
"""
from __future__ import annotations

import base64
import pathlib
import sys

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCE = ROOT / "app/src/main/icon/app_icon.png.b64"
RES = ROOT / "app/src/main/res"

# The artwork's own border colour, sampled from its outer ring.
BACKGROUND = (1, 14, 35, 255)

# 108dp canvas at 4x (xxxhdpi), the size Android reads the layers at.
CANVAS = 432
# Fraction of the canvas the artwork occupies. The visible viewport is 72dp of
# the 108dp canvas, so a square of side S survives a circular mask only while
# S/2 * sqrt(2) <= 36dp, i.e. S <= 50.9dp = 0.471 of the canvas. 0.46 leaves a
# margin so no launcher mask touches the frame.
ADAPTIVE_ART = 0.46
LEGACY_SQUARE_ART = 0.84
LEGACY_ROUND_ART = 0.62

LEGACY_SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}


def load_art() -> Image.Image:
    encoded = SOURCE.read_text()
    encoded = "".join(encoded.split())
    return Image.open(__import__("io").BytesIO(base64.b64decode(encoded))).convert("RGBA")


def scaled(art: Image.Image, size: int) -> Image.Image:
    return art.resize((size, size), Image.LANCZOS)


def centered_on(art: Image.Image, canvas: int, fraction: float, background: Image.Image) -> Image.Image:
    """Place the whole artwork, scaled to `fraction` of the canvas, in the middle."""
    out = background.copy()
    side = int(round(canvas * fraction))
    offset = (canvas - side) // 2
    out.alpha_composite(scaled(art, side), (offset, offset))
    return out


def flat(canvas: int) -> Image.Image:
    return Image.new("RGBA", (canvas, canvas), BACKGROUND)


def transparent(canvas: int) -> Image.Image:
    return Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))


def disc(canvas: int) -> Image.Image:
    out = Image.new("RGBA", (canvas, canvas), (0, 0, 0, 0))
    ImageDraw.Draw(out).ellipse([0, 0, canvas - 1, canvas - 1], fill=BACKGROUND)
    return out


def write(image: Image.Image, relative: str, opaque: bool = False) -> None:
    path = RES / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    (image.convert("RGB") if opaque else image).save(path)
    print(f"{path.relative_to(ROOT)}  {image.size[0]}x{image.size[1]}")


def main() -> int:
    art = load_art()

    # Adaptive icon layers. The background is the artwork's own deep blue; the
    # foreground carries the complete artwork inside the 72dp viewport.
    write(flat(CANVAS), "drawable-nodpi/ic_launcher_background.png", opaque=True)
    write(centered_on(art, CANVAS, ADAPTIVE_ART, transparent(CANVAS)), "drawable-nodpi/ic_launcher_foreground.png")

    # Notification large icon and the in-app splash mark: the artwork unchanged.
    write(scaled(art, 384), "drawable-nodpi/ic_launcher_art.png")
    write(scaled(art, 384), "drawable-nodpi/logo_full.png")

    # Legacy icons for launchers that do not read an adaptive icon.
    for folder, size in LEGACY_SIZES.items():
        write(centered_on(art, size, LEGACY_SQUARE_ART, flat(size)), f"{folder}/ic_launcher.png", opaque=True)
        write(centered_on(art, size, LEGACY_ROUND_ART, disc(size)), f"{folder}/ic_launcher_round.png")

    return 0


if __name__ == "__main__":
    sys.exit(main())
