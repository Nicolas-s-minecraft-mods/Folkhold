"""Sign emblems: the picture of each job and of each kind of building on its sign.

An emblem is a picture of 22 x 22 pixels with a dark outline: an anvil, a tankard, a mortar... The pixels are half as
large as the pixels of a vanilla block (32 pixels for each block), so a small sign keeps its details. The plaque of the
frame (see sign_frames.py) is behind the picture. The game puts the emblem on the two faces of the plaque (see
SignEmblemModel in the Java code). The two faces show the same picture.

Each emblem is a function that draws shapes on a Picture (see _picture.py). The function has the name of the emblem, or
EMBLEMS gives the name.

build() makes the models emblem_<name> for export.py. export.py writes them to models/emblem/<name>.json: the game
loads each model of that folder as an emblem. The emblem of a job has the name of the job file. The emblem of a
building sign has the name of the kind (see BuildingSignKind).
"""
from _picture import SIZE, Picture
from pixvox import Model, Volume

MATERIALS = {
    "iron": "#6f757f",
    "steel": "#b9c0c9",
    "wood": "#96632f",
    "dark": "#5f3d1f",
    "plank": "#c1945c",
    "gold": "#e6b53c",
    "red": "#c23a2c",
    "orange": "#ee8424",
    "yellow": "#ffd75a",
    "green": "#5cab3c",
    "leaf": "#3b7a2c",
    "stone": "#9c9ea2",
    "cream": "#efe2bf",
    "black": "#2e2824",
    "tan": "#cf9d5e",
    "pink": "#e39a96",
    "blue": "#4676bf",
    "white": "#ebe6dc",
    "straw": "#dfae4a",
    "sand": "#dcc98c",
    "copper": "#b0622f",
}

# The wood of each lumberjack and sawyer: the color of the log end, of its rings and of the bark.
WOODS = {
    "oak": ("#b8945a", "#8c6c3c", "#5e4528"),
    "acacia": ("#c4683a", "#954a26", "#6b6159"),
    "birch": ("#d8c890", "#b0a068", "#e8e4d8"),
    "cherry": ("#e2b0a8", "#b9837c", "#4a2a35"),
    "dark_oak": ("#6b4a2b", "#4a321c", "#3b2c1c"),
    "jungle": ("#b8875a", "#8c623c", "#584419"),
    "mangrove": ("#8a3e36", "#642a24", "#5a4a3a"),
    "spruce": ("#8a6844", "#644a2e", "#3e2c1c"),
}


# The shapes that more than one emblem uses.

def anvil(p, top):
    """An anvil with its horn on the left. The top face is at the row top."""
    p.poly([(1, top), (20.5, top), (20.5, top + 3), (16, top + 4), (14, top + 6), (14, top + 7), (17.5, top + 9),
            (17.5, 21), (4.5, 21), (4.5, top + 9), (8, top + 7), (8, top + 6), (6, top + 4), (3, top + 2.5)], "iron")
    p.rect(3, top, 20, top + 1, "steel", bevel=False)


def fire(p, x, y, scale=1.0):
    """A flame. The middle of its base is at (x, y)."""
    def at(points):
        return [(x + dx * scale, y + dy * scale) for dx, dy in points]
    p.poly(at([(-5, 0), (-6, -3), (-4, -7), (-3, -4.5), (-0.5, -10), (2, -5.5), (3.5, -7.5), (6, -3), (5, 0)]),
           "orange")
    p.poly(at([(-3, 0), (-3, -2), (-0.5, -5.5), (3, -2), (3, 0)]), "yellow", bevel=False)


def leaf(p, x0, y0, x1, y1, width):
    """A leaf from its stem (x0, y0) to its point (x1, y1), with a dark vein."""
    dx, dy = x1 - x0, y1 - y0
    length = (dx * dx + dy * dy) ** 0.5
    nx, ny = -dy / length * width / 2, dx / length * width / 2
    p.poly([(x0, y0), (x0 + dx * 0.3 + nx, y0 + dy * 0.3 + ny), (x0 + dx * 0.65 + nx, y0 + dy * 0.65 + ny), (x1, y1),
            (x0 + dx * 0.65 - nx, y0 + dy * 0.65 - ny), (x0 + dx * 0.3 - nx, y0 + dy * 0.3 - ny)], "green")
    p.line([(x0, y0), (x0 + dx * 0.75, y0 + dy * 0.75)], 1, "leaf", bevel=False)


