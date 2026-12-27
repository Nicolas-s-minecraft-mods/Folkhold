"""The houses of the jobs of the wood: the lumberjacks and the sawyers.

A lumberjack lives in a lodge of the wood of the job: the walls, the frame and the log pile are that wood in all the
biome variants. A sawyer has an open hall at the street: a log lies on the saw bench, and the planks stand next to it.
"""
import functools
import random

import village as v
from trades import kit

# The woods with a dark stripped log: their lodges have a light roof.
DARK_WOODS = ("dark_oak", "mangrove", "spruce")


def lodge_look(wood):
    """The materials of a lodge of a wood: walls of stripped logs, a frame with the bark, and a roof with an edge of
    the wood."""
    roof = kit.BIRCH_ROOF if wood == "dark_oak" else kit.DARK_ROOF
    edge = tuple(f"minecraft:{wood}_{part}" for part in ("stairs", "slab", "planks"))
    return kit.Look("minecraft:cobblestone", kit.log(wood), kit.log(wood, False), roof, edge,
                    f"minecraft:{wood}_planks", f"minecraft:{wood}_planks", wood, logs=True)


def sapling(t, x, z, wood, y=1):
    t.set(x, y, z, v.POTTED.get(wood, f"minecraft:potted_{wood}_sapling"))


def sawbuck(t, x0, x1, z, wood):
    """A log on 2 trestles along x, at the layer 2."""
    for x in (x0, x1):
        t.set(x, 1, z, f"minecraft:{wood}_fence")
    for x in range(x0, x1 + 1):
        t.set(x, 2, z, kit.log(wood), {"axis": "x"})


