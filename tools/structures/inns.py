"""The coaching inns: 17 x 21, larger than each tavern of a town (see landmarks.py). An import registers them in the
CATALOGUE of village.py.

Each inn has a yard for the caravans that a player sees from the street: stalls with hay and water, a room for the
guests and the large sign of the taverns. The guests sleep on pallets: no inn has a bed of the village."""
import random

import village as v
from landmarks import BRASS, PLAIN, QUARTZ, RED_SAND, SEA, landmark
from trades import kit

COBBLE = "minecraft:cobblestone"
SPRUCE = "minecraft:spruce_planks"


def cross_gable(t, x0, x1, z0, rows, y, roof, rise=1, other=None):
    """The rows of a gable roof along z, from the row z0 to the south, that go into a roof along x behind them. other(z)
    is the layer of the roof behind at the row z: each row keeps only the part of the gable above it."""
    for z in range(z0, z0 + rows):
        ring = 0
        while other and y + ring * rise <= other(z) and x0 + ring <= x1 - ring:
            ring += 1
        if x0 + ring <= x1 - ring:
            v.gable_roof(t, x0 + ring, x1 - ring, z, z, y + ring * rise, roof, rise, hollow_ridge=rise > 1)


def seats(t, x, z, wood="spruce", y=1):
    """A table with a bench on its north side and on its south side."""
    v.cloth_table(t, x, y, z, wood, "minecraft:white_carpet")
    t.set(x, y, z - 1, f"minecraft:{wood}_stairs", v.stairs("north"))
    t.set(x, y, z + 1, f"minecraft:{wood}_stairs", v.stairs("south"))


def coach(t, x, z, wood, cloth):
    """A travel coach of 2 x 3 blocks at the position (x, z): 4 wheels, a cabin with windows and a roof of cloth."""
    for a in (x, x + 1):
        out = "west" if a == x else "east"
        for b in (z, z + 2):
            t.set(a, 1, b, "minecraft:grindstone", {"face": "wall", "facing": out})
        t.set(a, 1, z + 1, *v.slab(f"minecraft:{wood}_slab", "top"))
        for b in (z, z + 1, z + 2):
            t.set(a, 2, b, f"minecraft:{wood}_planks" if b != z + 1 else "minecraft:glass")
            t.set(a, 3, b, f"minecraft:{cloth}_carpet")


# ---------------------------------------------------------------- Ashmark

