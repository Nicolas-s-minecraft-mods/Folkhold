"""The houses of the jobs of the rock and the fire: the miner, the digger and the smelters.

The object of each job stands at the street: the headframe over the shaft or the mouth of the mine, the bays of sand and
clay, and the furnaces with their chimneys.
"""
import functools
import random

import village as v
from trades import kit

MINER = ("miner", "minecraft:iron_pickaxe")
DIGGER = ("digger", "minecraft:iron_shovel")
ROCK = ("minecraft:stone", "minecraft:stone", "minecraft:andesite", "minecraft:cobblestone", "minecraft:tuff")
ORES = ("minecraft:coal_ore", "minecraft:iron_ore", "minecraft:copper_ore")


def shaft(t, x0, z0, x1, z1):
    """The mouth of a shaft: a dark floor with a low wall of cobblestone round it, open on the side of the track."""
    for x, z in v.ring(x0 - 1, z0 - 1, x1 + 1, z1 + 1):
        t.set(x, 0, z, "minecraft:cobblestone")
        t.set(x, 1, z, "minecraft:cobblestone_slab", {"type": "bottom", "waterlogged": "false"})
    v.floor_fill(t, x0, z0, x1, z1, 0, "minecraft:black_concrete")


def ore_heaps(t, *cells):
    """Heaps of ore: each cell is (x, z, height, ore)."""
    kit.materials(t, [(x, z, height, f"minecraft:{ore}") for x, z, height, ore in cells])


def mine_head():
    """The mine head (Ashmark, 9 x 9): a timber headframe stands over the shaft at the street, higher than the house.
    The chain of the winch carries a barrel of ore. The house of the miner is behind it, with a base of
    cobblestone."""
    rng = random.Random(2201)
    look = kit.Look("minecraft:cobblestone", v.OCHRE, v.DARK_STRIPPED, kit.DARK_ROOF, kit.SPRUCE_ROOF)
    t = v.open_ground(9, 13, 9)
    v.floor_fill(t, 0, 0, 8, 4, 0, lambda p: rng.choice(("minecraft:gravel", "minecraft:coarse_dirt",
                                                        "minecraft:cobblestone")))
    kit.house(t, look, 1, 5, 7, 8, 4, along="x", rise=2, out=(1, 0), posts=((3, 5),))
    kit.jigsaw_door(t, 5, 5)
    v.window(t, 6, 2, 5, "north")
    v.window(t, 2, 2, 5, "north")
    v.window(t, 4, 2, 8, "south")
    # The headframe over the shaft: x 0..3, z 1..4.
    shaft(t, 1, 2, 2, 3)
    for x in (0, 3):
        for z in (1, 4):
            v.log_post(t, x, z, 1, 8, v.SPRUCE_LOG)
    for y in (5, 8):
        for x in (1, 2):
            for z in (1, 4):
                t.set(x, y, z, v.STRIPPED, {"axis": "x"})
        for z in (2, 3):
            for x in (0, 3):
                t.set(x, y, z, v.STRIPPED, {"axis": "z"})
    for x in (1, 2):
        t.set(x, 7, 1, "minecraft:spruce_stairs", v.stairs("west" if x == 1 else "east", "top"))
        t.set(x, 8, 2, v.STRIPPED, {"axis": "x"})
    kit.chain(t, 1, 2, 4, 7)
    t.set(1, 3, 2, "minecraft:barrel", {"facing": "up", "open": "false"})
    v.steep_hip_roof(t, 0, 3, 1, 4, 9, kit.DARK_ROOF, rise=1)
    kit.lamp(t, 2, 3, 6)
    # The track from the shaft, and the ore.
    kit.rails(t, 4, 1, 3)
    ore_heaps(t, (8, 2, 1, "coal_ore"), (8, 3, 2, "iron_ore"), (7, 3, 1, "copper_ore"),
              (7, 2, 1, "cobblestone"))
    kit.barrel(t, 8, 4)
    # Inside: 2 beds on the back wall, the bench of the tools between them.
    kit.beds(t, (3, 7, "west"), (5, 7, "east"))
    t.set(4, 1, 7, "minecraft:smithing_table")
    kit.lamp(t, 4, 6, 3, 1)
    v.job_sign_on(t, 7, 1, 0, *MINER)
    return t


