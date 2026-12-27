"""The homes of the catalogue that use the parts of the trade houses (see trades/kit.py). An import registers the homes
in the CATALOGUE of village.py.

Each home has its own outline and its own pair of colors for the walls and the roof: 2 homes next to each other in a
street are easy to tell apart."""
import random

import village as v
from trades import kit


def hearth(t, x, z, facing="north"):
    """A fire place at the foot of a chimney: a lit furnace."""
    t.set(x, 1, z, "minecraft:furnace", {"facing": facing, "lit": "true"})


def stove_pipe(t, rng, x, z, top):
    """A chimney of 1 block from the ground to the layer top, with smoke."""
    v.stack(t, x, z, x, z, 1, top, lambda p: v.rubble(rng))
    t.set(x, top + 1, z, *v.LIT_CAMPFIRE)


def flower_box(t, x, z, *flowers):
    """A row of flowers on grass, from the position (x, z) to the east."""
    for k, name in enumerate(flowers):
        t.set(x + k, 0, z, *v.GRASS)
        t.set(x + k, 1, z, f"minecraft:{name}")


def red_cabin():
    """The red cabin (Valeholm, 9 x 9): boards with a red paint, white corners and a steep dark roof. A porch with 2
    white posts shelters the door, between 2 beds of flowers. A stone chimney stands on the east side. 2 beds."""
    rng = random.Random(3501)
    look = kit.Look("minecraft:cobblestone", "minecraft:mangrove_planks", "minecraft:stripped_birch_log", kit.DARK_ROOF,
                    kit.BIRCH_ROOF)
    t = v.open_ground(9, 13, 9)
    kit.house(t, look, 1, 3, 7, 7, 3, rise=2)
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if "birch" in name)
    kit.jigsaw_door(t, 4, 3, "birch")
    for x in (2, 6):
        v.window(t, x, 2, 3, "north", shutters=None)
    v.window(t, 3, 5, 3, "north")
    v.window(t, 5, 5, 3, "north")
    v.window(t, 1, 2, 5, "west", shutters="birch")
    for x in (3, 5):
        for y in (1, 2):
            t.set(x, y, 1, "minecraft:birch_fence")
    for x in (3, 4, 5):
        t.set(x, 3, 1, *v.slab(kit.DARK_ROOF[1]))
        t.set(x, 3, 2, *v.slab(kit.DARK_ROOF[1], "top"))
    flower_box(t, 1, 1, "poppy", "oxeye_daisy")
    flower_box(t, 6, 1, "oxeye_daisy", "poppy")
    stove_pipe(t, rng, 8, 5, 9)
    hearth(t, 6, 5, "west")
    kit.beds(t, (2, 5, "south"), (6, 6, "west"))
    kit.chest(t, 2, 4, "east")
    kit.crafting(t, 6, 4)
    kit.lamp(t, 4, 6, 3, 1)
    v.house_sign(t, 5, 0)
    return t


