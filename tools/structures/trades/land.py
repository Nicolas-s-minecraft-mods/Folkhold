"""The houses of the jobs of the land: the farmer, the gardeners and the shepherd.

The work of these jobs is in the open: the field, the beds and the pen stand at the street, and the house behind them is
low, with straw or turf on its roof.
"""
import random

import village as v
from trades import kit

FARMER = ("farmer", "minecraft:wheat")
GARDENER = ("gardener", "minecraft:pumpkin")
JUNGLE_GARDENER = ("gardener_jungle", "minecraft:cocoa_beans")
SHEPHERD = ("shepherd", "minecraft:shears")


def field(t, rng, x0, x1, z0, z1, crops, water):
    """A field on the box: a crop on each column (in turn), farmland, and a waterlogged slab at each position of
    water."""
    for x in range(x0, x1 + 1):
        crop = crops[(x - x0) % len(crops)]
        for z in range(z0, z1 + 1):
            if (x, z) in water:
                t.set(x, 0, z, *v.WATER_SLAB)
                continue
            t.set(x, 0, z, *v.FARMLAND)
            t.set(x, 1, z, *v.crop(f"minecraft:{crop}", rng, 3 if crop == "beetroots" else 7))


def composter(t, x, z):
    t.set(x, 1, z, *v.COMPOSTER)


def hay(t, *cells):
    for x, y, z in cells:
        t.set(x, y, z, "minecraft:hay_block", v.LOG_Y)


def scarecrow(t, x, z):
    """A scarecrow: a post, a body of straw and the head of a carved pumpkin. A golem needs snow or iron under the
    head."""
    t.set(x, 1, z, "minecraft:spruce_fence")
    t.set(x, 2, z, "minecraft:hay_block", v.LOG_Y)
    t.set(x, 3, z, "minecraft:carved_pumpkin", {"facing": "north"})


def patch(t, x, z, fruit, toward):
    """A stem on farmland, and its fruit 1 block in the direction toward."""
    dx, dz = v.SIDES[toward]
    t.set(x, 0, z, *v.FARMLAND)
    t.set(x, 1, z, f"minecraft:attached_{fruit}_stem", {"facing": toward})
    t.set(x + dx, 1, z + dz, f"minecraft:{fruit}")


def gate(t, x, z, facing, wood="spruce"):
    t.set(x, 1, z, f"minecraft:{wood}_fence_gate",
          {"facing": facing, "in_wall": "false", "open": "false", "powered": "false"})


def pen(t, x0, z0, x1, z1, gate_at, wood="spruce", hay_at=None):
    """A pen under the open sky: a closed fence round the box, a gate (x, z, facing), and a bale of hay. The animals
    of the shepherd live in the yard with the nearest bale (see VillagePens). A small pen has its bale in the fence,
    with a fence on it: an animal does not jump over it."""
    for x, z in v.ring(x0, z0, x1, z1):
        t.set(x, 0, z, *v.GRASS)
        t.set(x, 1, z, f"minecraft:{wood}_fence")
    for x in range(x0 + 1, x1):
        for z in range(z0 + 1, z1):
            t.set(x, 0, z, *v.GRASS)
    gate(t, *gate_at, wood)
    hx, hz = hay_at or (x0 + 2, z0 + 2)
    t.set(hx, 1, hz, "minecraft:hay_block", v.LOG_Y)
    if hx in (x0, x1):
        t.set(hx, 2, hz, f"minecraft:{wood}_fence")


