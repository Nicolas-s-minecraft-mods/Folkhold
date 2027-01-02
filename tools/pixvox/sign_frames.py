"""Sign frames: the plaque of a job sign or of a building sign, and the stand or the bar that holds it.

The frames have 32 voxels for each block, two times finer than a vanilla block. The plaque is a carved and painted
wooden board of 26 x 26 voxels (13/16 of a block), 2 voxels thick. The emblem (see _emblem.py) is at
the middle of the plaque, on its two faces. The plaque hangs from a bar on 2 iron links.

The forms:
- post: a stand on the ground, 22/16 of a block high. The bar goes from one post to the other.
- wall: the bar comes out of a wall. The wall is on the south side of the block (the facing of the block points away
  from the wall). The plaque is across the wall: a walk along the street sees its two faces. The bar is at the top of
  the block: a lantern can stand on it.
- board: the bar is flat on a wall, on the south side of the block. The front of the plaque faces away from the wall.
- hanging: the bar is under the block above, on 2 short rods.

The styles of the cultures:
- ashmark: dark oak, a black wrought iron bar with scrolls, a green field. The bottom of the plaque is a point, as a
  shield.
- valeholm: spruce, a carved bar with a dragon head at its ends, a blue field. The plaque has 3 planks that do not
  have the same length.
- sunreach: light birch, a brass bar with round ends, a light field. The edge of the plaque is of oak, and its
  corners are round.

The models face north. build() makes the models sign_frame_<culture>_<form> for export.py. export.py writes
each emblem at the middle of the plaques (PLAQUES).
"""
import numpy as np

from _palette import BIRCH, DARK_OAK, GOLD, IRON, OAK, PAINT_RED, SPRUCE, SPRUCE_DARK
from pixvox import Model, Volume, ramp

FORMS = ("post", "wall", "hanging", "board")
CULTURES = ("ashmark", "valeholm", "sunreach")
# The middle of the plaque of a sign that faces north, in pixels. A wall sign uses the place "hanging", with a
# quarter turn.
PLAQUES = {"post": (8, 13, 8), "hanging": (8, 7, 8), "board": (8, 7, 14.5)}
# The width and the height of a plaque.
PLAQUE = 26
# Black wrought iron.
BLACK_IRON = ramp("#3b3942", n=5, spread=0.46, hue_shift=10, tint=0.01)
# The painted field of the plaque of each culture.
FIELDS = {"ashmark": ramp("#35523f", n=5, spread=0.26, hue_shift=8),
          "valeholm": ramp("#293e66", n=5, spread=0.26, hue_shift=8),
          "sunreach": ramp("#dccb9f", n=5, spread=0.18, hue_shift=8)}
# The wood of the edge of the plaque and the wood of the stand.
WOODS = {"ashmark": DARK_OAK, "valeholm": SPRUCE, "sunreach": OAK}
POSTS = {"ashmark": DARK_OAK, "valeholm": SPRUCE_DARK, "sunreach": BIRCH}
METALS = {"ashmark": BLACK_IRON, "valeholm": IRON, "sunreach": GOLD}
LIGHT = (-0.5, 1.0, -0.35)


def metal(v, mask, colors):
    """Paints a part of metal: a shade from the light, with a light top."""
    v.set(mask, colors[2])
    v.shade(mask, colors, light=LIGHT, contrast=1.2, bias=0.1)


def wood(v, mask, colors, seed, along="y"):
    """Paints a part of wood. The grain goes along the axis "x", "y" or "z". The top gets a lighter tone."""
    cells = {"x": (2, 16, 16), "y": (16, 2, 16), "z": (16, 16, 2)}[along]
    v.set(mask, colors[2])
    v.noise(colors, cells=cells, octaves=2, seed=seed, mask=mask, weights=[0, 2, 4, 3, 1])
    v.shift_ramp(mask & v.m_exposed("up"), colors, 1)