def rock_mound(t, rng, heights):
    """A mound of rock with ores in it and moss on it. heights gives the height of each position (x, z)."""
    for (x, z), height in heights.items():
        for y in range(0, height + 1):
            ore = rng.random() < 0.12 and 0 < y < height
            t.set(x, y, z, rng.choice(ORES if ore else ROCK))
        if height > 1 and rng.random() < 0.6:
            t.set(x, height, z, "minecraft:moss_block")


def adit():
    """The adit (Valeholm, 9 x 17): a rock with moss at the street, and the mouth of the mine in it, between timbers.
    The track comes out of the dark to the street. A steep house of stone and logs stands behind the rock."""
    rng = random.Random(2202)
    look = kit.Look("minecraft:cobblestone", v.STRIPPED, v.SPRUCE_LOG, kit.DARK_ROOF, kit.SPRUCE_ROOF, logs=True)
    t = v.open_ground(9, 15, 17)
    v.floor_fill(t, 0, 0, 8, 8, 0, lambda p: rng.choice(("minecraft:gravel", "minecraft:coarse_dirt",
                                                        "minecraft:podzol")))
    shape = {(x, z): 6 - abs(x - 2) - max(0, 4 - z) - max(0, z - 6) + rng.randint(-1, 0)
             for x in range(0, 6) for z in range(2, 9)}
    rock_mound(t, rng, {pos: h for pos, h in shape.items() if h > 0})
    # The mouth: a gallery of 3 rows between timbers, with a dark end.
    for z in range(1, 6):
        for y in (1, 2):
            t.set(2, y, z, kit.AIR)
        t.set(2, 0, z, "minecraft:gravel")
    for z in (2, 4):
        for x in (1, 3):
            v.log_post(t, x, z, 1, 2, v.SPRUCE_LOG)
        for x in (1, 2, 3):
            t.set(x, 3, z, v.SPRUCE_LOG, {"axis": "x"})
    for y in (1, 2):
        t.set(2, y, 5, "minecraft:coal_ore")
    t.set(2, 3, 3, "minecraft:stone")
    t.set(2, 2, 3, *v.HANGING_LANTERN)
    kit.rails(t, 2, 1, 4)
    t.set(2, 4, 2, "minecraft:stone")
    t.set(1, 3, 1, *v.wall_torch("north"))
    t.set(3, 3, 1, *v.wall_torch("north"))
    ore_heaps(t, (8, 2, 1, "iron_ore"), (8, 3, 2, "coal_ore"), (8, 4, 2, "copper_ore"), (7, 3, 1, "cobblestone"),
              (8, 5, 1, "coal_block"))
    # The house.
    kit.house(t, look, 1, 10, 7, 15, 4, rise=2, posts=((4, 15),))
    for x, z in v.ring(1, 10, 7, 15):
        if t.get(x, 2, z) == look.wall:
            t.set(x, 2, z, look.base)
    kit.horns(t, 4, 12, 9)
    kit.jigsaw_door(t, 6, 10)
    v.window(t, 4, 6, 10, "north", height=2)
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 13, side)
    v.stack(t, 1, 12, 1, 12, 1, 11, "minecraft:cobblestone")
    kit.beds(t, (2, 13, "south"), (4, 13, "south"))
    t.set(6, 1, 14, "minecraft:smithing_table")
    kit.barrel(t, 6, 13)
    t.set(2, 1, 12, "minecraft:furnace", {"facing": "east", "lit": "false"})
    kit.chest(t, 2, 11, "south")
    kit.lamp(t, 4, 12, 3, 3)
    v.job_sign_on(t, 5, 1, 0, *MINER)
    return t


