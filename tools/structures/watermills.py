"""The watermills of the 3 cultures, for a village next to water. An import registers them in the CATALOGUE of village.py.

A mill race goes along the east side of each house, in a channel of stone: the wheel turns in the race of its own plot, and
the shape of the bank does not matter. Each mill is the home of its miller. The rows of the village plan place a watermill near the water."""
import dataclasses
import math
import random

import village as v
from landmarks import AIR, PLAIN, QUARTZ, RED_SAND, SEA, landmark
from trades import kit

COBBLE = "minecraft:cobblestone"
SPRUCE = "minecraft:spruce_planks"
WATER = "minecraft:water"
MILLER = "miller"


def mill(build, culture, pools=None):
    """The catalogue entry of a mill: the home and the job post of a miller. The rows of the village plan place it (see
    village_buildings.json)."""
    return dataclasses.replace(landmark("mill", build, culture, pools), type=None)


def race(t, x0, x1, z0, z1, edge, y=0):
    """A channel of water of 1 block, with its edge on the 4 sides of the box, and 2 lanterns on the outer edge."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            rim = x in (x0, x1) or z in (z0, z1)
            t.set(x, y, z, edge((x, y, z)) if rim and callable(edge) else edge if rim else WATER)
    for z in (z0 + 2, z1 - 2):
        t.set(x1, y + 1, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})


def wheel(t, x, y, z, radius, rim, spoke, paddle):
    """A wheel that turns around an axle along x: a rim of planks, 8 spokes, and paddles out of the rim. The lowest paddles
    go into the water."""
    for dy in range(-radius, radius + 1):
        for dz in range(-radius, radius + 1):
            far = math.hypot(dy, dz)
            pos = (x, y + dy, z + dz)
            if radius - 1.45 < far <= radius - 0.45:
                t.set(*pos, rim)
            elif far < 1:
                t.set(*pos, spoke, {"axis": "x"})
            elif far <= radius - 1.45 and (0 in (dy, dz) or abs(dy) == abs(dz)):
                t.set(*pos, spoke, {"axis": "z" if dy == 0 else "y"})
            elif far <= radius + 0.3 and (dy + dz) % 2 == 0:
                t.set(*pos, paddle)


def gears(t, x, z, wood):
    """The mill in the house: the millstones on a base, the shaft that turns them, and the flour at their side."""
    t.set(x, 1, z, "minecraft:polished_andesite")
    t.set(x, 2, z, *v.slab("minecraft:smooth_stone_slab"))
    for dx, dz, facing in ((-1, 0, "east"), (0, -1, "south"), (0, 1, "north")):
        t.set(x + dx, 1, z + dz, "minecraft:smooth_stone_slab", {"type": "bottom", "waterlogged": "false"})
    t.set(x, 3, z, f"minecraft:{wood}_fence")


def goods(t, places):
    """The goods of the mill: each place is (x, y, z, kind) with the kind barrel, hay or sack."""
    for x, y, z, kind in places:
        if kind == "barrel":
            kit.barrel(t, x, z, y)
        else:
            t.set(x, y, z, "minecraft:hay_block" if kind == "hay" else "minecraft:white_wool", v.LOG_Y if kind == "hay" else None)


def timber_watermill():
    """The timber watermill (Ashmark, 13 x 17): a house of rubble and timber with a red roof, and a large wheel of oak in the
    race on its east side. A hoist lifts the sacks to the loft over the door."""
    rng = random.Random(1337)
    t = v.open_ground(13, 18, 17)
    t_look = kit.Look(COBBLE, v.DAUB, v.SPRUCE_LOG, v.TILE_ROOF, None, gable=v.DAUB)
    race(t, 9, 12, 2, 16, lambda p: v.rubble(rng))
    ridge = kit.house(t, t_look, 1, 4, 8, 15, 8, rise=1, posts=((4, 4), (5, 15), (1, 8), (1, 12), (8, 12)))
    for x, z in v.ring(1, 4, 8, 15):
        for y in (1, 2, 3):
            t.set(x, y, z, v.rubble(rng))
        t.set(x, 4, z, v.SPRUCE_LOG, {"axis": "x" if z in (4, 15) else "z"})
    v.floor_fill(t, 2, 5, 7, 14, 4, SPRUCE)
    wheel(t, 10, 5, 9, 5, "minecraft:oak_planks", "minecraft:stripped_oak_log", "minecraft:dark_oak_planks")
    t.set(9, 5, 9, "minecraft:stripped_oak_log", {"axis": "x"})
    for y in (1, 2, 3, 4):
        t.set(12, y, 9, v.rubble(rng))
    for x in (11, 12):
        t.set(x, 5, 9, "minecraft:stripped_oak_log", {"axis": "x"})
    kit.jigsaw_door(t, 6, 4, "spruce", path="minecraft:gravel")
    v.hoist(t, 4, ridge - 2, 4, drop=2)
    for x in (2, 6):
        v.window(t, x, 6, 4, "north")
        v.window(t, x + 1, 6, 15, "south")
    v.window(t, 3, 2, 4, "north")
    for z in (6, 10, 14):
        v.window(t, 1, 6, z, "west")
        v.window(t, 1, 2, z, "west")
    v.window(t, 8, 6, 14, "east")
    v.job_sign(t, 8, 1, 1, MILLER)
    goods(t, ((1, 1, 3, "barrel"), (2, 1, 3, "barrel"), (1, 2, 3, "sack"), (1, 1, 2, "hay")))
    gears(t, 6, 9, "spruce")
    v.stair_run(t, 2, 1, 12, "north", 4)
    goods(t, ((7, 1, 13, "barrel"), (7, 1, 14, "sack"), (6, 1, 14, "sack"), (5, 1, 14, "sack"), (7, 2, 14, "sack"),
              (7, 5, 14, "hay"), (6, 5, 14, "hay"), (7, 5, 13, "hay"), (7, 5, 6, "sack"), (7, 5, 7, "sack")))
    kit.beds(t, (3, 13, "south"), (5, 13, "south"), y=5)
    for z in (6, 12):
        kit.lamp(t, 4, z, 2)
        kit.lamp(t, 4, z, 6, 1)
    return t


def turf_watermill():
    """The turf watermill (Valeholm, 13 x 17): a long house of dark logs under a high roof of straw, with crossed boards on its
    gables. A large wheel of spruce turns in the race."""
    rng = random.Random(1338)
    t = v.open_ground(13, 20, 17)
    log = v.DARK_LOG
    look = kit.Look(COBBLE, v.SPRUCE_LOG, log, kit.THATCH, kit.DARK_ROOF, logs=True, gable=SPRUCE)
    race(t, 9, 12, 2, 16, lambda p: v.rubble(rng))
    ridge = kit.house(t, look, 2, 4, 8, 15, 5, rise=2, posts=((2, 9), (8, 12)))
    kit.horns(t, 5, ridge, 3, "mangrove")
    kit.horns(t, 5, ridge, 16, "mangrove")
    wheel(t, 10, 5, 9, 5, SPRUCE, "minecraft:stripped_spruce_log", "minecraft:dark_oak_planks")
    t.set(9, 5, 9, "minecraft:stripped_spruce_log", {"axis": "x"})
    for y in (1, 2, 3, 4):
        t.set(12, y, 9, log, v.LOG_Y)
    for x in (11, 12):
        t.set(x, 5, 9, "minecraft:stripped_spruce_log", {"axis": "x"})
    kit.jigsaw_door(t, 6, 4, "mangrove", path="minecraft:gravel")
    v.hoist(t, 5, ridge - 4, 4, drop=2)
    for z in (6, 11, 13):
        v.window(t, 2, 3, z, "west")
    v.window(t, 3, 3, 4, "north")
    v.window(t, 5, 3, 15, "south", height=2)
    v.window(t, 5, 8, 15, "south", height=2)
    v.job_sign(t, 8, 1, 1, MILLER)
    goods(t, ((1, 1, 3, "barrel"), (2, 1, 3, "barrel"), (3, 1, 3, "sack"), (2, 2, 3, "sack")))
    gears(t, 6, 9, "spruce")
    goods(t, ((3, 1, 14, "sack"), (4, 1, 14, "barrel"), (3, 2, 14, "sack"), (7, 1, 14, "hay"), (7, 2, 14, "hay"),
              (6, 1, 14, "hay"), (3, 1, 12, "sack"), (3, 1, 13, "sack")))
    kit.beds(t, (3, 6, "south"), (3, 9, "south"))
    for z in (7, 12):
        v.log_beam(t, 3, z, 7, z, 5, log)
        kit.lamp(t, 5, z, 3)
    return t


def noria_mill():
    """The noria (Sunreach, 13 x 17): a very high wheel lifts the water of the race to an aqueduct on white arches. The mill is
    a house of red sandstone with merlons and a striped awning."""
    t = v.open_ground(13, 18, 17)
    v.floor_fill(t, 0, 0, 12, 3, 0, PLAIN)
    race(t, 9, 12, 2, 16, "minecraft:cut_sandstone")
    kit.flat_house(t, 1, 5, 7, 15, 5, RED_SAND, QUARTZ, base="minecraft:cut_red_sandstone", band=QUARTZ, roof=PLAIN)
    kit.parapet(t, 1, 5, 7, 15, 7, "merlons", QUARTZ)
    wheel(t, 10, 6, 8, 6, "minecraft:acacia_planks", "minecraft:stripped_acacia_log", "minecraft:dark_oak_planks")
    # The 2 piers of the axle.
    for x in (9, 11):
        for y in range(1, 7):
            for z in (7, 8, 9) if y < 4 else (8,):
                t.set(x, y, z, QUARTZ if y < 6 else SEA)
    # The aqueduct: a channel on arches, from the top of the wheel to the back of the plot.
    for z in range(10, 17):
        pier = z in (12, 16)
        for x in (10, 11, 12):
            for y in range(1, 10) if pier else (9,):
                if x != 11 or y > 7:
                    t.set(x, y, z, QUARTZ)
            t.set(x, 10, z, SEA if x != 11 else PLAIN)
            t.set(x, 11, z, WATER if x == 11 and z not in (10, 16) else QUARTZ)
    kit.jigsaw_door(t, 6, 5, "jungle", path=PLAIN)
    kit.awning(t, range(4, 8), 3, 4, ("orange", "white"))
    for z in (7, 10, 13):
        v.window(t, 1, 3, z, "west")
    v.window(t, 3, 3, 5, "north")
    v.window(t, 4, 3, 15, "south")
    v.job_sign(t, 8, 1, 1, MILLER)
    goods(t, ((1, 1, 4, "barrel"), (2, 1, 4, "barrel"), (1, 1, 3, "sack"), (1, 2, 4, "sack")))
    gears(t, 5, 10, "acacia")
    goods(t, ((2, 1, 14, "sack"), (3, 1, 14, "barrel"), (2, 2, 14, "sack"), (6, 1, 14, "hay"), (6, 2, 14, "hay"),
              (2, 1, 13, "sack")))
    kit.beds(t, (2, 7, "south"), (2, 10, "south"))
    for z in (7, 12):
        kit.lamp(t, 4, z, 3)
    return t


v.CATALOGUE["timber_watermill"] = mill(timber_watermill, v.BASE_CULTURE)
v.CATALOGUE["turf_watermill"] = mill(turf_watermill, "valeholm")
v.CATALOGUE["noria_mill"] = mill(noria_mill, "sunreach")