def sword(p, x0, y0, x1, y1):
    """A sword from its pommel (x0, y0) to its point (x1, y1)."""
    dx, dy = x1 - x0, y1 - y0

    def at(t, side=0.0):
        return x0 + dx * t - dy * side, y0 + dy * t + dx * side
    p.line([at(0.3), at(1)], 2, "steel")
    p.line([at(0.02), at(0.3)], 1.6, "dark")
    p.line([at(0.29, -0.13), at(0.29, 0.13)], 1.7, "gold")
    p.disc(*at(0.02), 1.2, 1.2, "gold")


def ingot(p, material):
    """An ingot over a fire: its front, its top and its end."""
    fire(p, 11, 21, 0.95)
    p.poly([(5, 2), (16.5, 2), (14, 6), (2.8, 6)], material, tone=1)
    p.poly([(16.5, 2), (20.5, 6), (16, 11), (14, 6)], material, bevel=False, tone=-1)
    p.poly([(2.8, 6), (14, 6), (16, 11), (1, 11)], material)


# The jobs.

def baker(p):
    """A round loaf with 3 cuts."""
    p.poly([(1, 13), (2, 9), (5, 6.5), (11, 5.5), (17, 6.5), (20, 9), (21, 13), (19.5, 16.5), (2.5, 16.5)], "tan")
    p.rect(3, 15, 19, 16.5, "copper", bevel=False)
    for x in (4.5, 9.5, 14.5):
        p.line([(x + 1.5, 7.5), (x, 12)], 1.7, "cream", bevel=False)
        p.line([(x + 3, 8), (x + 1.5, 12)], 1, "copper", bevel=False)


def pastry_cook(p):
    """A cake of 2 layers with icing and a candle."""
    p.rect(2, 12, 20, 20, "tan")
    p.rect(2, 15.5, 20, 17, "red", bevel=False)
    p.poly([(2, 9), (20, 9), (20, 13), (18, 14.5), (16, 12.5), (14, 14.5), (12, 12.5), (10, 14.5), (8, 12.5),
            (6, 14.5), (4, 12.5), (2, 13.5)], "white")
    p.rect(10, 4.5, 12, 9, "blue")
    p.disc(11, 2.8, 1.1, 1.8, "yellow", bevel=False)
    for x in (4.5, 16.5):
        p.disc(x + 0.5, 8.5, 1.5, 1.5, "red")
    p.rect(1, 20, 21, 21, "stone", bevel=False)


def butcher(p):
    """A cleaver over a ham."""
    p.disc(13.5, 15.5, 6.5, 5, "pink")
    p.disc(15.5, 15, 2.8, 2.4, "red", bevel=False)
    p.disc(15.5, 15, 1.2, 1.2, "white", bevel=False)
    p.line([(7.5, 18.5), (3.5, 20)], 2, "white")
    p.disc(2.8, 19.3, 1.4, 1.4, "white")
    p.rect(1.5, 2, 12.5, 9.5, "steel")
    p.rect(1.5, 8, 12.5, 9.5, "white", bevel=False)
    p.cut(3.5, 4, 0.8, 0.8)
    p.rect(12.5, 3, 20.5, 5.7, "wood")
    p.dots([(14, 4), (18, 4)], "gold", tone=1)


def fisher(p):
    """A fish with scales."""
    p.poly([(15, 11), (20.8, 5), (19.5, 11), (20.8, 17)], "blue", tone=-1)
    p.poly([(7, 7), (10, 3), (14, 6.5)], "blue", tone=-1)
    p.poly([(8, 15), (10.5, 18.5), (13, 15)], "blue", tone=-1)
    p.disc(9, 11, 8, 5, "blue")
    p.poly([(2, 12.5), (15, 12.5), (12, 15), (8.5, 16), (4.5, 15)], "white", bevel=False)
    p.line([(6.8, 7.5), (7.8, 11), (6.8, 14.5)], 1, "blue", bevel=False, tone=-2)
    p.dots([(9, 9), (11, 9), (13, 9), (10, 11), (12, 11), (14, 11)], "blue", tone=2)
    p.dots([(4, 9)], "black")
    p.dots([(4, 8), (5, 9), (3, 9), (4, 10)], "white", tone=1)


