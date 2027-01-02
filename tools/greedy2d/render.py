"""Images of the 2D greedy prototype (Pillow).

Each function returns a Pillow image. One cell is `scale` pixels. The PNG files use a palette of at most 256 colors,
thus they stay small.
"""
from PIL import Image, ImageDraw

import terrain

WATER = (70, 120, 200)
CLIFF = (70, 64, 60)
CREVASSE = (20, 16, 16)
PLAZA = (235, 200, 70)
STREET = (225, 215, 190)
PALISADE = (150, 40, 30)
NATURAL = (240, 120, 30)
INNER_WALL = (190, 90, 60)
GATE = (255, 255, 255)
REGION = (255, 255, 255)
TEXT = (20, 20, 20)
BRIDGE = (120, 85, 60)
SPARE = (214, 196, 170)
BANNER = 14

# Colors of the building types. A type with no color here gets a gray.
TYPE_COLORS = {
    "detached_home": (196, 92, 60),
    "apartment": (150, 50, 110),
    "mill": (60, 160, 200),
    "warehouse": (110, 80, 50),
    "workshop": (220, 140, 40),
    "pen": (120, 170, 60),
    "barracks": (60, 60, 140),
    "church": (240, 240, 250),
    "market_hall": (200, 60, 60),
    "inn": (170, 60, 60),
    "town_hall": (230, 180, 40),
    "manor": (120, 30, 80),
    "townhouse": (215, 120, 95),
    "farmhouse": (165, 125, 60),
    "stables": (95, 140, 50),
    "bank": (250, 215, 90),
    "windmill": (150, 200, 215),
    "watermill": (60, 160, 200),
    "fishing_hut": (40, 110, 160),
}


def type_color(name):
    return TYPE_COLORS.get(name, (128, 128, 128))


def _mix(a, b, t):
    return tuple(int(a[k] + (b[k] - a[k]) * t) for k in range(3))


def _ground_color(t):
    """Color of dry ground from low (t = 0) to high (t = 1)."""
    stops = [(0.0, (110, 160, 80)), (0.45, (170, 180, 100)), (0.75, (165, 140, 100)), (1.0, (200, 200, 200))]
    for (t0, c0), (t1, c1) in zip(stops, stops[1:]):
        if t <= t1:
            return _mix(c0, c1, (t - t0) / (t1 - t0) if t1 > t0 else 0.0)
    return stops[-1][1]


def base_colors(site):
    """Give the color of each cell: ground with a hill shade, water and barriers."""
    n = site.size
    hs = site.heights
    land = [hs[i] for i in range(n * n) if not site.water[i] and site.barrier[i] != terrain.CREVASSE]
    lo, hi = (min(land), max(land)) if land else (0, 1)
    span = max(1, hi - lo)
    colors = []
    for y in range(n):
        for x in range(n):
            i = y * n + x
            if site.water[i]:
                colors.append(WATER)
                continue
            if site.barrier[i] == terrain.CREVASSE:
                colors.append(CREVASSE)
                continue
            if site.barrier[i] == terrain.CLIFF:
                colors.append(CLIFF)
                continue
            c = _ground_color((hs[i] - lo) / span)
            west = hs[i - 1] if x > 0 else hs[i]
            north = hs[i - n] if y > 0 else hs[i]
            shade = max(-1.0, min(1.0, ((hs[i] - west) + (hs[i] - north)) / 4.0))
            c = _mix(c, (255, 255, 255), shade * 0.5) if shade > 0 else _mix(c, (0, 0, 0), -shade * 0.5)
            # Contour lines: one each 5 blocks.
            if hs[i] % 5 == 0 and (west // 5 != hs[i] // 5 or north // 5 != hs[i] // 5):
                c = _mix(c, (0, 0, 0), 0.25)
            colors.append(c)
    return colors


class Canvas:
    """An image of a site that the plan steps draw on."""

    def __init__(self, site, scale=3, title=""):
        self.site = site
        self.scale = scale
        self.colors = base_colors(site)
        self.title = title

    def tint(self, cells, color, alpha):
        for i in cells:
            self.colors[i] = _mix(self.colors[i], color, alpha)

    def paint(self, cells, color):
        for i in cells:
            self.colors[i] = color

    def image(self, marks=(), boxes=(), lines=()):
        """Make the image.

        A mark is (cell, color, radius). A box is (x, y, w, h, color, label). A line is (cells, color).
        """
        n, s = self.site.size, self.scale
        small = Image.new("RGB", (n, n))
        small.putdata(self.colors)
        img = Image.new("RGB", (n * s, n * s + BANNER), (250, 250, 245))
        img.paste(small.resize((n * s, n * s), Image.NEAREST), (0, BANNER))
        draw = ImageDraw.Draw(img)
        for x, y, w, h, color, label in boxes:
            draw.rectangle([x * s, y * s + BANNER, (x + w) * s - 1, (y + h) * s - 1 + BANNER], fill=color,
                           outline=(30, 30, 30))
            if label:
                draw.text((x * s + w * s // 2, y * s + h * s // 2 + BANNER), label, fill=(255, 255, 255), anchor="mm",
                          stroke_width=1, stroke_fill=(30, 30, 30))
        for cells, color in lines:
            pts = [((i % n) * s + s // 2, (i // n) * s + s // 2 + BANNER) for i in cells]
            if len(pts) > 1:
                draw.line(pts, fill=color, width=max(1, s // 2))
        for i, color, r in marks:
            cx, cy = (i % n) * s + s // 2, (i // n) * s + s // 2 + BANNER
            draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color, outline=(0, 0, 0))
        draw.text((3, 2), self.title, fill=TEXT)
        return img


def save(img, path):
    """Write a small PNG file with a palette of 256 colors."""
    img.quantize(colors=256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.NONE).save(path, optimize=True)


def site_image(site, scale=3, title=None):
    canvas = Canvas(site, scale, title or "%s, seed %d" % (site.name, site.seed))
    return canvas.image()


def sheet(images, columns, gap=4):
    """Put images of the same size on one sheet, in rows."""
    w, h = images[0].size
    rows = (len(images) + columns - 1) // columns
    out = Image.new("RGB", (columns * w + (columns - 1) * gap, rows * h + (rows - 1) * gap), (255, 255, 255))
    for k, img in enumerate(images):
        out.paste(img, ((k % columns) * (w + gap), (k // columns) * (h + gap)))
    return out
