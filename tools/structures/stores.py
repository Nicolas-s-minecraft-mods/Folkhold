"""The merchant warehouses of Ashmark and Valeholm. An import registers them in the CATALOGUE of village.py.

Each warehouse is higher than the homes near it. Its gable looks at the street, with one loading door on each floor and a
hoist with a load at the top."""
import random

import village as v
from trades import kit

SPRUCE = "minecraft:spruce_planks"


def loading_door(t, x, y, z, wood, hatch=None):
    """A loading door of 2 blocks in the wall at (x, y, z): boards between 2 open shutters on the street side."""
    for k in (0, 1):
        t.set(x, y + k, z, hatch or f"minecraft:{wood}_planks")
        for side, out in ((-1, "north"), (1, "north")):
            if t.get(x + side, y + k, z - 1) in (None, kit.AIR):
                t.set(x + side, y + k, z - 1, *v.trapdoor(wood, out, is_open=True))


def goods(t, y, places):
    """The goods of a floor: each place is (x, z, kind) with the kind barrel, hay, sack or crate."""
    for x, z, kind in places:
        if kind == "barrel":
            kit.barrel(t, x, z, y)
        elif kind == "hay":
            t.set(x, y, z, "minecraft:hay_block", v.LOG_Y)
        else:
            t.set(x, y, z, "minecraft:white_wool" if kind == "sack" else "minecraft:composter")


def stepped_store():
    """The stepped store (Ashmark, 9 x 9): 3 floors of red bricks with pale bands under a gable that goes up in steps. A
    loading door opens on each floor, and a hoist holds a bale under the top of the gable."""
    t = v.open_ground(9, 20, 9)
    brick, pale, base = "minecraft:bricks", v.OCHRE, "minecraft:polished_andesite"
    v.floor_fill(t, 0, 0, 8, 1, 0, "minecraft:stone_bricks")
    v.floor_fill(t, 1, 2, 7, 8, 0, SPRUCE)
    v.walls(t, 1, 2, 7, 8, 1, 11, lambda x, y, z, corner: base if y == 1 else pale if y in (4, 8, 11) or corner and y % 2
            else brick)
    for y in (4, 8):
        v.floor_fill(t, 2, 3, 6, 7, y, SPRUCE)
    v.gable_roof(t, 0, 8, 3, 7, 11, v.ROOF_TILES)
    # The gables in steps, 1 layer over the roof.
    for z in (2, 8):
        for x in range(1, 8):
            high = 12 + min(x - 1, 7 - x)
            for y in range(12, high + 1):
                t.set(x, y, z, brick)
            t.set(x, high + 1, z, *v.slab("minecraft:smooth_sandstone_slab"))
            t.set(x, high, z, pale)
        t.set(4, 13, z, "minecraft:glass_pane")
    t.set(4, 16, 2, pale)
    t.set(4, 17, 2, *v.slab("minecraft:smooth_sandstone_slab"))
    # The front: the wide door, the loading doors and the hoist.
    kit.jigsaw_door(t, 4, 2, "dark_oak", path="minecraft:stone_bricks")
    for y in (5, 9):
        loading_door(t, 4, y, 2, "dark_oak")
    v.hoist(t, 4, 15, 2, drop=3)
    for x in (2, 6):
        v.window(t, x, 2, 2, "north")
        for y in (6, 9):
            v.window(t, x, y, 2, "north")
    for z in (4, 6):
        for x, out in ((1, "west"), (7, "east")):
            v.window(t, x, 6, z, out)
            v.window(t, x, 9, z, out)
    v.building_sign(t, 7, 1, 0, v.STOREHOUSE)
    kit.barrel(t, 1, 1)
    kit.barrel(t, 1, 1, 2)
    kit.barrel(t, 2, 1)
    t.set(6, 1, 1, "minecraft:hay_block", v.LOG_Y)
    # Inside: the stairs along the 2 side walls, and the goods.
    v.stair_run(t, 2, 1, 7, "north", 4)
    v.stair_run(t, 6, 5, 3, "south", 4)
    goods(t, 1, ((6, 3, "barrel"), (6, 4, "barrel"), (6, 6, "sack"), (6, 7, "hay"), (4, 7, "crate")))
    goods(t, 5, ((4, 7, "barrel"), (3, 7, "barrel"), (5, 7, "hay")))
    goods(t, 9, ((2, 3, "sack"), (2, 4, "sack"), (2, 6, "hay"), (3, 3, "barrel")))
    kit.lamp(t, 4, 5, 2)
    kit.lamp(t, 4, 5, 6)
    kit.lamp(t, 4, 5, 10, 2)
    return t


