"""The houses of the forager, one for each culture.

The forager brings finds from the wild: mushrooms, flowers, vines, bamboo and cactus. The finds grow or dry in front of
the house, and the house is small, with moss or plants on it.
"""
import random

import village as v
from trades import kit

FORAGER = "forager"
POT = "minecraft:potted_"


def plants(t, *cells, soil=v.HERB_SOIL):
    """Small plants on soil: each cell is (x, z, plant)."""
    for x, z, plant in cells:
        t.set(x, 0, z, *soil)
        t.set(x, 1, z, f"minecraft:{plant}")


def rack(t, x0, x1, z, pots, wood="spruce"):
    """A drying rack along x: a table of slabs on 2 legs, with a find in a pot on each slab."""
    for k, x in enumerate(range(x0, x1 + 1)):
        t.set(x, 1, z, f"minecraft:{wood}_slab", {"type": "top", "waterlogged": "false"})
        t.set(x, 2, z, f"{POT}{pots[k % len(pots)]}")


def mushroom_cottage():
    """The mushroom cottage (Ashmark, 9 x 9): a low cottage of field stones and logs under a wide roof of straw. A giant
    brown mushroom gives shade to a bed of small mushrooms, and a rack with the finds stands on the other side."""
    look = kit.Look("minecraft:mossy_cobblestone", v.DAUB, v.STRIPPED, kit.THATCH, kit.SPRUCE_ROOF,
                    gable="minecraft:spruce_planks")
    t = v.open_ground(9, 11, 9)
    kit.house(t, look, 1, 4, 7, 7, 3, along="x", out=(1, 1), posts=((3, 4), (5, 4)))
    kit.jigsaw_door(t, 4, 4)
    for x in (2, 6):
        v.window(t, x, 2, 4, "north")
        v.window(t, x, 2, 7, "south")
    # The giant mushroom: a stem and a flat cap.
    for x in range(0, 3):
        for z in range(0, 3):
            t.set(x, 0, z, *v.HERB_SOIL)
            t.set(x, 4, z, "minecraft:brown_mushroom_block")
    for y in (1, 2, 3):
        t.set(1, y, 1, "minecraft:mushroom_stem")
    plants(t, (0, 2, "red_mushroom"), (2, 1, "brown_mushroom"), (0, 0, "brown_mushroom"), (2, 2, "fern"),
           (1, 2, "red_mushroom"))
    rack(t, 6, 8, 1, ("red_mushroom", "cornflower", "brown_mushroom"))
    plants(t, (8, 2, "poppy"), (7, 2, "dandelion"), (8, 0, "fern"))
    kit.barrel(t, 0, 3)
    t.set(8, 1, 3, "minecraft:moss_block")
    kit.beds(t, (2, 5, "south"), (6, 5, "south"))
    kit.barrel(t, 3, 5)
    kit.chest(t, 5, 5, "north")
    kit.lamp(t, 4, 6, 3)
    v.job_sign_on(t, 5, 1, 0, FORAGER)
    return t


