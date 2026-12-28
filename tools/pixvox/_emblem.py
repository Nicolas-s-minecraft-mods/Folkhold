"""The common parts of the sign emblems: the materials, the shapes that more than one emblem uses, and the model.

An emblem is a picture of 22 x 22 pixels with a dark outline: an anvil, a tankard, a mortar... The pixels are half as
large as the pixels of a vanilla block (32 pixels for each block), so a small sign keeps its details. The emblem goes
through the plaque of the sign (see sign_frames.py): the two faces of the plaque show the same picture.

Each file emblems/<name>.py makes the emblem <name>: draw() draws shapes on a Picture (see _picture.py), and build()
gives the model to export.py. The emblem of a job has the name of the job file. The emblem of a building sign has the
name of the kind (see BuildingSignKind). To add an emblem, add a file there.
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


# The depth of an emblem in voxels: the plaque (2 voxels) and a relief of 1 voxel on each face.
DEPTH = 4


def pixels(draw, materials=None):
    """The colors of an emblem with its outline: rows of "#rrggbb" or None (empty), from the top row."""
    picture = Picture({**MATERIALS, **(materials or {})})
    draw(picture)
    return picture.pixels()


def emblem(name, draw, materials=None):
    """The model of an emblem: the picture on the X-Y plane, with its own materials. The front of the picture is the
    north face (z = 0): the column u of the picture is at x = SIZE - 1 - u."""
    v = Volume(SIZE, SIZE, DEPTH)
    for row, line in enumerate(pixels(draw, materials)):
        for u, color in enumerate(line):
            if color:
                v.box(SIZE - 1 - u, SIZE - 1 - row, 0, SIZE - 1 - u, SIZE - 1 - row, DEPTH - 1, color)
    return Model(f"emblem_{name}", v, voxel_size=0.5)
