#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
# Copyright (C) 2026 TinyASR Android contributors
"""Generate the TinyASR Android launcher icons (legacy PNG + adaptive foreground)."""
import os
from PIL import Image, ImageDraw

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "app", "src", "main", "res")
BLUE_TOP = (55, 124, 240)
BLUE_BOTTOM = (28, 76, 178)
WHITE = (255, 255, 255, 255)

def gradient(size, top, bottom):
    img = Image.new("RGB", (1, size), top)
    d = ImageDraw.Draw(img)
    for y in range(size):
        t = y / max(1, size - 1)
        d.point((0, y), fill=tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)))
    return img.resize((size, size))

def draw_bars(img, box_center, box_size, fill=WHITE, ss=4):
    """Draw the 7-bar waveform inside a square of side box_size centered at box_center."""
    big = img.resize((img.width * ss, img.height * ss), Image.LANCZOS) if ss > 1 else img
    d = ImageDraw.Draw(big)
    cx, cy = box_center[0] * ss, box_center[1] * ss
    S = box_size * ss
    widths = [0.085, 0.085, 0.085, 0.085, 0.085, 0.085, 0.085]
    heights = [0.34, 0.62, 0.92, 1.0, 0.72, 0.48, 0.28]
    gap = 0.075
    total = sum(widths) + gap * (len(widths) - 1)
    x = cx - total * S / 2
    for w, h in zip(widths, heights):
        bw = w * S
        bh = h * S * 0.82
        r = bw / 2
        d.rounded_rectangle([x, cy - bh / 2, x + bw, cy + bh / 2], radius=r, fill=fill)
        x += bw + gap * S
    if ss > 1:
        big = big.resize((img.width, img.height), Image.LANCZOS)
    return big

def rounded_mask(size, radius):
    m = Image.new("L", (size * 4, size * 4), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, size * 4 - 1, size * 4 - 1], radius=radius * 4, fill=255)
    return m.resize((size, size), Image.LANCZOS)

def legacy_icon(size, round_icon=False):
    bg = gradient(size, BLUE_TOP, BLUE_BOTTOM).convert("RGBA")
    bg = draw_bars(bg, (size / 2, size / 2), size * 1.01, WHITE)
    if round_icon:
        mask = Image.new("L", (size * 4, size * 4), 0)
        ImageDraw.Draw(mask).ellipse([0, 0, size * 4 - 1, size * 4 - 1], fill=255)
        mask = mask.resize((size, size), Image.LANCZOS)
    else:
        mask = rounded_mask(size, int(size * 0.22))
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(bg, (0, 0), mask)
    return out

def adaptive_foreground(size=432):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    # safe zone is the central 66/108 of the canvas; keep the waveform inside it
    img = draw_bars(img, (size / 2, size / 2), size * 0.62, WHITE)
    return img

def main():
    os.makedirs(os.path.join(RES, "drawable-xxxhdpi"), exist_ok=True)
    for d, px in (("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)):
        folder = os.path.join(RES, "mipmap-" + d)
        os.makedirs(folder, exist_ok=True)
        legacy_icon(px).save(os.path.join(folder, "ic_launcher.png"))
        legacy_icon(px, True).save(os.path.join(folder, "ic_launcher_round.png"))
    adaptive_foreground().save(os.path.join(RES, "drawable-xxxhdpi", "ic_launcher_foreground.png"))
    print("icons written")

if __name__ == "__main__":
    main()