def winch_tower():
    """The winch tower (Sunreach, 9 x 13): 4 piers of mud bricks carry a white dome over the shaft, and the winch hangs
    in the open arches. The house behind has a flat roof with a low edge."""
    rng = random.Random(2203)
    t = v.open_ground(9, 13, 13, ground=("minecraft:coarse_dirt", None))
    v.floor_fill(t, 0, 0, 8, 4, 0, lambda p: rng.choice(("minecraft:gravel", "minecraft:coarse_dirt",
                                                        "minecraft:sandstone")))
    kit.flat_house(t, 1, 6, 7, 12, 4, "minecraft:packed_mud", "minecraft:mud_bricks", base="minecraft:mud_bricks",
                   band="minecraft:smooth_sandstone", roof="minecraft:packed_mud")
    kit.parapet(t, 1, 6, 7, 12, 6, "edge", "minecraft:smooth_sandstone_slab")
    shaft(t, 1, 2, 3, 4)
    for x in (0, 4):
        for z in (1, 5):
            for y in range(1, 7):
                t.set(x, y, z, "minecraft:mud_bricks")
    for x, z in v.ring(0, 1, 4, 5):
        t.set(x, 6, z, "minecraft:smooth_sandstone")
        if t.get(x, 5, z) == kit.AIR and (x in (1, 3) or z in (2, 4)):
            side = ("west" if x == 1 else "east") if z in (1, 5) else "north" if z == 2 else "south"
            t.set(x, 5, z, "minecraft:mud_brick_stairs", v.stairs(side, "top"))
    v.dome(t, {(x, z) for x in range(0, 5) for z in range(1, 6)} - {(0, 1), (4, 1), (0, 5), (4, 5)}, 7,
           "minecraft:calcite", rises=(1, 1), cap="minecraft:calcite")
    # The top of the dome is flat: a builder in the shaft does not reach a block above it.
    t.set(2, 9, 3, kit.AIR)
    t.set(2, 8, 3, "minecraft:calcite")
    for x in range(1, 4):
        t.set(x, 6, 3, v.STRIPPED, {"axis": "x"})
    kit.chain(t, 2, 3, 4, 5)
    t.set(2, 3, 3, "minecraft:coal_ore")
    kit.jigsaw_door(t, 5, 6, "acacia")
    v.window(t, 2, 3, 6, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 9, side)
    kit.awning(t, (5, 6), 3, 5, ("orange", "white"))
    kit.rails(t, 6, 0, 3)
    ore_heaps(t, (8, 1, 1, "coal_ore"), (8, 2, 2, "iron_ore"), (8, 3, 2, "copper_ore"), (8, 4, 1, "coal_block"))
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    t.set(4, 1, 11, "minecraft:smithing_table")
    kit.barrel(t, 2, 7)
    kit.chest(t, 6, 8, "west")
    kit.lamp(t, 4, 9, 3)
    v.job_sign_on(t, 7, 1, 0, *MINER)
    return t


def bays(t, cells, walls, wood="spruce"):
    """The bays of the digger: heaps of sand, gravel, clay and dirt between low walls of logs."""
    kit.materials(t, [(x, z, height, f"minecraft:{block}") for x, z, height, block in cells])
    for x, z0, z1 in walls:
        for z in range(z0, z1 + 1):
            for y in (1, 2) if z == z1 else (1,):
                t.set(x, y, z, f"minecraft:{wood}_log", {"axis": "z"})


