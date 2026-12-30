"""Lantern brand asset generator.

Geometry is defined once and emitted as Android vector drawables and as
supersampled Pillow rasters (PNG / video frames).
Usage: python brand.py <repo> <outdir>
"""
import math
import os
import subprocess
import sys

from fontTools.pens.basePen import BasePen
from fontTools.pens.boundsPen import BoundsPen
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont
from PIL import Image, ImageChops, ImageDraw, ImageFilter

REPO = sys.argv[1]
OUT = sys.argv[2]
FONT = os.path.join(REPO, "androidApp/src/androidMain/res/font/outfit_semibold.ttf")

BG = (0x17, 0x12, 0x1C)
BG_LIGHT = (0x2E, 0x22, 0x36)
AMBER_A = (0xF2, 0xA6, 0x5A)
AMBER_B = (0xE8, 0x79, 0x4A)
AMBER_SOLID = (0xF0, 0x9A, 0x55)
WHITE = (0xFF, 0xF8, 0xF0)  # warm white for the word


def fmt(v):
    s = f"{v:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


# ---------------------------------------------------------------- shapes
# A shape is a list of closed contours; a contour is a list of commands:
# ("M", x, y) ("L", x, y) ("Q", cx, cy, x, y) ("A", r, x, y)  (clockwise arc)


def rounded_rect(x, y, w, h, r):
    r = min(r, w / 2, h / 2)
    return [
        ("M", x + r, y), ("L", x + w - r, y), ("A", r, x + w, y + r),
        ("L", x + w, y + h - r), ("A", r, x + w - r, y + h),
        ("L", x + r, y + h), ("A", r, x, y + h - r),
        ("L", x, y + r), ("A", r, x + r, y),
    ]


def h_mark(x, y, w, h, stem, bar, dip, bar_top=0.40):
    """The Lantern H: two pill stems joined by a crossbar that sags like a
    smile (or a hammock). Returns contours, all clockwise (nonZero union)."""
    left = rounded_rect(x, y, stem, h, stem / 2)
    right = rounded_rect(x + w - stem, y, stem, h, stem / 2)
    xl = x + stem * 0.5
    xr = x + w - stem * 0.5
    xm = (xl + xr) / 2
    yt = y + h * bar_top
    band = [
        ("M", xl, yt), ("Q", xm, yt + 2 * dip, xr, yt),
        ("L", xr, yt + bar), ("Q", xm, yt + bar + 2 * dip, xl, yt + bar),
        ("L", xl, yt),
    ]
    return [left, right, band]


def contour_to_d(c, tx=0.0, ty=0.0, s=1.0):
    out = []
    for cmd in c:
        if cmd[0] == "M":
            out.append(f"M{fmt(tx + s * cmd[1])},{fmt(ty + s * cmd[2])}")
        elif cmd[0] == "L":
            out.append(f"L{fmt(tx + s * cmd[1])},{fmt(ty + s * cmd[2])}")
        elif cmd[0] == "Q":
            out.append(
                f"Q{fmt(tx + s * cmd[1])},{fmt(ty + s * cmd[2])} {fmt(tx + s * cmd[3])},{fmt(ty + s * cmd[4])}"
            )
        elif cmd[0] == "A":
            r = s * cmd[1]
            out.append(f"A{fmt(r)},{fmt(r)} 0 0 1 {fmt(tx + s * cmd[2])},{fmt(ty + s * cmd[3])}")
    out.append("Z")
    return "".join(out)