def post_house():
    """The post house (Ashmark, 17 x 21): 2 gables with a dark frame and white panels look at the street, with a high
    carriage arch between them. The yard behind it has a gallery with the doors of the guest rooms, an open stable and a
    coach."""
    rng = random.Random(1341)
    t = v.open_ground(17, 22, 21)
    v.floor_fill(t, 0, 0, 16, 20, 0, lambda p: "minecraft:gravel" if (p[0] * 3 + p[1]) % 5 == 0 else COBBLE)
    look = kit.Look("minecraft:stone_bricks", v.DAUB, v.DARK_LOG, v.TILE_ROOF, None, wood="dark_oak")
    # The front range: a ground floor of stone, a storey of timber frame, a roof along the street.
    v.walls(t, 1, 2, 15, 8, 1, 4, lambda x, y, z, corner: v.rubble(rng) if y == 1 else v.stone_mix(rng, 0.08))
    ridge = kit.house(t, look, 1, 2, 15, 8, 9, along="x", y0=5, floor=False,
                      posts=((6, 2), (10, 2), (3, 2), (13, 2), (6, 8), (10, 8), (1, 5), (15, 5)))
    v.floor_fill(t, 2, 3, 14, 7, 5, SPRUCE)
    v.floor_fill(t, 2, 3, 5, 7, 0, SPRUCE)
    v.floor_fill(t, 11, 3, 14, 7, 0, SPRUCE)
    # The 2 gables to the street.
    for x0, x1 in ((0, 6), (10, 16)):
        for x in range(x0 + 1, x1):
            for y in range(9, ridge + 1):
                t.set(x, y, 1, kit.AIR)
                t.set(x, y + 1, 2, kit.AIR)
        cross_gable(t, x0, x1, 1, 4, 9, v.TILE_ROOF, other=lambda z: 8 + z - 1)
        v.gable_wall(t, x0, x1, 2, 9, 1, lambda p, m=(x0 + x1) // 2: (v.DARK_LOG, v.LOG_Y) if p[0] == m
                     else (v.DAUB, None))
        for x in (x0 + 2, x0 + 4):
            v.window(t, x, 7, 2, "north", height=2)
    # The carriage arch: 3 wide and 4 high, through the range.
    for z in range(2, 9):
        for y in range(1, 5):
            for x in (7, 8, 9):
                t.set(x, y, z, kit.AIR)
            for x in (6, 10):
                t.set(x, y, z, v.rubble(rng) if y == 1 else v.stone_mix(rng, 0.08))
    for z in (2, 8):
        t.set(8, 4, z, *v.slab("minecraft:stone_brick_slab", "top"))
        t.set(7, 4, z, "minecraft:stone_brick_stairs", v.stairs("west", "top"))
        t.set(9, 4, z, "minecraft:stone_brick_stairs", v.stairs("east", "top"))
    for x in (7, 8, 9):
        v.window(t, x, 7, 2, "north", height=2)
    kit.lamp(t, 8, 5, 3)
    kit.entrance(t, 8, 9, "minecraft:dirt_path")
    v.tavern_sign(t, 6, 6, 1)
    v.tavern_sign(t, 10, 6, 1)
    # The chimneys of the common room and of the kitchen.
    for x in (5, 11):
        v.stack(t, x, 7, x, 7, 1, ridge + 2, lambda p: v.stone_mix(rng, 0.1))
    # The common room on the west, the kitchen on the east.
    v.wood_door(t, 6, 1, 4, "east", "dark_oak")
    v.wood_door(t, 10, 1, 4, "west", "dark_oak")
    for x in (3, 13):
        v.window(t, x, 2, 2, "north", height=2)
    for x, out in ((1, "west"), (15, "east")):
        v.window(t, x, 2, 5, out, height=2)
        v.window(t, x, 7, 4, out, height=2)
    seats(t, 2, 4)
    for z in (6, 7):
        kit.barrel(t, 2, z, 1, "east")
    kit.barrel(t, 2, 7, 2, "east")
    t.set(4, 1, 6, *v.slab("minecraft:spruce_slab", "top"))
    t.set(4, 1, 7, *v.slab("minecraft:spruce_slab", "top"))
    t.set(13, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "false"})
    t.set(12, 1, 7, "minecraft:furnace", {"facing": "north", "lit": "false"})
    t.set(14, 1, 7, "minecraft:crafting_table")
    kit.barrel(t, 14, 3)
    kit.vat(t, 14, 4)
    for x in (3, 12):
        kit.lamp(t, x, 5, 3)
    # The west wing: 2 guest rooms over the store, with their doors on the gallery.
    wing = kit.house(t, look, 1, 9, 5, 19, 8, y0=5, floor=False, verge=(0, 1), posts=((5, 14), (1, 14)))
    v.walls(t, 1, 9, 5, 19, 1, 4, lambda x, y, z, corner: v.rubble(rng) if y == 1 else v.stone_mix(rng, 0.08))
    v.floor_fill(t, 2, 9, 4, 18, 5, SPRUCE)
    v.floor_fill(t, 2, 9, 4, 18, 0, SPRUCE)
    for z in (8, 9):
        for x in (2, 3, 4):
            for y in (6, 7, 8):
                t.set(x, y, z, kit.AIR if z == 9 or x == 3 and y < 8 else v.DAUB)
            for y in (1, 2, 3, 4):
                t.set(x, y, 9, kit.AIR)
    for x in (2, 3, 4):
        for y in (6, 7, 8):
            t.set(x, y, 14, kit.AIR if x == 3 and y < 8 else v.DAUB)
    v.wood_door(t, 5, 1, 12, "east", "dark_oak")
    v.wood_door(t, 5, 6, 11, "east", "dark_oak")
    for z in (11, 17):
        v.window(t, 1, 7, z, "west")
        v.window(t, 1, 2, z, "west")
    v.window(t, 5, 2, 16, "east", height=2)
    v.window(t, 5, 7, 16, "east")
    v.window(t, 3, 7, 19, "south", height=2)
    v.window(t, 3, 2, 19, "south", height=2)
    # The gallery: a floor on posts, a rail, and the stair from the yard.
    for z in range(9, 15):
        for x in (6, 7):
            t.set(x, 5, z, SPRUCE)
        if z < 14:
            t.set(7, 6, z, "minecraft:dark_oak_fence")
    for z in (9, 13):
        v.log_post(t, 7, z, 1, 4, v.DARK_LOG)
    v.stair_run(t, 7, 1, 19, "north", 5, "minecraft:dark_oak_stairs")
    for k in range(1, 5):
        for y in range(1, k + 1):
            t.set(7, y, 19 - k, SPRUCE)
    # The guest rooms: 2 in the wing, 2 in the front range.
    for x, z, color in ((2, 12, "red"), (2, 17, "white"), (4, 18, "red"), (2, 3, "white"), (14, 3, "red"),
                        (12, 3, "white")):
        v.pallet(t, x, 6, z, color)
    for x, z, side in ((2, 10, "east"), (2, 15, "east"), (4, 3, "south"), (14, 6, "west")):
        kit.chest(t, x, z, side, y=6)
    for x, z in ((3, 11), (3, 17), (3, 5), (8, 5), (13, 5)):
        kit.lamp(t, x, z, 7)
    for z in (11, 17):
        kit.lamp(t, 3, z, 2)
    for z in (13, 15, 18):
        kit.barrel(t, 2, z)
    kit.chest(t, 4, 18, "west")
    # The stable on the east side of the yard: 3 stalls under a roof of tiles.
    v.walls(t, 11, 9, 15, 19, 1, 4, lambda x, y, z, corner: kit.AIR if x == 11 and not corner and z % 3
            else (v.DARK_LOG, v.LOG_Y) if x == 11 else v.rubble(rng) if y == 1 else SPRUCE)
    v.log_beam(t, 11, 9, 11, 19, 4, v.DARK_LOG)
    v.gable_roof(t, 10, 16, 9, 20, 4, v.TILE_ROOF)
    v.gable_wall(t, 10, 16, 19, 4, 1, lambda p: (SPRUCE, None))
    for z in (12, 15):
        for x in (13, 14):
            t.set(x, 1, z, "minecraft:spruce_fence")
    for z in (10, 13, 16):
        t.set(14, 1, z, "minecraft:hay_block", v.LOG_Y)
        t.set(14, 1, z + 1, *v.WATER_CAULDRON)
        t.set(13, 0, z, "minecraft:dirt")
    for z in (11, 17):
        kit.lamp(t, 13, z, 3)
    # The yard: the coach and a trough.
    coach(t, 8, 16, "mangrove", "black")
    return t


