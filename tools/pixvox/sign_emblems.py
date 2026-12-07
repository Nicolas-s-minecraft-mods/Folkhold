"""Sign emblems: the cut-out picture of each job and of each kind of building on its sign.

An emblem is a flat shape of 2 voxels in depth with a dark outline: an anvil, a tankard, a mortar... It has no board
behind it, so each sign has its own outline. The two faces show the same picture. The frame of the sign (see
sign_frames.py) holds the emblem: the game puts the emblem under the arm of the frame (see SignEmblemModel in the
Java code).

Each emblem is a pixel picture in EMBLEMS: rows of characters, "." is empty, the other characters are keys of PALETTE.
An entry can also be a pair (rows, colors): the colors replace or add keys of PALETTE for this emblem.
The script adds the outline around the shape, a light edge at the top of each color area and a dark edge at the
bottom. A normal emblem is 12 x 12 pixels in the picture and 14 x 14 pixels with the outline. The tavern emblem is
larger (16 x 16, 18 x 18 with the outline): the tavern sign is the largest sign of the village.

build() makes the models emblem_<name> for export.py. export.py writes them to models/emblem/<name>.json: the game
loads each model of that folder as an emblem. The emblem of a job has the name of the job file. The emblem of a
building sign has the name of the kind (see BuildingSignKind).
"""
import numpy as np

from pixvox import Model, Volume

OUTLINE = "#1e1712"
# The colors of the pictures. Upper case is the main tone, lower case is a dark tone of the same material.
PALETTE = {
    "I": "#7b818a", "i": "#4b5058", "L": "#b4bac3",  # iron
    "W": "#8b5a2b", "w": "#5e3b1c", "B": "#bf9159",  # wood
    "G": "#e3b341", "g": "#a8791f",  # gold and brass
    "R": "#c0392b", "r": "#7c2219",  # red
    "O": "#f08a24", "Y": "#ffd84a",  # fire
    "E": "#5aa83a", "e": "#2f6420",  # green leaves
    "S": "#9a9c9f", "s": "#646669",  # stone
    "C": "#f1e6c6", "c": "#cdb98a",  # cream, paper, foam
    "K": "#2b2520",  # black
    "T": "#cf9d5e", "t": "#9a6a34",  # tan leather, bread crust
    "P": "#e7a3a0", "p": "#b86764",  # pink meat
    "U": "#3f6fb5", "u": "#24467a",  # blue
    "V": "#e9e4da",  # white wool, white paint
}

EMBLEMS = {
    # The blacksmith: an anvil with a hammer on it.
    "blacksmith": [
        "..........w.",
        ".........w..",
        ".....LLLw...",
        ".....iIIi...",
        "LLLLLLLLLLL.",
        ".LLIIIIIIIIi",
        "...iIIIIIi..",
        "....iIIIi...",
        "....iIIIi...",
        "...iIIIIIi..",
        "..IIIIIIIIIi",
        "..iiiiiiiiii",
    ],
    # The forge (building): an anvil on the fire of the hearth.
    "forge": [
        "...Y....Y...",
        "..YO..Y.OY..",
        "..OO.YO.OO..",
        "..OOOOOOOO..",
        "LLLLLLLLLLL.",
        ".LLIIIIIIIIi",
        "...iIIIIIi..",
        "....iIIIi...",
        "....iIIIi...",
        "...iIIIIIi..",
        "..IIIIIIIIIi",
        "..iiiiiiiiii",
    ],
    # The tavern (building): a tankard of ale with foam. It is the largest emblem.
    "tavern": [
        "...CCCCCCC......",
        "..CCCCCCCCC.....",
        ".CCCCCCCCCCC....",
        ".CCCCCCCCCCC....",
        ".GGCcCGcCCGG....",
        ".WGGGGGGGGGW....",
        ".WwBWBWwBWBWLLL.",
        ".WwBWBWwBWBWL..L",
        ".WwBWBWwBWBWL..L",
        ".GGGGGGGGGGGL..L",
        ".WwBWBWwBWBWL..L",
        ".WwBWBWwBWBWL..L",
        ".WwBWBWwBWBWLLL.",
        ".WwBWBWwBWBW....",
        ".GGGGGGGGGGG....",
        "..ggggggggg.....",
    ],
    # The herbalist: a stone mortar with a pestle and a green leaf.
    "herbalist": [
        ".........EE.",
        "...w....EEEE",
        "....w..EEeEE",
        ".....w.EeEE.",
        "......w.EE..",
        ".SSSSSSSSSSS",
        ".sSSSSSSSSSs",
        "..SSSSSSSSS.",
        "..sSSSSSSSs.",
        "...SSSSSSS..",
        "....sSSSs...",
        "...sssssss..",
    ],
    # A job with no emblem of its own: a blank wooden shield. The game shows the icon item of the job on it.
    "generic": [
        "WWWWWWWWWWWW",
        "WBBBBBBBBBBW",
        "WBBBBBBBBBBW",
        "WBBBBBBBBBBW",
        "WBBBBBBBBBBW",
        "WBBBBBBBBBBW",
        "WBBBBBBBBBBW",
        "WBBBBBBBBBBW",
        ".WBBBBBBBBW.",
        "..WBBBBBBW..",
        "...WBBBBW...",
        "....WWWW....",
    ],
}