def contour_to_poly(c, tx=0.0, ty=0.0, s=1.0, steps=24):
    pts = []
    cx_, cy_ = 0.0, 0.0
    for cmd in c:
        if cmd[0] in ("M", "L"):
            cx_, cy_ = cmd[1], cmd[2]
            pts.append((cx_, cy_))
        elif cmd[0] == "Q":
            p0 = (cx_, cy_)
            p1 = (cmd[1], cmd[2])
            p2 = (cmd[3], cmd[4])
            for i in range(1, steps + 1):
                t = i / steps
                a = (1 - t) ** 2
                b = 2 * (1 - t) * t
                d = t * t
                pts.append((a * p0[0] + b * p1[0] + d * p2[0], a * p0[1] + b * p1[1] + d * p2[1]))
            cx_, cy_ = p2
        elif cmd[0] == "A":
            r, ex, ey = cmd[1], cmd[2], cmd[3]
            # quarter-circle clockwise (screen coords) from current to end.
            # centre: the point at distance r from both, on the inside.
            mx, my = (cx_ + ex) / 2, (cy_ + ey) / 2
            dx, dy = ex - cx_, ey - cy_
            dist = math.hypot(dx, dy)
            hlen = math.sqrt(max(r * r - (dist / 2) ** 2, 0))
            # clockwise sweep in y-down coordinates => centre is to the right of the chord direction
            nx, ny = -dy / dist, dx / dist
            ccx, ccy = mx + nx * hlen, my + ny * hlen
            a0 = math.atan2(cy_ - ccy, cx_ - ccx)
            a1 = math.atan2(ey - ccy, ex - ccx)
            while a1 < a0:
                a1 += 2 * math.pi
            for i in range(1, steps + 1):
                a = a0 + (a1 - a0) * i / steps
                pts.append((ccx + r * math.cos(a), ccy + r * math.sin(a)))
            cx_, cy_ = ex, ey
    return [(tx + s * x, ty + s * y) for x, y in pts]


# ---------------------------------------------------------------- font
class FlattenPen(BasePen):
    def __init__(self, glyphSet, steps=12):
        super().__init__(glyphSet)
        self.contours = []
        self.cur = None
        self.steps = steps

    def _moveTo(self, p):
        self.cur = [p]

    def _lineTo(self, p):
        self.cur.append(p)

    def _curveToOne(self, p1, p2, p3):
        p0 = self.cur[-1]
        for i in range(1, self.steps + 1):
            t = i / self.steps
            mt = 1 - t
            self.cur.append((
                mt ** 3 * p0[0] + 3 * mt * mt * t * p1[0] + 3 * mt * t * t * p2[0] + t ** 3 * p3[0],
                mt ** 3 * p0[1] + 3 * mt * mt * t * p1[1] + 3 * mt * t * t * p2[1] + t ** 3 * p3[1],
            ))

    def _qCurveToOne(self, p1, p2):
        p0 = self.cur[-1]
        for i in range(1, self.steps + 1):
            t = i / self.steps
            mt = 1 - t
            self.cur.append((
                mt * mt * p0[0] + 2 * mt * t * p1[0] + t * t * p2[0],
                mt * mt * p0[1] + 2 * mt * t * p1[1] + t * t * p2[1],
            ))

    def _closePath(self):
        if self.cur:
            self.contours.append(self.cur)
        self.cur = None

    _endPath = _closePath


font = TTFont(FONT)
gs = font.getGlyphSet()
cmap = font.getBestCmap()
CAP = font["OS/2"].sCapHeight  # 703
TRACK = -8


def word_layout(text, x0):
    """Returns [(glyphname, x)] and the end x, in font units (y up)."""
    out = []
    x = x0
    for ch in text:
        g = cmap[ord(ch)]
        out.append((g, x))
        x += gs[g].width + TRACK
    return out, x - TRACK


# ---------------------------------------------------------------- wordmark geometry
# Font units, y DOWN, baseline at y = CAP (so cap top is y = 0).
WM_H_W = 600
WM_STEM = 146
WM_BAR = 120
WM_DIP = 50
WM_GAP = 52


def wordmark_geometry():
    h = h_mark(0, 0, WM_H_W, CAP, WM_STEM, WM_BAR, WM_DIP)
    first = cmap[ord("y")]
    bp = BoundsPen(gs)
    gs[first].draw(bp)
    lsb = bp.bounds[0]
    glyphs, end = word_layout("yggeren", WM_H_W + WM_GAP - lsb)
    # text bounds
    ymin = 0
    for g, gx in glyphs:
        bp = BoundsPen(gs)
        gs[g].draw(bp)
        if bp.bounds:
            ymin = min(ymin, bp.bounds[1])
    last = glyphs[-1]
    bp = BoundsPen(gs)
    gs[last[0]].draw(bp)
    right = last[1] + bp.bounds[2]
    descent = -ymin  # below baseline
    return h, glyphs, right, descent