def farmstead():
    """The farmstead (Ashmark, 9 x 9): a house with a roof of straw and an open hay loft in its gable. The field of
    wheat, carrots and beetroots grows between the house and the street, on the 2 sides of the path."""
    look = kit.Look("minecraft:cobblestone", v.DAUB, v.OAK_STRIPPED, kit.SPRUCE_ROOF)
    rng = random.Random(2501)
    t = v.open_ground(9, 12, 9)
    v.floor_fill(t, 1, 4, 7, 8, 0, lambda p: look.base if p[0] in (1, 7) or p[1] in (4, 8) else look.floor)
    v.walls(t, 1, 4, 7, 8, 1, 3, lambda x, y, z, corner: (look.post, v.LOG_Y) if corner or x in (3, 5) and z == 4
            else look.base if y == 1 else look.wall)
    kit.thatch(t, 0, 8, 3, 8, 3)
    for z in (4, 8):
        v.gable_wall(t, 0, 8, z, 3, 1, lambda p: (look.post, v.LOG_Y) if p[0] in (2, 6) else (look.wall, None))
    # The hay loft: an opening with bales in it, and the beam of the hoist.
    hay(t, (3, 5, 5), (4, 5, 5), (5, 5, 5))
    t.set(4, 5, 4, kit.AIR)
    t.set(4, 6, 4, look.post, {"axis": "z"})
    kit.jigsaw_door(t, 4, 4, "oak")
    for x in (2, 6):
        v.window(t, x, 2, 4, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 6, side)
    field(t, rng, 0, 2, 0, 2, ("wheat", "wheat", "carrots"), {(1, 1)})
    field(t, rng, 6, 8, 0, 2, ("potatoes", "beetroots", "wheat"), {(7, 1)})
    composter(t, 3, 3)
    hay(t, (0, 1, 3), (1, 1, 3), (0, 2, 3), (8, 1, 3))
    kit.beds(t, (2, 6, "south"), (6, 6, "south"))
    kit.barrel(t, 6, 5)
    kit.chest(t, 2, 5, "east")
    kit.lamp(t, 4, 6, 3)
    v.job_sign_on(t, 5, 1, 0, *FARMER)
    return t


def turf_farm():
    """The turf farm (Valeholm, 9 x 17): a low house of stone and logs under turf, with a barn of boards on its side. A
    large field with a fence and a scarecrow lies in front of it."""
    rng = random.Random(2502)
    t = v.open_ground(9, 12, 17)
    # The field, with the path in the middle.
    field(t, rng, 1, 3, 2, 7, ("wheat", "wheat", "potatoes"), {(2, 4)})
    field(t, rng, 5, 7, 2, 7, ("carrots", "wheat", "beetroots"), {(6, 5)})
    for x in (0, 1, 2, 3, 5, 6, 7, 8):
        t.set(x, 1, 1, "minecraft:spruce_fence")
    for z in range(2, 9):
        for x in (0, 8):
            t.set(x, 1, z, "minecraft:spruce_fence")
    t.set(6, 0, 3, "minecraft:coarse_dirt")
    scarecrow(t, 6, 3)
    # The house.
    v.floor_fill(t, 1, 9, 7, 16, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (9, 16)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 9, 7, 16, 1, 3, lambda x, y, z, corner: "minecraft:cobblestone" if y < 2 or corner and y < 3
            else (v.STRIPPED, {"axis": "x" if z in (9, 16) else "z"}))
    top = v.turf_roof(t, rng, 0, 8, 8, 16, 3, plants=0.4)
    for z in (9, 16):
        v.gable_wall(t, 0, 8, z, 3, 1, lambda p: (v.SPRUCE_LOG, v.LOG_Y) if p[0] in (3, 5)
                     else ("minecraft:spruce_planks", None))
    kit.horns(t, 4, top, 8)
    kit.jigsaw_door(t, 4, 9, path="minecraft:coarse_dirt")
    for x in (2, 6):
        v.window(t, x, 2, 9, "north", shutters="spruce" if x == 2 else None)
    hay(t, (4, 5, 9))
    composter(t, 3, 8)
    hay(t, (7, 1, 8), (6, 1, 8), (7, 2, 8))
    v.stack(t, 7, 14, 7, 14, 1, 8, "minecraft:cobblestone")
    t.set(6, 1, 14, "minecraft:smoker", {"facing": "west", "lit": "false"})
    kit.beds(t, (2, 14, "south"), (4, 14, "south"))
    kit.chest(t, 2, 11, "east")
    kit.barrel(t, 6, 11)
    v.cloth_table(t, 6, 1, 12)
    kit.lamp(t, 4, 12, 3, 1)
    v.job_sign_on(t, 2, 1, 0, *FARMER)
    return t


