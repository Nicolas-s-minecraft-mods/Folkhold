"""The taverns, the churches and the market halls of the cultures Valeholm and Sunreach, and the town halls of the 3
cultures. An import registers them in the CATALOGUE of village.py.

Each landmark has a shape that no house of its culture has: a player finds the landmark from the gate of the village.
The size of each landmark is the size of a home of its culture (see StreetStyle in the Java code), or of a class of
plots near the plaza."""
import random

import village as v
from trades import kit

WHITE = "minecraft:calcite"
PIER = "minecraft:cut_sandstone"
PLAIN = "minecraft:smooth_sandstone"
SEA = "minecraft:waxed_oxidized_cut_copper"
RED_SAND = "minecraft:smooth_red_sandstone"
QUARTZ = "minecraft:smooth_quartz"
BRASS = "minecraft:waxed_copper_block"
AIR = kit.AIR


def skirt(t, x0, z0, x1, z1, y, rings, roof):
    """A roof with 4 slopes around a higher box: each ring of stairs is 1 block in and 1 layer up."""
    for k in range(rings):
        cells = {(x, z) for x in range(x0 + k, x1 - k + 1) for z in range(z0 + k, z1 - k + 1)}
        for x, z in v.edge(cells):
            t.set(x, y + k, z, roof[0], v.slope_stair(cells, x, z))


def beam(t, x0, z0, x1, z1, y, name=v.DARK_LOG):
    """A closed frame of beams on the edge of a box."""
    for x, z in v.ring(x0, z0, x1, z1):
        t.set(x, y, z, name, {"axis": "x" if z in (z0, z1) else "z"})


def altar(t, x, z, block, stair):
    """An altar with 3 candles against the back wall, and a seat on each side."""
    v.put(t, x, 1, z, block)
    v.put(t, x, 2, z, v.candle("white", 3))
    for side in (-1, 1):
        v.put(t, x + side, 1, z, v.stair(stair, "south"))
        v.put(t, x + side, 2, z, v.candle(None, 1))


# ---------------------------------------------------------------- Valeholm