def farmer(p):
    """A sheaf of wheat."""
    for x0, x1 in ((8, 3.5), (9.5, 7), (11, 11), (12.5, 15), (14, 18.5)):
        p.line([(22 - x0, 15), (22 - x1, 20.5)], 1.6, "straw", tone=-1)
        p.line([(x0, 14), (x1, 6)], 1.3, "straw")
    for x, y, lean in ((3.5, 5.5, -0.8), (7, 4, -0.4), (11, 3.5, 0), (15, 4, 0.4), (18.5, 5.5, 0.8)):
        p.poly([(x - 1.7, y + 3.5), (x - 1.7, y), (x + lean, y - 2.4), (x + 1.7, y), (x + 1.7, y + 3.5)], "yellow")
        p.dots([(int(x), int(y) + 1), (int(x), int(y) + 3)], "straw", tone=-1)
    p.poly([(7, 12), (15, 12), (15.5, 15), (6.5, 15)], "red")


def gardener(p):
    """A pumpkin with a leaf."""
    p.disc(5.5, 13.5, 4.5, 6.2, "orange", tone=-1)
    p.disc(16.5, 13.5, 4.5, 6.2, "orange", tone=-1)
    p.disc(8, 13.7, 4, 6.8, "orange")
    p.disc(14, 13.7, 4, 6.8, "orange")
    p.disc(11, 14, 3, 7, "orange", tone=1)
    p.line([(11, 7), (11, 4), (9, 1.8)], 2, "leaf")
    leaf(p, 12, 6, 20, 3, 5)


def gardener_jungle(p):
    """A cocoa pod on a leaf."""
    leaf(p, 5, 7, 20.5, 2.5, 8)
    p.line([(3, 2), (6, 5), (9, 8)], 1.5, "dark")
    p.poly([(8, 6.5), (12, 7.5), (14.5, 11.5), (14, 16), (11, 20.5), (7.5, 18.5), (4.5, 14.5), (5, 9.5)], "copper")
    p.line([(9.2, 8), (8, 13), (10, 19)], 1, "copper", bevel=False, tone=2)
    p.line([(11.5, 9), (11.5, 13.5), (11, 18.5)], 1, "copper", bevel=False, tone=-2)


def forager(p):
    """A red mushroom with white dots, and a small one."""
    p.poly([(8, 11), (13, 11), (13.5, 20.5), (7, 20.5)], "cream")
    p.poly([(1, 11), (2, 6.5), (6, 2.5), (10.5, 1.3), (15, 2.5), (19, 6.5), (20, 11), (16, 12.7), (5, 12.7)], "red")
    p.rect(5, 11.6, 16, 13, "cream", bevel=False, tone=-1)
    for x, y, r in ((6, 6.5, 1.6), (12, 4.3, 1.5), (15.8, 8, 1.6), (10.5, 9, 1.2)):
        p.disc(x, y, r, r, "white", bevel=False, tone=1)
    p.rect(16.5, 17, 18.5, 20.5, "cream")
    p.poly([(14.6, 17.6), (15.5, 15.3), (17.5, 14.4), (19.6, 15.3), (20.6, 17.6)], "red")


def beekeeper(p):
    """A straw hive with a bee."""
    for y, r in ((18.5, 8.6), (15.5, 8.2), (12.5, 7.2), (9.5, 5.6), (6.8, 3.5)):
        p.rect(10 - r, y - 1.6, 10 + r, y + 1.6, "straw")
    p.disc(10, 17.6, 2.3, 2.6, "black", bevel=False)
    p.rect(1, 20, 19, 21, "dark", bevel=False)
    p.disc(17, 5.5, 2.8, 2, "yellow", bevel=False)
    p.rect(16, 4, 17, 7, "black", bevel=False)
    p.rect(18, 4, 19, 7, "black", bevel=False)
    p.disc(16, 2.5, 1.5, 1.3, "white", tone=1)
    p.disc(18.7, 2.5, 1.3, 1.3, "white", tone=1)


def rancher(p):
    """A horseshoe with its nails."""
    p.ring(11, 10.5, 9, 9, 4.2, "steel", start=140, end=40)
    p.poly([(3.6, 14.5), (7.5, 12.8), (8.7, 18), (9, 20.5), (4.5, 20.5)], "steel")
    p.poly([(18.4, 14.5), (14.5, 12.8), (13.3, 18), (13, 20.5), (17.5, 20.5)], "steel")
    p.dots([(4, 9), (6, 5), (10, 3), (11, 3), (15, 5), (17, 9), (5, 14), (16, 14)], "black")