# ---------------------------------------------------------------- Valeholm

def guest_hall():
    """The guest hall (Valeholm, 17 x 21): a high hall of dark logs with a roof of straw stands across the back of a yard.
    2 houses go from the hall to the street, with their crossed boards: the stable on the west, the room of the guests on
    the east. The yard is open at the street."""
    t = v.open_ground(17, 26, 21)
    look = kit.Look(COBBLE, v.SPRUCE_LOG, v.DARK_LOG, kit.THATCH, kit.DARK_ROOF, logs=True, gable=SPRUCE)
    red = "minecraft:stripped_mangrove_log"
    ridge = kit.house(t, look, 1, 11, 15, 19, 5, along="x", rise=2,
                      posts=((6, 11), (10, 11), (6, 19), (10, 19), (1, 15), (15, 15)))
    for x0, x1 in ((1, 5), (11, 15)):
        top = kit.house(t, look, x0, 3, x1, 10, 4, rise=2, verge=(1, 0), posts=((x0, 6), (x1, 6)))
        cross_gable(t, x0 - 1, x1 + 1, 11, 3, 4, kit.THATCH, 2, other=lambda z: 5 + 2 * (z - 10))
        kit.horns(t, x0 + 2, top, 2, "mangrove")
        for x in (x0 + 1, x0 + 3):
            t.set(x, 5, 3, SPRUCE)
    # The yard.
    v.floor_fill(t, 6, 1, 10, 10, 0, lambda p: "minecraft:gravel" if sum(p) % 4 == 0 else COBBLE)
    kit.jigsaw_door(t, 8, 11, "mangrove")
    # The gate of the yard: 2 red posts with a beam and the sign.
    for x in (6, 10):
        v.log_post(t, x, 2, 1, 5, red)
    v.log_beam(t, 6, 2, 10, 2, 6, red)
    kit.horns(t, 8, 7, 2, "mangrove")
    t.set(8, 7, 2, red, v.LOG_Y)
    v.building_sign(t, 8, 5, 2, "tavern", form="hanging", size="large")
    # The gable over the door of the hall, and the shields on it.
    for x, color in ((6, "red"), (7, "white"), (9, "white"), (10, "red")):
        t.set(x, 4, 11, f"minecraft:{color}_terracotta")
    for x in (7, 9):
        v.window(t, x, 2, 11, "north", height=2)
    # The smoke louvre on the ridge.
    for x in (7, 9):
        for z in (14, 16):
            for y in (ridge, ridge + 1):
                t.set(x, y, z, "minecraft:dark_oak_fence")
    for x in (7, 8, 9):
        for z in (14, 15, 16):
            edge = x != 8 or z != 15
            t.set(x, ridge + 2, z, *(v.slab("minecraft:dark_oak_slab") if edge else ("minecraft:dark_oak_planks", None)))
    t.set(8, ridge + 1, 15, *v.LIT_CAMPFIRE)
    # The hall: the long hearth in stone, the tables, the bar at the east end, the kitchen at the west end.
    for x in range(7, 10):
        t.set(x, 0, 15, "minecraft:cobblestone")
        t.set(x, 1, 15, "minecraft:cobblestone_slab", {"type": "bottom", "waterlogged": "false"})
    t.set(8, 1, 15, "minecraft:campfire", {"facing": "east", "lit": "true", "signal_fire": "false",
                                           "waterlogged": "false"})
    for x in (5, 11):
        seats(t, x, 14)
        seats(t, x, 17)
    t.set(13, 1, 14, *v.slab("minecraft:spruce_slab", "top"))
    for z in (13, 15, 16):
        kit.barrel(t, 14, z, 1, "west")
    for z in (15, 16):
        kit.barrel(t, 14, z, 2, "west")
    t.set(2, 1, 14, "minecraft:smoker", {"facing": "east", "lit": "false"})
    t.set(2, 1, 15, "minecraft:furnace", {"facing": "east", "lit": "false"})
    t.set(2, 1, 17, "minecraft:crafting_table")
    kit.vat(t, 2, 18)
    for x in (4, 8, 12):
        v.window(t, x, 2, 19, "south", height=2)
    for x, out in ((1, "west"), (15, "east")):
        for z in (13, 17):
            v.window(t, x, 2, z, out, height=2)
        for z in (14, 16):
            t.set(x, 7, z, "minecraft:glass_pane")
    for x in (4, 12):
        v.log_beam(t, x, 12, x, 18, 6, v.DARK_LOG)
        for z in (13, 17):
            kit.lamp(t, x, z, 3, 1)
    # The stable: 2 wide openings on the yard, and the stalls.
    for z in (4, 5, 7, 8):
        for y in (1, 2, 3):
            t.set(5, y, z, kit.AIR)
    t.set(5, 1, 9, "minecraft:cobblestone")
    for x in (2, 3):
        t.set(x, 1, 6, "minecraft:spruce_fence")
    for z in (4, 8):
        t.set(2, 1, z, "minecraft:hay_block", v.LOG_Y)
        t.set(2, 1, z + 1, *v.WATER_CAULDRON)
    for z in (5, 8):
        kit.lamp(t, 3, z, 3)
        v.window(t, 1, 3, z, "west")
        v.window(t, 15, 2, z, "east", height=2)
    # The room of the guests.
    v.wood_door(t, 11, 1, 7, "west", "mangrove")
    for z, color in ((4, "red"), (6, "white"), (9, "red")):
        v.pallet(t, 14, 1, z, color)
    v.pallet(t, 12, 1, 4, "white")
    kit.chest(t, 12, 9, "north")
    for z in (5, 8):
        kit.lamp(t, 13, z, 3)
    for x in (3, 13):
        v.window(t, x, 2, 3, "north", height=2)
        t.set(x, 7, 3, "minecraft:glass_pane")
    # The sled of the travellers, and the lights of the yard.
    t.set(9, 1, 8, "minecraft:spruce_trapdoor", {"facing": "north", "half": "bottom", "open": "false",
                                                 "powered": "false", "waterlogged": "false"})
    kit.barrel(t, 10, 9)
    kit.barrel(t, 10, 10)
    kit.barrel(t, 10, 10, 2)
    t.set(6, 1, 10, "minecraft:hay_block", v.LOG_Y)
    return t