def bay_yard():
    """The yard of the bays (Ashmark, 9 x 9): 2 bays with heaps of sand, clay and gravel at the street, and a small
    house of ochre daub with a thick roof of straw behind them."""
    look = kit.Look("minecraft:cobblestone", v.OCHRE, v.OAK_STRIPPED, kit.SPRUCE_ROOF)
    rng = random.Random(2204)
    t = v.open_ground(9, 12, 9)
    v.floor_fill(t, 0, 0, 8, 3, 0, lambda p: rng.choice(("minecraft:coarse_dirt", "minecraft:dirt_path")))
    v.floor_fill(t, 1, 4, 7, 8, 0, lambda p: look.base if p[0] in (1, 7) or p[1] in (4, 8) else look.floor)
    v.walls(t, 1, 4, 7, 8, 1, 3, lambda x, y, z, corner: (look.post, v.LOG_Y) if corner or x == 4 and z == 8
            else look.base if y == 1 else look.wall)
    kit.thatch(t, 0, 8, 3, 8, 3)
    for z in (4, 8):
        v.gable_wall(t, 0, 8, z, 3, 1, lambda p: (look.post, v.LOG_Y) if p[0] in (2, 6) else (look.wall, None))
    kit.jigsaw_door(t, 4, 4, "oak")
    for x in (2, 6):
        v.window(t, x, 2, 4, "north")
    v.window(t, 4, 5, 4, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 6, side)
    bays(t, ((0, 1, 1, "sand"), (0, 2, 2, "sand"), (1, 1, 1, "sand"), (1, 2, 1, "sand"),
             (7, 1, 1, "clay"), (8, 1, 1, "gravel"), (7, 2, 2, "clay"), (8, 2, 2, "gravel")),
         ((2, 1, 2), (6, 1, 2)), "oak")
    for x in (0, 1, 7, 8):
        t.set(x, 1, 3, "minecraft:oak_planks" if x in (1, 7) else "minecraft:oak_log")
    # Inside: 2 beds on the back wall, and the cutter that makes the bricks.
    kit.beds(t, (2, 6, "south"), (6, 6, "south"))
    kit.cutter(t, 4, 7)
    kit.barrel(t, 2, 5)
    kit.chest(t, 6, 5, "west")
    kit.lamp(t, 4, 6, 3, 1)
    v.job_sign_on(t, 5, 1, 0, *DIGGER)
    return t