def shepherd(p):
    """A sheep."""
    for x in (6, 9, 13, 16):
        p.rect(x, 15, x + 1.8, 20.5, "black", tone=1)
    for x, y, r in ((7, 10, 3.6), (11, 8, 3.8), (15, 9, 3.6), (17, 12.5, 3), (12, 13, 4), (7.5, 13.5, 3.4)):
        p.disc(x, y, r, r, "white")
    p.disc(12, 11, 4.5, 3.5, "white", bevel=False)
    p.dots([(10, 10), (14, 12), (12, 8), (16, 10), (9, 13)], "white", tone=-1)
    p.poly([(1.5, 9), (3, 6.5), (6.5, 6.5), (7, 9.5), (5, 13.5), (3, 13.5)], "black", tone=1)
    p.line([(6, 7.5), (8.5, 8.5)], 1.4, "black", tone=1)
    p.dots([(4, 9)], "white", tone=1)
    p.disc(5.2, 5.8, 1.8, 1.4, "white")


def tanner(p):
    """A hide with its 4 legs and its tail."""
    p.poly([(8.5, 1.5), (13.5, 1.5), (14, 4.5), (17, 4.5), (20.5, 2.5), (21, 6), (17.3, 9), (17.3, 13), (21, 16),
            (20.5, 19.5), (17, 17.5), (13.5, 18), (12, 21), (10, 21), (8.5, 18), (5, 17.5), (1.5, 19.5), (1, 16),
            (4.7, 13), (4.7, 9), (1, 6), (1.5, 2.5), (5, 4.5), (8, 4.5)], "copper")
    p.poly([(9, 5.5), (13, 5.5), (15, 9), (15, 13.5), (12.5, 16.5), (9.5, 16.5), (7, 13.5), (7, 9)], "tan",
           bevel=False)
    p.line([(11, 6.5), (11, 15.5)], 1, "tan", bevel=False, tone=-1)
    p.dots([(8, 10), (13, 8), (13, 13)], "tan", tone=1)


def weaver(p):
    """A loom with a cloth of red and blue."""
    p.rect(2, 1.5, 4, 20.5, "wood")
    p.rect(18, 1.5, 20, 20.5, "wood")
    p.rect(1.2, 2.5, 20.8, 5, "plank")
    for x in (5, 7, 9, 11, 13, 15):
        p.rect(x + 0.5, 5, x + 1.5, 10, "cream", bevel=False)
    p.rect(5, 10, 17, 18, "red")
    p.rect(5, 12, 17, 13, "yellow", bevel=False)
    p.rect(5, 15, 17, 16, "yellow", bevel=False)
    p.dots([(6, 13), (8, 14), (10, 13), (12, 14), (14, 13), (7, 14), (9, 13), (11, 14), (13, 13), (15, 14)], "blue",
           tone=1)
    p.rect(1.2, 17.5, 20.8, 19.5, "plank")


def log_and_axe(p):
    """The end of a log with its rings, and an axe in it. The materials end, rings and bark are the wood."""
    p.disc(9.5, 13.5, 8, 7.3, "bark")
    p.disc(9.5, 13.5, 6.5, 5.8, "end", bevel=False)
    p.ring(9.5, 13.5, 4.8, 4.2, 1, "rings")
    p.ring(9.5, 13.5, 2.3, 2, 1, "rings")
    p.line([(10.5, 9.5), (19.5, 1.8)], 1.9, "wood")
    p.poly([(5, 8.5), (8.5, 3.5), (12, 5), (14, 7.7), (12, 10), (9.5, 12.5)], "steel")
    p.line([(5.6, 8.8), (9.6, 12.3)], 1.2, "white", bevel=False, tone=1)


def saw_and_plank(p):
    """A saw over a plank. The materials end and rings are the wood."""
    p.poly([(1, 5), (14.5, 2.5), (14.5, 9), (1, 9)], "steel")
    p.dots([(x, 9) for x in range(1, 14, 2)], "steel", tone=-1)
    p.ring(17, 6, 4, 4, 2.1, "wood")
    p.rect(1, 13, 21, 20, "end")
    p.rect(1, 16, 21, 17, "rings", bevel=False)
    p.line([(3, 14.6), (9, 14.6)], 1, "rings", bevel=False)
    p.line([(12, 18.5), (18, 18.5)], 1, "rings", bevel=False)
    p.disc(15, 14.7, 1.2, 0.8, "rings", bevel=False, tone=-1)


