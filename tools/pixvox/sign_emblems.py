"""Sign emblems: the cut-out picture of each job and of each kind of building on its sign.

An emblem is a flat shape of 2 voxels in depth with a dark outline: an anvil, a tankard, a mortar... It has no board
behind it, so each sign has its own outline. The two faces show the same picture. The frame of the sign (see
sign_frames.py) holds the emblem: the game puts the emblem under the arm of the frame (see SignEmblemModel in the
Java code).

Each emblem is a pixel picture in EMBLEMS: rows of characters, "." is empty, the other characters are keys of PALETTE.
An entry can also be a pair (rows, colors): the colors replace or add keys of PALETTE for this emblem.
The script adds the dark outline around the shape, then a light outline (HALO) around the dark outline, a light edge
at the top of each color area and a dark edge at the bottom. The light outline keeps the emblem clear on a dark wall,
and the dark outline keeps it clear on a light wall. A normal emblem is 12 x 12 pixels in the picture and 16 x 16
pixels with the two outlines. The tavern emblem is larger (16 x 16, 20 x 20 with the two outlines): the tavern sign is
the largest sign of the village.

build() makes the models emblem_<name> for export.py. export.py writes them to models/emblem/<name>.json: the game
loads each model of that folder as an emblem. The emblem of a job has the name of the job file. The emblem of a
building sign has the name of the kind (see BuildingSignKind).
"""
import numpy as np

from pixvox import Model, Volume

OUTLINE = "#1e1712"
# The light outline around the dark outline: a pale painted edge.
HALO = "#efe3c4"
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
        "..LLL.......",
        ".LLLLL......",
        "..LIIBB.....",
        "......BB....",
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


# The wood of each lumberjack and sawyer: the color of the log end, of its rings and of the bark.
WOODS = {
    # wood: (log end, rings, bark)
    "oak": ("#b8945a", "#8c6c3c", "#5e4528"),
    "acacia": ("#c4683a", "#954a26", "#6b6159"),
    "birch": ("#d8c890", "#b0a068", "#e8e4d8"),
    "cherry": ("#e2b0a8", "#b9837c", "#3b2128"),
    "dark_oak": ("#6b4a2b", "#4a321c", "#3b2c1c"),
    "jungle": ("#b8875a", "#8c623c", "#584419"),
    "mangrove": ("#8a3e36", "#642a24", "#5a4a3a"),
    "spruce": ("#8a6844", "#644a2e", "#3e2c1c"),
}

# The lumberjack: an axe in the end of a log, with its rings. The keys A, a, b and B are the colors of the wood (see
# WOODS).
LUMBER = [
    "..........ww",
    ".........ww.",
    "...LLL..ww..",
    "..LLLLLww...",
    "..LLLLLb....",
    "..bLLLbbb...",
    ".bAAAAAAAb..",
    "bAAaaaaaAAb.",
    "bAaAAAAAaAb.",
    "bAaAaaaAaAb.",
    "bAaAAAAAaAb.",
    "bAAaaaaaAAb.",
    ".bAAAAAAAb..",
    "..bbbbbbb...",
]

# The sawyer: a saw over a plank. The keys A and a are the colors of the wood.
SAW = [
    "............",
    "LLLLLLLLLLww",
    "LLLLLLLLLLww",
    "LiLiLiLiLi..",
    "............",
    "AAAAAAAAAAAA",
    "AaAAAAaAAAAA",
    "AAAAAAAAAaAA",
    "aaaaaaaaaaaa",
]

