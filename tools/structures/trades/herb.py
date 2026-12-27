"""The herbalist houses of Valeholm and Sunreach: the house-workshop of the forager."""
import random

import village as v
from trades import kit

LEAVES = {"distance": "7", "persistent": "true", "waterlogged": "false"}


def herb_sign(t, x, z=0):
    v.job_sign(t, x, 1, z, *v.FORAGER, emblem=v.HERBALIST)


def brewing(t, x, z):
    t.set(x, 1, z, "minecraft:brewing_stand", {"has_bottle_0": "true", "has_bottle_1": "false", "has_bottle_2": "true"})


def tree_house():
    """The house at the old tree (Valeholm, 9 x 13): a small house of logs with a steep roof of moss stands at the foot
    of a high tree of spruce. The branches are over the garden. Herbs dry under the eave, and mushrooms grow in the garden."""
    rng = random.Random(3601)
    look = kit.Look("minecraft:mossy_cobblestone", v.STRIPPED, v.SPRUCE_LOG,
                    ("minecraft:mossy_cobblestone_stairs", "minecraft:mossy_cobblestone_slab", "minecraft:moss_block"),
                    kit.SPRUCE_ROOF, "minecraft:spruce_planks", logs=True)
    t = v.open_ground(9, 18, 13)
    for x in range(9):
        for z in range(7):
            t.set(x, 0, z, *(v.HERB_SOIL if rng.random() < 0.5 else v.GRASS))
    kit.house(t, look, 3, 7, 7, 12, 4, rise=2, verge=(1, 0))
    # The tree: a trunk of 2 x 2, its roots, and 3 groups of leaves.
    for x in (0, 1):
        for z in (4, 5):
            v.log_post(t, x, z, 1, 13, v.SPRUCE_LOG)
    for x, z in ((2, 4), (1, 3), (0, 6)):
        t.set(x, 1, z, v.SPRUCE_LOG, v.LOG_Y)
    # The leaves: a wide ring of 1 layer, and a small top. A builder reaches each leaf from a free column at its side.
    for cx, cz, r, layers in ((1, 4, 3.0, (12,)), (1, 4, 2.3, (13,)), (0.5, 4.5, 1.6, (14, 15)), (4, 3, 1.5, (10,)),
                              (0.5, 4.5, 0.8, (16,))):
        for x, z in v.disc(cx, cz, r):
            for level in layers:
                if t.inside(x, level, z) and t.get(x, level, z) == kit.AIR:
                    t.set(x, level, z, "minecraft:spruce_leaves", LEAVES)
    t.set(2, 8, 4, v.SPRUCE_LOG, {"axis": "x"})
    t.set(2, 7, 4, *v.HANGING_LANTERN)
    # The tree keeps its wood in each biome variant: a desert has no trunk of sandstone.
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if name == v.SPRUCE_LOG and pos[0] <= 2 and pos[2] <= 6
                   and pos[1] > 0)
    # The garden: mushrooms and flowers on the 2 sides of the path, a cauldron on a fire.
    for x, z, plant in ((0, 1, "red_mushroom"), (2, 2, "brown_mushroom"), (3, 3, "fern"), (6, 4, "allium"),
                        (7, 5, "fern"), (8, 4, "red_mushroom"), (8, 2, "cornflower"), (3, 5, "lily_of_the_valley")):
        t.set(x, 0, z, *v.HERB_SOIL)
        t.set(x, 1, z, f"minecraft:{plant}")
    t.set(7, 1, 2, *v.WATER_CAULDRON)
    kit.jigsaw_door(t, 5, 7)
    v.drying_herbs(t, [(x, 3, 6) for x in (3, 7) if t.get(x, 4, 6) not in (None, kit.AIR)])
    for x, side in ((3, "west"), (7, "east")):
        v.window(t, x, 2, 9, side)
    v.window(t, 5, 6, 12, "south")
    # Inside.
    kit.beds(t, (4, 10, "south"), (6, 10, "south"))
    brewing(t, 4, 8)
    kit.barrel(t, 6, 8)
    kit.chest(t, 6, 9, "west")
    kit.lamp(t, 5, 10, 3, 3)
    herb_sign(t, 7)
    return t


def roof_garden():
    """The house with a garden on its roof (Sunreach, 9 x 9): a white house with green bands. Beds of herbs and a green
    pergola with leaves are on the flat roof, and leaves hang over the parapet."""
    t = v.open_ground(9, 13, 9, ground=("minecraft:smooth_sandstone", None))
    white, green = "minecraft:calcite", "minecraft:green_terracotta"
    kit.flat_house(t, 0, 2, 8, 8, 4, white, white, base=green, band=green, roof="minecraft:smooth_sandstone")
    kit.parapet(t, 0, 2, 8, 8, 6, "wall", white)
    for x in range(1, 8):
        for z in (3, 7):
            if x != 4:
                t.set(x, 6, z, "minecraft:moss_block")
                t.set(x, 7, z, v.HERBS[(x + z) % len(v.HERBS)])
    # The pergola over the middle of the roof.
    for x in (1, 7):
        for z in (4, 6):
            for y in (6, 7, 8):
                t.set(x, y, z, "minecraft:warped_fence")
    for x in range(0, 9):
        for z in (4, 6):
            t.set(x, 9, z, "minecraft:stripped_warped_stem", {"axis": "x"})
        if x % 2:
            t.set(x, 9, 5, "minecraft:flowering_azalea_leaves", LEAVES)
    for x, z in ((0, 4), (1, 4), (2, 4), (5, 4), (6, 4), (3, 6), (4, 6), (8, 6)):
        t.set(x, 10, z, "minecraft:flowering_azalea_leaves" if x % 2 else "minecraft:azalea_leaves", LEAVES)
    for x, z in ((3, 4), (5, 6)):
        t.set(x, 8, z, *v.HANGING_LANTERN)
    # Leaves over the front parapet.
    for x in (0, 1, 7, 8):
        t.set(x, 5, 1, "minecraft:flowering_azalea_leaves", LEAVES)
        if x in (0, 8):
            t.set(x, 4, 1, "minecraft:azalea_leaves", LEAVES)
    kit.jigsaw_door(t, 4, 2, "warped", path="minecraft:cut_sandstone")
    for x in (2, 6):
        v.window(t, x, 2, 2, "north")
        t.set(x, 1, 1, "minecraft:potted_fern" if x == 2 else "minecraft:potted_allium")
    for x, side in ((0, "west"), (8, "east")):
        v.window(t, x, 2, 5, side)
    for x in (2, 6):
        v.window(t, x, 3, 8, "south")
    # Inside.
    kit.beds(t, (3, 6, "south"), (6, 6, "south"))
    brewing(t, 7, 3)
    t.set(7, 1, 4, *v.WATER_CAULDRON)
    kit.barrel(t, 1, 3)
    kit.chest(t, 2, 3, "south")
    kit.lamp(t, 4, 5, 3)
    herb_sign(t, 7)
    return t


for _culture, _build in (("valeholm", tree_house), ("sunreach", roof_garden)):
    v.CATALOGUE[f"herbalist_{_build.__name__}"] = kit.trade("herbalist", _build, "forager", _culture)
