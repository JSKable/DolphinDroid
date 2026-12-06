#!/usr/bin/env python3
"""Generate DolphinDroid launcher icons (legacy PNGs + adaptive foreground)."""
import os
from PIL import Image, ImageDraw

S = 2048            # supersample canvas
OUT = os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "res")
K = S / 1024.0      # scale factor: design coords are in a 1024x1024 space

DOLPHIN = (232, 247, 255, 255)   # light cyan-white
EYE = (18, 63, 99, 255)          # dark blue

def sc(*coords):
    return [c * K for c in coords]

def draw_dolphin(size, with_bg, rot_deg=15):
    """Draw dolphin (and optional rounded-square bg) at `size` px."""
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    k = size / S

    if with_bg:
        # vertical gradient background #3DAEE9 -> #1665A0
        top, bot = (61, 174, 233), (22, 101, 160)
        grad = Image.new("RGBA", (size, size))
        gd = ImageDraw.Draw(grad)
        for y in range(size):
            t = y / max(size - 1, 1)
            c = tuple(int(top[i] + (bot[i] - top[i]) * t) for i in range(3)) + (255,)
            gd.line([(0, y), (size, y)], fill=c)
        # rounded-rect mask (squircle-ish, iOS-like ~22% radius)
        mask = Image.new("L", (size, size), 0)
        md = ImageDraw.Draw(mask)
        r = int(size * 0.22)
        md.rounded_rectangle([0, 0, size - 1, size - 1], radius=r, fill=255)
        img.paste(grad, (0, 0), mask)
        d = ImageDraw.Draw(img)

    # ---- dolphin drawn horizontally on its own layer, then rotated ----
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ld = ImageDraw.Draw(layer)

    # body
    ld.ellipse([v * k for v in (300, 430, 720, 600)], fill=DOLPHIN)
    # rostrum (snout)
    ld.ellipse([v * k for v in (690, 488, 860, 536)], fill=DOLPHIN)
    # tail peduncle
    ld.ellipse([v * k for v in (255, 480, 360, 550)], fill=DOLPHIN)
    # flukes (tail fin lobes)
    fl_up = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    fd = ImageDraw.Draw(fl_up)
    fd.ellipse([v * k for v in (150, 400, 320, 470)], fill=DOLPHIN)
    fl_up = fl_up.rotate(-35, resample=Image.BICUBIC, center=(235 * k, 435 * k))
    fl_dn = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    fd2 = ImageDraw.Draw(fl_dn)
    fd2.ellipse([v * k for v in (150, 490, 320, 560)], fill=DOLPHIN)
    fl_dn = fl_dn.rotate(35, resample=Image.BICUBIC, center=(235 * k, 525 * k))
    layer = Image.alpha_composite(layer, fl_up)
    layer = Image.alpha_composite(layer, fl_dn)
    d = ImageDraw.Draw(layer)
    # dorsal fin
    d.polygon([(480 * k, 450 * k), (555 * k, 330 * k), (625 * k, 455 * k)], fill=DOLPHIN)
    # pectoral fin
    pec = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    pd = ImageDraw.Draw(pec)
    pd.ellipse([v * k for v in (520, 560, 640, 620)], fill=DOLPHIN)
    pec = pec.rotate(40, resample=Image.BICUBIC, center=(580 * k, 590 * k))
    layer = Image.alpha_composite(layer, pec)
    d = ImageDraw.Draw(layer)
    # eye
    ex, ey, er = 760 * k, 495 * k, 16 * k
    d.ellipse([ex - er, ey - er, ex + er, ey + er], fill=EYE)
    # smile line (subtle)
    d.arc([790 * k, 505 * k, 850 * k, 545 * k], start=200, end=340, fill=(120, 170, 200, 255), width=max(int(6 * k), 2))

    # rotate whole dolphin so it "leaps" (head up-right), then center it
    layer = layer.rotate(rot_deg, resample=Image.BICUBIC, center=(size / 2, size / 2))

    if not with_bg:
        # adaptive-icon foreground: scale dolphin into safe zone (~62% of canvas)
        bbox = layer.getbbox()
        crop = layer.crop(bbox)
        target = int(size * 0.62)
        ratio = min(target / crop.width, target / crop.height)
        crop = crop.resize((int(crop.width * ratio), int(crop.height * ratio)), Image.LANCZOS)
        img.alpha_composite(crop, ((size - crop.width) // 2, (size - crop.height) // 2))
    else:
        img.alpha_composite(layer)
    return img


def circle_mask(img):
    size = img.width
    mask = Image.new("L", (size, size), 0)
    ImageDraw.Draw(mask).ellipse([0, 0, size - 1, size - 1], fill=255)
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    out.paste(img, (0, 0), mask)
    return out


def save(img, path, size):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.resize((size, size), Image.LANCZOS).save(path, "PNG")
    print(f"wrote {os.path.relpath(path, OUT)} ({size}x{size})")


full = draw_dolphin(S, with_bg=True)
fg = draw_dolphin(S, with_bg=False)

densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
for dpi, px in densities.items():
    save(full, f"{OUT}/mipmap-{dpi}/ic_launcher.png", px)
    save(circle_mask(full), f"{OUT}/mipmap-{dpi}/ic_launcher_round.png", px)

# adaptive foreground (xxxhdpi 108dp = 432px) -> single nodpi asset
save(fg, f"{OUT}/drawable-nodpi/ic_launcher_foreground.png", 432)
# a large source copy for reference/store listing
save(full, os.path.join(os.path.dirname(__file__), "ic_launcher_512.png"), 512)
print("done")