def plank_stack(t, x0, z0, x1, z1, height, wood):
    """A stack of planks with a slab on its top."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(1, height + 1):
                v.job_material(t, x, y, z, f"minecraft:{wood}_planks")
            v.job_material(t, x, height + 1, z, *v.slab(f"minecraft:{wood}_slab"))


def lodge(job, wood):
    """The log lodge (Ashmark, 9 x 9): a small house of the logs of the job with a steep roof, and a lean-to on its east
    side with a wall of logs: their ends look at the street. A log on trestles and the grindstone stand in the yard."""
    rng = random.Random(2101)
    look = lodge_look(wood)
    t = v.open_ground(9, 14, 9)
    v.floor_fill(t, 0, 0, 8, 3, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.5 else "minecraft:podzol")
    kit.house(t, look, 1, 3, 5, 7, 4, rise=2, verge=(1, 1))
    kit.jigsaw_door(t, 3, 3, wood)
    for x in (2, 4):
        v.window(t, x, 2, 3, "north")
    v.window(t, 3, 6, 3, "north")
    v.window(t, 1, 2, 5, "west", shutters=wood)
    v.window(t, 3, 2, 7, "south", height=1)
    # The lean-to: a roof from the wall of the house to 2 posts, and the logs under it.
    for z in (2, 8):
        v.log_post(t, 8, z, 1, 3, kit.log(wood, False))
    for z in range(2, 9):
        t.set(6, 5, z, *v.slab(look.roof[1]))
        t.set(7, 4, z, look.roof[0], v.stairs("west"))
        t.set(8, 4, z, *v.slab(look.roof[1]))
    kit.log_pile(t, 6, 8, 3, 7, kit.log(wood, False), tops=(3, 3, 2))
    # The yard: a log on trestles, the chopping block and the grindstone.
    sawbuck(t, 0, 1, 1, wood)
    t.set(6, 1, 1, kit.log(wood, False), v.LOG_Y)
    kit.grindstone(t, 7, 1)
    sapling(t, 6, 1, wood, 2)
    # Inside: 2 beds on the back wall, a chest and a barrel at the door.
    kit.beds(t, (2, 5, "south"), (4, 5, "south"))
    kit.chest(t, 2, 4, "east")
    kit.barrel(t, 4, 4)
    kit.lamp(t, 3, 5, 3)
    v.job_sign_on(t, 4, 1, 0, job, kit.log(wood, False))
    kit.keep_wood(t, wood)
    return t


def cabin(job, wood):
    """The turf cabin (Valeholm, 9 x 17): a cabin of round logs with crossed ends, under a thick turf roof with carved
    boards. A pyramid of logs lies along the yard, with the ends of the logs at the street."""
    rng = random.Random(2102)
    bark = kit.log(wood, False)
    t = v.open_ground(9, 13, 17)
    v.floor_fill(t, 0, 0, 8, 8, 0, lambda p: rng.choice(("minecraft:coarse_dirt", "minecraft:podzol",
                                                        "minecraft:podzol", v.GRASS)))
    v.floor_fill(t, 1, 9, 7, 15, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (9, 15)
                 else f"minecraft:{wood}_planks")
    v.walls(t, 1, 9, 7, 15, 1, 4, lambda x, y, z, corner: "minecraft:cobblestone" if y == 1
            else (bark, {"axis": "x" if z in (9, 15) else "z"}))
    kit.notches(t, 1, 9, 7, 15, 2, 4, bark)
    top = v.turf_roof(t, rng, 0, 8, 8, 16, 4, plants=0.2)
    for z in (9, 15):
        v.gable_wall(t, 0, 8, z, 4, 1, lambda p: (bark, {"axis": "x"}))
    for z in (8, 16):
        kit.horns(t, 4, top, z, wood)
    kit.jigsaw_door(t, 5, 9, wood)
    v.window(t, 3, 2, 9, "north", shutters=wood)
    v.window(t, 4, 5, 9, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 12, side)
    v.stack(t, 7, 14, 7, 14, 1, 9, "minecraft:cobblestone")
    # The pyramid of logs, between posts, and the chopping yard.
    v.log_pile(t, 0, 1, 2, 6, 3, wood, axis="z")
    kit.log_pile(t, 0, 2, 1, 6, bark, tops=(3, 4, 2))
    sawbuck(t, 6, 8, 3, wood)
    t.set(7, 1, 5, bark, v.LOG_Y)
    kit.grindstone(t, 8, 6)
    kit.barrel(t, 8, 7)
    sapling(t, 7, 5, wood, 2)
    v.log_post(t, 8, 1, 1, 3, bark)
    t.set(8, 4, 1, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Inside: the hearth, the beds at the back, and a table.
    t.set(6, 1, 14, "minecraft:furnace", {"facing": "west", "lit": "false"})
    kit.beds(t, (2, 13, "south"), (4, 13, "south"))
    kit.chest(t, 2, 11, "east")
    v.cloth_table(t, 6, 1, 11, wood)
    v.chair(t, 6, 1, 12, "south", wood)
    kit.lamp(t, 4, 11, 2, 1)
    v.job_sign_on(t, 4, 1, 0, job, bark)
    kit.keep_wood(t, wood)
    return t


def pole_house(job, wood):
    """The pole house (Sunreach, 9 x 13): a house of sandstone and mud bricks with a flat roof. The ends of the roof
    poles go out of the front wall, long poles lean on the wall, and a shelter of poles keeps the logs in the
    shade."""
    bark = kit.log(wood, False)
    t = v.open_ground(9, 11, 13, ground=("minecraft:coarse_dirt", None))
    kit.flat_house(t, 1, 5, 7, 11, 4, "minecraft:smooth_sandstone", "minecraft:mud_bricks", base="minecraft:mud_bricks",
                   band="minecraft:packed_mud", floor=f"minecraft:{wood}_planks", roof="minecraft:packed_mud")
    kit.parapet(t, 1, 5, 7, 11, 6, "wall", "minecraft:mud_bricks", skip={(x, 5) for x in (3, 4, 5)})
    for x in (1, 7):
        for z in (5, 11):
            t.set(x, 7, z, "minecraft:mud_brick_slab", {"type": "bottom", "waterlogged": "false"})
    # The ends of the roof poles, on the front and on the back.
    for x in (2, 4, 6):
        for z in (4, 12):
            t.set(x, 5, z, bark, {"axis": "z"})
    kit.jigsaw_door(t, 4, 5, wood)
    for x in (3, 5):
        for y in (1, 2):
            t.set(x, y, 5, bark, v.LOG_Y)
    for x in (3, 4, 5):
        t.set(x, 3, 5, bark, {"axis": "x"})
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 8, side)
    # The shelter of poles over the log pile, at the street.
    for x, z in ((0, 1), (3, 1), (0, 4)):
        v.log_post(t, x, z, 1, 3, bark)
    for x in range(0, 4):
        for z in range(1, 5):
            if t.get(x, 4, z) == kit.AIR:
                t.set(x, 4, z, f"minecraft:{wood}_slab", {"type": "bottom" if (x + z) % 2 else "top",
                                                         "waterlogged": "false"})
    kit.log_pile(t, 0, 2, 2, 3, bark, tops=(3, 2, 2))
    # The long poles on the wall, and the work place.
    for x, z, high in ((7, 4, 7), (8, 4, 5), (8, 5, 8), (8, 6, 6)):
        v.log_post(t, x, z, 1, high, bark)
    t.set(7, 1, 2, bark, v.LOG_Y)
    sapling(t, 7, 2, wood, 2)
    kit.grindstone(t, 6, 3)
    # Inside.
    kit.beds(t, (2, 9, "south"), (6, 9, "south"))
    kit.chest(t, 4, 10, "north")
    kit.barrel(t, 2, 6)
    v.cloth_table(t, 6, 1, 6, wood, "minecraft:orange_carpet")
    kit.lamp(t, 4, 8, 3)
    v.job_sign_on(t, 5, 1, 0, job, bark)
    kit.keep_wood(t, wood)
    return t


def saw_bench(t, x, z0, z1, wood, cut):
    """A saw bench along z at the column x: a log on trestles at the layer 2, the saw under it at the row cut, and the
    log has no bark after the saw."""
    for z in range(z0, z1 + 1):
        v.job_material(t, x, 2, z, kit.log(wood, z > cut), {"axis": "z"})
    for z in (z0, z1):
        t.set(x, 1, z, "minecraft:spruce_fence")
    kit.cutter(t, x, cut, "east")


def saw_hall(job, wood):
    """The saw hall (Ashmark, 9 x 9): a barn with an open ground floor. A long log goes through the hall, over the saw,
    and its end stands out at the street. The home is on the upper floor, under a gambrel roof."""
    look = kit.Look("minecraft:stone_bricks", v.DAUB, v.DARK_STRIPPED, kit.SPRUCE_ROOF, kit.DARK_ROOF)
    t = v.open_ground(9, 15, 9)
    v.floor_fill(t, 0, 0, 8, 8, 0, lambda p: "minecraft:coarse_dirt" if p[0] % 3 else "minecraft:dirt_path")
    # The frame of the hall: 3 posts on each side, beams, and the back wall.
    for x in (1, 7):
        for z in (2, 5, 8):
            v.log_post(t, x, z, 1, 4, look.post)
        v.log_beam(t, x, 2, x, 8, 4, look.post)
        for z in (2, 5, 8):
            t.set(x, 4, z, look.post, v.LOG_Y)
    v.walls(t, 1, 8, 7, 8, 1, 3, lambda x, y, z, corner: (look.post, v.LOG_Y) if x in (1, 7)
            else look.base if y == 1 else look.wall)
    for z in (6, 7):
        for y in (1, 2, 3):
            t.set(7, y, z, look.base if y == 1 else look.wall)
    for x in range(2, 7):
        t.set(x, 4, 2, look.post, {"axis": "x"})
        t.set(x, 4, 8, look.post, {"axis": "x"})
        for z in range(3, 8):
            t.set(x, 4, z, "minecraft:spruce_planks")
    v.gambrel_roof(t, 0, 8, 1, 8, 4, look.roof)
    for z in (1, 8):
        v.gambrel_roof(t, 0, 8, z, z, 4, look.edge)
    for z in (2, 8):
        v.gambrel_wall(t, 0, 8, z, 4, lambda p: (look.post, v.LOG_Y) if p[0] in (2, 6) else (look.wall, None))
    # The window in the gable.
    for y in (6, 7):
        t.set(4, y, 2, "minecraft:glass_pane")
    # The saw, the logs and the planks.
    saw_bench(t, 3, 1, 5, wood, 3)
    plank_stack(t, 0, 1, 0, 1, 2, wood)
    plank_stack(t, 0, 3, 0, 4, 3, wood)
    plank_stack(t, 8, 3, 8, 4, 2, wood)
    kit.log_pile(t, 8, 8, 6, 7, kit.log(wood, False), tops=(3,), fixed=True)
    kit.crafting(t, 2, 7)
    kit.barrel(t, 3, 7)
    v.loft_stair(t, 6, 4)
    # The home on the upper floor.
    kit.beds(t, (2, 5, "south"), (4, 6, "south"), y=5)
    kit.lamp(t, 4, 4, 6)
    kit.lamp(t, 5, 3, 2)
    kit.lamp(t, 2, 6, 2)
    kit.lamp(t, 5, 7, 2)
    v.path_to_door(t, 5, 3)
    t.jigsaw(5, 1, 0, "north_up", v.HOUSE_FRONT, "minecraft:empty", "minecraft:empty", kit.AIR)
    v.job_sign_on(t, 7, 1, 0, job, f"minecraft:{wood}_planks")
    return t


def saw_pit(job, wood):
    """The saw pit (Valeholm, 9 x 17): a long steep roof on posts. Its front half is open: a log lies on 2 high trestles
    with a long iron saw. The house is under the back half of the same roof."""
    look = kit.Look("minecraft:cobblestone", "minecraft:stripped_spruce_log", v.SPRUCE_LOG, kit.DARK_ROOF,
                    kit.SPRUCE_ROOF, logs=True)
    rng = random.Random(2104)
    t = v.open_ground(9, 15, 17)
    v.floor_fill(t, 0, 0, 8, 8, 0, lambda p: rng.choice(("minecraft:coarse_dirt", "minecraft:podzol")))
    kit.house(t, look, 1, 9, 7, 15, 4, rise=2, verge=(8, 1))
    # The open half: posts, beams and a truss at the front.
    for x in (1, 7):
        for z in (2, 5):
            v.log_post(t, x, z, 1, 3, look.post)
        v.log_beam(t, x, 1, x, 8, 4, look.post)
    v.log_beam(t, 2, 2, 6, 2, 4, look.post)
    v.log_beam(t, 2, 5, 6, 5, 4, look.post)
    for x in (3, 5):
        t.set(x, 5, 2, "minecraft:spruce_fence")
        t.set(x, 6, 2, "minecraft:spruce_fence")
    v.log_post(t, 4, 2, 5, 10, look.post)
    kit.horns(t, 4, 12, 1)
    # The log on the trestles (layer 3), and the saw of iron bars through it.
    for z in (2, 6):
        for y in (1, 2):
            t.set(2, y, z, "minecraft:spruce_fence")
            t.set(3, y, z, "minecraft:spruce_fence")
    for z in range(1, 8):
        for x in (2, 3):
            v.job_material(t, x, 3, z, kit.log(wood, z > 4), {"axis": "z"})
    for x in (2, 3):
        for y in (1, 2):
            t.set(x, y, 4, "minecraft:iron_bars")
    kit.cutter(t, 2, 7, "east")
    # The planks and the logs.
    plank_stack(t, 0, 3, 0, 6, 2, wood)
    plank_stack(t, 6, 6, 6, 7, 2, wood)
    kit.log_pile(t, 8, 8, 1, 7, kit.log(wood, False), tops=(2,), fixed=True)
    kit.jigsaw_door(t, 5, 9)
    v.window(t, 3, 2, 9, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 12, side, height=1, shutters="spruce")
    v.window(t, 4, 6, 15, "south")
    # Inside.
    kit.beds(t, (2, 13, "south"), (6, 13, "south"))
    kit.crafting(t, 2, 10)
    kit.barrel(t, 6, 10)
    kit.chest(t, 4, 14, "north")
    v.cloth_table(t, 2, 1, 12)
    kit.lamp(t, 4, 12, 3, 3)
    for x in (0, 8):
        kit.lamp(t, x, 16, 1)
    kit.lamp(t, 5, 5, 2)
    v.job_sign_on(t, 6, 1, 0, job, f"minecraft:{wood}_planks")
    return t


def saw_pergola(job, wood):
    """The saw court (Sunreach, 9 x 13): a red house with a white edge. A pergola of beams and striped wool shades the
    court at the street, with the saw bench, the logs and the planks under it."""
    t = v.open_ground(9, 11, 13, ground=("minecraft:smooth_sandstone", None))
    kit.flat_house(t, 1, 6, 7, 12, 4, "minecraft:terracotta", "minecraft:terracotta", base="minecraft:cut_sandstone",
                   band="minecraft:white_terracotta", roof="minecraft:smooth_sandstone")
    kit.parapet(t, 1, 6, 7, 12, 6, "merlons", "minecraft:smooth_sandstone")
    # The pergola: 4 posts, 2 beams along x, and the shade on the beams.
    for x in (0, 8):
        for z in (1, 5):
            v.log_post(t, x, z, 1, 3, "minecraft:stripped_acacia_log")
    for z in (1, 5):
        v.log_beam(t, 0, z, 8, z, 4, "minecraft:stripped_acacia_log")
    for x in range(0, 9):
        for z in (0, 2, 3, 4):
            if x % 2 == 0:
                t.set(x, 4, z, "minecraft:stripped_acacia_log", {"axis": "z"})
            elif z in (2, 3, 4):
                t.set(x, 4, z, "minecraft:white_wool" if x % 4 == 1 else "minecraft:red_wool")
    saw_bench(t, 2, 1, 5, wood, 3)
    plank_stack(t, 0, 2, 0, 3, 1, wood)
    plank_stack(t, 6, 5, 7, 5, 2, wood)
    kit.log_pile(t, 7, 8, 2, 3, kit.log(wood, False), tops=(1, 2), fixed=True)
    kit.jigsaw_door(t, 4, 6, "acacia", path="minecraft:cut_sandstone")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 9, side)
    # Inside.
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.crafting(t, 2, 7)
    kit.barrel(t, 6, 7)
    kit.chest(t, 4, 11, "north")
    kit.lamp(t, 4, 9, 3)
    kit.lamp(t, 4, 3, 3)
    v.job_sign_on(t, 6, 1, 0, job, f"minecraft:{wood}_planks")
    return t


FORMS = {"ashmark": (lodge, saw_hall), "valeholm": (cabin, saw_pit), "sunreach": (pole_house, saw_pergola)}
for _culture, (_lodge, _mill) in FORMS.items():
    for _job, _wood in v.LUMBERJACKS.items():
        v.CATALOGUE[f"{_job}_{_lodge.__name__}"] = kit.trade(
            "lumberjack", functools.partial(_lodge, _job, _wood), _job, _culture)
    for _job, _wood in v.SAWYERS.items():
        v.CATALOGUE[f"{_job}_{_mill.__name__}"] = kit.trade(
            "sawyer", functools.partial(_mill, _job, _wood), _job, _culture)