def terrace_farm():
    """The terrace farm (Sunreach, 9 x 13): the crops grow in raised beds with walls of mud bricks. The yellow house
    has 2 round silos on its roof line, and the grain dries on cloths on the flat roof."""
    rng = random.Random(2503)
    t = v.open_ground(9, 12, 13, ground=("minecraft:packed_mud", None))
    kit.flat_house(t, 1, 6, 7, 12, 4, v.OCHRE, "minecraft:mud_bricks", base="minecraft:mud_bricks",
                   roof="minecraft:packed_mud")
    kit.parapet(t, 1, 6, 7, 12, 6, "edge", "minecraft:mud_brick_slab")
    # The silo: a round tower with a dome, in the corner of the house.
    cells = v.disc(6, 7, 1.5)
    for y in range(1, 8):
        for x, z in v.edge(cells):
            t.set(x, y, z, "minecraft:packed_mud")
    v.dome(t, cells, 8, "minecraft:mud_bricks", rises=(1,))
    for y in range(1, 8):
        t.set(6, y, 7, "minecraft:hay_block", v.LOG_Y)
    t.set(6, 6, 6, "minecraft:hay_block", v.LOG_Y)
    # The raised beds: a rim of mud bricks, and the field in it.
    for x0, crops, water in ((0, ("wheat", "carrots"), (1, 3)), (5, ("beetroots", "wheat"), (7, 3))):
        field(t, rng, x0, x0 + 3 if x0 else 2, 1, 4, crops, {water})
    for z in range(1, 5):
        t.set(3, 1, z, "minecraft:mud_brick_slab", {"type": "bottom", "waterlogged": "false"})
        t.set(5, 1, z, "minecraft:mud_brick_slab", {"type": "bottom", "waterlogged": "false"})
        t.set(5, 0, z, "minecraft:packed_mud")
        t.set(3, 0, z, "minecraft:packed_mud")
    kit.jigsaw_door(t, 4, 6, "acacia", path="minecraft:mud_bricks")
    v.window(t, 2, 3, 6, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 10, side)
    composter(t, 2, 5)
    hay(t, (0, 1, 5), (1, 1, 5), (0, 2, 5))
    for x, z in ((2, 8), (2, 9), (3, 8), (3, 10), (4, 10), (5, 10)):
        t.set(x, 6, z, "minecraft:yellow_carpet")
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.chest(t, 4, 11, "north")
    kit.barrel(t, 2, 7)
    kit.lamp(t, 4, 9, 3)
    v.job_sign_on(t, 6, 1, 0, *FARMER)
    return t


def cocoa_post(t, rng, x, z, high):
    """A post of jungle logs with cocoa pods on its sides."""
    for y in range(1, high + 1):
        v.job_material(t, x, y, z, "minecraft:jungle_log", v.LOG_Y)
    for y in range(2, high + 1):
        for side, (dx, dz) in v.SIDES.items():
            if t.inside(x + dx, y, z + dz) and t.get(x + dx, y, z + dz) == kit.AIR and (y + dx) % 2 == 0:
                t.set(x + dx, y, z + dz, "minecraft:cocoa", {"age": str(rng.randint(1, 2)), "facing": v.TOWARD[side]})


def fruits(t, rng, jungle, xs, zs):
    """The beds of a gardener: pumpkins in the west and melons in the east. The gardener of the jungle has posts with
    cocoa pods in place of the pumpkins. xs: the west and the east columns of the stems. zs: the rows."""
    west, east = xs
    for z in zs:
        if jungle:
            t.set(west, 0, z, "minecraft:podzol")
        else:
            patch(t, west, z, "pumpkin", "west")
        patch(t, east, z, "melon", "east")
    if jungle:
        cocoa_post(t, rng, west, zs[0], 4)


