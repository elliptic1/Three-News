"""Draws the launcher icon, Play icon and feature graphic with Pillow (no AI, no outlet logos).

Usage: python3 tools/make_graphics.py <repo-root>
"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(sys.argv[1])
BG = (0x1F, 0x3A, 0x5F)
BG2 = (0x2C, 0x3E, 0x50)
WHITE = (255, 255, 255)
RED = (0xE7, 0x4C, 0x3C)


def panes(draw, ox, oy, s, alpha_white=WHITE):
    """Same geometry as drawable/ic_launcher_foreground.xml (108-unit canvas), scaled by s."""
    def rr(x0, y0, x1, y1, fill, r=3):
        draw.rounded_rectangle([ox + x0 * s, oy + y0 * s, ox + x1 * s, oy + y1 * s], r * s, fill=fill)
    rr(30, 32, 59, 76, alpha_white)
    rr(62, 32, 78, 53, alpha_white)
    rr(62, 55, 78, 76, alpha_white)
    rr(30, 63, 59, 69, RED, 0)
    rr(62, 45, 78, 48, RED, 0)
    rr(62, 68, 78, 71, RED, 0)


def icon(size, rounded):
    ss = 4
    big = size * ss
    im = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    if rounded:
        d.rounded_rectangle([0, 0, big - 1, big - 1], big * 0.18, fill=BG)
    else:
        d.rectangle([0, 0, big, big], fill=BG)
    # Legacy/Play icons show the whole 108 canvas cropped to the central 72 units.
    s = big / 72.0
    panes(d, -18 * s, -18 * s, s)
    return im.resize((size, size), Image.LANCZOS)


def font(size, bold=True):
    for p in ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else
              "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
              "/usr/share/fonts/truetype/liberation/LiberationSans-Bold.ttf"]:
        if Path(p).exists():
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def feature():
    w, h = 1024, 500
    im = Image.new("RGB", (w, h), BG)
    d = ImageDraw.Draw(im)
    for y in range(h):  # vertical gradient
        t = y / h
        d.line([(0, y), (w, y)], fill=tuple(int(BG[i] * (1 - t) + BG2[i] * t) for i in range(3)))
    s = 4.2
    panes(d, 20 - 30 * s + 60, (h - 44 * s) / 2 - 32 * s, s)
    d.text((440, 150), "Three News", font=font(78), fill=WHITE)
    d.text((444, 255), "Top three headlines,", font=font(34, False), fill=(0xEC, 0xF0, 0xF1))
    d.text((444, 302), "plus a home-screen widget.", font=font(34, False), fill=(0xEC, 0xF0, 0xF1))
    d.rectangle([444, 365, 560, 371], fill=RED)
    return im


res = ROOT / "mobile/src/main/res"
for folder, px in {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}.items():
    out = res / f"mipmap-{folder}"
    out.mkdir(parents=True, exist_ok=True)
    icon(px, True).save(out / "ic_launcher.png")
play = ROOT / "play"
play.mkdir(exist_ok=True)
icon(512, False).convert("RGB").save(play / "icon-512.png")
feature().save(play / "feature-graphic-1024x500.png")
print("ok")