def glyph_path_d(glyphs, tx, ty, s):
    """SVG path data for glyphs, flipped to y-down, scaled by s, baseline at ty."""
    pen = SVGPathPen(gs, ntos=fmt)
    for g, gx in glyphs:
        tp = TransformPen(pen, (s, 0, 0, -s, tx + s * gx, ty))
        gs[g].draw(tp)
    return pen.getCommands()


def glyph_polys(glyphs, tx, ty, s):
    polys = []
    for g, gx in glyphs:
        fp = FlattenPen(gs)
        gs[g].draw(fp)
        for c in fp.contours:
            polys.append([(tx + s * (gx + x), ty - s * y) for x, y in c])
    return polys


# ---------------------------------------------------------------- raster helpers
SS = 4


def mask_union(size, polys):
    m = Image.new("L", size, 0)
    d = ImageDraw.Draw(m)
    for p in polys:
        d.polygon(p, fill=255)
    return m


def mask_nonzero(size, polys):
    """Scanline nonzero-winding fill; font contours may self-intersect."""
    import numpy as np

    w, h = size
    xs0, ys0, xs1, ys1 = [], [], [], []
    for p in polys:
        for (x0, y0), (x1, y1) in zip(p, p[1:] + p[:1]):
            if y0 != y1:
                xs0.append(x0); ys0.append(y0); xs1.append(x1); ys1.append(y1)
    x0 = np.array(xs0); y0 = np.array(ys0); x1 = np.array(xs1); y1 = np.array(ys1)
    ylo = np.minimum(y0, y1); yhi = np.maximum(y0, y1)
    dirs = np.where(y1 > y0, 1, -1)
    out = np.zeros((h, w), dtype="uint8")
    cols = np.arange(w) + 0.5
    for row in range(h):
        yc = row + 0.5
        sel = (ylo <= yc) & (yc < yhi)
        if not sel.any():
            continue
        t = (yc - y0[sel]) / (y1[sel] - y0[sel])
        xi = x0[sel] + t * (x1[sel] - x0[sel])
        order = np.argsort(xi)
        xi = xi[order]
        wind = np.cumsum(dirs[sel][order])
        for k in range(len(xi) - 1):
            if wind[k] != 0:
                a = int(np.ceil(xi[k] - 0.5)); b = int(np.ceil(xi[k + 1] - 0.5))
                if b > a:
                    out[row, max(a, 0):min(b, w)] = 255
    return Image.fromarray(out, "L")


def linear_gradient(size, c0, c1, start, end):
    w, h = size
    img = Image.new("RGB", size)
    px = img.load()
    sx, sy = start
    ex, ey = end
    dx, dy = ex - sx, ey - sy
    L2 = dx * dx + dy * dy
    # vectorised through numpy
    import numpy as np

    ys, xs = np.mgrid[0:h, 0:w].astype("float32")
    t = ((xs - sx) * dx + (ys - sy) * dy) / L2
    t = np.clip(t, 0, 1)[..., None]
    a = np.array(c0, dtype="float32")
    b = np.array(c1, dtype="float32")
    arr = (a * (1 - t) + b * t).astype("uint8")
    return Image.fromarray(arr, "RGB")


def radial_gradient(size, c0, c1, centre, radius):
    import numpy as np

    w, h = size
    ys, xs = np.mgrid[0:h, 0:w].astype("float32")
    t = np.sqrt((xs - centre[0]) ** 2 + (ys - centre[1]) ** 2) / radius
    t = np.clip(t, 0, 1)[..., None]
    a = np.array(c0, dtype="float32")
    b = np.array(c1, dtype="float32")
    return Image.fromarray((a * (1 - t) + b * t).astype("uint8"), "RGB")


def down(img, size):
    return img.resize(size, Image.LANCZOS)