def trellis_house(jungle):
    """The trellis house (Ashmark, 9 x 9): a small house of ochre daub with plants on its walls. An arch of leaves
    stands over the path, between beds of pumpkins and melons. The gardener of the jungle has posts of cocoa."""
    look = kit.Look("minecraft:mossy_cobblestone", v.OCHRE, v.DARK_STRIPPED, kit.DARK_ROOF, kit.SPRUCE_ROOF)
    rng = random.Random(2504)
    t = v.open_ground(9, 14, 9)
    kit.house(t, look, 1, 4, 7, 8, 3, rise=2, out=(1, 1), verge=(0, 0))
    kit.jigsaw_door(t, 4, 4, "jungle" if jungle else "dark_oak")
    for x in (2, 6):
        v.window(t, x, 2, 4, "north")
        t.set(x, 1, 3, "minecraft:flowering_azalea" if x == 2 else "minecraft:azalea")
    for x in (3, 5):
        v.window(t, x, 6, 4, "north")
    for x in (1, 3, 5, 7):
        for y in (3, 4) if x in (1, 7) else (3,):
            leaves(t, x, y, 3, rng)
    # The arch over the path.
    for x in (3, 5):
        for y in (1, 2, 3):
            t.set(x, y, 1, "minecraft:dark_oak_fence")
    for x in (2, 3, 4, 5, 6):
        leaves(t, x, 4, 1, rng)
    for x in (2, 6):
        leaves(t, x, 3, 1, rng)
    fruits(t, rng, jungle, (1, 7), (0, 2))
    composter(t, 7, 1)
    t.set(8, 0, 1, *v.WATER_SLAB)
    kit.beds(t, (2, 6, "south"), (6, 6, "south"))
    kit.barrel(t, 2, 5)
    kit.chest(t, 4, 7, "north")
    # The lamp is over the chest: the builder of the ridge stands in the free columns next to it.
    kit.lamp(t, 4, 7, 3, 2)
    v.job_sign_on(t, 5, 1, 0, *(JUNGLE_GARDENER if jungle else GARDENER))
    return t


def leaves(t, x, y, z, rng):
    """A block of leaves that stays with no log near it."""
    name = "minecraft:flowering_azalea_leaves" if rng.random() < 0.4 else "minecraft:azalea_leaves"
    t.set(x, y, z, name, {"persistent": "true", "distance": "7", "waterlogged": "false"})


def glass_garden(jungle):
    """The glass garden (Valeholm, 9 x 17): a high house of glass between dark timbers keeps the melons and the pumpkins
    from the cold. The house of the gardener behind has logs and a roof of turf."""
    rng = random.Random(2505)
    post = v.SPRUCE_LOG
    t = v.open_ground(9, 13, 17)
    # The glass house: x 1..7, z 2..8, open doors at its 2 ends.
    for x, z in v.ring(1, 2, 7, 8):
        t.set(x, 0, z, "minecraft:cobblestone")
        t.set(x, 1, z, "minecraft:cobblestone")
        corner = (x in (1, 7) and z in (2, 5, 8)) or (x in (3, 5) and z in (2, 8))
        for y in (2, 3):
            t.set(x, y, z, *((post, v.LOG_Y) if corner else ("minecraft:glass", None)))
        t.set(x, 4, z, v.STRIPPED, {"axis": "x" if z in (2, 8) else "z"})
    for x in (3, 5):
        for z in (2, 8):
            t.set(x, 1, z, post, v.LOG_Y)
    for k in range(1, 4):
        for z in range(2, 9):
            for x in {1 + k, 7 - k}:
                timber = z in (2, 5, 8) or k == 3
                t.set(x, 4 + k, z, *((v.STRIPPED, {"axis": "z"}) if timber else ("minecraft:glass", None)))
    for z in (2, 8):
        for x in range(2, 7):
            for y in range(5, 5 + min(x - 1, 7 - x)):
                if t.get(x, y, z) == kit.AIR:
                    t.set(x, y, z, "minecraft:glass")
    for z in (2, 8):
        for y in (1, 2):
            t.set(4, y, z, kit.AIR)
    for z in range(3, 8):
        for x in (2, 3, 5, 6):
            t.set(x, 0, z, *v.GRASS)
    if jungle:
        cocoa_post(t, rng, 2, 3, 4)
        cocoa_post(t, rng, 2, 6, 4)
    else:
        for z in (3, 6):
            patch(t, 3, z, "pumpkin", "west")
    for z in (3, 6):
        patch(t, 5, z, "melon", "east")
    composter(t, 3, 5)
    t.set(6, 0, 5, *v.WATER_SLAB)
    kit.lamp(t, 4, 5, 3)
    for x, z in ((0, 1), (0, 4), (8, 1), (8, 6)):
        t.set(x, 1, z, "minecraft:sweet_berry_bush", {"age": "3"})
    # The house.
    v.floor_fill(t, 1, 10, 7, 16, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (10, 16)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 10, 7, 16, 1, 3, lambda x, y, z, corner: (post, v.LOG_Y) if corner
            else "minecraft:cobblestone" if y == 1 else v.DAUB)
    top = v.turf_roof(t, rng, 0, 8, 9, 16, 3, plants=0.4)
    for z in (10, 16):
        v.gable_wall(t, 0, 8, z, 3, 1, lambda p: (post, v.LOG_Y) if p[0] in (2, 6) else (v.DAUB, None))
    kit.horns(t, 4, top, 9)
    kit.jigsaw_door(t, 4, 10, path="minecraft:coarse_dirt")
    for x in (2, 6):
        v.window(t, x, 2, 10, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 13, side)
    kit.beds(t, (2, 14, "south"), (6, 14, "south"))
    kit.barrel(t, 2, 11)
    kit.chest(t, 6, 11, "west")
    kit.lamp(t, 4, 13, 3, 1)
    v.job_sign_on(t, 5, 1, 0, *(JUNGLE_GARDENER if jungle else GARDENER))
    return t