def carpenter(p):
    """A hammer and a set square."""
    p.poly([(2, 20.5), (2, 5), (5, 5), (5, 17.5), (17.5, 17.5), (17.5, 20.5)], "plank")
    p.dots([(3, 8), (3, 11), (3, 14), (7, 19), (10, 19), (13, 19)], "dark")
    p.line([(8.5, 16), (15.5, 6.5)], 2.1, "wood")
    p.poly([(10.8, 4.5), (13.5, 1.5), (20.5, 7), (18.2, 9.7)], "steel")
    p.line([(19, 5.5), (20.7, 8.5)], 1.3, "iron")


def fletcher(p):
    """A bow and an arrow."""
    p.line([(4.5, 2), (4.5, 20)], 1, "cream", bevel=False)
    p.line([(4.5, 1.8), (9, 3), (12.5, 6.5), (13.5, 11), (12.5, 15.5), (9, 19), (4.5, 20.2)], 2, "wood")
    p.rect(12.4, 9.3, 14.6, 12.7, "red")
    p.rect(2, 10.4, 18, 11.6, "plank", bevel=False, tone=1)
    p.poly([(17, 8), (21, 11), (17, 14)], "steel")
    p.poly([(1, 8.5), (4, 8.5), (6, 11), (4, 13.5), (1, 13.5), (2.5, 11)], "white")


def miner(p):
    """Two crossed pickaxes."""
    for side in (1, -1):
        def at(points, side=side):
            return [(11 + side * (x - 11), y) for x, y in points]
        p.line(at([(4, 20), (16, 6)]), 2.1, "wood" if side == 1 else "dark", tone=0 if side == 1 else 1)
        p.poly(at([(8.5, 2), (13.5, 1.8), (18, 4), (20.2, 8.5), (20, 13.2), (17.8, 9), (15, 6.3), (11.8, 4.3)]),
               "steel" if side == 1 else "iron")


def digger(p):
    """A shovel in a heap of sand."""
    p.line([(11, 3), (11, 12)], 2, "wood")
    p.rect(7.5, 1.5, 14.5, 3.5, "wood")
    p.poly([(7.5, 9.5), (14.5, 9.5), (14.5, 15), (11, 19), (7.5, 15)], "steel")
    p.poly([(1, 20.5), (3.5, 16.5), (7, 14.8), (10, 16), (14, 14.3), (18, 16.5), (20.8, 20.5)], "sand")
    p.dots([(5, 18), (9, 18), (13, 17), (16, 19), (11, 19)], "sand", tone=-2)


def mason(p):
    """A trowel over a wall of bricks."""
    p.rect(1.5, 11, 20.5, 20.5, "cream", bevel=False, tone=-1)
    for y, xs in ((11, ((1.5, 7), (8, 14), (15, 20.5))), (14.3, ((1.5, 4), (5, 11), (12, 18), (19, 20.5))),
                  (17.6, ((1.5, 7), (8, 14), (15, 20.5)))):
        for x0, x1 in xs:
            p.rect(x0, y, x1, y + 2.6, "red", tone=-1 if x0 == 8 else 0)
    p.poly([(1.5, 9), (8.5, 2), (12.5, 7.5)], "steel")
    p.line([(11, 5), (14, 4)], 1.4, "iron")
    p.line([(14, 4), (20, 2.5)], 2.4, "wood")


def smelter(p):
    """An iron ingot over a fire."""
    ingot(p, "steel")


def gold_smelter(p):
    """A gold ingot over a fire."""
    ingot(p, "gold")


def blacksmith(p):
    """An anvil with a hammer over it."""
    anvil(p, 11)
    p.line([(9, 7.6), (20, 3.6)], 2, "wood")
    p.poly([(4, 4.3), (8.7, 1.8), (12, 8), (7.3, 10.3)], "steel")


def tinker(p):
    """A lantern with a warm light."""
    p.ring(11, 4, 3, 2.7, 1.3, "iron")
    p.poly([(7, 5), (15, 5), (17, 8), (5, 8)], "iron")
    p.rect(5.5, 8, 16.5, 18, "yellow", bevel=False)
    p.disc(11, 13.5, 3.5, 4, "yellow", bevel=False, tone=2)
    p.disc(11, 14.5, 1.4, 2.4, "orange", bevel=False)
    p.rect(5, 8, 6.5, 18, "iron")
    p.rect(15.5, 8, 17, 18, "iron")
    p.rect(4, 18, 18, 20.5, "iron")