# ---------------------------------------------------------------- Sunreach

def caravanserai():
    """The caravanserai (Sunreach, 17 x 21): 4 closed ranges of red sandstone around a large court with a pool. A white
    portal with a high arch stands in the middle of the front, between 2 round towers with copper domes. The caravans rest
    in the east arcade, and the guests in the west arcade."""
    t = v.open_ground(17, 24, 21)
    v.floor_fill(t, 0, 0, 16, 1, 0, PLAIN)
    kit.flat_house(t, 0, 2, 16, 20, 5, RED_SAND, QUARTZ, base="minecraft:cut_red_sandstone", band=QUARTZ, roof=PLAIN)
    # The court, open to the sky, with an arcade on its 4 sides.
    x0, z0, x1, z1 = 4, 7, 12, 16
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 6, z, kit.AIR)
            t.set(x, 0, z, "minecraft:cut_sandstone" if (x + z) % 2 else PLAIN)
    for x, z in v.ring(x0, z0, x1, z1):
        pier = x in (x0, 8, x1) and z in (z0, z1) and (x, z) != (8, z0) or x in (x0, x1) and z in (10, 13)
        t.set(x, 5, z, QUARTZ)
        t.set(x, 6, z, SEA)
        if pier:
            for y in (1, 2, 3, 4):
                t.set(x, y, z, "minecraft:quartz_pillar", v.LOG_Y)
    # The pool with its edge.
    for x in (7, 8, 9):
        for z in (11, 12):
            t.set(x, 0, z, "minecraft:water")
    # The parapet and the storey over the front range.
    kit.parapet(t, 0, 2, 16, 20, 7, "merlons", QUARTZ)
    v.walls(t, 3, 2, 13, 6, 7, 10, lambda x, y, z, corner: QUARTZ if corner or y == 10 else RED_SAND)
    v.floor_fill(t, 3, 2, 13, 6, 11, lambda p: SEA if p[0] in (3, 13) or p[1] in (2, 6) else PLAIN)
    kit.parapet(t, 3, 2, 13, 6, 12, "merlons", QUARTZ)
    for x in (5, 8, 11):
        v.window(t, x, 8, 6, "south", height=2)
    # The portal: a high frame with a pointed arch in front of the door.
    for x in range(5, 12):
        for y in range(1, 15):
            edge = x in (5, 11) or y in (13, 14)
            half = 2 if y < 8 else {8: 2, 9: 1, 10: 1, 11: 0}.get(y, -1)
            t.set(x, y, 1, kit.AIR if abs(x - 8) <= half else QUARTZ if edge else SEA if (x + y) % 2 and y > 7
                  else "minecraft:calcite")
    for x in range(6, 11):
        for y in range(1, 12):
            t.set(x, y, 2, "minecraft:orange_terracotta" if y > 4 and (x + y) % 2 else "minecraft:calcite")
    for x in (5, 7, 9, 11):
        t.set(x, 15, 1, QUARTZ)
    kit.jigsaw_door(t, 8, 2, "jungle", path=PLAIN)
    for x in (7, 9):
        v.window(t, x, 8, 2, "north")
    v.building_sign(t, 8, 5, 1, "tavern", form="board", size="large")
    # The 2 towers at the corners of the front.
    for cx in (2, 14):
        cells = v.disc(cx, 3, 2.3)
        for x, z in v.edge(cells):
            if not t.inside(x, 1, z):
                continue
            for y in range(1, 14):
                t.set(x, y, z, SEA if y in (6, 12) else QUARTZ if y == 13 else RED_SAND)
        for x, z in cells - v.edge(cells):
            for y in range(1, 13):
                t.set(x, y, z, PLAIN if y in (6, 12) else kit.AIR)
            for y in (13, 14, 15):
                t.set(x, y, z, PLAIN)
        top = v.dome(t, cells, 14, lambda p: BRASS, rises=(2, 1), cap=BRASS)
        t.set(cx, top + 1, 3, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
        for y in (3, 9):
            v.window(t, cx, y, 1, "north", height=2)
        kit.lamp(t, cx, 3, 3)
        kit.lamp(t, cx, 3, 9)
    # The windows of the ranges.
    for z in (9, 12, 15):
        v.window(t, 0, 3, z, "west")
        v.window(t, 16, 3, z, "east")
    for x in (4, 8, 12):
        v.window(t, x, 2, 20, "south", height=2)
    # The room of the merchants over the front range, and its stair.
    v.stair_run(t, 5, 1, 5, "east", 6, "minecraft:smooth_sandstone_stairs")
    for x, color in ((6, "orange"), (10, "cyan")):
        v.cloth_table(t, x, 7, 3, "acacia", f"minecraft:{color}_carpet")
        t.set(x - 1, 7, 3, "minecraft:acacia_stairs", v.stairs("west"))
        t.set(x + 1, 7, 3, "minecraft:acacia_stairs", v.stairs("east"))
    for x in (6, 10):
        kit.lamp(t, x, 4, 8)
    # The east arcade: 3 stalls for the animals of the caravans.
    for z in (8, 11, 14):
        t.set(15, 1, z, "minecraft:hay_block", v.LOG_Y)
        t.set(15, 1, z + 1, *v.WATER_CAULDRON)
    for z in (10, 13):
        for x in (14, 15):
            t.set(x, 1, z, "minecraft:acacia_fence")
    # The west arcade: the pallets of the guests.
    for z, color in ((8, "orange"), (10, "white"), (12, "orange"), (14, "white")):
        v.pallet(t, 1, 1, z, color)
        kit.chest(t, 1, z + 1, "east")
    # The back range: the kitchen, the bar and the tables.
    t.set(2, 1, 19, "minecraft:smoker", {"facing": "north", "lit": "false"})
    t.set(3, 1, 19, "minecraft:furnace", {"facing": "north", "lit": "false"})
    t.set(1, 1, 18, "minecraft:crafting_table")
    for x in (13, 14, 15):
        kit.barrel(t, x, 19)
    kit.barrel(t, 14, 19, 2)
    for x in (13, 14):
        t.set(x, 1, 17, "minecraft:smooth_quartz_slab", {"type": "top", "waterlogged": "false"})
    for x in (6, 10):
        v.cloth_table(t, x, 1, 18, "acacia", "minecraft:orange_carpet")
        t.set(x - 1, 1, 18, "minecraft:acacia_stairs", v.stairs("west"))
        t.set(x + 1, 1, 18, "minecraft:acacia_stairs", v.stairs("east"))
    # The shades of striped cloth: one in the court, one on the roof.
    kit.shade(t, 9, 13, 11, 15, 1, 4, ("orange", "white"))
    kit.barrel(t, 10, 14)
    kit.shade(t, 10, 17, 14, 19, 7, 9, ("orange", "white"))
    kit.lamp(t, 12, 18, 7)
    for x, z in ((2, 9), (2, 14), (14, 9), (14, 14), (6, 18), (10, 18), (14, 18), (2, 18), (7, 4), (3, 6), (13, 6)):
        kit.lamp(t, x, z, 3)
    return t


for _build, _culture in ((post_house, "ashmark"), (guest_hall, "valeholm"), (caravanserai, "sunreach")):
    v.CATALOGUE[_build.__name__] = landmark("tavern", _build, _culture)