def water_garden(jungle):
    """The water garden (Sunreach, 9 x 13): a basin with a blue edge lies in the middle of a court with palms and beds
    of fruits. Leaves hang from the roof of the white house."""
    rng = random.Random(2506)
    t = v.open_ground(9, 12, 13, ground=("minecraft:smooth_sandstone", None))
    kit.flat_house(t, 1, 7, 7, 12, 4, "minecraft:calcite", "minecraft:calcite", base="minecraft:cut_sandstone",
                   roof="minecraft:smooth_sandstone")
    kit.parapet(t, 1, 7, 7, 12, 6, "merlons", "minecraft:cut_sandstone")
    for x in range(1, 8):
        leaves(t, x, 5, 6, rng)
        if x in (1, 2, 6, 7):
            leaves(t, x, 4, 6, rng)
        if x in (1, 7):
            leaves(t, x, 3, 6, rng)
    # The basin: water in slabs, with an edge of green copper.
    for z in (2, 3, 4):
        t.set(3, 0, z, *v.WATER_SLAB)
        t.set(5, 0, z, *v.WATER_SLAB)
    for x in (3, 5):
        for z in (1, 5):
            t.set(x, 0, z, "minecraft:waxed_oxidized_cut_copper")
    for x in (0, 1, 2, 6, 7, 8):
        for z in range(1, 6):
            t.set(x, 0, z, *v.GRASS)
    # The palm on the east side and the beds.
    trunk = "minecraft:jungle_log"
    for y in range(1, 8):
        v.job_material(t, 7, y, 3, trunk, v.LOG_Y)
    for dx, dz, y in ((0, 0, 8), (1, 0, 8), (-1, 0, 8), (-2, 0, 7), (0, 1, 8), (0, -1, 8), (0, 2, 7), (0, -2, 7)):
        t.set(7 + dx, y, 3 + dz, "minecraft:jungle_leaves", {"persistent": "true", "distance": "1",
                                                            "waterlogged": "false"})
    patch(t, 7, 1, "melon", "east")
    patch(t, 7, 5, "melon", "east")
    if jungle:
        for z in (1, 5):
            cocoa_post(t, rng, 1, z, 3)
        for side, (dx, dz) in (("west", (-1, 0)), ("south", (0, 1)), ("north", (0, -1))):
            t.set(7 + dx, 5, 3 + dz, "minecraft:cocoa", {"age": "2", "facing": v.TOWARD[side]})
    else:
        patch(t, 1, 1, "pumpkin", "west")
        patch(t, 1, 5, "pumpkin", "west")
    t.set(1, 1, 3, "minecraft:flowering_azalea")
    composter(t, 6, 5)
    kit.jigsaw_door(t, 4, 7, "acacia", path="minecraft:cut_sandstone")
    for x in (2, 6):
        v.window(t, x, 2, 7, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 10, side)
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.barrel(t, 2, 8)
    kit.chest(t, 4, 11, "north")
    kit.lamp(t, 4, 9, 3)
    v.job_sign_on(t, 5, 1, 0, *(JUNGLE_GARDENER if jungle else GARDENER))
    return t