def dyer(p):
    """3 drops: red, yellow and blue."""
    for x, y, material in ((11, 1.5, "red"), (6, 10, "yellow"), (16, 10, "blue")):
        p.poly([(x, y), (x + 2.6, y + 4.3), (x + 3.6, y + 6.6), (x + 2.6, y + 9.3), (x, y + 10.3), (x - 2.6, y + 9.3),
                (x - 3.6, y + 6.6), (x - 2.6, y + 4.3)], material)
        p.line([(x - 1.5, y + 5.5), (x - 1.8, y + 7.5)], 1, "white", bevel=False, tone=1)


def papermaker(p):
    """An open book with a quill."""
    p.poly([(1, 9), (11, 11), (21, 9), (21, 19), (11, 21), (1, 19)], "red", tone=-1)
    p.poly([(2, 7.5), (6, 7), (11, 9), (11, 19.5), (6, 17.5), (2, 18)], "cream")
    p.poly([(20, 7.5), (16, 7), (11, 9), (11, 19.5), (16, 17.5), (20, 18)], "cream")
    p.rect(10.5, 9, 11.5, 19.5, "tan", bevel=False)
    for y in (10, 12, 14):
        p.line([(3.5, y), (8.5, y + 1)], 0.9, "tan", bevel=False, tone=-1)
    p.poly([(13, 14.5), (14, 8), (17.5, 3), (20.8, 1.2), (20, 5.5), (17, 9.5), (14.3, 11.5)], "white")
    p.line([(13, 15.5), (19, 3.5)], 1, "blue", bevel=False)


# The other emblems of the job signs.

def herbalist(p):
    """A stone mortar with a pestle and a leaf."""
    p.line([(9.5, 11), (4.5, 2.8)], 2.6, "wood")
    leaf(p, 12.5, 11, 19.5, 2, 6)
    p.poly([(3.5, 11), (18.5, 11), (17.5, 15.5), (14, 18.3), (8, 18.3), (4.5, 15.5)], "stone")
    p.rect(2, 9.6, 20, 12, "stone", tone=1)
    p.poly([(8, 18), (14, 18), (16, 20.7), (6, 20.7)], "stone", tone=-1)


def generic(p):
    """An empty shield. The game shows the icon item of the job on it."""
    p.poly([(2, 1.5), (20, 1.5), (20, 11), (17, 16.5), (11, 20.7), (5, 16.5), (2, 11)], "dark")
    p.poly([(3.7, 3.2), (18.3, 3.2), (18.3, 10.6), (15.8, 15.2), (11, 18.6), (6.2, 15.2), (3.7, 10.6)], "plank",
           bevel=False)


# The kinds of buildings.

def house(p):
    """A house with a red roof and a chimney."""
    p.rect(15, 2.5, 18, 8, "stone")
    p.rect(3.5, 10, 18.5, 20.5, "cream")
    p.poly([(11, 1.5), (21, 11), (19, 12.5), (11, 5.5), (3, 12.5), (1, 11)], "red")
    p.poly([(11, 4.5), (18.5, 11.5), (3.5, 11.5)], "red", bevel=False, tone=-1)
    p.rect(9, 14, 13, 20.5, "wood")
    p.dots([(12, 17)], "gold", tone=1)
    for x in (5, 15):
        p.rect(x, 14, x + 2.4, 17, "blue", tone=1)


def barracks(p):
    """Two crossed swords over a blue shield."""
    sword(p, 3.2, 19.3, 19.6, 2.2)
    sword(p, 18.8, 19.3, 2.4, 2.2)
    p.poly([(5.8, 6), (16.2, 6), (16.2, 12), (14.5, 15.5), (11, 18.5), (7.5, 15.5), (5.8, 12)], "blue")
    p.rect(10, 7, 12, 16.5, "gold", bevel=False)
    p.rect(7, 9.5, 15, 11.5, "gold", bevel=False)


def forge(p):
    """An anvil on the fire of the hearth."""
    fire(p, 11, 12.5, 1.1)
    anvil(p, 11)