def turf_hall():
    """The turf hall (Valeholm, 9 x 17): the roof of turf comes down to the ground on the 2 sides, so the house looks
    like a hill with a door. In front of it, a boardwalk crosses the clay pit with its pools of water."""
    rng = random.Random(2205)
    t = v.open_ground(9, 11, 17)
    v.floor_fill(t, 1, 9, 7, 16, 0, "minecraft:spruce_planks")
    v.walls(t, 1, 9, 7, 16, 1, 1, lambda x, y, z, corner: "minecraft:cobblestone")
    top = v.turf_roof(t, rng, 0, 8, 8, 16, 1, plants=0.35)
    for x in range(1, 8):
        for z in (9, 16):
            for y in range(1, 8):
                if t.get(x, y, z) == kit.AIR and any(t.get(x, k, z) != kit.AIR for k in range(y, 9)):
                    t.set(x, y, z, *(("minecraft:cobblestone", None) if y == 1 or x in (2, 6) and y < 3
                                     else (v.STRIPPED, v.LOG_Y) if x in (3, 5) else ("minecraft:spruce_planks", None)))
    kit.horns(t, 4, top + 1, 8)
    t.set(4, top + 1, 8, "minecraft:spruce_planks")
    kit.jigsaw_door(t, 4, 9, path="minecraft:spruce_planks")
    v.window(t, 4, 4, 9, "north")
    v.stack(t, 6, 13, 6, 13, 1, 7, "minecraft:cobblestone")
    # The clay pit with the boardwalk, and the heaps.
    pit = ("minecraft:clay", "minecraft:clay", "minecraft:mud", "minecraft:coarse_dirt")
    v.floor_fill(t, 0, 1, 3, 6, 0, lambda p: rng.choice(pit))
    v.floor_fill(t, 5, 1, 8, 6, 0, lambda p: rng.choice(pit))
    for x, z in ((1, 3), (1, 4), (2, 4), (6, 2), (7, 2)):
        t.set(x, 0, z, *v.WATER_SLAB)
    bays(t, ((0, 5, 1, "sand"), (0, 6, 2, "sand"), (1, 6, 1, "sand"), (0, 7, 1, "sand"), (8, 4, 1, "clay"),
             (8, 5, 2, "clay"), (7, 5, 1, "clay"), (8, 6, 2, "gravel"), (8, 7, 1, "gravel")), ())
    for x, z in ((3, 1), (5, 1), (3, 5), (5, 5)):
        t.set(x, 1, z, "minecraft:spruce_fence")
    t.set(3, 2, 1, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Inside.
    kit.beds(t, (3, 14, "south"), (5, 14, "south"))
    kit.cutter(t, 2, 11, "east")
    kit.barrel(t, 2, 12)
    kit.chest(t, 6, 11, "west")
    t.set(6, 1, 12, "minecraft:furnace", {"facing": "west", "lit": "false"})
    kit.lamp(t, 4, 12, 2, 1)
    v.job_sign_on(t, 2, 1, 0, *DIGGER)
    return t


def pot_kiln():
    """The pot kiln (Sunreach, 9 x 13): a round kiln of mud bricks smokes at the street, with bays of clay and sand
    and rows of pots. The house behind is red, with a stepped edge on its flat roof."""
    t = v.open_ground(9, 12, 13, ground=("minecraft:packed_mud", None))
    kit.flat_house(t, 1, 6, 7, 12, 4, "minecraft:orange_terracotta", "minecraft:orange_terracotta",
                   base="minecraft:mud_bricks", band="minecraft:mud_bricks", roof="minecraft:mud_bricks")
    for x, height in zip(range(1, 8), (2, 1, 1, 0, 1, 1, 2)):
        for y in range(6, 6 + height):
            for z in (6, 12):
                t.set(x, y, z, "minecraft:orange_terracotta")
    kit.parapet(t, 1, 6, 7, 12, 6, "edge", "minecraft:mud_brick_slab",
                skip={(x, z) for x in (1, 2, 3, 5, 6, 7) for z in (6, 12)})
    v.oven_dome(t, v.disc(2, 3, 2.3), lambda p: "minecraft:mud_bricks" if p[1] % 2 else "minecraft:packed_mud",
                (2, 1, "north"), (2, 3), 7, rises=(2, 1))
    kit.jigsaw_door(t, 5, 6, "acacia", path="minecraft:mud_bricks")
    v.window(t, 3, 3, 6, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 9, side)
    bays(t, ((7, 3, 1, "clay"), (8, 3, 2, "clay"), (7, 5, 1, "sand"), (8, 5, 2, "sand"), (7, 1, 1, "gravel"),
             (8, 1, 1, "gravel")), ())
    for z in (2, 4):
        for x in (7, 8):
            t.set(x, 1, z, "minecraft:mud_brick_wall")
    for x, z in ((3, 5), (6, 5), (0, 1), (0, 5), (4, 1)):
        t.set(x, 1, z, "minecraft:decorated_pot", {"cracked": "false", "facing": "north", "waterlogged": "false"})
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.cutter(t, 4, 11)
    kit.barrel(t, 2, 7)
    kit.chest(t, 6, 7, "west")
    kit.lamp(t, 4, 9, 3)
    v.job_sign_on(t, 6, 1, 0, *DIGGER)
    return t


def ingots(t, x, z, plate, y=1):
    """A bench with ingots on it: a top slab with a weighted plate."""
    t.set(x, y, z, "minecraft:stone_brick_slab", {"type": "top", "waterlogged": "false"})
    t.set(x, y + 1, z, plate, {"power": "0"})


def furnace(t, x, z, facing, kind="blast_furnace", lit=True, y=1):
    t.set(x, y, z, f"minecraft:{kind}", {"facing": facing, "lit": str(lit).lower()})


def furnace_house(job):
    """The furnace house (Ashmark, 9 x 9): a tower of bricks with a fire at its foot and smoke on its top stands at the
    side of a narrow house. The smelter of iron has walls of bricks, the smelter of gold has walls of ochre daub."""
    icon, ores, plate = v.SMELTERS[job]
    gold = job == "gold_smelter"
    look = kit.Look("minecraft:stone_bricks", v.OCHRE if gold else "minecraft:bricks", v.DARK_STRIPPED,
                    kit.BRICK_ROOF if gold else kit.DARK_ROOF, kit.DARK_ROOF if gold else kit.SPRUCE_ROOF,
                    v.OCHRE if gold else v.DAUB, "minecraft:stone_bricks")
    t = v.open_ground(9, 15, 9)
    v.floor_fill(t, 0, 0, 8, 2, 0, lambda p: "minecraft:cobblestone" if (p[0] + p[1]) % 3 else "minecraft:gravel")
    kit.house(t, look, 3, 3, 7, 8, 4, rise=2, out=(1, 1), verge=(1, 0))
    # The tower: 3 x 3 up to the layer 6, 2 rings of stairs, and a chimney.
    stone = "minecraft:bricks" if gold else "minecraft:stone_bricks"
    for x in range(0, 3):
        for z in range(2, 5):
            for y in range(0, 7):
                t.set(x, y, z, stone if (x + y + z) % 5 else "minecraft:cobblestone")
    for x, z in v.ring(0, 2, 2, 4):
        if x == 1 or z == 3:
            side = "south" if z == 2 else "north" if z == 4 else "east" if x == 0 else "west"
            t.set(x, 7, z, f"{stone[:-1]}_stairs", v.stairs(side))
        else:
            t.set(x, 7, z, f"{stone[:-1]}_slab", {"type": "bottom", "waterlogged": "false"})
    v.stack(t, 1, 3, 1, 3, 7, 10, stone)
    furnace(t, 1, 2, "north")
    t.set(1, 2, 2, "minecraft:iron_bars")
    t.set(1, 3, 2, f"{stone[:-1]}_stairs", v.stairs("south", "top"))
    kit.jigsaw_door(t, 5, 3, "dark_oak")
    v.window(t, 5, 6, 3, "north")
    for x in (4, 6):
        v.window(t, x, 2, 3, "north")
    v.window(t, 7, 2, 6, "east")
    # The raw ore, the coal, the bench with the ingots and the water at the street.
    kit.materials(t, ((0, 1, 1, ores[0]), (2, 0, 1, "minecraft:coal_block"), (3, 1, 1, ores[1])))
    ingots(t, 7, 1, plate)
    t.set(8, 1, 1, *v.WATER_CAULDRON)
    # Inside.
    furnace(t, 4, 4, "east", lit=False)
    furnace(t, 6, 4, "west", "furnace", False)
    kit.beds(t, (4, 6, "south"), (6, 6, "south"))
    kit.barrel(t, 6, 5)
    kit.lamp(t, 5, 5, 3, 1)
    v.job_sign_on(t, 5, 1, 0, job, icon)
    return t


def furnace_mound(job):
    """The furnace mound (Valeholm, 9 x 17): a high stepped furnace of stone with moss on its steps, and a shed for the
    casts on its side. A house of stone and logs with a steep roof stands behind it."""
    icon, ores, plate = v.SMELTERS[job]
    gold = job == "gold_smelter"
    look = kit.Look("minecraft:cobblestone", v.DAUB if gold else v.STRIPPED, v.SPRUCE_LOG, kit.DARK_ROOF,
                    kit.SPRUCE_ROOF, logs=not gold)
    rng = random.Random(2208)
    t = v.open_ground(9, 15, 17)
    v.floor_fill(t, 0, 0, 8, 8, 0, lambda p: rng.choice(("minecraft:gravel", "minecraft:cobblestone",
                                                        "minecraft:coarse_dirt")))
    kinds = ("minecraft:cobblestone", "minecraft:stone_bricks", "minecraft:mossy_cobblestone")
    for ring, top in ((0, 3), (1, 6)):
        for x in range(ring, 5 - ring):
            for z in range(3 + ring, 8 - ring):
                for y in range(1, top + 1):
                    t.set(x, y, z, rng.choice(kinds))
                if t.get(x, top + 1, z) == kit.AIR and rng.random() < 0.4:
                    t.set(x, top + 1, z, "minecraft:moss_carpet")
    v.stack(t, 2, 5, 2, 5, 7, 10, "minecraft:cobblestone")
    furnace(t, 2, 3, "north")
    for x in (1, 3):
        t.set(x, 1, 2, "minecraft:cobblestone_wall")
        t.set(x, 2, 3, "minecraft:cobblestone_stairs", v.stairs("east" if x == 1 else "west", "top"))
    t.set(2, 2, 3, "minecraft:iron_bars")
    furnace(t, 4, 5, "east")
    # The shed of the casts on the east side of the furnace.
    for z in (3, 7):
        v.log_post(t, 8, z, 1, 3, v.SPRUCE_LOG)
    for z in range(2, 9):
        for x in range(5, 9):
            t.set(x, 5 - (x - 5) // 2, z, *v.slab(kit.DARK_ROOF[1], "bottom" if x % 2 == 0 else "top"))
    ingots(t, 8, 5, plate)
    ingots(t, 8, 6, plate)
    t.set(8, 1, 4, *v.WATER_CAULDRON)
    kit.lamp(t, 7, 5, 2)
    kit.materials(t, ((0, 1, 1, ores[0]), (0, 2, 2, ores[0]), (1, 1, 1, ores[1]), (4, 2, 1, "minecraft:coal_block"),
                      (4, 1, 1, "minecraft:coal_block")))
    # The house.
    kit.house(t, look, 1, 10, 7, 15, 4, rise=2)
    kit.horns(t, 4, 12, 9)
    kit.jigsaw_door(t, 6, 10)
    v.window(t, 4, 6, 10, "north", height=2)
    v.window(t, 3, 2, 10, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 13, side)
    kit.beds(t, (2, 13, "south"), (4, 13, "south"))
    kit.barrel(t, 6, 14)
    furnace(t, 2, 11, "east", "furnace", False)
    kit.chest(t, 6, 13, "west")
    kit.lamp(t, 4, 12, 3, 3)
    v.job_sign_on(t, 7, 1, 0, job, icon)
    return t


def twin_kilns(job):
    """The twin kilns (Sunreach, 9 x 13): 2 round furnaces with high chimneys stand on the 2 sides of the path, one
    higher than the other. The house behind is white with a band of the color of the metal."""
    icon, ores, plate = v.SMELTERS[job]
    gold = job == "gold_smelter"
    band = "minecraft:yellow_terracotta" if gold else "minecraft:red_terracotta"
    brick = "minecraft:mud_bricks" if gold else "minecraft:bricks"
    t = v.open_ground(9, 13, 13, ground=("minecraft:smooth_sandstone", None))
    kit.flat_house(t, 1, 6, 7, 12, 4, "minecraft:white_terracotta", band, base=band, band=band,
                   roof="minecraft:smooth_sandstone")
    kit.parapet(t, 1, 6, 7, 12, 6, "merlons", band)
    for cx, high in ((1, 9), (7, 7)):
        for x in range(cx - 1, cx + 2):
            for z in range(2, 5):
                corner = x != cx and z != 3
                for y in range(1, 4 if corner else 5):
                    t.set(x, y, z, brick if y % 3 else "minecraft:smooth_sandstone")
        v.stack(t, cx, 3, cx, 3, 5, high, lambda p: brick if p[1] % 3 else "minecraft:smooth_sandstone")
        furnace(t, cx, 2, "north")
        t.set(cx, 2, 2, "minecraft:iron_bars")
    kit.jigsaw_door(t, 4, 6, "acacia", path="minecraft:cut_sandstone")
    for x in (2, 6):
        v.window(t, x, 3, 6, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 9, side)
    kit.materials(t, ((0, 1, 1, ores[0]), (0, 5, 1, ores[1]), (8, 5, 1, "minecraft:coal_block")))
    ingots(t, 8, 1, plate)
    t.set(6, 1, 5, *v.WATER_CAULDRON)
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.barrel(t, 2, 7)
    furnace(t, 6, 7, "west", "furnace", False)
    kit.chest(t, 4, 11, "north")
    kit.lamp(t, 4, 9, 3)
    v.job_sign_on(t, 5, 1, 0, job, icon)
    return t


for _culture, _mine, _dig, _smelt in (("ashmark", mine_head, bay_yard, furnace_house),
                                      ("valeholm", adit, turf_hall, furnace_mound),
                                      ("sunreach", winch_tower, pot_kiln, twin_kilns)):
    v.CATALOGUE[f"miner_{_mine.__name__}"] = kit.trade("miner", _mine, "miner", _culture)
    v.CATALOGUE[f"digger_{_dig.__name__}"] = kit.trade("digger", _dig, "digger", _culture)
    for _job in v.SMELTERS:
        v.CATALOGUE[f"{_job}_{_smelt.__name__}"] = kit.trade("smelter", functools.partial(_smelt, _job), _job, _culture)