# ---------------------------------------------------------------- icon geometry (108 x 108 adaptive canvas)
ICON_H = dict(x=36.0, y=33.5, w=36.0, h=41.0, stem=10.4, bar=8.4, dip=5.0)


def icon_h_contours(scale=1.0, ox=0.0, oy=0.0):
    p = ICON_H
    return h_mark(ox + p["x"] * scale, oy + p["y"] * scale, p["w"] * scale, p["h"] * scale,
                  p["stem"] * scale, p["bar"] * scale, p["dip"] * scale)


def render_icon_layers(px, full_bleed=False, rounded=True, legacy=False):
    """Renders the icon at px x px. legacy: the 108-canvas mapped so the icon
    tile fills the square (like a pre-O launcher icon)."""
    S = px * SS
    # For legacy / project icons we crop to the 72dp visible part (18..90)
    if legacy or full_bleed:
        k = S / 72.0
        off = -18 * k
    else:
        k = S / 108.0
        off = 0
    bg = radial_gradient((S, S), BG_LIGHT, BG, (S * 0.30, S * 0.22), S * 0.95)
    hpolys = [contour_to_poly(c, off, off, k) for c in icon_h_contours()]
    hm = mask_union((S, S), hpolys)
    grad = linear_gradient((S, S), AMBER_A, AMBER_B, (S * 0.35, S * 0.25), (S * 0.65, S * 0.78))
    # soft warm glow behind the H
    glow = hm.filter(ImageFilter.GaussianBlur(S * 0.06)).point(lambda v: int(v * 0.35))
    img = bg.convert("RGBA")
    img = Image.composite(Image.new("RGBA", (S, S), AMBER_B + (255,)), img, glow)
    img = Image.composite(grad.convert("RGBA"), img, hm)
    if rounded:
        r = S * 0.22
        m = Image.new("L", (S, S), 0)
        ImageDraw.Draw(m).rounded_rectangle([0, 0, S - 1, S - 1], radius=r, fill=255)
        img.putalpha(m)
    return down(img, (px, px))


def render_foreground(px):
    S = px * SS
    k = S / 108.0
    hpolys = [contour_to_poly(c, 0, 0, k) for c in icon_h_contours()]
    hm = mask_union((S, S), hpolys)
    grad = linear_gradient((S, S), AMBER_A, AMBER_B, (S * 0.35, S * 0.25), (S * 0.65, S * 0.78))
    img = grad.convert("RGBA")
    img.putalpha(hm)
    return down(img, (px, px))