def storehouse(p):
    """A barrel with iron bands."""
    p.poly([(5, 1.5), (17, 1.5), (19.3, 7), (19.3, 15), (17, 20.5), (5, 20.5), (2.7, 15), (2.7, 7)], "wood")
    for x in (7, 11, 15):
        p.line([(x, 2), (x, 20)], 1, "wood", bevel=False, tone=-2)
    p.rect(3.6, 4.3, 18.4, 6.4, "steel", tone=-1)
    p.rect(3.6, 15.6, 18.4, 17.7, "steel", tone=-1)
    p.disc(11, 11, 1.6, 1.6, "dark")


def bank(p):
    """A purse with gold coins."""
    p.poly([(6.5, 2), (9, 3.3), (11, 1.8), (13, 3.3), (15.5, 2), (13.5, 6), (8.5, 6)], "tan")
    p.poly([(8.5, 6.5), (13.5, 6.5), (18, 11), (19.3, 16), (17, 20), (5, 20), (2.7, 16), (4, 11)], "tan")
    p.rect(7.5, 5.5, 14.5, 7.4, "red")
    p.disc(11, 13.5, 3.4, 3.4, "gold")
    p.rect(10, 12, 12, 15, "gold", bevel=False, tone=-2)
    p.disc(17.7, 18.2, 3, 2.6, "gold", tone=1)


def hall(p):
    """A flag with a gold sun on a pole."""
    p.rect(3, 2, 5, 21, "wood")
    p.disc(4, 2.2, 1.6, 1.2, "gold")
    p.poly([(5, 3.5), (12, 4.5), (20.5, 3.5), (17.5, 8.5), (20.5, 14), (12, 14.5), (5, 13.5)], "red")
    p.disc(11.5, 9, 2.3, 2.3, "gold")
    p.dots([(11, 5), (11, 12), (7, 8), (15, 8), (8, 5), (14, 5), (8, 11), (14, 11)], "gold")


def farm(p):
    """A scythe."""
    p.line([(5, 20.5), (17, 4)], 2, "wood")
    p.line([(8, 12.5), (11.5, 14.5)], 1.6, "wood")
    p.poly([(18.6, 5.5), (17, 2.2), (12, 1.3), (6.5, 2.8), (1.5, 8.5), (7, 5.8), (12, 5), (16, 6)], "steel")


def market(p):
    """A pair of scales."""
    p.rect(10, 3, 12, 19, "gold")
    p.disc(11, 2.6, 1.6, 1.4, "gold")
    p.rect(2.5, 4.5, 19.5, 6.3, "gold")
    p.poly([(7, 18.5), (15, 18.5), (16.5, 20.7), (5.5, 20.7)], "gold", tone=-1)
    for x in (4.7, 17.3):
        p.line([(x, 6.5), (x - 2.4, 12)], 1, "steel", bevel=False, tone=-1)
        p.line([(x, 6.5), (x + 2.4, 12)], 1, "steel", bevel=False, tone=-1)
        p.poly([(x - 3.6, 12), (x + 3.6, 12), (x + 2, 15), (x - 2, 15)], "gold")


def mill(p):
    """The 4 sails of a windmill."""
    for turn in range(4):
        def at(points, turn=turn):
            out = []
            for x, y in points:
                for _ in range(turn):
                    x, y = -y, x
                out.append((11 + x, 11 + y))
            return out
        p.poly(at([(0.5, -9.9), (5.5, -9.9), (5.5, -3), (0.5, -3)]), "white")
        p.line(at([(0.5, -6.5), (5.5, -6.5)]), 1, "wood", bevel=False)
        p.line(at([(3, -9.9), (3, -3)]), 1, "wood", bevel=False)
        p.line(at([(0, -9.9), (0, 0)]), 1.9, "wood")
    p.disc(11, 11, 2.2, 2.2, "gold")


def tavern(p):
    """A tankard of ale with foam."""
    p.ring(15.5, 12.5, 5, 5, 2.2, "steel")
    p.poly([(3, 7), (16, 7), (16.5, 20.5), (2.5, 20.5)], "wood")
    for x in (6, 9.5, 13):
        p.line([(x, 8), (x, 20)], 1, "wood", bevel=False, tone=-2)
    p.rect(2.7, 10, 16.3, 11.7, "gold")
    p.rect(2.5, 17.3, 16.5, 19, "gold")
    for x, y, r in ((4.5, 5.2, 2.7), (9, 4, 2.9), (13.5, 5, 2.8)):
        p.disc(x, y, r, r, "cream", tone=1)
    p.rect(3, 5.5, 16, 7.5, "cream", bevel=False, tone=1)
    p.poly([(5, 7), (7.5, 7), (7, 10.5), (5.5, 10.5)], "cream", bevel=False, tone=1)


