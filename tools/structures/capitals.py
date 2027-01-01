"""The town halls of a capital: 17 x 21, larger than each town hall of a city (see landmarks.py). An import registers them in
the CATALOGUE of village.py.

Each hall keeps the sign of its culture on a higher building: the clock tower of Ashmark, the steep roof of Valeholm and the
copper domes of Sunreach. No hall has a bed."""
import random

import village as v
from landmarks import (BRASS, PLAIN, QUARTZ, SEA, WHITE, council, desk, landmark, raised_door, raised_floor)
from trades import kit

ANDESITE = "minecraft:polished_andesite"


def dial(t, x, y, z, along="x"):
    """The large face of a clock: a light in a dark cross, with 4 pale corners. The wall goes along x or along z."""
    for a in (-1, 0, 1):
        for b in (-1, 0, 1):
            pos = (x + a, y + b, z) if along == "x" else (x, y + b, z + a)
            if a == b == 0:
                t.set(*pos, "minecraft:ochre_froglight", v.LOG_Y)
            else:
                t.set(*pos, "minecraft:polished_blackstone" if 0 in (a, b) else "minecraft:smooth_quartz")


def belfry_hall():
    """The belfry hall (Ashmark, 17 x 21): 2 storeys of red bricks with pale bands, between 2 gables that go up in steps. A
    high clock tower stands in the middle of the front, with an arcade on each side of the door."""
    t = v.open_ground(17, 34, 21)
    brick, pale, stone = "minecraft:bricks", v.OCHRE, "minecraft:stone_bricks"
    x0, z0, x1, z1 = 1, 5, 15, 19
    raised_floor(t, x0, z0, x1, z1, ANDESITE, "minecraft:spruce_planks")
    v.walls(t, x0, z0, x1, z1, 2, 10, lambda x, y, z, corner: ANDESITE if corner and y < 6 else stone if y < 6
            else pale if y in (6, 10) or corner else brick)
    v.floor_fill(t, x0 + 1, z0 + 1, x1 - 1, z1 - 1, 6, "minecraft:spruce_planks")
    v.floor_fill(t, x0 + 1, z0 + 1, x1 - 1, z1 - 1, 10, "minecraft:spruce_planks")
    # The roof of slate between the stepped gables.
    v.gable_roof(t, z0 - 1, z1 + 1, x0 + 1, x1 - 1, 10, v.ROOF_TILES, along="x")
    for x in (x0, x1):
        for z in range(z0, z1 + 1):
            high = 10 + min(z - z0, z1 - z) + 2
            for y in range(11, high):
                t.set(x, y, z, brick)
            t.set(x, high, z, *v.slab("minecraft:smooth_sandstone_slab"))
        for y in (13, 14):
            t.set(x, y, 12, "minecraft:glass_pane")
    # The clock tower, from the street row of the arcade up.
    a0, a1, b0, b1 = 6, 10, 2, 6
    v.floor_fill(t, a0, b0, a1, b1, 0, ANDESITE)
    v.floor_fill(t, a0, b0, a1, b1, 1, ANDESITE)
    top = 23
    for x in range(a0, a1 + 1):
        for z in range(b0, b1 + 1):
            edge = x in (a0, a1) or z in (b0, b1)
            corner = x in (a0, a1) and z in (b0, b1)
            for y in range(2, top + 1):
                if edge:
                    t.set(x, y, z, pale if y in (6, 10, 16, top) else ANDESITE if corner else brick)
                else:
                    t.set(x, y, z, kit.AIR)
            if not edge:
                for y in (6, 10, 16):
                    t.set(x, y, z, "minecraft:spruce_planks")
    for x in (7, 8, 9):
        for y in (2, 3, 4):
            t.set(x, y, b1, kit.AIR)
        for y in (7, 8):
            t.set(x, y, b1, kit.AIR)
    dial(t, 8, 20, b0)
    dial(t, 8, 20, b1)
    for x in (a0, a1):
        dial(t, x, 20, 4, "z")
    for y in (8, 12, 13, 14):
        t.set(8, y, b0, "minecraft:glass_pane")
    # The spire of green copper.
    copper = v.COPPER_ROOF
    for x, z in v.ring(a0 - 1, b0 - 1, a1 + 1, b1 + 1):
        t.set(x, top + 1, z, *v.slab(copper[1]))
    level = top + 1
    for inset, high in ((0, 2), (1, 3), (2, 3)):
        for y in range(high):
            for x in range(a0 + inset, a1 - inset + 1):
                for z in range(b0 + inset, b1 - inset + 1):
                    if inset == 2 or x in (a0 + inset, a1 - inset) or z in (b0 + inset, b1 - inset):
                        t.set(x, level + y, z, copper[2])
        level += high
    t.set(8, level, 4, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
    # The arcades with their terraces.
    for side in (range(1, 6), range(11, 16)):
        for x in side:
            for z in (3, 4):
                t.set(x, 0, z, ANDESITE)
                t.set(x, 1, z, ANDESITE)
                t.set(x, 6, z, pale)
            t.set(x, 7, 3, "minecraft:stone_brick_wall")
        for x in (side[0], side[2], side[-1]):
            for y in (2, 3, 4, 5):
                t.set(x, y, 3, ANDESITE)
        for x in (side[1], side[3]):
            t.set(x, 5, 3, "minecraft:polished_andesite_slab", {"type": "top", "waterlogged": "false"})
    for x in (1, 15):
        t.set(x, 7, 4, "minecraft:stone_brick_wall")
    for x in (3, 13):
        v.wood_door(t, x, 7, z0, "north", "dark_oak")
        kit.lamp(t, x, 4, 3)
    raised_door(t, 8, b0, "dark_oak", "minecraft:polished_andesite_stairs", ANDESITE)
    # The sign is on a pier of the arcade.
    v.building_sign(t, 13, 4, 2, "town_hall", form="board")
    # The windows.
    for x in (2, 4, 12, 14):
        v.window(t, x, 3, z0, "north", height=2)
    for x in (3, 5, 8, 11, 13):
        v.window(t, x, 3, z1, "south", height=2)
        v.window(t, x, 8, z1, "south", height=2)
    for z in (7, 10, 14, 17):
        for x, out in ((x0, "west"), (x1, "east")):
            v.window(t, x, 3, z, out, height=2)
            v.window(t, x, 8, z, out, height=2)
    # Inside: the hall of the clerks below, the council above.
    v.stair_run(t, 14, 2, 9, "south", 5, clear=3)
    for z in range(3, 16):
        t.set(8, 2, z, "minecraft:red_carpet")
    desk(t, 8, 2, 17)
    desk(t, 4, 2, 17)
    for z in (8, 9, 12, 13):
        for y in (2, 3):
            t.set(2, y, z, "minecraft:bookshelf")
    kit.chest(t, 2, 15, "east", y=2)
    council(t, 5, 11, 13, 7, "dark_oak", "red")
    kit.chest(t, 2, 17, "east", y=7)
    for x, z in ((4, 7), (12, 7), (4, 12), (10, 12), (12, 17), (6, 16)):
        kit.lamp(t, x, z, 3)
        kit.lamp(t, x, z, 8)
    for x, z in ((3, 8), (8, 9), (13, 8), (3, 16), (8, 15), (13, 16), (3, 12), (13, 12), (8, 12)):
        kit.lamp(t, x, z, 11)
    for y in (3, 8, 12, 18):
        kit.lamp(t, 8, 4, y)
    return t


def high_hall():
    """The high hall (Valeholm, 17 x 21): a wide hall of dark logs under a very steep roof of slate with white edges. A porch with
    its own gable stands in front of it, and a small turret rides on the ridge."""
    rng = random.Random(3621)
    t = v.open_ground(17, 32, 21)
    plinth = "minecraft:cobbled_deepslate"
    look = kit.Look(plinth, v.DARK_STRIPPED, v.DARK_LOG, v.ROOF_TILES, kit.BIRCH_ROOF, logs=True, gable=v.DAUB)
    raised_floor(t, 2, 6, 14, 19, plinth, "minecraft:spruce_planks")
    ridge = kit.house(t, look, 2, 6, 14, 19, 6, rise=2, y0=2, floor=False,
                      posts=((5, 6), (11, 6), (2, 10), (2, 14), (14, 10), (14, 14), (5, 19), (11, 19)))
    # The porch: a small house in front of the hall, open at the street.
    raised_floor(t, 5, 3, 11, 5, plinth, "minecraft:spruce_planks")
    porch = kit.house(t, look, 5, 3, 11, 6, 6, rise=2, y0=2, floor=False, verge=(1, 0))
    for x in range(6, 11):
        for y in range(2, 7):
            t.set(x, y, 6, kit.AIR)
    v.log_beam(t, 6, 6, 10, 6, 7, v.DARK_LOG)
    for y in range(7, porch):
        for x in range(6, 11):
            if t.get(x, y, 6) in (None, kit.AIR):
                t.set(x, y, 6, v.DAUB)
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if "birch" in name)
    for row, high in ((2, porch), (5, ridge), (20, ridge)):
        kit.horns(t, 8, high, row, "birch")
    # The frame of the back gable and of the front gable.
    for z in (6, 19):
        v.log_beam(t, 4, z, 12, z, 11, v.DARK_LOG)
        v.log_beam(t, 6, z, 10, z, 15, v.DARK_LOG)
    for x in (7, 9):
        t.set(x, 9, 19, "minecraft:glass_pane")
        t.set(x, 13, 19, "minecraft:glass_pane")
        t.set(x, 9, 3, "minecraft:glass_pane")
    # The turret on the ridge.
    for x in (7, 8, 9):
        for z in (12, 13, 14):
            for y in range(ridge - 2, ridge + 4):
                corner = x != 8 and z != 13
                t.set(x, y, z, v.DARK_LOG if corner else v.DAUB if y > ridge else "minecraft:deepslate_tiles")
            t.set(x, ridge + 4, z, "minecraft:deepslate_tiles")
    for y in (ridge + 5, ridge + 6):
        t.set(8, y, 13, "minecraft:deepslate_tiles")
    # The door in the porch, the sign and the windows.
    raised_door(t, 8, 3, "dark_oak", "minecraft:cobbled_deepslate_stairs", "minecraft:cobblestone")
    v.building_sign(t, 13, 3, 5, "town_hall", form="board")
    for x in (6, 10):
        v.window(t, x, 3, 3, "north", height=2)
    for z in (8, 12, 16):
        for x, side in ((2, "west"), (14, "east")):
            v.window(t, x, 3, z, side, height=2)
    for x in (4, 8, 12):
        v.window(t, x, 3, 19, "south", height=2)
    # The 2 long cloths of the council hang on the posts of the porch.
    for x in (5, 11):
        for y in range(4, 8):
            t.set(x, y, 2, "minecraft:yellow_wool" if y == 6 else "minecraft:blue_wool")
    # The 2 chimneys out of the line of the roof.
    for x in (0, 16):
        v.stack(t, x, 12, x, 13, 1, 15, lambda p: v.rubble(rng))
    # Inside: the hall is open up to the roof, with tables on the 2 sides and the seat of the chief at the end.
    for z in range(4, 16):
        t.set(8, 2, z, "minecraft:blue_carpet")
    for x in range(6, 11):
        t.set(x, 2, 17, "minecraft:spruce_planks")
    t.set(8, 2, 17, "minecraft:dark_oak_stairs", v.stairs("south"))
    for x in (6, 10):
        t.set(x, 3, 17, *v.candle(None, 3))
    desk(t, 4, 2, 18)
    for z0 in (8, 14):
        for z in (z0, z0 + 1, z0 + 2):
            for x in (5, 11):
                v.cloth_table(t, x, 2, z, "spruce", "minecraft:white_carpet")
    for x, side in ((3, "east"), (13, "west")):
        t.set(x, 2, 12, "minecraft:furnace", {"facing": side, "lit": "true"})
    kit.chest(t, 13, 18, "west", y=2)
    for z in (9, 16):
        v.log_beam(t, 3, z, 13, z, 7, v.DARK_LOG)
        for x in (4, 12):
            kit.lamp(t, x, z, 3)
    for x in (4, 12):
        v.log_beam(t, x, 12, x, 12, 7, v.DARK_LOG)
    v.log_beam(t, 3, 12, 13, 12, 7, v.DARK_LOG)
    for x in (4, 12):
        kit.lamp(t, x, 12, 3)
    kit.lamp(t, 7, 4, 4, 2)
    return t