# The emblems of the other jobs and of the other kinds of buildings.
OTHER_EMBLEMS = {
    # Jobs.
    "farmer": [
        "..Y.Y..Y.Y..",
        ".YY.YY.YY.Y.",
        "..YYYYYYYY..",
        "...YYYYYY...",
        "....GGGG....",
        "....wwww....",
        "....GGGG....",
        "...GGgGGG...",
        "..GGgGGgGG..",
        ".GG.gG.Gg.G.",
        "GG..G..G..GG",
    ],
    "gardener": ([
        "......w.EE..",
        ".....ww.EEE.",
        "..NOONOONO..",
        ".NOONOONOON.",
        "NOOONOONOOON",
        "NOOONOONOOON",
        "NOOONOONOOON",
        "NOOONOONOOON",
        ".NOONOONOON.",
        "..NNNNNNNN..",
    ], {"N": "#b85c10"}),
    "gardener_jungle": ([
        "........EE..",
        "......EEEEE.",
        ".....EEeEEE.",
        "....EEeEEE..",
        "..qqqeEEE...",
        ".qQQqqEE....",
        "qQQqQqq.....",
        "qQqQqQq.....",
        "qQQqQqq.....",
        ".qQQqq......",
        "..qqq.......",
    ], {"Q": "#b0602c", "q": "#70381a"}),
    "forager": [
        "...RRRRRR...",
        ".RRVRRRRVRR.",
        "RRRRRRVRRRRR",
        "RVRRRRRRRVRR",
        "RRRRVRRRRRRR",
        "rrrrrrrrrrrr",
        "....CCCC....",
        "....CCCC....",
        "....CCCC....",
        "...cCCCCc...",
        "...cccccc...",
    ],
    "beekeeper": [
        ".........YKY",
        ".....GG..KYK",
        "...GGGGGG...",
        "..gggggggg..",
        ".GGGGGGGGGG.",
        ".gggggggggg.",
        "GGGGGGGGGGGG",
        "gggggKKggggg",
        "GGGGKKKKGGGG",
        "ggggKKKKgggg",
        "wwwwwwwwwwww",
    ],
    "baker": [
        "...tttttt...",
        ".ttTTTTTTtt.",
        "tTTCTTCTTCTt",
        "tTCTTCTTCTTt",
        "tTTTTTTTTTTt",
        "tTTTTTTTTTTt",
        ".tttttttttt.",
    ],
    "pastry_cook": [
        ".....Y......",
        ".....O......",
        ".....R......",
        ".....R......",
        "VVVVVVVVVVVV",
        "VRVVRVVRVVRV",
        "TTTTTTTTTTTT",
        "VVVVVVVVVVVV",
        "TTTTTTTTTTTT",
        "tttttttttttt",
    ],
    "rancher": [
        "IIL......LII",
        "IiL......LiI",
        "ILI......ILI",
        "IiL......LiI",
        "ILI......ILI",
        "IiL......LiI",
        "IILI....ILII",
        ".IiLI..ILiI.",
        ".IIILLLLIII.",
        "..IIIIIIII..",
        "...iiiiii...",
    ],
    "butcher": [
        "LLLLLLww....",
        "LLLLLL.ww...",
        "LLLLLL..ww..",
        "iiiiii......",
        "......PPPP..",
        "....PPPPPPP.",
        "...PPpPPPPPP",
        "..PPPPPpPPPP",
        ".VPPpPPPPPP.",
        "VV.PPPPPPP..",
        "V....PPP....",
    ],
    "fisher": ([
        ".......X....",
        "..XXXXXXX..X",
        ".XXXXXXXXXXX",
        "XKXXXXXXXXX.",
        "XXXXXXXXXXXX",
        ".VVVVVVVVVVX",
        "..VVVVVVV..X",
        ".......V....",
    ], {"X": "#8195a8"}),
    "miner": [
        ".LLL....LLL.",
        "L..LL..LL..L",
        "....LLLL....",
        "....wLLw....",
        "...ww..ww...",
        "..ww....ww..",
        ".ww......ww.",
        "ww........ww",
    ],
    "digger": ([
        "........LL..",
        ".......LLLL.",
        "......LLLLL.",
        ".......LLL..",
        "......w.L...",
        ".....w......",
        "....w.......",
        "...w..AA....",
        "..wAAAAAAA..",
        ".AAAAAAAAAA.",
        "AAAAAAAAAAAA",
    ], {"A": "#dccb8f"}),
    "shepherd": [
        "..VVVVVVV...",
        ".VVVVVVVVV..",
        "VVVVVVVVVVKK",
        "VVVVVVVVVKKK",
        "VVVVVVVVVKVK",
        "VVVVVVVVVVKK",
        ".VVVVVVVVV..",
        "..K.K..K.K..",
        "..K.K..K.K..",
    ],
    "smelter": [
        "....Y..Y....",
        "...YO.YO....",
        "...OO.OOY...",
        "..OOOOOOO...",
        "...LLLLLL...",
        "..LLLLLLLL..",
        ".IIIIIIIIII.",
        "IIIIIIIIIIII",
        "iiiiiiiiiiii",
    ],
    "gold_smelter": [
        "....Y..Y....",
        "...YO.YO....",
        "...OO.OOY...",
        "..OOOOOOO...",
        "...YYYYYY...",
        "..YYYYYYYY..",
        ".GGGGGGGGGG.",
        "GGGGGGGGGGGG",
        "gggggggggggg",
    ],
    "mason": [
        "...LL.......",
        "..LLLL......",
        ".LLLLLL.....",
        "..LLLL......",
        "....w.......",
        "....ww......",
        "............",
        "RRRRRRRRRRRR",
        "RRRRRCRRRRRR",
        "CCCCCCCCCCCC",
        "RRRRRRRRRCRR",
        "rrrrrrrrrrrr",
    ],
    "dyer": [
        "..R.........",
        ".RR....Y....",
        "RRRR..YY....",
        "RRRR.YYYY...",
        ".RR..YYYY...",
        "......YY..U.",
        ".........UU.",
        "........UUUU",
        "........UUUU",
        ".........UU.",
    ],
    "papermaker": [
        "..........V.",
        ".........VV.",
        "........VV..",
        ".......KV...",
        "CCCCC.CCCCC.",
        "CKKKCwCKKKC.",
        "CCCCCwCCCCC.",
        "CKKKCwCKKKC.",
        "CCCCCwCCCCC.",
        "ccccccccccc.",
    ],
    "fletcher": [
        "..........V.",
        "w.......VVV.",
        ".w.....LLV..",
        "..w...w.....",
        "..w..w......",
        "..w.w.......",
        "..ww........",
        "..ww........",
        ".w.w........",
        "Vww.w.......",
        "VV...w......",
    ],
    "carpenter": [
        "LLLL........",
        "LLLLw.......",
        "LLLL.w......",
        ".....w......",
        "......w.....",
        "......w.....",
        "I.......w...",
        "I...........",
        "I...........",
        "I...........",
        "IIIIIIIIIII.",
        "IIIIIIIIIII.",
    ],
    "tanner": [
        ".T........T.",
        "TTTTTTTTTTTT",
        ".TTtTTTTtTT.",
        "..TTTTTTTT..",
        "..TtTTTTtT..",
        "..TTTTTTTT..",
        ".TTTTTTTTTT.",
        "TTTtTTTTtTTT",
        ".T...TT...T.",
    ],
    "weaver": [
        ".....w......",
        "....www.....",
        "...VVVVV....",
        "..VRVVVRV...",
        "..VVRVRVV...",
        "..VVVRVVV...",
        "..VRVVVRV...",
        "...VVVVV....",
        "....www.....",
        ".....w......",
        ".....w......",
        ".....w......",
    ],
    "tinker": [
        ".....ii.....",
        "....i..i....",
        "...iiiiii...",
        "..iIIIIIIi..",
        "..IYYYYYYI..",
        "..IYOOOOYI..",
        "..IYOYYOYI..",
        "..IYYYYYYI..",
        "..iIIIIIIi..",
        "...iiiiii...",
    ],
    # Building kinds.
    "house": [
        ".....RR.....",
        "....RRRR....",
        "...RRRRRR...",
        "..RRRRRRRR..",
        ".RRRRRRRRRR.",
        "RRRRRRRRRRRR",
        ".CCCCCCCCCC.",
        ".CUCCwwCCUC.",
        ".CCCCwwCCCC.",
        ".CCCCwwCCCC.",
    ],
    "barracks": [
        "L.........L.",
        ".L.......L..",
        "..L.....L...",
        "...L...L....",
        "...UUUUUU...",
        "...UUGGUU...",
        "...UGUUGU...",
        "...UUGGUU...",
        "....UUUU....",
        ".....UU.....",
    ],
    "storehouse": [
        "..wwwwwwww..",
        ".wWWWWWWWWw.",
        ".IIIIIIIIII.",
        "wWWWWWWWWWWw",
        "wWWWWWWWWWWw",
        "wIIIIIIIIIIw",
        "wWWWWWWWWWWw",
        ".wWWWWWWWWw.",
        ".IIIIIIIIII.",
        "..wwwwwwww..",
    ],
    "bank": [
        "...ww..ww...",
        "....wwww....",
        ".....ww.....",
        "....TTTT....",
        "...TTTTTT...",
        "..TTTTTTTT..",
        ".TTTTTTTTTT.",
        ".TTTTTTGGGG.",
        ".TTTTTGYYYYG",
        "..TTTTGYggYG",
        "......GYYYYG",
        ".......GGGG.",
    ],
    "hall": [
        "w...........",
        "wRRRRRRRR...",
        "wRRGGRRRRR..",
        "wRGRRGRRRRR.",
        "wRRGGRRRRR..",
        "wRRRRRRRR...",
        "w...........",
        "w...........",
        "w...........",
        "w...........",
        "ww..........",
    ],
    "farm": [
        "...LLLLLL...",
        ".LL.....LL..",
        "L.........L.",
        "..........w.",
        ".........w..",
        "........w...",
        ".......w....",
        "......w.....",
        ".....w......",
        "....w.......",
        "...w........",
    ],
    "market": [
        ".....GG.....",
        ".....GG.....",
        "GGGGGGGGGGGG",
        "G....GG....G",
        "G....GG....G",
        "GG...GG...GG",
        "GGG..GG..GGG",
        ".....GG.....",
        "....gGGg....",
        "...gggggg...",
    ],
    "mill": [
        "..VVVww.....",
        "..VVVww.....",
        "..VVVwwVVVVV",
        "..VVVwwVVVVV",
        ".....wwVVVVV",
        "wwwwwwwwwwww",
        "wwwwwwwwwwww",
        "VVVVVww.....",
        "VVVVVwwVVV..",
        "VVVVVwwVVV..",
        ".....wwVVV..",
        ".....wwVVV..",
    ],
    "church": [
        ".....w......",
        "....www.....",
        ".....w......",
        "....GGG.....",
        "...GGGGG....",
        "...GGGGG....",
        "..GGGGGGG...",
        "..GGGGGGG...",
        ".GGGGGGGGG..",
        "ggggggggggg.",
        ".....g......",
    ],
    "town_hall": [
        "..GGGG......",
        ".GG..GG.....",
        ".G....G.....",
        ".GG..GG.....",
        "..GGGG......",
        "....GG......",
        "....GG......",
        "....GGGG....",
        "....GG......",
        "....GGGG....",
        "....GG......",
    ],
    "stables": [
        "....WW......",
        "...WWWW.....",
        "..WWKWWW....",
        ".WWWWWWWW...",
        "WWWWWWWWWW..",
        "wWW..WWWWW..",
        "ww...WWWWWW.",
        ".....WWWWWWW",
        "....WWWWWWWW",
        "...WWWWWWWWW",
    ],
}