def moss_lodge():
    """The moss lodge (Valeholm, 9 x 13): a low house of logs under a roof of turf. A fallen log with mushrooms lies in
    the front garden, next to ferns and a rack with the finds."""
    rng = random.Random(3701)
    t = v.open_ground(9, 11, 13)
    v.floor_fill(t, 1, 6, 7, 11, 0, lambda p: "minecraft:mossy_cobblestone" if p[0] in (1, 7) or p[1] in (6, 11)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 6, 7, 11, 1, 3, lambda x, y, z, corner: "minecraft:mossy_cobblestone" if y == 1 else
            (v.SPRUCE_LOG, v.LOG_Y) if corner else (v.STRIPPED, {"axis": "x" if z in (6, 11) else "z"}))
    top = v.turf_roof(t, rng, 0, 8, 5, 12, 3, plants=0.5)
    for z in (6, 11):
        v.gable_wall(t, 0, 8, z, 3, 1, lambda p: (v.SPRUCE_LOG, v.LOG_Y) if p[0] in (3, 5)
                     else ("minecraft:spruce_planks", None))
    kit.horns(t, 4, top, 5)
    kit.jigsaw_door(t, 4, 6, path="minecraft:coarse_dirt")
    v.window(t, 2, 2, 6, "north")
    v.window(t, 6, 2, 6, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 9, side)
    # The fallen log, with mushrooms and moss on it.
    for z in range(1, 5):
        t.set(1, 0, z, *v.HERB_SOIL)
        t.set(1, 1, z, v.SPRUCE_LOG, {"axis": "z"})
    for z, top_block in ((1, "red_mushroom"), (2, "moss_carpet"), (4, "brown_mushroom")):
        t.set(1, 2, z, f"minecraft:{top_block}")
    plants(t, (0, 2, "fern"), (0, 4, "brown_mushroom"), (2, 1, "brown_mushroom"), (2, 3, "red_mushroom"),
           (2, 4, "fern"), (8, 4, "fern"), (7, 4, "poppy"), (6, 1, "fern"), (8, 1, "cornflower"))
    rack(t, 6, 8, 2, ("brown_mushroom", "fern", "red_mushroom"))
    kit.beds(t, (2, 9, "south"), (6, 9, "south"))
    kit.barrel(t, 6, 7)
    kit.barrel(t, 2, 7)
    kit.chest(t, 4, 10, "north")
    kit.lamp(t, 4, 8, 3)
    v.job_sign_on(t, 5, 1, 0, FORAGER)
    return t


def cactus_house():
    """The cactus house (Sunreach, 9 x 9): a small house of mud bricks with vines on its front. Cactus plants in pots
    stand on a long table under a striped awning, and bundles of bamboo stand against the wall."""
    mud, pier = "minecraft:mud_bricks", "minecraft:packed_mud"
    t = v.open_ground(9, 9, 9, ground=("minecraft:smooth_sandstone", None))
    kit.flat_house(t, 1, 3, 7, 8, 3, mud, pier, base="minecraft:cut_sandstone", band="minecraft:green_terracotta")
    kit.parapet(t, 1, 3, 7, 8, 5, "merlons", mud)
    kit.jigsaw_door(t, 4, 3, "acacia", path="minecraft:packed_mud")
    kit.awning(t, range(5, 8), 3, 2, ("lime", "white"))
    for x in (2, 6):
        v.window(t, x, 2, 3, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 6, side)
    # Vines on the front wall, and plants on the roof.
    sides = {side: "false" for side in ("east", "north", "up", "west")}
    for x, y in ((1, 3), (1, 2), (3, 3)):
        t.set(x, y, 2, "minecraft:vine", {**sides, "south": "true"})
    for x, z, plant in ((2, 7, "cactus"), (6, 7, "bamboo"), (6, 5, "red_mushroom")):
        t.set(x, 5, z, f"{POT}{plant}")
    rack(t, 6, 8, 1, ("cactus", "dead_bush", "cactus"), "acacia")
    for x, z, plant in ((0, 1, "cornflower"), (1, 1, "poppy"), (2, 1, "dandelion")):
        plants(t, (x, z, plant), soil=v.GRASS)
    for y in (1, 2):
        t.set(0, y, 4, "minecraft:bamboo_block", v.LOG_Y)
    t.set(0, 1, 5, "minecraft:bamboo_block", v.LOG_Y)
    kit.barrel(t, 8, 4)
    kit.beds(t, (2, 6, "south"), (6, 6, "south"))
    kit.barrel(t, 2, 4)
    kit.chest(t, 4, 7, "north")
    kit.lamp(t, 4, 6, 3)
    v.job_sign_on(t, 5, 1, 0, FORAGER)
    return t


for _culture, _build in (("ashmark", mushroom_cottage), ("valeholm", moss_lodge), ("sunreach", cactus_house)):
    v.CATALOGUE[f"{FORAGER}_{_build.__name__}"] = kit.trade(FORAGER, _build, FORAGER, _culture)