def stave_church():
    """The stave church (Valeholm, 13 x 17): 3 steep roofs of dark shingles stand one over the other. A low gallery goes
    around the nave, the nave rises over it, and a bell turret with a spire stands on the ridge. Dragon heads look out
    of the gables. Inside, tall posts carry the nave."""
    t = v.open_ground(13, 28, 17)
    plank, post = "minecraft:spruce_planks", v.DARK_LOG
    v.floor_fill(t, 1, 2, 11, 15, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 11) or p[1] in (2, 15) else plank)
    # The gallery: low walls and a roof on the 4 sides.
    v.walls(t, 1, 2, 11, 15, 1, 3, lambda x, y, z, corner: (post, v.LOG_Y) if corner or z in (5, 8, 9, 12) and x in (1, 11)
            or x in (4, 8) else "minecraft:cobblestone" if y == 1 else plank)
    skirt(t, 0, 1, 12, 16, 3, 3, kit.DARK_ROOF)
    # The nave: posts, a frame of beams on them, and the high walls with the windows.
    for x in (3, 9):
        for z in (4, 7, 10, 13):
            v.log_post(t, x, z, 1, 4, post)
    beam(t, 3, 4, 9, 13, 5)
    v.walls(t, 3, 4, 9, 13, 6, 8, lambda x, y, z, corner: (post, v.LOG_Y) if corner or z in (7, 10) and x in (3, 9)
            else plank)
    top = v.gable_roof(t, 2, 10, 3, 14, 8, kit.DARK_ROOF, 2, hollow_ridge=True)
    for row in (3, 14):
        v.gable_roof(t, 2, 10, row, row, 8, kit.MANGROVE_ROOF, 2, hollow_ridge=True)
    v.solid_ridge(t, 6, top, 3, 14, kit.DARK_ROOF[2])
    ridge = top - 1
    for z in (4, 13):
        v.gable_wall(t, 2, 10, z, 8, 2, lambda p: (post, v.LOG_Y) if p[0] == 6 else (plank, None), hollow_ridge=True)
        for x, y in ((5, 7), (6, 7), (7, 7), (6, 10), (6, 11)):
            t.set(x, y, z, "minecraft:glass_pane")
    for z in (5, 6, 8, 9, 11, 12):
        for x in (3, 9):
            t.set(x, 7, z, "minecraft:glass_pane")
    # The dragon heads at the 2 ends of the ridge.
    for z, out, back in ((2, "south", "north"), (15, "north", "south")):
        t.set(6, ridge, z, "minecraft:mangrove_stairs", v.stairs(out, "top"))
        t.set(6, ridge + 1, z, "minecraft:mangrove_stairs", v.stairs(back))
    # The bell turret on the ridge, with its spire.
    for y in range(ridge - 2, ridge + 2):
        for x, z in v.ring(5, 8, 7, 10):
            t.set(x, y, z, plank)
    for y in (ridge + 2, ridge + 3):
        for x in (5, 7):
            for z in (8, 10):
                t.set(x, y, z, post, v.LOG_Y)
    for y in range(ridge, ridge + 2):
        t.set(6, y, 9, plank)
    v.lantern(t, 6, ridge + 2, 9)
    spire = ridge + 4
    skirt(t, 4, 7, 8, 11, spire, 1, kit.DARK_ROOF)
    t.set(6, spire, 9, plank)
    v.bell(t, 6, spire - 1, 9, "ceiling")
    for y in (spire, spire + 1, spire + 2):
        for x, z in v.ring(5, 8, 7, 10):
            t.set(x, y, z, kit.DARK_ROOF[2])
    skirt(t, 5, 8, 7, 10, spire + 3, 1, kit.DARK_ROOF)
    for y in range(spire + 1, spire + 7):
        t.set(6, y, 9, kit.DARK_ROOF[2])
    t.set(6, spire + 7, 9, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
    # The porch in front of the door.
    for x in (5, 6, 7):
        t.set(x, 3, 1, plank)
        t.set(x, 4, 2, plank)
    v.gable_roof(t, 3, 9, 1, 3, 3, kit.MANGROVE_ROOF)
    v.gable_wall(t, 3, 9, 1, 3, 1, lambda p: (plank, None))
    for x in (4, 8):
        v.log_post(t, x, 1, 1, 3, post)
    kit.jigsaw_door(t, 6, 2, "dark_oak")
    v.building_sign(t, 6, 3, 0, "church", form="board")
    for z in (4, 7, 10, 13):
        for x in (1, 11):
            t.set(x, 2, z, "minecraft:glass_pane")
    for x in (3, 9):
        t.set(x, 2, 2, "minecraft:glass_pane")
        t.set(x, 0, 0, *v.GRASS)
        t.set(x, 1, 0, "minecraft:fern")
    # Inside: the aisle, the benches, the altar in front of a carved screen, the light on the beams.
    for z in range(3, 12):
        t.set(6, 1, z, "minecraft:red_carpet")
    for z in (6, 8, 10):
        for x in (4, 5, 7, 8):
            t.set(x, 1, z, "minecraft:spruce_stairs", v.stairs("north"))
    for x in (4, 5, 6, 7, 8):
        for y in (1, 2, 3, 4):
            t.set(x, y, 13, "minecraft:stripped_dark_oak_log" if x != 6 else "minecraft:red_terracotta",
                  v.LOG_Y if x != 6 else None)
    altar(t, 6, 12, "minecraft:polished_andesite",
          "minecraft:polished_andesite_stairs")
    for z in (6, 11):
        v.log_beam(t, 4, z, 8, z, 8, post)
        kit.lamp(t, 6, z, 4, 1)
    for z in (4, 13):
        for x in (2, 10):
            kit.lamp(t, x, z, 2)
    return t


def mead_hall():
    """The mead hall (Valeholm, 9 x 17): a long hall of dark logs under a golden roof of straw. The roof goes over an
    open porch at the street, with red carved posts, barrels of mead and a table. Smoke of the hearth goes out of a
    louvre on the ridge. Shields hang on the front wall. Pallets for guests are at the back."""
    t = v.open_ground(9, 20, 17)
    look = kit.Look("minecraft:cobblestone", v.SPRUCE_LOG, v.DARK_LOG, kit.THATCH, kit.DARK_ROOF, logs=True,
                    gable="minecraft:spruce_planks")
    ridge = kit.house(t, look, 1, 4, 7, 15, 4, rise=2, verge=(3, 1), posts=((1, 8), (7, 8), (1, 12), (7, 12)))
    v.floor_fill(t, 1, 1, 7, 3, 0, "minecraft:spruce_planks")
    red = "minecraft:stripped_mangrove_log"
    for x in (1, 7):
        for z in (1, 3):
            v.log_post(t, x, z, 1, 4, red)
    v.log_beam(t, 1, 1, 7, 1, 5, red)
    for x in (2, 6):
        t.set(x, 4, 1, "minecraft:mangrove_stairs", v.stairs("west" if x == 2 else "east", "top"))
    kit.horns(t, 4, ridge, 1, "mangrove")
    kit.horns(t, 4, ridge, 16, "mangrove")
    # The door, the shields on the gable, the sign.
    kit.jigsaw_door(t, 4, 4, "mangrove", path="minecraft:spruce_planks")
    t.set(4, 0, 0, "minecraft:dirt_path")
    for x, color in ((2, "red"), (3, "white"), (5, "white"), (6, "red")):
        t.set(x, 5, 4, f"minecraft:{color}_terracotta")
    for x in (3, 5):
        t.set(x, 7, 4, "minecraft:glass_pane")
    for x in (2, 6):
        v.log_post(t, x, 1, 6, 7, red)
    v.tavern_sign(t, 6, 6, 0)
    # The porch: a stack of barrels of mead at the wall, a bench and a table with a candle.
    for x, z, y in ((1, 2, 1), (1, 2, 2), (2, 3, 1), (2, 3, 2), (3, 3, 1), (3, 3, 2)):
        kit.barrel(t, x, z, y, "north")
    v.table(t, 6, 2)
    t.set(6, 1, 3, "minecraft:spruce_stairs", v.stairs("south"))
    # The louvre over the hearth.
    for z in (9, 11):
        for x in (3, 5):
            for y in (ridge, ridge + 1):
                t.set(x, y, z, "minecraft:dark_oak_fence")
    skirt(t, 3, 9, 5, 11, ridge + 2, 1, kit.DARK_ROOF)
    t.set(4, ridge + 2, 10, kit.DARK_ROOF[2])
    t.set(4, ridge + 1, 10, *v.LIT_CAMPFIRE)
    # Inside: the hearth in the west wall, the tables, the bar with its barrels, the pallets.
    for z in (9, 10, 11):
        t.set(1, 1, z, "minecraft:cobblestone")
        t.set(1, 2, z, "minecraft:cobblestone")
        t.set(1, 3, z, "minecraft:cobblestone")
    t.set(1, 1, 10, "minecraft:campfire", {"facing": "east", "lit": "true", "signal_fire": "false",
                                           "waterlogged": "false"})
    t.set(1, 2, 10, "minecraft:cobblestone_stairs", v.stairs("west", "top"))
    for z in (6, 7):
        v.table(t, 2, z)
        v.table(t, 6, z)
    for z in (5, 8):
        t.set(2, 1, z, "minecraft:spruce_stairs", v.stairs("north" if z == 5 else "south"))
        t.set(6, 1, z, "minecraft:spruce_stairs", v.stairs("north" if z == 5 else "south"))
    for z in (10, 11):
        t.set(5, 1, z, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
        for y in (1, 2):
            kit.barrel(t, 6, z, y, "west")
    t.set(2, 1, 12, "minecraft:smoker", {"facing": "east", "lit": "false"})
    for x in (2, 6):
        v.pallet(t, x, 1, 14, "red" if x == 2 else "white")
        kit.chest(t, x, 13, "north")
    for x in (1, 7):
        for z in (6, 14):
            t.set(x, 2, z, "minecraft:glass_pane")
    for z in (7, 13):
        v.log_beam(t, 2, z, 6, z, 5)
        kit.lamp(t, 4, z, 3)
    kit.lamp(t, 4, 2, 4, 2)
    return t


def turf_market():
    """The market hall (Valeholm, 9 x 15): a long roof of turf on carved posts covers the market square. The sides are
    open, and strips of blue and white cloth hang under the eaves."""
    rng = random.Random(3603)
    t = v.market_ground(12, "deep", "valeholm")
    log = "minecraft:stripped_spruce_log"
    for x in (0, 8):
        for z in (0, 4, 7, 10, 14):
            v.log_post(t, x, z, 1, 3, log)
            t.set(x, 1, z, "minecraft:cobblestone")
        v.log_beam(t, x, 0, x, 14, 4, log)
        for z in (1, 2, 3, 5, 6, 8, 9, 11, 12, 13):
            t.set(x, 3, z, "minecraft:blue_wool" if z % 2 else "minecraft:white_wool")
    # The roof: turf on boards, with its edges of spruce.
    v.turf_roof(t, rng, 0, 8, 1, 13, 5, plants=0.3)
    for (x, y, z), ((name, _), _) in list(t.blocks.items()):
        if name == "minecraft:dirt" and y > 4:
            t.set(x, y, z, "minecraft:spruce_planks")
    for z in (0, 14):
        top = v.gable_roof(t, 0, 8, z, z, 5, kit.SPRUCE_ROOF)
        v.log_beam(t, 0, z, 8, z, 4, log)
        v.log_post(t, 4, z, 5, top - 1, log)
        kit.horns(t, 4, top, z)
    for z in (4, 10):
        v.log_beam(t, 1, z, 7, z, 5, log)
    for x, z in ((2, 4), (6, 4), (2, 10), (6, 10)):
        kit.lamp(t, x, z, 3)
    return t


# ---------------------------------------------------------------- Sunreach

def dome_temple():
    """The temple with a dome (Sunreach, 13 x 13): a white hall under a large sea-green dome. A high portal opens on the
    street, and a slim bell tower stands at its side. Inside, 4 columns carry the dome over a carpet."""
    t = v.open_ground(13, 21, 13)
    v.floor_fill(t, 0, 0, 12, 12, 0, PLAIN)
    v.floor_fill(t, 2, 3, 10, 11, 0, lambda p: WHITE if sum(p) % 2 else PLAIN)
    v.walls(t, 1, 2, 11, 12, 1, 6, lambda x, y, z, corner: PIER if corner else SEA if y == 6
            else "minecraft:sandstone" if y == 1 else WHITE)
    # The roof, open under the dome, with its low edge.
    drum = {(x, z) for x, z in v.disc(6, 7, 4.3)}
    for x in range(1, 12):
        for z in range(2, 13):
            if (x, z) not in drum or (x, z) in v.edge(drum):
                t.set(x, 7, z, PLAIN)
    for x, z in v.ring(1, 2, 11, 12):
        if (x + z) % 2:
            t.set(x, 8, z, PIER)
    # The drum with its windows, and the dome.
    for x, z in v.edge(drum):
        for y in (8, 9):
            glass = y == 9 and (x == 6 or z == 7) or y == 9 and abs(x - 6) == abs(z - 7)
            t.set(x, y, z, "minecraft:light_blue_stained_glass" if glass else WHITE)
    top = v.dome(t, drum, 10, lambda p: PIER if p[1] == 10 else SEA, rises=(3, 2, 1), cap=BRASS)
    # The portal: a high frame with a pointed arch around the door.
    for x in range(4, 9):
        for y in range(1, 10):
            edge = x in (4, 8) or y == 9
            t.set(x, y, 1, PIER if edge else SEA if y in (7, 8) or y == 6 and x != 6 else AIR)
    for x in (5, 6, 7):
        for y in range(1, 9):
            t.set(x, y, 2, SEA if y > 3 and (x + y) % 2 else WHITE)
    for x in (4, 6, 8):
        t.set(x, 10, 1, PIER)
    kit.entrance(t, 6, 2, PLAIN)
    v.wood_door(t, 6, 1, 2, "north", "jungle")
    v.building_sign(t, 6, 3, 1, "church", form="board")
    # The bell tower at the east side of the portal.
    for y in range(1, 13):
        for x in (10, 11, 12):
            for z in (1, 2, 3):
                corner = x != 11 and z != 2
                t.set(x, y, z, SEA if y in (6, 11) else PIER if corner or y == 12 else WHITE)
    for y in (13, 14):
        for x in (10, 12):
            for z in (1, 3):
                t.set(x, y, z, PIER)
    for x in (10, 11, 12):
        for z in (1, 2, 3):
            t.set(x, 15, z, PIER)
            if x == 11 or z == 2:
                t.set(x, 16, z, SEA)
    t.set(11, 17, 2, BRASS)
    v.bell(t, 11, 14, 2, "ceiling")
    v.lantern(t, 11, 13, 2)
    # Inside: the 4 columns, the carpets, the altar, the light.
    for x in (3, 9):
        for z in (4, 10):
            for y in range(1, 7):
                t.set(x, y, z, PIER if y in (1, 6) else "minecraft:quartz_pillar", None if y in (1, 6) else v.LOG_Y)
    for z in range(4, 11):
        for x in (5, 6, 7):
            t.set(x, 1, z, "minecraft:cyan_carpet" if x == 6 else "minecraft:orange_carpet")
    altar(t, 6, 11, "minecraft:chiseled_sandstone", "minecraft:smooth_sandstone_stairs")
    for z in (5, 7, 9):
        v.window(t, 1, 3, z, "west", height=2)
        v.window(t, 11, 3, z, "east", height=2)
    for x in (4, 6, 8):
        v.window(t, x, 3, 12, "south", height=2)
    for x, z in ((2, 7), (10, 7), (4, 3), (8, 3), (4, 11), (8, 11)):
        kit.lamp(t, x, z, 3)
    kit.lamp(t, 6, 7, 4, 5)
    for x in (2, 9):
        t.set(x, 1, 1, v.potted("cactus"))
    return t


def caravan_inn():
    """The inn of the caravans (Sunreach, 13 x 13): 4 ranges of red sandstone around a courtyard with a fountain and a
    shade of striped cloth. A tower room with a roof of tiles looks over the street, and an awning shades the front."""
    t = v.open_ground(13, 17, 13)
    v.floor_fill(t, 0, 0, 12, 1, 0, PLAIN)
    kit.flat_house(t, 0, 2, 12, 12, 4, RED_SAND, "minecraft:smooth_quartz", base="minecraft:cut_red_sandstone",
                   band="minecraft:smooth_quartz", roof=PLAIN)
    # The courtyard: open to the sky, with an arcade around it.
    for x in range(4, 9):
        for z in range(5, 10):
            t.set(x, 5, z, AIR)
            inside = 4 < x < 8 and 5 < z < 9
            if (x, z) in ((4, 5), (8, 5), (4, 9), (8, 9)):
                for y in (1, 2, 3, 4):
                    t.set(x, y, z, "minecraft:quartz_pillar", v.LOG_Y)
            elif not inside:
                t.set(x, 4, z, "minecraft:smooth_quartz")
    for x, z in v.ring(4, 5, 8, 9):
        t.set(x, 5, z, "minecraft:smooth_quartz")
    t.set(6, 0, 7, "minecraft:water")
    # The parapet, and the tower room over the west corner of the front.
    kit.parapet(t, 0, 2, 12, 12, 6, "merlons", "minecraft:smooth_quartz")
    v.walls(t, 0, 2, 4, 6, 5, 9, lambda x, y, z, corner: "minecraft:smooth_quartz" if corner or y in (5, 9)
            else RED_SAND)
    v.hip_roof(t, 0, 4, 2, 6, 10, v.RED_TILES)
    for x, z, out in ((2, 2, "north"), (0, 4, "west"), (4, 4, "east"), (2, 6, "south")):
        v.window(t, x, 7, z, out)
    v.floor_fill(t, 1, 3, 3, 5, 5, PLAIN)
    kit.lamp(t, 2, 4, 6)
    # The shade of striped cloth on the roof, for the guests.
    kit.shade(t, 9, 8, 11, 11, 6, 8, ("orange", "white"))
    # The front: the door, the awning, the counter, the sign.
    kit.jigsaw_door(t, 6, 2, "jungle", path=PLAIN)
    kit.awning(t, (8, 9, 10, 11), 3, 1, ("orange", "white"))
    v.tavern_sign(t, 3, 6, 1)
    for x in (9, 10):
        t.set(x, 1, 2, "minecraft:smooth_quartz_slab", {"type": "top", "waterlogged": "false"})
        t.set(x, 2, 2, AIR)
    v.window(t, 2, 2, 2, "north")
    kit.barrel(t, 0, 1)
    kit.barrel(t, 1, 1)
    t.set(12, 1, 1, v.potted("cactus"))
    for z in (4, 7, 10):
        v.window(t, 0, 2, z, "west")
        v.window(t, 12, 2, z, "east")
    for x in (3, 6, 9):
        v.window(t, x, 2, 12, "south")
    # Inside: the bar at the counter, the tables of the arcade, the pallets at the back.
    for x in (9, 10, 11):
        kit.barrel(t, x, 4, 1)
    kit.barrel(t, 11, 3, 1)
    t.set(1, 1, 3, "minecraft:smoker", {"facing": "south", "lit": "false"})
    t.set(2, 1, 3, "minecraft:crafting_table")
    for x, z in ((1, 6), (11, 7)):
        v.table(t, x, z)
        t.set(x, 1, z - 1, "minecraft:acacia_stairs", v.stairs("north"))
        t.set(x, 1, z + 1, "minecraft:acacia_stairs", v.stairs("south"))
    for x, color in ((2, "orange"), (6, "white"), (10, "orange")):
        v.pallet(t, x, 1, 11, color)
        kit.chest(t, x + 1, 11, "north")
    for x, z in ((2, 4), (6, 3), (10, 3), (2, 7), (10, 7), (2, 10), (6, 11), (10, 10)):
        kit.lamp(t, x, z, 3)
    return t


def cloth_market():
    """The covered market (Sunreach, 15 x 9): an arcade of sandstone around the market square, under a tent of orange and
    white cloth. A small sea-green dome stands over the market post."""
    t = v.market_ground(14, "wide", "sunreach")
    for z in (0, 8):
        for x in (0, 4, 10, 14):
            for y in (1, 2, 3, 4):
                t.set(x, y, z, PIER)
        for x, out in ((1, "west"), (3, "east"), (5, "west"), (9, "east"), (11, "west"), (13, "east")):
            t.set(x, 4, z, "minecraft:smooth_sandstone_stairs", v.stairs(out, "top"))
    for x in (0, 14):
        t.set(x, 4, 4, PLAIN)
        for y in (1, 2, 3):
            t.set(x, y, 4, PIER)
    for x, z in v.ring(0, 0, 14, 8):
        t.set(x, 5, z, SEA if (x + z) % 4 == 0 else PLAIN)
    for x in (0, 4, 10, 14):
        for z in (0, 8):
            t.set(x, 6, z, PIER)
    # The tent: each row goes up to the middle.
    for x in range(1, 14):
        for z in range(1, 8):
            t.set(x, 5 + (min(z, 8 - z) + 1) // 2, z, "minecraft:orange_wool" if x // 2 % 2 else "minecraft:white_wool")
    cells = v.disc(7, 4, 2.3)
    for x, z in cells:
        for y in (5, 6, 7):
            t.set(x, y, z, AIR)
    for x, z in v.edge(cells):
        t.set(x, 6, z, PLAIN)
        t.set(x, 7, z, PIER)
    v.dome(t, cells, 8, SEA, rises=(2,), cap=BRASS)
    for x, z in ((3, 4), (11, 4), (1, 1), (13, 1), (1, 7), (13, 7)):
        if t.get(x, 4, z) in (None, AIR):
            kit.lamp(t, x, z, 4)
    return t


# ---------------------------------------------------------------- town halls

def raised_floor(t, x0, z0, x1, z1, plinth, floor):
    """The raised floor of a town hall: a full plinth, with its floor at the layer 1. The feet of a villager are in the
    layer 2."""
    v.floor_fill(t, x0, z0, x1, z1, 0, plinth)
    v.floor_fill(t, x0, z0, x1, z1, 1, lambda p: plinth if p[0] in (x0, x1) or p[1] in (z0, z1) else floor)


def raised_door(t, x, z, wood, stair, path):
    """The door of a raised floor: a stair of 3 blocks goes up to the door at (x, 2, z). See kit.entrance."""
    v.wood_door(t, x, 2, z, "north", wood)
    kit.entrance(t, x, z - 1, path)
    for dx in (-1, 0, 1):
        t.set(x + dx, 0, z - 1, path)
        t.set(x + dx, 1, z - 1, stair, v.stairs("south"))


def council(t, x0, x1, z, y, wood, cloth):
    """The room of the council: a long table with a cloth from x0 to x1, and chairs on its 2 long sides."""
    for x in range(x0, x1 + 1):
        v.cloth_table(t, x, y, z, wood, f"minecraft:{cloth}_carpet")
        if (x - x0) % 2 == 0:
            v.chair(t, x, y, z - 1, "north", wood)
            v.chair(t, x, y, z + 1, "south", wood)


def desk(t, x, y, z, facing="north"):
    """The desk of the clerk: a lectern between 2 bookshelves."""
    t.set(x, y, z, "minecraft:lectern", {"facing": facing, "has_book": "false", "powered": "false"})
    for dx in (-1, 1):
        t.set(x + dx, y, z, "minecraft:bookshelf")


def clock(t, x, y, z):
    """The face of a clock: a block of light in a frame of 4 dark blocks."""
    t.set(x, y, z, "minecraft:ochre_froglight", v.LOG_Y)
    for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
        t.set(x + dx, y + dy, z, "minecraft:polished_blackstone")


def clock_hall():
    """The town hall with a clock tower (Ashmark, 13 x 17): a ground floor of stone bricks, a storey of timber frame and
    a roof of red tiles. A square tower stands over the raised door, with a balcony, 3 clock faces and a green spire."""
    t = v.open_ground(13, 32, 17)
    stone, log = "minecraft:stone_bricks", v.DARK_LOG
    raised_floor(t, 1, 3, 11, 15, "minecraft:polished_andesite", "minecraft:spruce_planks")
    v.walls(t, 1, 3, 11, 15, 2, 5, lambda x, y, z, corner: "minecraft:polished_andesite" if corner or y == 5 else stone)
    v.floor_fill(t, 2, 4, 10, 14, 6, "minecraft:spruce_planks")
    v.frame_wall(t, 1, 11, 3, 15, 6, 10, (4, 6, 8, 9, 12), 6)
    ridge = v.hip_roof(t, 0, 12, 2, 16, 10, v.TILE_ROOF)
    v.floor_fill(t, 2, 4, 10, 14, 10, "minecraft:spruce_planks")
    # The tower over the door.
    x0, z0, x1, z1 = 4, 3, 8, 7
    top = ridge + 4
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(11, top + 1):
                side = x in (x0, x1) or z in (z0, z1)
                t.set(x, y, z, "minecraft:polished_andesite" if side and (x in (x0, x1) and z in (z0, z1) or y == top)
                      else stone if side else kit.AIR)
    for y in range(2, 11):
        for x in (x0, x1):
            t.set(x, y, z0, "minecraft:polished_andesite")
    clock(t, 6, top - 3, z0)
    for x in (x0, x1):
        t.set(x, top - 3, 5, "minecraft:ochre_froglight", v.LOG_Y)
        for dz, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            t.set(x, top - 3 + dy, 5 + dz, "minecraft:polished_blackstone")
    skirt(t, x0 - 1, z0 - 1, x1 + 1, z1 + 1, top + 1, 1, v.COPPER_ROOF)
    spire = top + 1
    for inset, high in ((0, 1), (1, 2), (2, 4)):
        for y in range(high):
            for x in range(x0 + inset, x1 - inset + 1):
                for z in range(z0 + inset, z1 - inset + 1):
                    if inset == 2 or x in (x0 + inset, x1 - inset) or z in (z0 + inset, z1 - inset):
                        t.set(x, spire + y, z, v.COPPER_ROOF[2])
        spire += high
    t.set(6, spire, 5, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
    # The door, the balcony over it, the sign.
    raised_door(t, 6, 3, "dark_oak", "minecraft:polished_andesite_stairs", "minecraft:polished_andesite")
    for x in range(4, 9):
        for z in (1, 2):
            t.set(x, 6, z, "minecraft:dark_oak_planks")
            if z == 1 or x in (4, 8):
                t.set(x, 7, z, "minecraft:dark_oak_fence")
    for x in (4, 8):
        t.set(x, 5, 2, v.DARK_LOG, {"axis": "z"})
        t.set(x, 5, 1, "minecraft:dark_oak_stairs", v.stairs("south", "top"))
    v.wood_door(t, 6, 7, 3, "north", "dark_oak")
    v.building_sign(t, 10, 3, 2, "town_hall", form="board")
    # The windows.
    glass = "minecraft:glass_pane"
    for x in (2, 10):
        v.window(t, x, 8, 3, "north", height=2)
        v.window(t, x, 8, 15, "south", height=2)
    v.window(t, 2, 3, 3, "north", height=2)
    for z in (5, 7, 10, 13):
        for x in (1, 11):
            for y in (3, 4, 8):
                t.set(x, y, z, glass)
    for x in (4, 6, 8):
        t.set(x, 3, 15, glass)
        t.set(x, 4, 15, glass)
    # Inside: the hall of the clerk below, the stair at the back, the council above.
    v.stair_run(t, 10, 2, 8, "south", 5, clear=3)
    for z in range(4, 12):
        t.set(6, 2, z, "minecraft:red_carpet")
    desk(t, 6, 2, 13)
    for z in (6, 9):
        t.set(2, 2, z, "minecraft:bookshelf")
        t.set(2, 3, z, "minecraft:bookshelf")
    kit.chest(t, 2, 12, "east", y=2)
    council(t, 4, 8, 11, 7, "dark_oak", "red")
    kit.chest(t, 2, 13, "east", y=7)
    for x, z in ((3, 5), (9, 5), (6, 8), (3, 12)):
        kit.lamp(t, x, z, 3)
    for x, z in ((3, 5), (9, 5), (3, 11), (9, 13)):
        kit.lamp(t, x, z, 8)
    # The attic, dark without these lanterns.
    for x, z in ((3, 6), (9, 6), (4, 11), (8, 11), (6, 9), (6, 13)):
        kit.lamp(t, x, z, 11)
    return t


def jarl_hall():
    """The hall of the chief (Valeholm, 13 x 17): a very wide gable with white edges and a slate roof faces the street, on
    a plinth of rubble. The gable has white panels between dark beams, a balcony over the raised door, and carved horns.
    A loft under the roof is the room of the council."""
    rng = random.Random(3611)
    t = v.open_ground(13, 24, 17)
    look = kit.Look("minecraft:cobbled_deepslate", v.DARK_STRIPPED, v.DARK_LOG, v.ROOF_TILES, kit.BIRCH_ROOF, logs=True, gable=v.DAUB)
    raised_floor(t, 1, 3, 11, 15, "minecraft:cobbled_deepslate", "minecraft:spruce_planks")
    ridge = kit.house(t, look, 1, 3, 11, 15, 5, rise=2, y0=2, floor=False, posts=((4, 3), (8, 3), (1, 7), (1, 11), (11, 7),
                                                                                   (11, 11)))
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if "birch" in name)
    kit.horns(t, 6, ridge, 2, "birch")
    kit.horns(t, 6, ridge, 16, "birch")
    # The frame of the gable: beams across, and posts between the white panels.
    for z in (3, 15):
        for y, half in ((9, 3), (13, 1)):
            v.log_beam(t, 6 - half, z, 6 + half, z, y, v.DARK_LOG)
        for x in (4, 8):
            for y in range(6, 9):
                t.set(x, y, z, v.DARK_LOG, v.LOG_Y)
    v.floor_fill(t, 2, 4, 10, 14, 6, "minecraft:spruce_planks")
    # The door, the balcony, the sign.
    raised_door(t, 6, 3, "dark_oak", "minecraft:cobbled_deepslate_stairs", "minecraft:cobblestone")
    for x in range(4, 9):
        t.set(x, 6, 2, "minecraft:spruce_planks")
        t.set(x, 7, 2, "minecraft:spruce_fence")
    for x in (4, 8):
        v.log_post(t, x, 2, 1, 5, v.DARK_LOG)
    v.wood_door(t, 6, 7, 3, "north", "dark_oak")
    v.building_sign(t, 10, 3, 2, "town_hall", form="board")
    for x in (5, 7):
        t.set(x, 10, 3, "minecraft:glass_pane")
        t.set(x, 7, 15, "minecraft:glass_pane")
        t.set(x, 10, 15, "minecraft:glass_pane")
    kit.lamp(t, 6, 2, 4)
    for z in (5, 9, 13):
        for x, side in ((1, "west"), (11, "east")):
            v.window(t, x, 3, z, side)
    for x in (3, 9):
        v.window(t, x, 3, 15, "south")
    # The chimney at the west side.
    v.stack(t, 0, 9, 0, 9, 1, ridge, lambda p: v.rubble(rng))
    t.set(0, ridge + 1, 9, *v.LIT_CAMPFIRE)
    # Inside: the seat of the chief at the end of the hall, the stair, the council in the loft.
    for z in range(4, 12):
        t.set(6, 2, z, "minecraft:blue_carpet")
    for x in (5, 6, 7):
        t.set(x, 2, 13, "minecraft:spruce_planks" if x != 6 else "minecraft:dark_oak_stairs",
              None if x != 6 else v.stairs("south"))
    for x in (5, 7):
        t.set(x, 3, 13, *v.candle(None, 3))
    desk(t, 3, 2, 14)
    t.set(2, 2, 9, "minecraft:furnace", {"facing": "east", "lit": "true"})
    v.stair_run(t, 10, 2, 5, "south", 5, clear=2)
    kit.chest(t, 2, 11, "east", y=2)
    for z in (7, 11):
        v.cloth_table(t, 4, 2, z, "spruce", "minecraft:white_carpet")
    council(t, 5, 7, 11, 7, "spruce", "blue")
    for x, z in ((3, 5), (6, 9), (3, 13), (9, 13)):
        kit.lamp(t, x, z, 3)
    for z in (6, 13):
        v.log_beam(t, 4, z, 8, z, 11, v.DARK_LOG)
        kit.lamp(t, 6, z, 8, 1)
    kit.lamp(t, 9, 12, 7)
    return t


def palace_hall():
    """The palace of the council (Sunreach, 13 x 17): 2 storeys of pale stone with sea-green bands. 3 arches open on a
    loggia with the raised door, and a balcony is over them. A round tower with a copper dome stands at each end of the
    front."""
    t = v.open_ground(13, 23, 17)
    pale, trim, tile = "minecraft:smooth_sandstone", QUARTZ, SEA
    raised_floor(t, 1, 2, 11, 15, "minecraft:cut_sandstone", "minecraft:smooth_sandstone")
    v.walls(t, 1, 4, 11, 15, 2, 5, lambda x, y, z, corner: trim if corner else pale)
    v.floor_fill(t, 1, 2, 11, 15, 6, lambda p: tile if p[0] in (1, 11) or p[1] in (2, 15) else "minecraft:acacia_planks")
    v.walls(t, 1, 4, 11, 15, 7, 10, lambda x, y, z, corner: trim if corner else WHITE)
    v.floor_fill(t, 1, 4, 11, 15, 11, lambda p: tile if p[0] in (1, 11) or p[1] in (4, 15) else pale)
    kit.parapet(t, 1, 4, 11, 15, 12, "merlons", trim)
    # The loggia: 3 arches, and the balcony on them.
    for x in (4, 8):
        for y in (2, 3, 4):
            t.set(x, y, 2, "minecraft:quartz_pillar", v.LOG_Y)
    for x in range(3, 10):
        t.set(x, 5, 2, trim)
        t.set(x, 7, 2, "minecraft:sandstone_wall")
    for x, side in ((5, "west"), (7, "east")):
        t.set(x, 4, 2, "minecraft:smooth_quartz_stairs", v.stairs(side, "top"))
    # The 2 towers with their domes.
    for cx in (1, 11):
        for x in range(cx - 1, cx + 2):
            for z in (2, 3, 4):
                for y in range(1, 14):
                    corner = x != cx and z != 3
                    t.set(x, y, z, tile if y in (6, 11) else trim if corner or y == 13 else pale)
                t.set(x, 14, z, BRASS)
                if x == cx or z == 3:
                    t.set(x, 15, z, BRASS)
        for y in (8, 9):
            t.set(cx, y, 2, "minecraft:light_blue_stained_glass")
    # The high gate of the roof, with the clock.
    for x in range(4, 9):
        for y in range(12, 16):
            t.set(x, y, 4, trim if x in (4, 8) or y == 15 else pale)
    clock(t, 6, 13, 4)
    t.set(6, 16, 4, trim)
    # The doors and the sign.
    v.wood_door(t, 6, 2, 4, "north", "jungle")
    kit.entrance(t, 6, 1, "minecraft:smooth_sandstone")
    for x in (5, 6, 7):
        t.set(x, 0, 1, pale)
        t.set(x, 1, 1, "minecraft:smooth_sandstone_stairs", v.stairs("south"))
    v.wood_door(t, 6, 7, 4, "north", "jungle")
    v.building_sign(t, 11, 3, 1, "town_hall", form="board")
    for x in (3, 9):
        t.set(x, 8, 4, "minecraft:glass_pane")
        t.set(x, 9, 4, "minecraft:glass_pane")
    for z in (7, 10, 13):
        for x, side in ((1, "west"), (11, "east")):
            v.window(t, x, 3, z, side, height=2)
            v.window(t, x, 8, z, side, height=2)
    for x in (4, 6, 8):
        v.window(t, x, 3, 15, "south", height=2)
        v.window(t, x, 8, 15, "south", height=2)
    # Inside: the hall of the clerk below, the stair at the side, the council above.
    v.stair_run(t, 10, 2, 7, "south", 5, "minecraft:smooth_sandstone_stairs", clear=3)
    for z in range(5, 12):
        for x in (5, 6, 7):
            t.set(x, 2, z, "minecraft:cyan_carpet" if x == 6 else "minecraft:orange_carpet")
    desk(t, 6, 2, 13)
    kit.chest(t, 2, 12, "east", y=2)
    for z in (6, 9):
        t.set(2, 2, z, "minecraft:decorated_pot", {"facing": "east", "cracked": "false", "waterlogged": "false"})
    council(t, 4, 8, 11, 7, "acacia", "orange")
    kit.chest(t, 2, 13, "east", y=7)
    for x, z in ((3, 6), (8, 6), (3, 12), (8, 12), (6, 3)):
        kit.lamp(t, x, z, 3)
        if z != 3:
            kit.lamp(t, x, z, 8)
    # The campfire of the watch on the roof.
    t.set(6, 12, 11, *v.LIT_CAMPFIRE)
    return t


def citadel():
    """The citadel (Sunreach, 13 x 13): barracks behind a high wall of ochre with 2 towers and a pointed gate. The drill
    court is behind the gate, and the bunk room with 4 beds is at the back, below a walk with merlons."""
    t = v.open_ground(13, 16, 13, ground=("minecraft:smooth_sandstone", None))
    wall, trim, band = "minecraft:cut_sandstone", "minecraft:sandstone", "minecraft:red_terracotta"
    v.floor_fill(t, 1, 2, 11, 7, 0, lambda p: "minecraft:sand" if (p[0] * 3 + p[1]) % 4 else "minecraft:coarse_dirt")
    for z in range(1, 8):
        t.set(6, 0, z, "minecraft:cut_sandstone")
    # The front wall with its gate, and the low walls of the court.
    for x in range(0, 13):
        for y in range(1, 7):
            t.set(x, y, 1, band if y == 5 else wall)
        if x % 2 == 0:
            t.set(x, 7, 1, trim)
    for x in (0, 12):
        for z in range(2, 8):
            for y in range(1, 5):
                t.set(x, y, z, wall)
            if z % 2:
                t.set(x, 5, z, trim)
    for x in (5, 6, 7):
        for y in (1, 2, 3):
            t.set(x, y, 1, kit.AIR)
    for x, side in ((5, "west"), (7, "east")):
        t.set(x, 3, 1, "minecraft:sandstone_stairs", v.stairs(side, "top"))
    # The 2 towers of the gate.
    for x0 in (1, 9):
        v.walls(t, x0, 1, x0 + 2, 3, 1, 9, lambda x, y, z, corner: band if y in (5, 9) else trim if corner else wall)
        v.floor_fill(t, x0, 1, x0 + 2, 3, 10, trim)
        for x, z in v.ring(x0, 1, x0 + 2, 3):
            if x != x0 + 1 and z != 2:
                t.set(x, 11, z, trim)
        t.set(x0 + 1, 11, 2, *v.LIT_CAMPFIRE)
        for y in (7, 8):
            t.set(x0 + 1, y, 1, "minecraft:iron_bars")
        t.set(x0 + 1, 4, 0, v.WALL_BANNER, {"facing": "north"})
    kit.entrance(t, 6, 1, "minecraft:cut_sandstone")
    # The court: 2 dummies, 2 targets and a rack.
    v.dummy(t, 3, 5)
    v.dummy(t, 1, 6)
    for z in (5, 6):
        t.set(11, 1, z, "minecraft:hay_block", v.LOG_Y)
        t.set(11, 2, z, "minecraft:target", {"power": "0"})
    v.weapon_rack(t, 8, 10, 7, "acacia")
    # The bunk room with its walk.
    kit.flat_house(t, 0, 8, 12, 12, 4, wall, trim, band=band)
    kit.parapet(t, 0, 8, 12, 12, 6, "merlons", trim)
    v.wood_door(t, 6, 1, 8, "north", "acacia")
    for x in (3, 9):
        v.window(t, x, 2, 8, "north")
    for x in (2, 6, 10):
        v.window(t, x, 2, 12, "south")
    for x in (2, 4, 8, 10):
        v.bed_at(t, x, 1, 10, v.BUNK_COLOR, "south")
    kit.chest(t, 1, 9, "east")
    kit.barrel(t, 11, 9)
    for x in (3, 6, 9):
        kit.lamp(t, x, 10, 3)
    v.building_sign(t, 8, 1, 0, v.BARRACKS_SIGN)
    return t


def landmark(kind, build, culture, pools=None):
    """The catalogue entry of a landmark: only the rows of the village plan place it (see village_buildings.json)."""
    style = v.BASE_STYLE if culture == v.BASE_CULTURE else culture
    return v.CataloguePiece(kind, lambda: kit.finish(build()), pools or {}, (style,), culture, type=kind)


v.CATALOGUE.update({
    "stave_church": landmark("church", stave_church, "valeholm"),
    "mead_hall": landmark("tavern", mead_hall, "valeholm"),
    "turf_market": landmark("market", turf_market, "valeholm", {"market": 0}),
    "dome_temple": landmark("church", dome_temple, "sunreach"),
    "caravan_inn": landmark("tavern", caravan_inn, "sunreach"),
    "cloth_market": landmark("market", cloth_market, "sunreach", {"market": 0}),
    "clock_hall": landmark("town_hall", clock_hall, "ashmark"),
    "jarl_hall": landmark("town_hall", jarl_hall, "valeholm"),
    "palace_hall": landmark("town_hall", palace_hall, "sunreach"),
})
v.CATALOGUE["barracks_citadel"] = landmark("barracks", citadel, "sunreach", {"houses": 2})
v.CATALOGUE_WEIGHTS[("sunreach", "house_barracks")] = {"houses": 0}
v.CATALOGUE_WEIGHTS[("sunreach", "house_storehouse")] = {"houses": 1}