# One lumberjack for each wood, two sawyers. The light bark is the bark color, 35 % lighter.
for wood, (end, rings, bark) in WOODS.items():
    job = "lumberjack" if wood == "oak" else f"lumberjack_{wood}"
    light = "#" + "".join(f"{min(255, int(int(bark[i:i + 2], 16) * 1.35)):02x}" for i in (1, 3, 5))
    OTHER_EMBLEMS[job] = (LUMBER, {"A": end, "a": rings, "b": bark, "B": light})
for wood in ("oak", "spruce"):
    job = "sawyer" if wood == "oak" else f"sawyer_{wood}"
    end, rings, _bark = WOODS[wood]
    OTHER_EMBLEMS[job] = (SAW, {"A": end, "a": rings})

EMBLEMS.update(OTHER_EMBLEMS)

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


def grow(mask):
    """The mask with each pixel next to it, also on a diagonal."""
    h, w = mask.shape
    padded = np.pad(mask, 1)
    near = np.zeros_like(mask)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            near |= padded[1 + dy:1 + dy + h, 1 + dx:1 + dx + w]
    return near


def pixels(name):
    """The colors of the emblem with the two outlines: rows of "#rrggbb" or None (empty), from the top row."""
    rows = picture(name)
    colors = palette(name)
    h, w = len(rows) + 4, len(rows[0]) + 4
    keys = np.full((h, w), ".", dtype="<U1")
    for y, row in enumerate(rows):
        keys[y + 2, 2:w - 2] = list(row)
    filled = keys != "."
    # The dark outline: each empty pixel next to the shape, also on a diagonal. The light outline: each empty pixel
    # next to the dark outline, also on a diagonal.
    outline = grow(filled) & ~filled
    halo = grow(filled | outline) & ~(filled | outline)
    out = [[None] * w for _ in range(h)]
    for y in range(h):
        for x in range(w):
            if halo[y, x]:
                out[y][x] = HALO
            elif outline[y, x]:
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