def loft_house():
    """The loft house (Valeholm, 9 x 17): a house of 2 storeys stands at the street, with white daub over dark logs and
    a gallery under its gable. A low hall with a roof of turf goes out of its back. 4 beds."""
    rng = random.Random(3502)
    look = kit.Look("minecraft:cobblestone", v.DAUB, v.DARK_STRIPPED, kit.TUFF_ROOF, kit.DARK_ROOF)
    t = v.open_ground(9, 17, 17)
    # The low hall at the back, under turf.
    v.floor_fill(t, 1, 9, 7, 16, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] == 16
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 9, 7, 16, 1, 3, lambda x, y, z, corner: (v.SPRUCE_LOG, v.LOG_Y) if corner
            else v.rubble(rng) if y == 1 else (v.SPRUCE_LOG, {"axis": "x" if z == 16 else "z"}))
    v.turf_roof(t, rng, 0, 8, 9, 16, 3, plants=0.3)
    v.gable_wall(t, 0, 8, 16, 3, 1, lambda p: ("minecraft:spruce_planks", None))
    # The front house: logs below, white daub above, and the floor between them.
    top = kit.house(t, look, 1, 3, 7, 9, 7, rise=1, y0=5, verge=(1, 0))
    v.floor_fill(t, 1, 3, 7, 9, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (3, 9)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 3, 7, 9, 1, 3, lambda x, y, z, corner: (v.DARK_STRIPPED, v.LOG_Y) if corner
            else "minecraft:cobblestone" if y == 1 else (v.SPRUCE_LOG, {"axis": "x" if z in (3, 9) else "z"}))
    v.floor_fill(t, 1, 3, 7, 9, 4, lambda p: (v.DARK_STRIPPED, {"axis": "x" if p[1] in (3, 9) else "z"})
                 if p[0] in (1, 7) or p[1] in (3, 9) else "minecraft:spruce_planks")
    kit.horns(t, 4, top, 2)
    for y in (1, 2):
        t.set(4, y, 9, kit.AIR)
    # The gallery at the street.
    for x in (1, 4, 7):
        if x != 4:
            for y in (1, 2, 3):
                t.set(x, y, 1, v.SPRUCE_LOG, v.LOG_Y)
        for y in (5, 6, 7):
            t.set(x, y, 1, "minecraft:spruce_fence")
    for x in range(1, 8):
        t.set(x, 4, 1, v.SPRUCE_LOG, {"axis": "x"})
        t.set(x, 4, 2, "minecraft:spruce_planks")
        t.set(x, 5, 1, "minecraft:spruce_fence")
    v.wood_door(t, 4, 5, 3, "north", "spruce")
    kit.jigsaw_door(t, 4, 3)
    for x in (2, 6):
        v.window(t, x, 2, 3, "north")
        v.window(t, x, 6, 3, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 6, 4, side)
        v.window(t, x, 2, 13, side)
    # Inside: the kitchen and the stair in front, 2 beds upstairs and 2 beds in the hall.
    v.loft_stair(t, 6, 5)
    t.set(6, 4, 5, kit.AIR)
    t.set(6, 4, 6, kit.AIR)
    kit.crafting(t, 2, 4)
    hearth(t, 2, 6, "east")
    stove_pipe(t, rng, 0, 6, top)
    kit.barrel(t, 2, 7)
    kit.beds(t, (2, 7, "south"), (4, 7, "south"), y=5)
    kit.chest(t, 2, 5, "east", y=5)
    kit.beds(t, (2, 14, "south"), (6, 14, "south"))
    kit.chest(t, 4, 15, "north")
    v.cloth_table(t, 2, 1, 11)
    kit.lamp(t, 4, 6, 2)
    kit.lamp(t, 3, 6, 6)
    kit.lamp(t, 4, 12, 3, 1)
    v.house_sign(t, 5, 0)
    return t


def stave_house():
    """The stave house (Valeholm, 9 x 9): a small square house with 2 roofs, one over the other. The low roof goes round
    the 4 sides, and a narrow upper storey with a steep gable stands on it. Ochre daub, dark posts, crossed horns. 2
    beds."""
    look = kit.Look("minecraft:cobblestone", v.OCHRE, v.DARK_STRIPPED, kit.DARK_ROOF, kit.SPRUCE_ROOF)
    t = v.open_ground(9, 17, 9)
    v.floor_fill(t, 1, 1, 7, 7, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (1, 7)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 1, 7, 7, 1, 3, lambda x, y, z, corner: (v.DARK_STRIPPED, v.LOG_Y) if corner or z == 4 or x in (3, 5)
            else "minecraft:cobblestone" if y == 1 else v.OCHRE)
    # The low roof: a ring of stairs on the walls and 1 block out of them, and the floor of the upper storey.
    for k, y in ((0, 4), (1, 5)):
        for x in range(k, 9 - k):
            for z in range(k, 9 - k):
                cells = {(a, b) for a in range(k, 9 - k) for b in range(k, 9 - k)}
                stair = v.slope_stair(cells, x, z)
                if stair:
                    t.set(x, y, z, kit.DARK_ROOF[0], stair)
    v.floor_fill(t, 1, 1, 7, 7, 4, lambda p: (v.DARK_STRIPPED, {"axis": "x" if p[1] in (1, 7) else "z"})
                 if p[0] in (1, 7) or p[1] in (1, 7) else "minecraft:spruce_planks")
    top = kit.house(t, look, 2, 2, 6, 6, 7, rise=2, y0=5, floor=False)
    kit.horns(t, 4, top - 1, 1)
    kit.jigsaw_door(t, 4, 1, "dark_oak")
    for x in (2, 6):
        v.window(t, x, 2, 1, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 3, side)
    v.window(t, 6, 6, 4, "east")
    v.window(t, 3, 6, 2, "north")
    v.window(t, 5, 6, 2, "north")
    # Inside: 1 bed and the stair below, 1 bed above.
    v.loft_stair(t, 5, 3)
    t.set(5, 4, 3, kit.AIR)
    t.set(5, 4, 4, kit.AIR)
    kit.beds(t, (2, 5, "south"))
    kit.beds(t, (3, 3, "south"), y=5)
    kit.crafting(t, 2, 2)
    hearth(t, 2, 4, "east")
    stove_pipe(t, random.Random(3503), 1, 4, top - 1)
    kit.chest(t, 4, 6, "north")
    kit.lamp(t, 3, 4, 2)
    kit.lamp(t, 4, 5, 6, 1)
    v.house_sign(t, 7, 0)
    return t