def crown_palace():
    """The crown palace (Sunreach, 17 x 21): 2 storeys of pale stone with sea-green bands, a loggia of 3 arches and 4 corner
    towers with copper tops. A large dome of green copper stands over the room of the council."""
    t = v.open_ground(17, 30, 21)
    x0, z0, x1, z1 = 1, 5, 15, 19
    raised_floor(t, x0, 2, x1, z1, "minecraft:cut_sandstone", PLAIN)
    v.walls(t, x0, z0, x1, z1, 2, 5, lambda x, y, z, corner: QUARTZ if corner else PLAIN)
    v.floor_fill(t, x0, 2, x1, z1, 6, lambda p: SEA if p[0] in (x0, x1) or p[1] in (2, z1) else "minecraft:acacia_planks")
    v.walls(t, x0, z0, x1, z1, 7, 10, lambda x, y, z, corner: QUARTZ if corner else WHITE)
    v.floor_fill(t, x0, z0, x1, z1, 11, lambda p: SEA if p[0] in (x0, x1) or p[1] in (z0, z1) else PLAIN)
    kit.parapet(t, x0, z0, x1, z1, 12, "merlons", QUARTZ)
    # The loggia: 3 arches, and the balcony on them.
    for x in range(3, 14):
        t.set(x, 5, 2, QUARTZ)
        t.set(x, 7, 2, "minecraft:sandstone_wall")
    for x in (3, 6, 10, 13):
        for y in (2, 3, 4):
            t.set(x, y, 2, "minecraft:quartz_pillar", v.LOG_Y)
    for x, side in ((4, "west"), (5, "east"), (7, "west"), (9, "east"), (11, "west"), (12, "east")):
        t.set(x, 4, 2, "minecraft:smooth_quartz_stairs", v.stairs(side, "top"))
    # The 4 towers.
    for cx in (1, 15):
        for cz, high in ((3, 16), (18, 14)):
            for x in range(cx - 1, cx + 2):
                for z in range(cz - 1, cz + 2):
                    for y in range(1, high):
                        corner = x != cx and z != cz
                        t.set(x, y, z, SEA if y in (6, 11) else QUARTZ if corner or y == high - 1 else WHITE)
                    t.set(x, high, z, BRASS)
                    if x == cx or z == cz:
                        t.set(x, high + 1, z, BRASS)
            t.set(cx, high + 2, cz, BRASS)
    for cx in (1, 15):
        for y in (8, 9):
            t.set(cx, y, 2, "minecraft:light_blue_stained_glass")
    # The dome: a drum with windows, open to the room below it.
    cells = v.disc(8, 12, 4.4)
    for x, z in v.disc(8, 12, 3.4):
        t.set(x, 11, z, kit.AIR)
    top = v.dome(t, cells, 12, lambda p: "minecraft:light_blue_stained_glass" if p[1] == 13 and (p[0] == 8 or p[2] == 12)
                 else QUARTZ if p[1] < 15 else SEA, rises=(4, 2, 1), cap=SEA)
    t.set(8, top + 1, 12, BRASS)
    t.set(8, top + 2, 12, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
    # The doors, the sign and the windows.
    v.wood_door(t, 8, 2, z0, "north", "jungle")
    kit.entrance(t, 8, 1, PLAIN)
    for x in (7, 8, 9):
        t.set(x, 0, 1, PLAIN)
        t.set(x, 1, 1, "minecraft:smooth_sandstone_stairs", v.stairs("south"))
    v.wood_door(t, 8, 7, z0, "north", "jungle")
    v.building_sign(t, 15, 4, 1, "town_hall", form="board")
    for x in (4, 6, 10, 12):
        for y in (3, 8):
            v.window(t, x, y, z0, "north", height=2)
    for x in (4, 6, 8, 10, 12):
        for y in (3, 8):
            v.window(t, x, y, z1, "south", height=2)
    for z in (7, 10, 14):
        for x, side in ((x0, "west"), (x1, "east")):
            v.window(t, x, 3, z, side, height=2)
            v.window(t, x, 8, z, side, height=2)
    # Inside: the hall of the clerks below, the council under the dome.
    v.stair_run(t, 14, 2, 8, "south", 5, "minecraft:smooth_sandstone_stairs", clear=3)
    for z in range(6, 16):
        for x in (7, 8, 9):
            t.set(x, 2, z, "minecraft:cyan_carpet" if x == 8 else "minecraft:orange_carpet")
    desk(t, 8, 2, 17)
    desk(t, 4, 2, 17)
    kit.chest(t, 2, 12, "east", y=2)
    for z in (8, 14):
        t.set(2, 2, z, "minecraft:decorated_pot", {"facing": "east", "cracked": "false", "waterlogged": "false"})
    council(t, 5, 11, 12, 7, "acacia", "orange")
    kit.chest(t, 2, 15, "east", y=7)
    for x, z in ((3, 7), (6, 10), (10, 10), (12, 7), (4, 14), (12, 15), (6, 17)):
        kit.lamp(t, x, z, 3)
    for x, z in ((3, 7), (8, 7), (12, 7), (3, 13), (3, 17), (8, 17), (12, 17), (13, 11)):
        kit.lamp(t, x, z, 8)
    kit.lamp(t, 8, 12, 9, 2)
    for x in (4, 7, 9, 12):
        kit.lamp(t, x, 3, 3)
    return t


for _build, _culture in ((belfry_hall, "ashmark"), (high_hall, "valeholm"), (crown_palace, "sunreach")):
    v.CATALOGUE[_build.__name__] = landmark("town_hall", _build, _culture)