def fold_house():
    """The fold house (Ashmark, 9 x 9): the pen of the sheep is at the street, with a gate on the path. The house is
    low, with walls of field stones and a roof of straw. Bales of wool stand at the door."""
    rng = random.Random(2507)
    t = v.open_ground(9, 11, 9)
    v.floor_fill(t, 0, 5, 8, 8, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (5, 8)
                 else "minecraft:spruce_planks")
    stones = ("minecraft:cobblestone", "minecraft:mossy_cobblestone", "minecraft:andesite", "minecraft:stone")
    v.walls(t, 0, 5, 8, 8, 1, 3, lambda x, y, z, corner: rng.choice(stones) if y < 3 or corner
            else (v.STRIPPED, {"axis": "x" if z in (5, 8) else "z"}))
    # A roof of straw with its eave to the street, over the back row of the pen.
    for z, y, side in ((4, 3, "south"), (5, 4, "south"), (8, 4, "north")):
        for x in range(0, 9):
            t.set(x, y, z, kit.THATCH[0], v.stairs(side))
    for z in (6, 7):
        for x in range(0, 9):
            t.set(x, 5, z, *v.slab(kit.THATCH[1]))
        for x in (0, 8):
            t.set(x, 4, z, "minecraft:spruce_planks")
    pen(t, 0, 1, 5, 4, (5, 2, "east"), hay_at=(0, 3))
    kit.jigsaw_door(t, 7, 5)
    v.window(t, 2, 2, 5, "north")
    v.window(t, 4, 2, 5, "north")
    for y in (1, 2):
        t.set(8, y, 4, "minecraft:white_wool")
    t.set(8, 1, 3, "minecraft:light_gray_wool")
    kit.beds(t, (2, 7, "west"), (4, 7, "east"))
    kit.loom(t, 3, 7)
    kit.barrel(t, 6, 7)
    kit.lamp(t, 4, 6, 2)
    kit.lamp(t, 6, 6, 2)
    v.path_to_door(t, 6, 5)
    v.job_sign_on(t, 6, 1, 0, *SHEPHERD)
    return t


def long_fold():
    """The long fold (Valeholm, 9 x 17): a pen with a fence of logs goes from the street to the house, with an open
    shelter of turf for the sheep at its side. The house has gray boards and a steep roof."""
    look = kit.Look("minecraft:cobblestone", v.DAUB, v.SPRUCE_LOG, kit.DARK_ROOF, kit.SPRUCE_ROOF)
    t = v.open_ground(9, 15, 17)
    top = kit.house(t, look, 1, 10, 7, 15, 3, rise=2)
    kit.horns(t, 4, top - 1, 9)
    pen(t, 0, 1, 6, 8, (6, 4, "east"), hay_at=(2, 3))
    t.set(4, 1, 6, "minecraft:calcite")
    t.set(3, 0, 5, *v.WATER_SLAB)
    for x in (0, 6):
        for z in (1, 8):
            v.log_post(t, x, z, 1, 2, v.SPRUCE_LOG)
    kit.jigsaw_door(t, 6, 10)
    for z in range(1, 10):
        t.set(7, 0, z, "minecraft:dirt_path")
    t.set(6, 0, 9, "minecraft:dirt_path")
    v.window(t, 3, 2, 10, "north")
    v.window(t, 3, 6, 10, "north")
    v.window(t, 5, 6, 10, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 13, side, shutters="spruce")
    # The bales of wool on a rack, along the path.
    for z, color in ((5, "white"), (6, "white"), (7, "gray")):
        t.set(8, 1, z, *v.slab("minecraft:spruce_slab", "top"))
        t.set(8, 2, z, f"minecraft:{color}_wool")
    kit.loom(t, 2, 11, "east")
    for y in (1, 2):
        t.set(2, y, 12, "minecraft:white_wool")
    kit.barrel(t, 4, 14)
    kit.beds(t, (2, 13, "south"), (6, 13, "south"))
    kit.lamp(t, 4, 12, 3, 3)
    v.job_sign_on(t, 8, 1, 0, *SHEPHERD)
    return t