def _rgb(color):
    return np.array([int(color[i:i + 2], 16) for i in (1, 3, 5)], dtype=float)


def _hex(rgb):
    return "#" + "".join(f"{int(round(min(255, max(0, c)))):02x}" for c in rgb)


def palette(name):
    """The palette of an emblem: PALETTE with the colors of the emblem (see the pairs of EMBLEMS)."""
    entry = EMBLEMS[name]
    return {**PALETTE, **entry[1]} if isinstance(entry, tuple) else PALETTE


def picture(name):
    """The rows of the picture of an emblem, checked."""
    entry = EMBLEMS[name]
    rows = entry[0] if isinstance(entry, tuple) else entry
    width = len(rows[0])
    if any(len(row) != width for row in rows):
        raise ValueError(f"The rows of the emblem {name} do not have the same length")
    unknown = set("".join(rows)) - set(palette(name)) - {"."}
    if unknown:
        raise ValueError(f"The emblem {name} uses keys that are not in its palette: {sorted(unknown)}")
    return rows


def pixels(name):
    """The colors of the emblem with the outline: rows of "#rrggbb" or None (empty), from the top row."""
    rows = picture(name)
    colors = palette(name)
    h, w = len(rows) + 2, len(rows[0]) + 2
    keys = np.full((h, w), ".", dtype="<U1")
    for y, row in enumerate(rows):
        keys[y + 1, 1:w - 1] = list(row)
    filled = keys != "."
    # The outline: each empty pixel next to the shape, also on a diagonal.
    padded = np.pad(filled, 1)
    near = np.zeros_like(filled)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            near |= padded[1 + dy:1 + dy + h, 1 + dx:1 + dx + w]
    outline = near & ~filled
    out = [[None] * w for _ in range(h)]
    for y in range(h):
        for x in range(w):
            if outline[y, x]:
                out[y][x] = OUTLINE
            elif filled[y, x]:
                color = _rgb(colors[keys[y, x]])
                # A light edge at the top of a color area, a dark edge at its bottom.
                if keys[y - 1, x] != keys[y, x]:
                    color = color + (255 - color) * 0.18
                elif keys[y + 1, x] != keys[y, x]:
                    color = color * 0.84
                out[y][x] = _hex(color)
    return out


def emblem_volume(name):
    """The volume of an emblem: the picture on the X-Y plane, 2 voxels deep. The front of the picture is the north face
    (z = 0): the column u of the picture is at x = width - 1 - u."""
    px = pixels(name)
    h, w = len(px), len(px[0])
    v = Volume(w, h, 2)
    for row, line in enumerate(px):
        for u, color in enumerate(line):
            if color:
                v.box(w - 1 - u, h - 1 - row, 0, w - 1 - u, h - 1 - row, 1, color)
    return v


def build():
    return [Model(f"emblem_{name}", emblem_volume(name), inventory_scale=1.0, inventory_center=True)
            for name in EMBLEMS]