def church(p):
    """A bell with its beam."""
    p.rect(3, 1.5, 19, 4, "wood")
    p.disc(11, 18.7, 2, 2, "gold", tone=-1)
    p.poly([(8.5, 4), (13.5, 4), (15.5, 7), (16.3, 13), (19.5, 17.5), (2.5, 17.5), (5.7, 13), (6.5, 7)], "gold")
    p.rect(5.6, 13, 16.4, 14, "gold", bevel=False, tone=-1)
    p.line([(8.6, 7), (8, 12)], 1.2, "gold", bevel=False, tone=2)


def stables(p):
    """The head of a horse with a bridle."""
    p.poly([(10, 4), (12, 1.3), (13, 4), (17, 7), (19.5, 13), (20, 20.7), (9, 20.7), (10.5, 15), (10, 12.5), (6.5, 14.8),
            (3, 15), (1.5, 12.8), (3, 9.5), (7, 6.5)], "wood")
    p.poly([(13, 2.8), (17, 5), (20.5, 11), (20.8, 20.7), (18, 20.7), (17.3, 12), (14, 7)], "dark")
    p.line([(6, 7.3), (7.5, 14)], 1.2, "red", bevel=False)
    p.line([(6.7, 10), (13, 9), (15, 14)], 1.1, "red", bevel=False)
    p.dots([(9, 7)], "black")
    p.dots([(3, 12)], "black")


def town_hall(p):
    """A key with a clover bow."""
    for x, y in ((11, 4.4), (7.4, 8), (14.6, 8)):
        p.disc(x, y, 3.1, 3.1, "gold")
    for x, y in ((11, 4.4), (7.4, 8), (14.6, 8)):
        p.cut(x, y, 1.1, 1.1)
    p.rect(9.8, 7, 12.2, 20.5, "gold")
    p.rect(12, 14, 16, 16, "gold")
    p.rect(12, 18, 17, 20.5, "gold")


# The function of each emblem and the materials that it adds.
EMBLEMS = {function.__name__: (function, {}) for function in (
    farmer, gardener, gardener_jungle, forager, beekeeper, baker, pastry_cook, butcher, fisher, rancher, shepherd,
    tanner, weaver, carpenter, fletcher, miner, digger, mason, smelter, gold_smelter, blacksmith, tinker, dyer,
    papermaker, herbalist, generic, house, barracks, forge, storehouse, bank, hall, farm, market, mill, tavern, church,
    stables, town_hall)}
for wood, (end, rings, bark) in WOODS.items():
    EMBLEMS["lumberjack" if wood == "oak" else f"lumberjack_{wood}"] = (
        log_and_axe, {"end": end, "rings": rings, "bark": bark})
for wood in ("oak", "spruce"):
    EMBLEMS["sawyer" if wood == "oak" else f"sawyer_{wood}"] = (
        saw_and_plank, {"end": WOODS[wood][0], "rings": WOODS[wood][1]})


def pixels(name):
    """The colors of an emblem with its outline: rows of "#rrggbb" or None (empty), from the top row."""
    draw, colors = EMBLEMS[name]
    picture = Picture({**MATERIALS, **colors})
    draw(picture)
    return picture.pixels()


# The depth of an emblem in voxels: the plaque (2 voxels) and a relief of 1 voxel on each face.
DEPTH = 4


def emblem_volume(name):
    """The volume of an emblem: the picture on the X-Y plane. The front of the picture is the north face (z = 0): the
    column u of the picture is at x = SIZE - 1 - u."""
    v = Volume(SIZE, SIZE, DEPTH)
    for row, line in enumerate(pixels(name)):
        for u, color in enumerate(line):
            if color:
                v.box(SIZE - 1 - u, SIZE - 1 - row, 0, SIZE - 1 - u, SIZE - 1 - row, DEPTH - 1, color)
    return v


def build():
    return [Model(f"emblem_{name}", emblem_volume(name), voxel_size=0.5, inventory_scale=1.0, inventory_center=True)
            for name in EMBLEMS]