def wool_tent():
    """The wool tent (Sunreach, 9 x 13): the shepherd lives in a long tent of dark wool with light bands, on poles
    that go through its ridge. A pen with a low wall of mud bricks stands at the street."""
    t = v.open_ground(9, 10, 13, ground=("minecraft:coarse_dirt", None))
    bands = ("brown", "brown", "white", "black", "white", "brown", "brown")
    # The tent: x 0..8, z 6..12, with its ridge along z. The 2 lower steps are 2 blocks high.
    heights = (2, 3, 4, 5, 5, 5, 4, 3, 2)
    v.floor_fill(t, 1, 6, 7, 11, 0, lambda p: "minecraft:red_wool" if p[0] == 4 else "minecraft:orange_wool")
    for z in range(6, 13):
        wool = f"minecraft:{bands[z - 6]}_wool"
        for x, top in enumerate(heights):
            for y in range(1, top + 1):
                if y == top or x in (0, 8) or z == 12 or y == top - 1 and x in (1, 7):
                    t.set(x, y, z, wool)
    # The front: a curtain on each side of the entrance, and the poles.
    for x in (1, 2, 6, 7):
        for y in range(1, heights[x]):
            t.set(x, y, 6, "minecraft:brown_wool" if x in (1, 7) else "minecraft:white_wool")
    for z in (6, 9, 12):
        for y in (6, 7):
            t.set(4, y, z, "minecraft:acacia_fence")
    # The pen, with walls of mud bricks and a gate on the path.
    pen(t, 0, 1, 5, 4, (5, 2, "east"), "acacia", hay_at=(0, 3))
    for x, z in v.ring(0, 1, 5, 4):
        if (x, z) not in ((5, 2), (0, 3)):
            t.set(x, 1, z, "minecraft:mud_brick_wall")
    for x in range(1, 5):
        for z in range(2, 4):
            t.set(x, 0, z, *v.GRASS)
    kit.entrance(t, 6, 6, "minecraft:packed_mud")
    for x in (4, 5, 6):
        t.set(x, 0, 5, "minecraft:packed_mud")
    for z, y, color in ((3, 1, "white"), (4, 1, "white"), (4, 2, "brown")):
        t.set(8, y, z, f"minecraft:{color}_wool")
    kit.beds(t, (3, 10, "south"), (5, 10, "south"))
    kit.loom(t, 2, 8, "east")
    kit.barrel(t, 6, 8)
    kit.chest(t, 6, 9, "west")
    kit.lamp(t, 4, 9, 3)
    v.job_sign_on(t, 7, 1, 0, *SHEPHERD)
    return t


for _culture, _farm, _garden, _fold in (("ashmark", farmstead, trellis_house, fold_house),
                                        ("valeholm", turf_farm, glass_garden, long_fold),
                                        ("sunreach", terrace_farm, water_garden, wool_tent)):
    v.CATALOGUE[f"farmer_{_farm.__name__}"] = kit.trade("farmer", _farm, "farmer", _culture)
    v.CATALOGUE[f"shepherd_{_fold.__name__}"] = kit.trade("shepherd", _fold, "shepherd", _culture)
    for _job, _jungle in (("gardener", False), ("gardener_jungle", True)):
        v.CATALOGUE[f"{_job}_{_garden.__name__}"] = kit.trade(
            "gardener", lambda build=_garden, jungle=_jungle: build(jungle), _job, _culture)