def plaque_shape(culture):
    """The outline of the plaque: an array [column, height from the bottom] of the voxels of the board."""
    u, h = np.meshgrid(np.arange(PLAQUE), np.arange(PLAQUE), indexing="ij")
    side = np.minimum(u, PLAQUE - 1 - u)
    if culture == "ashmark":
        # The bottom goes down to a point. The top corners are cut.
        return (h >= np.maximum(0, 4 - side // 2)) & (side + (PLAQUE - 1 - h) >= 2)
    if culture == "valeholm":
        # The middle plank is the longest, and the ends of the planks are cut.
        plank = np.where(side < 8, 2, 0)
        corner = (side == 0) & ((h == 2) | (h == PLAQUE - 1))
        return (h >= plank) & ~corner
    corner = 6
    dx, dy = np.maximum(0, corner - 0.5 - side), np.maximum(0, corner - 0.5 - np.minimum(h, PLAQUE - 1 - h))
    return dx ** 2 + dy ** 2 <= corner ** 2


def plaque(v, culture, x, y, z, seed, across=False):
    """Paints the plaque with its lowest corner at (x, y, z). The board is along the X axis, or along the Z axis for a
    plaque across the wall."""
    shape = plaque_shape(culture)
    padded = np.pad(shape, 1)
    inner = shape & padded[:-2, 1:-1] & padded[2:, 1:-1] & padded[1:-1, :-2] & padded[1:-1, 2:]
    along, thick = (v.Z - z, v.X - x) if across else (v.X - x, v.Z - z)
    height = v.Y - y
    space = (along >= 0) & (along < PLAQUE) & (height >= 0) & (height < PLAQUE) & (thick >= 0) & (thick < 2)
    columns, rows = np.clip(along, 0, PLAQUE - 1), np.clip(height, 0, PLAQUE - 1)
    board = space & shape[columns, rows]
    field = space & inner[columns, rows]
    wood(v, board, WOODS[culture], seed, along="z" if across else "x")
    colors = FIELDS[culture]
    v.set(field, colors[2])
    # The paint lets the grain of the planks show: 3 upright planks, with a dark joint between them.
    v.noise(colors, cells=(16, 3, 16), octaves=2, seed=seed + 7, mask=field, weights=[0, 1, 5, 2, 0])
    v.set(field & ((columns == 8) | (columns == 17)), colors[1])
    return board


def links(v, places, link):
    """Paints the iron links between the bar and the plaque. link gives the mask of the link at a place."""
    for place in places:
        metal(v, link(place), IRON)


def bar_ends(v, culture, x0, x1, y, z, seed):
    """Paints the ends of a bar along the X axis, from x0 to x1 at the rows y and y + 1."""
    if culture == "ashmark":
        # A curl up at each end.
        curl = v.m_box(x0, y, z, x0, y + 3, z + 1) | v.m_box(x1, y, z, x1, y + 3, z + 1)
        curl |= v.m_box(x0 + 1, y + 3, z, x0 + 2, y + 3, z + 1) | v.m_box(x1 - 2, y + 3, z, x1 - 1, y + 3, z + 1)
        metal(v, curl, BLACK_IRON)
    elif culture == "valeholm":
        # A dragon head at each end: a neck, a jaw and a red eye.
        for x, out in ((x0, -1), (x1, 1)):
            low, high = sorted((x, x - 2 * out))
            head = v.m_box(low, y + 2, z, high, y + 3, z + 1) | v.m_box(x - out, y + 4, z, x - out, y + 4, z + 1)
            wood(v, head, SPRUCE, seed + 3)
            v.set(v.m_box(x - out, y + 3, z, x - out, y + 3, z + 1), PAINT_RED[1])
    else:
        balls = v.m_box(x0, y - 1, z - 1, x0 + 2, y + 2, z + 2) | v.m_box(x1 - 2, y - 1, z - 1, x1, y + 2, z + 2)
        metal(v, balls, GOLD)


def bar(v, mask, culture, seed, along="x"):
    """Paints the bar: spruce for Valeholm, metal for the others."""
    if culture == "valeholm":
        wood(v, mask, SPRUCE, seed, along=along)
    else:
        metal(v, mask, METALS[culture])


# The stand goes 1 voxel out of the block on each side: the voxel x = 0 is at the model x = -0.5.
POST_OUT = 1


def post_frame(culture):
    """The post form: 2 posts on feet, the bar at y 40 and 41, and the plaque at y 13 to 38. The feet are at y 0."""
    v = Volume(32 + 2 * POST_OUT, 46, 32)
    seed = 1855 + len(culture)
    last = v.X.max()
    posts = v.m_box(0, 0, 15, 2, 42, 17) | v.m_box(last - 2, 0, 15, last, 42, 17)
    feet = v.m_box(0, 0, 10, 2, 1, 22) | v.m_box(last - 2, 0, 10, last, 1, 22)
    feet |= v.m_box(0, 2, 13, 2, 3, 19) | v.m_box(last - 2, 2, 13, last, 3, 19)
    wood(v, posts, POSTS[culture], seed)
    wood(v, feet, POSTS[culture], seed + 1, along="z")
    bar(v, v.m_box(3, 40, 15, last - 3, 41, 16), culture, seed + 2)
    for x in (0, last - 2):
        if culture == "ashmark":
            metal(v, v.m_box(x, 43, 15, x + 2, 43, 17) | v.m_box(x + 1, 44, 16, x + 1, 44, 16), BLACK_IRON)
        elif culture == "valeholm":
            out = -1 if x == 0 else 1
            wood(v, v.m_box(x, 43, 15, x + 2, 44, 17) | v.m_box(x + 1, 45, 15, x + 1, 45, 17), SPRUCE, seed + 3)
            v.set(v.m_box(x + 1, 44, 15, x + 1, 44, 17), PAINT_RED[1])
            wood(v, v.m_box(x + 1 - 2 * out, 38, 15, x + 1 - 2 * out, 39, 16), SPRUCE, seed + 4)
        else:
            metal(v, v.m_box(x, 43, 15, x + 2, 45, 17), GOLD)
    if culture == "ashmark":
        # A small scroll in each corner under the bar.
        metal(v, v.m_box(3, 38, 15, 3, 39, 16) | v.m_box(last - 3, 38, 15, last - 3, 39, 16), BLACK_IRON)
    links(v, (9, last - 10), lambda x: v.m_box(x, 39, 15, x + 1, 39, 16))
    plaque(v, culture, 3 + POST_OUT, 13, 15, seed + 5)
    return v


def wall_frame(culture):
    """The wall form: the plate on the wall at z 31, the bar at y 30 and 31, and the plaque at z 3 to 28."""
    v = Volume(32, 32, 32)
    seed = 1860 + len(culture)
    plate = v.m_box(14, 20, 31, 17, 31, 31)
    arm = v.m_box(15, 30, 2, 16, 31, 30)
    brace = v.m_box(15, 28, 30, 16, 29, 30) | v.m_box(15, 29, 29, 16, 29, 29)
    if culture == "valeholm":
        wood(v, plate, SPRUCE_DARK, seed)
        wood(v, arm | brace, SPRUCE, seed + 1, along="z")
        head = v.m_box(14, 29, 0, 17, 31, 2) | v.m_box(15, 28, 0, 16, 28, 0)
        wood(v, head, SPRUCE, seed + 2)
        v.set(v.m_box(14, 30, 1, 17, 30, 1), PAINT_RED[1])
    elif culture == "ashmark":
        curl = v.m_box(15, 27, 0, 16, 31, 0) | v.m_box(15, 31, 1, 16, 31, 1) | v.m_box(15, 27, 1, 16, 27, 1)
        metal(v, plate | arm | brace | curl, BLACK_IRON)
    else:
        metal(v, plate | arm | brace | v.m_box(14, 29, 0, 17, 31, 2), GOLD)
    links(v, (8, 22), lambda z: v.m_box(15, 27, z, 16, 29, z + 1))
    plaque(v, culture, 15, 1, 3, seed + 5, across=True)
    return v


def hanging_frame(culture):
    """The hanging form: 2 rods under the block above, the bar at y 28 and 29, and the plaque at y 1 to 26."""
    v = Volume(32, 32, 32)
    seed = 1861 + len(culture)
    rods = v.m_box(6, 30, 15, 7, 31, 16) | v.m_box(24, 30, 15, 25, 31, 16)
    plates = v.m_box(5, 31, 14, 8, 31, 17) | v.m_box(23, 31, 14, 26, 31, 17)
    metal(v, rods | plates, METALS[culture])
    bar(v, v.m_box(2, 28, 15, 29, 29, 16), culture, seed)
    ends = {"ashmark": (1, 30, 27), "valeholm": (1, 30, 27), "sunreach": (0, 31, 28)}[culture]
    bar_ends(v, culture, *ends, 15, seed)
    links(v, (9, 21), lambda x: v.m_box(x, 27, 15, x + 1, 27, 16))
    plaque(v, culture, 3, 1, 15, seed + 5)
    return v


def board_frame(culture):
    """The board form: 2 brackets on the wall, the bar at y 28 and 29, and the plaque at y 1 to 26. The volume has the
    voxels of the model from z = 26 to z = 31."""
    v = Volume(32, 32, 6)
    seed = 1862 + len(culture)
    brackets = v.m_box(6, 27, 5, 8, 31, 5) | v.m_box(23, 27, 5, 25, 31, 5)
    brackets |= v.m_box(7, 30, 2, 7, 30, 4) | v.m_box(24, 30, 2, 24, 30, 4)
    brackets |= v.m_box(7, 28, 4, 7, 29, 4) | v.m_box(24, 28, 4, 24, 29, 4)
    metal(v, brackets, METALS[culture])
    bar(v, v.m_box(2, 28, 2, 29, 29, 3), culture, seed)
    ends = {"ashmark": (1, 30, 27), "valeholm": (1, 30, 27), "sunreach": (0, 31, 28)}[culture]
    bar_ends(v, culture, *ends, 2, seed)
    links(v, (10, 20), lambda x: v.m_box(x, 27, 2, x + 1, 27, 3))
    plaque(v, culture, 3, 1, 2, seed + 5)
    return v


FRAMES = {"post": post_frame, "wall": wall_frame, "hanging": hanging_frame, "board": board_frame}
# The place of the first voxel of each form, in pixels of the model. The other forms start at the corner of the block.
ORIGINS = {"post": (-POST_OUT / 2, 0.0, 0.0), "board": (0.0, 0.0, 13.0)}


def frame_name(culture, form):
    return f"sign_frame_{culture}_{form}"


def build():
    return [Model(frame_name(culture, form), FRAMES[form](culture), voxel_size=0.5,
                  origin=ORIGINS.get(form, (0.0, 0.0, 0.0)), inventory_scale=0.8, inventory_center=True)
            for culture in CULTURES for form in FORMS]