def quay_store():
    """The quay store (Valeholm, 9 x 17): a high and narrow house of red boards with white edges on a base of stone. Its steep
    gable looks at the street, with the loading doors one over the other. A covered walk goes along the front."""
    rng = random.Random(1356)
    t = v.open_ground(9, 24, 17)
    red, log = "minecraft:mangrove_planks", v.DARK_LOG
    look = kit.Look("minecraft:cobblestone", red, log, kit.DARK_ROOF, kit.BIRCH_ROOF, gable=red)
    v.floor_fill(t, 0, 0, 8, 2, 0, lambda p: v.rubble(rng))
    ridge = kit.house(t, look, 1, 3, 7, 15, 8, rise=2, posts=((1, 7), (7, 7), (1, 11), (7, 11)))
    for x, z in v.ring(1, 3, 7, 15):
        if x not in (1, 7) or z not in (3, 7, 11, 15):
            t.set(x, 2, z, v.rubble(rng))
            t.set(x, 5, z, log, {"axis": "x" if z in (3, 15) else "z"})
    v.floor_fill(t, 2, 4, 6, 14, 5, SPRUCE)
    v.floor_fill(t, 2, 4, 6, 14, 9, SPRUCE)
    kit.horns(t, 4, ridge, 2, "birch")
    kit.horns(t, 4, ridge, 16, "birch")
    # The covered walk at the street.
    for x in (1, 7):
        v.log_post(t, x, 1, 1, 3, log)
    for x in range(0, 9):
        t.set(x, 4, 1, *v.slab("minecraft:dark_oak_slab"))
        t.set(x, 4, 2, "minecraft:dark_oak_stairs", v.stairs("south"))
    kit.jigsaw_door(t, 4, 3, "mangrove", path="minecraft:cobblestone")
    loading_door(t, 4, 6, 3, "birch")
    loading_door(t, 4, 10, 3, "birch")
    v.hoist(t, 4, 14, 3, drop=2, load=("minecraft:white_wool", None))
    for y in range(12, ridge - 1):
        if y != 14:
            t.set(4, y, 3, log, v.LOG_Y)
    for x in (2, 6):
        v.window(t, x, 7, 3, "north")
        v.window(t, x, 7, 15, "south")
    v.window(t, 4, 11, 15, "south", height=2)
    for z in (5, 9, 13):
        for x, out in ((1, "west"), (7, "east")):
            v.window(t, x, 3, z, out)
            v.window(t, x, 7, z, out)
    v.building_sign(t, 7, 1, 0, v.STOREHOUSE)
    for x, z, y in ((1, 2, 1), (2, 2, 1), (1, 2, 2), (2, 2, 2)):
        kit.barrel(t, x, z, y)
    for x, z, y in ((6, 2, 1), (7, 2, 1), (7, 2, 2), (8, 2, 1)):
        t.set(x, y, z, "minecraft:hay_block", v.LOG_Y)
    t.set(8, 1, 1, "minecraft:white_wool")
    # Inside: the 2 stairs and the goods. The upper stair stands under the high part of the roof.
    v.stair_run(t, 2, 1, 12, "north", 5)
    v.stair_run(t, 5, 6, 6, "south", 4)
    goods(t, 1, ((6, 5, "barrel"), (6, 6, "barrel"), (6, 8, "sack"), (6, 9, "sack"), (6, 11, "hay"), (6, 12, "hay"),
                 (6, 14, "crate"), (4, 14, "barrel"), (3, 14, "barrel")))
    goods(t, 6, ((6, 12, "hay"), (6, 13, "hay"), (6, 14, "sack"), (4, 14, "barrel"), (3, 14, "barrel")))
    goods(t, 10, ((3, 5, "sack"), (3, 7, "barrel"), (3, 12, "hay"), (5, 13, "barrel")))
    for z in (5, 9, 13):
        kit.lamp(t, 4, z, 2)
        kit.lamp(t, 4, z, 7)
        kit.lamp(t, 4, z, 11, 2)
    return t


v.CATALOGUE["granary_stepped_store"] = v.CataloguePiece("granary", lambda: kit.finish(stepped_store()), {"houses": 1},
                                                        type="storehouse")
v.CATALOGUE["granary_quay_store"] = v.CataloguePiece("granary", lambda: kit.finish(quay_store()), {"houses": 1},
                                                     ("valeholm",), "valeholm", type="storehouse")