# ---------------------------------------------------------------- wordmark raster
def render_wordmark(width_px, text_rgb=WHITE, bg=None, pad_frac=0.0):
    h_contours, glyphs, right, descent = wordmark_geometry()
    vw = right
    vh = CAP + descent
    s = width_px * SS / vw
    W = int(round(vw * s))
    H = int(round(vh * s))
    hpolys = [contour_to_poly(c, 0, 0, s) for c in h_contours]
    hm = mask_union((W, H), hpolys)
    tm = mask_nonzero((W, H), glyph_polys(glyphs, 0, CAP * s, s))
    grad = linear_gradient((W, H), AMBER_A, AMBER_B, (0, 0), (WM_H_W * s, CAP * s))
    base = Image.new("RGBA", (W, H), (0, 0, 0, 0)) if bg is None else Image.new("RGBA", (W, H), bg + (255,))
    base = Image.composite(grad.convert("RGBA"), base, hm)
    base = Image.composite(Image.new("RGBA", (W, H), text_rgb + (255,)), base, tm)
    return down(base, (W // SS, H // SS)), hm, tm


# ---------------------------------------------------------------- vector writers
AAPT = 'xmlns:aapt="http://schemas.android.com/aapt"'


def grad_fill(x0, y0, x1, y1, c0=AMBER_A, c1=AMBER_B):
    h = lambda c: "#FF%02X%02X%02X" % c
    return (
        '        <aapt:attr name="android:fillColor">\n'
        f'            <gradient android:type="linear" android:startX="{fmt(x0)}" android:startY="{fmt(y0)}"\n'
        f'                android:endX="{fmt(x1)}" android:endY="{fmt(y1)}">\n'
        f'                <item android:offset="0" android:color="{h(c0)}" />\n'
        f'                <item android:offset="1" android:color="{h(c1)}" />\n'
        '            </gradient>\n'
        '        </aapt:attr>\n'
    )


HEADER = '<?xml version="1.0" encoding="utf-8"?>\n'


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        f.write(text)


def vector_wordmark():
    h_contours, glyphs, right, descent = wordmark_geometry()
    vw, vh = right, CAP + descent
    hd = "".join(contour_to_d(c) for c in h_contours)
    td = glyph_path_d(glyphs, 0, CAP, 1.0)
    height_dp = 40
    width_dp = height_dp * vw / vh
    return vw / vh, (
        HEADER
        + "<!-- The Lantern wordmark: the amber Lantern H followed by \"yggeren\" set in\n"
        "     Outfit SemiBold (SIL OFL 1.1), converted to paths. Generated by\n"
        "     scripts/branding/brand.py; edit that script, not this file. -->\n"
        f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    {AAPT}\n'
        f'    android:width="{fmt(width_dp)}dp"\n    android:height="{height_dp}dp"\n'
        f'    android:viewportWidth="{fmt(vw)}"\n    android:viewportHeight="{fmt(vh)}">\n'
        f'    <path\n        android:pathData="{hd}">\n'
        + grad_fill(0, 0, WM_H_W, CAP)
        + "    </path>\n"
        f'    <path\n        android:fillColor="#FFFFF8F0"\n        android:pathData="{td}" />\n'
        "</vector>\n"
    )


def vector_mark():
    # Square 108 canvas, H only, same placement as on the app icon.
    d = "".join(contour_to_d(c) for c in icon_h_contours())
    return (
        HEADER
        + "<!-- The Lantern mark (the amber H), placed as on the app icon so it can be\n"
        "     drawn over @color/silo_icon_background. Generated by scripts/branding/brand.py. -->\n"
        f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    {AAPT}\n'
        '    android:width="48dp"\n    android:height="48dp"\n'
        '    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
        f'    <path\n        android:pathData="{d}">\n'
        + grad_fill(48, 31, 60, 77)
        + "    </path>\n</vector>\n"
    )


def vector_monochrome(comment):
    d = "".join(contour_to_d(c) for c in icon_h_contours())
    return (
        HEADER
        + f"<!-- {comment} Generated by scripts/branding/brand.py. -->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp"\n    android:height="108dp"\n'
        '    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
        f'    <path\n        android:fillColor="#FFFFFFFF"\n        android:pathData="{d}" />\n'
        "</vector>\n"
    )


def vector_notification():
    # 24dp: H scaled to fill most of the 24 box (status-bar icons are 22dp art in 24).
    p = ICON_H
    k = 20.0 / p["h"]
    ox = 12 - (p["x"] + p["w"] / 2) * k
    oy = 12 - (p["y"] + p["h"] / 2) * k
    d = "".join(contour_to_d(c, ox, oy, k) for c in icon_h_contours())
    return (
        HEADER
        + "<!-- The Lantern H for notifications: Android draws only a small icon's shape.\n"
        "     Generated by scripts/branding/brand.py. -->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="24dp"\n    android:height="24dp"\n'
        '    android:viewportWidth="24"\n    android:viewportHeight="24">\n'
        f'    <path\n        android:fillColor="#FFFFFFFF"\n        android:pathData="{d}" />\n'
        "</vector>\n"
    )


def vector_icon_background():
    return (
        HEADER
        + "<!-- Lantern adaptive icon background: deep aubergine with a soft lift at the\n"
        "     top left. Generated by scripts/branding/brand.py. -->\n"
        f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    {AAPT}\n'
        '    android:width="108dp"\n    android:height="108dp"\n'
        '    android:viewportWidth="108"\n    android:viewportHeight="108">\n'
        '    <path android:pathData="M0,0h108v108h-108z">\n'
        '        <aapt:attr name="android:fillColor">\n'
        '            <gradient android:type="radial" android:centerX="32" android:centerY="24"\n'
        '                android:gradientRadius="102">\n'
        '                <item android:offset="0" android:color="#FF2E2236" />\n'
        '                <item android:offset="1" android:color="#FF17121C" />\n'
        '            </gradient>\n'
        '        </aapt:attr>\n'
        '    </path>\n'
        "</vector>\n"
    )


# ---------------------------------------------------------------- banner
def render_banner(w, h):
    S = SS
    W, H = w * S, h * S
    bg = radial_gradient((W, H), BG_LIGHT, BG, (W * 0.25, H * 0.15), W * 0.9).convert("RGBA")
    wm, _, _ = render_wordmark(int(w * 0.70))
    wm = wm.resize((wm.width * S, wm.height * S), Image.LANCZOS)
    x = (W - wm.width) // 2
    # optical centre: cap+x-height region, so shift up a little for the descenders
    y = (H - wm.height) // 2 + int(wm.height * 0.06)
    bg.alpha_composite(wm, (x, y))
    return down(bg, (w, h)).convert("RGB")


# ---------------------------------------------------------------- splash video
def ease(t):
    t = max(0.0, min(1.0, t))
    return 1 - (1 - t) ** 3


def render_splash(path, w, h, fps, crf, level, tmpdir):
    os.makedirs(tmpdir, exist_ok=True)
    for f in os.listdir(tmpdir):
        os.remove(os.path.join(tmpdir, f))
    lock_w = int(w * 0.62)
    wm, hm_full, tm_full = render_wordmark(lock_w)
    # pieces: the H (with gradient) and the text separately, at final size
    h_contours, glyphs, right, descent = wordmark_geometry()
    s = lock_w / right
    split = int((WM_H_W + WM_GAP / 2) * s)
    hpiece = wm.crop((0, 0, split, wm.height))
    tpiece = wm.crop((split, 0, wm.width, wm.height))
    final_x = (w - wm.width) // 2
    y = (h - wm.height) // 2 + int(wm.height * 0.06)
    centre_x = (w - hpiece.width) // 2
    n = fps * 4
    for i in range(n):
        t = i / fps
        frame = Image.new("RGBA", (w, h), (0, 0, 0, 255))
        # 0.15-0.85s: H rises and fades in at centre, 1.0-1.7s: slides left, text reveals
        a_h = ease((t - 0.15) / 0.7)
        sc = 0.86 + 0.14 * ease((t - 0.15) / 0.8)
        slide = ease((t - 1.0) / 0.75)
        hx = centre_x + (final_x - centre_x) * slide
        if a_h > 0:
            hp = hpiece.resize((max(1, int(hpiece.width * sc)), max(1, int(hpiece.height * sc))), Image.BICUBIC)
            px = int(hx + (hpiece.width - hp.width) / 2)
            py = int(y + (hpiece.height - hp.height) / 2 + (1 - a_h) * h * 0.02)
            alpha = hp.getchannel("A").point(lambda v, a=a_h: int(v * a))
            hp.putalpha(alpha)
            frame.alpha_composite(hp, (px, py))
        a_t = ease((t - 1.25) / 0.8)
        if a_t > 0:
            tp = tpiece.copy()
            # reveal left to right with soft edge + fade
            mw = tp.width
            import numpy as np

            xs = np.arange(mw, dtype="float32")
            edge = a_t * (mw * 1.25)
            ramp = np.clip((edge - xs) / (mw * 0.25), 0, 1)
            ramp_img = Image.fromarray((np.tile(ramp, (tp.height, 1)) * 255).astype("uint8"), "L")
            alpha = ImageChops.multiply(tp.getchannel("A"), ramp_img)
            tp.putalpha(alpha)
            tx = int(final_x + split + (1 - a_t) * w * 0.015)
            frame.alpha_composite(tp, (tx, y))
        # fade out the last 0.25 s? The app crossfades itself; keep the hold.
        frame.convert("RGB").save(os.path.join(tmpdir, f"f{i:04d}.png"))
    subprocess.run([
        "ffmpeg", "-loglevel", "error", "-y", "-framerate", str(fps), "-i", os.path.join(tmpdir, "f%04d.png"),
        "-c:v", "libx264", "-profile:v", "high", "-level", level, "-pix_fmt", "yuv420p",
        "-preset", "veryslow", "-crf", str(crf), "-tune", "animation", "-movflags", "+faststart",
        "-an", "-map_metadata", "-1", path,
    ], check=True)


def main():
    res_phone = os.path.join(REPO, "androidApp/src/androidMain/res")
    res_tv = os.path.join(REPO, "androidTvApp/src/androidMain/res")
    res_shared = os.path.join(REPO, "android-shared/src/androidMain/res")
    os.makedirs(OUT, exist_ok=True)

    aspect, wm_xml = vector_wordmark()
    print("wordmark aspect", aspect)
    for res in (res_phone, res_tv):
        write(os.path.join(res, "drawable/silo_wordmark.xml"), wm_xml)
        write(os.path.join(res, "drawable/ic_launcher_background.xml"), vector_icon_background())
        write(os.path.join(res, "drawable/ic_launcher_monochrome.xml"),
              vector_monochrome("Lantern H for themed (monochrome) launcher icons."))
        dens = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
        for d, k in dens.items():
            render_icon_layers(int(48 * k), legacy=True).save(os.path.join(res, f"mipmap-{d}/ic_launcher.png"))
            render_foreground(int(108 * k)).save(os.path.join(res, f"mipmap-{d}/ic_launcher_foreground.png"))
    write(os.path.join(res_tv, "drawable/silo_mark.xml"), vector_mark())
    write(os.path.join(res_shared, "drawable/ic_notification.xml"), vector_notification())
    render_icon_layers(256, full_bleed=True, rounded=False).convert("RGB").save(
        os.path.join(res_shared, "drawable-nodpi/silo_project_icon.png"))
    for d, (bw, bh) in {"xhdpi": (320, 180), "xxhdpi": (480, 270), "xxxhdpi": (640, 360)}.items():
        render_banner(bw, bh).save(os.path.join(res_tv, f"drawable-{d}/tv_banner.png") if d != "xhdpi"
                                   else os.path.join(res_tv, "drawable-xhdpi/tv_banner.png"))

    # previews
    render_icon_layers(512, legacy=True).save(os.path.join(OUT, "icon_legacy_512.png"))
    full = render_icon_layers(512)  # full 108 canvas
    full.save(os.path.join(OUT, "icon_adaptive_fullbleed_512.png"))
    # circle-masked adaptive preview
    circ = render_icon_layers(512, rounded=False)
    m = Image.new("L", (512, 512), 0)
    ImageDraw.Draw(m).ellipse([512 * 18 / 108, 512 * 18 / 108, 512 * 90 / 108, 512 * 90 / 108], fill=255)
    circ.putalpha(m)
    circ.crop((int(512 * 18 / 108), int(512 * 18 / 108), int(512 * 90 / 108), int(512 * 90 / 108))).save(
        os.path.join(OUT, "icon_adaptive_circle.png"))
    render_banner(320, 180).save(os.path.join(OUT, "tv_banner_320x180.png"))
    render_banner(640, 360).save(os.path.join(OUT, "tv_banner_640x360.png"))
    wm, _, _ = render_wordmark(1200)
    dark = Image.new("RGBA", (wm.width + 120, wm.height + 120), (0x11, 0x11, 0x11, 255))
    dark.alpha_composite(wm, (60, 60))
    dark.save(os.path.join(OUT, "wordmark_on_dark.png"))
    mark = render_icon_layers(256, full_bleed=True, rounded=False)
    mark.save(os.path.join(OUT, "project_icon_256.png"))

    if "--no-video" not in sys.argv:
        render_splash(os.path.join(res_shared, "raw/startup_splash.mp4"), 1280, 720, 30, 20, "3.1",
                      os.path.join(OUT, "_frames720"))
        render_splash(os.path.join(res_shared, "raw/startup_splash_hd.mp4"), 1920, 1080, 60, 20, "4.2",
                      os.path.join(OUT, "_frames1080"))
    return aspect


if __name__ == "__main__":
    main()