def straw_farm():
    """The straw farm (Valeholm, 9 x 17): a long low house of pale logs with a thick roof of straw stands across the
    plot, and a barn of dark boards comes out to the street at its side. A yard with a vegetable bed and a woodpile
    is between them. 3 beds."""
    rng = random.Random(3504)
    t = v.open_ground(9, 13, 17)
    birch = "minecraft:stripped_birch_log"
    v.floor_fill(t, 1, 9, 7, 15, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (9, 15)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 9, 7, 15, 1, 4, lambda x, y, z, corner: (v.DARK_STRIPPED, v.LOG_Y) if corner
            else v.rubble(rng) if y == 1 else (birch, {"axis": "x" if z in (9, 15) else "z"}))
    top = kit.thatch(t, 0, 8, 8, 16, 4, ridge=kit.DARK_ROOF)
    for z in (9, 15):
        v.gable_wall(t, 0, 8, z, 4, 1, lambda p: (v.DARK_STRIPPED, v.LOG_Y) if p[0] == 4 else
                     ("minecraft:dark_oak_planks", None))
    kit.horns(t, 4, top, 8)
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if "birch" in name)
    kit.jigsaw_door(t, 4, 9, "dark_oak", path="minecraft:coarse_dirt")
    for x in (2, 6):
        v.window(t, x, 2, 9, "north", shutters="dark_oak" if x == 2 else None)
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 12, side)
    # The barn at the street: open to the yard, with hay and barrels.
    for x, z in ((6, 1), (8, 1), (6, 6), (8, 6)):
        v.log_post(t, x, z, 1, 3, v.DARK_STRIPPED)
    for z in range(2, 6):
        for y in (1, 2, 3):
            t.set(8, y, z, "minecraft:dark_oak_planks")
    for z in range(0, 8):
        t.set(8, 4, z, *v.slab("minecraft:bamboo_mosaic_slab", "top"))
        t.set(7, 4, z, *v.slab("minecraft:bamboo_mosaic_slab", "top"))
        t.set(6, 4, z, *v.slab("minecraft:bamboo_mosaic_slab"))
        t.set(5, 4, z, *v.slab("minecraft:bamboo_mosaic_slab"))
    for z in (4, 5):
        kit.barrel(t, 7, z)
    t.set(7, 1, 3, "minecraft:composter", {"level": "4"})
    kit.lamp(t, 7, 2, 2)
    # The yard: the vegetable bed with its fence, and the woodpile at the wall.
    for z in (2, 3, 4):
        for x in (0, 1, 2):
            t.set(x, 0, z, *v.FARMLAND)
            t.set(x, 1, z, *v.crop("minecraft:carrots" if x == 0 else "minecraft:potatoes", rng, 7))
    t.set(1, 0, 3, *v.WATER_SLAB)
    t.set(1, 1, 3, kit.AIR)
    for x in (0, 1, 2):
        t.set(x, 1, 1, "minecraft:spruce_fence")
    kit.log_pile(t, 0, 1, 6, 7, v.SPRUCE_LOG, tops=(2, 1))
    kit.beds(t, (2, 13, "south"), (4, 13, "south"), (6, 13, "south"))
    hearth(t, 6, 11, "west")
    stove_pipe(t, rng, 8, 11, top)
    kit.crafting(t, 2, 11)
    kit.chest(t, 6, 10, "west")
    v.cloth_table(t, 2, 1, 10)
    kit.lamp(t, 4, 11, 4, 2)
    v.house_sign(t, 6, 0)
    return t


for _build in (red_cabin, loft_house, stave_house, straw_farm):
    v.CATALOGUE[f"home_{_build.__name__}"] = v.CataloguePiece(
        "home", lambda build=_build: kit.finish(build()), {"houses": 1}, ("valeholm",), "valeholm")
