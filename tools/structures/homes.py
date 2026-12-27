"""The homes of the catalogue that use the parts of the trade houses (see trades/kit.py). An import registers the homes
in the CATALOGUE of village.py.

Each home has its own outline and its own pair of colors for the walls and the roof: 2 homes next to each other in a
street are easy to tell apart."""
import random

import village as v
from trades import kit


def hearth(t, x, z, facing="north"):
    """A fire place at the foot of a chimney: a lit furnace."""
    t.set(x, 1, z, "minecraft:furnace", {"facing": facing, "lit": "true"})


def stove_pipe(t, rng, x, z, top):
    """A chimney of 1 block from the ground to the layer top, with smoke."""
    v.stack(t, x, z, x, z, 1, top, lambda p: v.rubble(rng))
    t.set(x, top + 1, z, *v.LIT_CAMPFIRE)


def flower_box(t, x, z, *flowers):
    """A row of flowers on grass, from the position (x, z) to the east."""
    for k, name in enumerate(flowers):
        t.set(x + k, 0, z, *v.GRASS)
        t.set(x + k, 1, z, f"minecraft:{name}")


# ---------------------------------------------------------------- Valeholm

def red_cabin():
    """The red cabin (Valeholm, 9 x 9): boards with a red paint, white corners and a steep dark roof. A porch with 2
    white posts shelters the door, between 2 beds of flowers. A stone chimney stands on the east side. 2 beds."""
    rng = random.Random(3501)
    look = kit.Look("minecraft:cobblestone", "minecraft:mangrove_planks", "minecraft:stripped_birch_log", kit.DARK_ROOF,
                    kit.BIRCH_ROOF)
    t = v.open_ground(9, 13, 9)
    kit.house(t, look, 1, 3, 7, 7, 3, rise=2)
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if "birch" in name)
    kit.jigsaw_door(t, 4, 3, "birch")
    for x in (2, 6):
        v.window(t, x, 2, 3, "north", shutters=None)
    v.window(t, 3, 5, 3, "north")
    v.window(t, 5, 5, 3, "north")
    v.window(t, 1, 2, 5, "west", shutters="birch")
    for x in (3, 5):
        for y in (1, 2):
            t.set(x, y, 1, "minecraft:birch_fence")
    for x in (3, 4, 5):
        t.set(x, 3, 1, *v.slab(kit.DARK_ROOF[1]))
        t.set(x, 3, 2, *v.slab(kit.DARK_ROOF[1], "top"))
    flower_box(t, 1, 1, "poppy", "oxeye_daisy")
    flower_box(t, 6, 1, "oxeye_daisy", "poppy")
    stove_pipe(t, rng, 8, 5, 9)
    hearth(t, 6, 5, "west")
    kit.beds(t, (2, 5, "south"), (6, 6, "west"))
    kit.chest(t, 2, 4, "east")
    kit.crafting(t, 6, 4)
    kit.lamp(t, 4, 6, 3, 1)
    v.house_sign(t, 5, 0)
    return t


def loft_house():
    """The loft house (Valeholm, 9 x 17): a house of 2 storeys stands at the street, with white daub over dark logs and
    a gallery under its gable. A low hall with a roof of turf goes out of its back. 4 beds."""
    rng = random.Random(3502)
    look = kit.Look("minecraft:cobblestone", v.DAUB, v.DARK_STRIPPED, kit.TUFF_ROOF, kit.DARK_ROOF)
    t = v.open_ground(9, 17, 17)
    # The low hall at the back, under turf.
    v.floor_fill(t, 1, 9, 7, 16, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] == 16
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 9, 7, 16, 1, 3, lambda x, y, z, corner: (v.SPRUCE_LOG, v.LOG_Y) if corner
            else v.rubble(rng) if y == 1 else (v.SPRUCE_LOG, {"axis": "x" if z == 16 else "z"}))
    v.turf_roof(t, rng, 0, 8, 9, 16, 3, plants=0.3)
    v.gable_wall(t, 0, 8, 16, 3, 1, lambda p: ("minecraft:spruce_planks", None))
    # The front house: logs below, white daub above, and the floor between them.
    top = kit.house(t, look, 1, 3, 7, 9, 7, rise=1, y0=5, verge=(1, 0))
    v.floor_fill(t, 1, 3, 7, 9, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (3, 9)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 3, 7, 9, 1, 3, lambda x, y, z, corner: (v.DARK_STRIPPED, v.LOG_Y) if corner
            else "minecraft:cobblestone" if y == 1 else (v.SPRUCE_LOG, {"axis": "x" if z in (3, 9) else "z"}))
    v.floor_fill(t, 1, 3, 7, 9, 4, lambda p: (v.DARK_STRIPPED, {"axis": "x" if p[1] in (3, 9) else "z"})
                 if p[0] in (1, 7) or p[1] in (3, 9) else "minecraft:spruce_planks")
    kit.horns(t, 4, top, 2)
    for y in (1, 2):
        t.set(4, y, 9, kit.AIR)
    # The gallery at the street.
    for x in (1, 4, 7):
        if x != 4:
            for y in (1, 2, 3):
                t.set(x, y, 1, v.SPRUCE_LOG, v.LOG_Y)
        for y in (5, 6, 7):
            t.set(x, y, 1, "minecraft:spruce_fence")
    for x in range(1, 8):
        t.set(x, 4, 1, v.SPRUCE_LOG, {"axis": "x"})
        t.set(x, 4, 2, "minecraft:spruce_planks")
        t.set(x, 5, 1, "minecraft:spruce_fence")
    v.wood_door(t, 4, 5, 3, "north", "spruce")
    kit.jigsaw_door(t, 4, 3)
    for x in (2, 6):
        v.window(t, x, 2, 3, "north")
        v.window(t, x, 6, 3, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 6, 4, side)
        v.window(t, x, 2, 13, side)
    # Inside: the kitchen and the stair in front, 2 beds upstairs and 2 beds in the hall.
    v.loft_stair(t, 6, 5)
    t.set(6, 4, 5, kit.AIR)
    t.set(6, 4, 6, kit.AIR)
    kit.crafting(t, 2, 4)
    hearth(t, 2, 6, "east")
    stove_pipe(t, rng, 0, 6, top)
    kit.barrel(t, 2, 7)
    kit.beds(t, (2, 7, "south"), (4, 7, "south"), y=5)
    kit.chest(t, 2, 5, "east", y=5)
    kit.beds(t, (2, 14, "south"), (6, 14, "south"))
    kit.chest(t, 4, 15, "north")
    v.cloth_table(t, 2, 1, 11)
    kit.lamp(t, 4, 6, 2)
    kit.lamp(t, 3, 6, 6)
    kit.lamp(t, 4, 12, 3, 1)
    v.house_sign(t, 5, 0)
    return t


def stave_house():
    """The stave house (Valeholm, 9 x 9): a small square house with 2 roofs, one over the other. The low roof goes round
    the 4 sides, and a narrow upper storey with a steep gable stands on it. Ochre daub, dark posts, crossed horns. 2
    beds."""
    look = kit.Look("minecraft:cobblestone", v.OCHRE, v.DARK_STRIPPED, kit.DARK_ROOF, kit.SPRUCE_ROOF)
    t = v.open_ground(9, 17, 9)
    v.floor_fill(t, 1, 1, 7, 7, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (1, 7)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 1, 7, 7, 1, 3, lambda x, y, z, corner: (v.DARK_STRIPPED, v.LOG_Y) if corner or z == 4 or x in (3, 5)
            else "minecraft:cobblestone" if y == 1 else v.OCHRE)
    # The low roof: a ring of stairs on the walls and 1 block out of them, and the floor of the upper storey.
    for k, y in ((0, 4), (1, 5)):
        for x in range(k, 9 - k):
            for z in range(k, 9 - k):
                cells = {(a, b) for a in range(k, 9 - k) for b in range(k, 9 - k)}
                stair = v.slope_stair(cells, x, z)
                if stair:
                    t.set(x, y, z, kit.DARK_ROOF[0], stair)
    v.floor_fill(t, 1, 1, 7, 7, 4, lambda p: (v.DARK_STRIPPED, {"axis": "x" if p[1] in (1, 7) else "z"})
                 if p[0] in (1, 7) or p[1] in (1, 7) else "minecraft:spruce_planks")
    top = kit.house(t, look, 2, 2, 6, 6, 7, rise=2, y0=5, floor=False)
    kit.horns(t, 4, top - 1, 1)
    kit.jigsaw_door(t, 4, 1, "dark_oak")
    for x in (2, 6):
        v.window(t, x, 2, 1, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 3, side)
    v.window(t, 6, 6, 4, "east")
    v.window(t, 3, 6, 2, "north")
    v.window(t, 5, 6, 2, "north")
    # Inside: 1 bed and the stair below, 1 bed above.
    v.loft_stair(t, 5, 3)
    t.set(5, 4, 3, kit.AIR)
    t.set(5, 4, 4, kit.AIR)
    kit.beds(t, (2, 5, "south"))
    kit.beds(t, (3, 3, "south"), y=5)
    kit.crafting(t, 2, 2)
    hearth(t, 2, 4, "east")
    stove_pipe(t, random.Random(3503), 1, 4, top - 1)
    kit.chest(t, 4, 6, "north")
    kit.lamp(t, 3, 4, 2)
    kit.lamp(t, 4, 5, 6, 1)
    v.house_sign(t, 7, 0)
    return t


def straw_farm():
    """The straw farm (Valeholm, 9 x 17): a long low house of pale logs with a thick roof of straw stands across the
    plot, and a barn of dark boards comes out to the street at its side. A yard with a vegetable bed and a woodpile
    is between them. 3 beds."""
    rng = random.Random(3504)
    t = v.open_ground(9, 13, 17)
    birch = "minecraft:stripped_birch_log"
    v.floor_fill(t, 1, 9, 7, 15, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (9, 15)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 9, 7, 15, 1, 4, lambda x, y, z, corner: (v.DARK_STRIPPED, v.LOG_Y) if corner
            else v.rubble(rng) if y == 1 else (birch, {"axis": "x" if z in (9, 15) else "z"}))
    top = kit.thatch(t, 0, 8, 8, 16, 4, ridge=kit.DARK_ROOF)
    for z in (9, 15):
        v.gable_wall(t, 0, 8, z, 4, 1, lambda p: (v.DARK_STRIPPED, v.LOG_Y) if p[0] == 4 else
                     ("minecraft:dark_oak_planks", None))
    kit.horns(t, 4, top, 8)
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if "birch" in name)
    kit.jigsaw_door(t, 4, 9, "dark_oak", path="minecraft:coarse_dirt")
    for x in (2, 6):
        v.window(t, x, 2, 9, "north", shutters="dark_oak" if x == 2 else None)
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 12, side)
    # The barn at the street: open to the yard, with hay and barrels.
    for x, z in ((6, 1), (8, 1), (6, 6), (8, 6)):
        v.log_post(t, x, z, 1, 3, v.DARK_STRIPPED)
    for z in range(2, 6):
        for y in (1, 2, 3):
            t.set(8, y, z, "minecraft:dark_oak_planks")
    for z in range(0, 8):
        t.set(8, 4, z, *v.slab("minecraft:bamboo_mosaic_slab", "top"))
        t.set(7, 4, z, *v.slab("minecraft:bamboo_mosaic_slab", "top"))
        t.set(6, 4, z, *v.slab("minecraft:bamboo_mosaic_slab"))
        t.set(5, 4, z, *v.slab("minecraft:bamboo_mosaic_slab"))
    for z in (4, 5):
        kit.barrel(t, 7, z)
    t.set(7, 1, 3, "minecraft:composter", {"level": "4"})
    kit.lamp(t, 7, 2, 2)
    # The yard: the vegetable bed with its fence, and the woodpile at the wall.
    for z in (2, 3, 4):
        for x in (0, 1, 2):
            t.set(x, 0, z, *v.FARMLAND)
            t.set(x, 1, z, *v.crop("minecraft:carrots" if x == 0 else "minecraft:potatoes", rng, 7))
    t.set(1, 0, 3, *v.WATER_SLAB)
    t.set(1, 1, 3, kit.AIR)
    for x in (0, 1, 2):
        t.set(x, 1, 1, "minecraft:spruce_fence")
    kit.log_pile(t, 0, 1, 6, 7, v.SPRUCE_LOG, tops=(2, 1))
    kit.beds(t, (2, 13, "south"), (4, 13, "south"), (6, 13, "south"))
    hearth(t, 6, 11, "west")
    stove_pipe(t, rng, 8, 11, top)
    kit.crafting(t, 2, 11)
    kit.chest(t, 6, 10, "west")
    v.cloth_table(t, 2, 1, 10)
    kit.lamp(t, 4, 11, 4, 2)
    v.house_sign(t, 6, 0)
    return t


# ---------------------------------------------------------------- Sunreach

QUARTZ = "minecraft:smooth_quartz"
WHITEWASH = "minecraft:calcite"


def oven(t, x, z, top, facing, block="minecraft:cut_sandstone"):
    """An oven at the foot of a flue from the layer 2 to the layer top, with smoke."""
    hearth(t, x, z, facing)
    v.stack(t, x, z, x, z, 2, top, lambda p: block)
    t.set(x, top + 1, z, *v.LIT_CAMPFIRE)


def white_house():
    """The white house (Sunreach, 9 x 13): 2 whitewashed cubes, one higher than the other, with blue doors and
    shutters. A blue dome stands on the high cube. A stair along the low cube goes up to its terrace. 3 beds."""
    t = v.open_ground(9, 15, 13)
    blue = "minecraft:blue_terracotta"
    # The high cube at the back, and the low cube with its terrace at the street.
    kit.flat_house(t, 1, 6, 8, 12, 5, WHITEWASH, QUARTZ, base=QUARTZ, floor=QUARTZ)
    kit.flat_house(t, 3, 2, 8, 6, 3, WHITEWASH, QUARTZ, base=QUARTZ, floor=QUARTZ)
    for y in (1, 2):
        t.set(5, y, 6, kit.AIR)
    kit.parapet(t, 3, 2, 8, 6, 5, "edge", "minecraft:smooth_quartz_slab",
                skip=[(x, 6) for x in range(3, 9)] + [(3, 5)])
    kit.parapet(t, 1, 6, 8, 12, 7, "edge", "minecraft:smooth_quartz_slab")
    cells = v.disc(4.5, 9.5, 2.6)
    v.dome(t, cells, 7, lambda p: WHITEWASH if p[1] == 7 else "minecraft:blue_concrete", rises=(2, 1))
    for x, z in cells - v.edge(cells):
        t.set(x, 6, z, kit.AIR)
    # The stair to the terrace, along the west side of the low cube.
    v.stair_run(t, 2, 1, 2, "south", 4, "minecraft:smooth_quartz_stairs", clear=2)
    for k in range(1, 4):
        for y in range(1, 1 + k):
            t.set(2, y, 2 + k, WHITEWASH)
    kit.jigsaw_door(t, 5, 2, "warped", path="minecraft:smooth_sandstone")
    v.window(t, 7, 2, 2, "north", shutters="warped")
    v.window(t, 6, 5, 6, "north")
    v.window(t, 8, 2, 4, "east")
    for z in (8, 10):
        v.window(t, 8, 3, z, "east")
        v.window(t, 1, 3, z, "west", shutters="warped")
    for x in (3, 6):
        v.window(t, x, 3, 12, "south")
    # The terrace: a table under a shade, and flowers in pots.
    v.cloth_table(t, 7, 5, 4, "warped", "minecraft:light_blue_carpet")
    for x, z, plant in ((1, 1, "allium"), (7, 1, "azure_bluet")):
        t.set(x, 1, z, v.potted(plant))
    # Inside: the kitchen in front, the beds under the dome.
    kit.crafting(t, 4, 3)
    oven(t, 7, 3, 6, "west", QUARTZ)
    kit.beds(t, (3, 10, "south"), (5, 10, "south"), (7, 10, "south"))
    kit.chest(t, 2, 8, "east")
    t.set(7, 1, 8, "minecraft:decorated_pot", {"facing": "west", "cracked": "false", "waterlogged": "false"})
    t.set(4, 1, 8, "minecraft:blue_carpet")
    t.set(5, 1, 8, "minecraft:blue_carpet")
    kit.lamp(t, 5, 4, 3)
    kit.lamp(t, 2, 8, 3)
    kit.lamp(t, 7, 9, 3)
    kit.lamp(t, 4, 9, 3, 2)
    kit.lamp(t, 5, 5, 3)
    v.house_sign(t, 7, 0)
    return t


def tower_house():
    """The tower house (Sunreach, 9 x 9): 3 storeys of brown mud bricks with white frames around the windows and a white
    line at each floor. White merlons stand on the roof. A low store stands at the side of the tower. 4 beds."""
    t = v.open_ground(9, 19, 9)
    mud, white = "minecraft:mud_bricks", WHITEWASH
    x0, z0, x1, z1 = 1, 2, 7, 8
    v.floor_fill(t, x0, z0, x1, z1, 0, "minecraft:packed_mud")
    v.walls(t, x0, z0, x1, z1, 1, 12, lambda x, y, z, corner: "minecraft:packed_mud" if y == 1 else white
            if y in (4, 8, 12) else mud)
    for y in (4, 8, 12):
        v.floor_fill(t, x0 + 1, z0 + 1, x1 - 1, z1 - 1, y, "minecraft:jungle_planks")
    for x, z in v.ring(x0, z0, x1, z1):
        corner = x in (x0, x1) and z in (z0, z1)
        if corner or (x + z) % 2 == 0:
            t.set(x, 13, z, white)
    for x in (x0, x1):
        for z in (z0, z1):
            t.set(x, 14, z, white)
    # The windows with their white frames: on the street and on the 2 sides.
    for base in (6, 10):
        for x in (3, 5):
            for y in (base, base + 1):
                t.set(x, y, z0, "minecraft:glass_pane")
            t.set(x, base - 1, z0, white)
        for y in (base, base + 1):
            t.set(4, y, z0, white)
            t.set(2, y, z0, white)
            t.set(6, y, z0, white)
        for x, side in ((x0, "west"), (x1, "east")):
            v.window(t, x, base, 5, side, height=2)
            for z in (4, 6):
                t.set(x, base, z, white)
                t.set(x, base + 1, z, white)
        v.window(t, 4, base, z1, "south")
    # The door in a white frame, with a balcony of wood over it.
    kit.jigsaw_door(t, 4, z0, "jungle", path="minecraft:smooth_sandstone")
    for x in (3, 5):
        for y in (1, 2):
            t.set(x, y, z0, white)
    for x in (3, 4, 5):
        t.set(x, 3, z0, white)
        t.set(x, 8, 1, "minecraft:jungle_slab", {"type": "top", "waterlogged": "false"})
        t.set(x, 9, 1, "minecraft:jungle_fence")
    # The stairs from storey to storey, along the 2 side walls.
    v.stair_run(t, 6, 1, 4, "south", 4, "minecraft:jungle_stairs", clear=2)
    for z in (4, 5, 6):
        t.set(6, 4, z, kit.AIR)
    v.stair_run(t, 2, 5, 7, "north", 4, "minecraft:jungle_stairs", clear=2)
    for z in (5, 6, 7):
        t.set(2, 8, z, kit.AIR)
    # Inside: the kitchen, then 2 storeys with 2 beds.
    oven(t, 2, 7, 3, "east", mud)
    t.set(2, 4, 7, "minecraft:jungle_planks")
    kit.crafting(t, 2, 4)
    kit.chest(t, 2, 3, "east")
    kit.beds(t, (3, 4, "north"), (5, 4, "north"), y=5)
    kit.beds(t, (4, 6, "south"), (6, 6, "south"), y=9)
    kit.chest(t, 6, 3, "west", y=9)
    for y in (2, 6, 10):
        kit.lamp(t, 4, 4, y)
    t.set(4, 13, 5, *v.LIT_CAMPFIRE)
    v.house_sign(t, 7, 0)
    return t


def wind_house():
    """The house with a wind tower (Sunreach, 9 x 13): a long vault of orange tiles covers the room, and a square tower
    with open sides takes the wind down into the house. Yellow walls. 3 beds."""
    t = v.open_ground(9, 17, 13)
    wall, pier = "minecraft:yellow_terracotta", "minecraft:cut_sandstone"
    v.floor_fill(t, 1, 2, 7, 12, 0, "minecraft:smooth_sandstone")
    v.walls(t, 1, 2, 7, 12, 1, 4, lambda x, y, z, corner: pier if corner or y == 4 else "minecraft:sandstone"
            if y == 1 else wall)
    # The vault: 3 layers, round from the side walls to the top.
    tile = ("minecraft:cut_red_sandstone", "minecraft:red_sandstone_stairs")
    for z in range(2, 13):
        for x, side in ((1, "east"), (7, "west")):
            t.set(x, 5, z, tile[0])
            t.set(x + (1 if x == 1 else -1), 6, z, tile[1], v.stairs(side))
        for x in (3, 4, 5):
            t.set(x, 7, z, tile[0] if x == 4 else "minecraft:smooth_red_sandstone_slab",
                  None if x == 4 else {"type": "bottom", "waterlogged": "false"})
    for z in (2, 12):
        for x in range(2, 7):
            for y in (5, 6):
                if y == 5 or 2 < x < 6:
                    t.set(x, y, z, wall)
        t.set(4, 6, z, "minecraft:glass_pane")
    # The wind tower at the back.
    for y in range(1, 13):
        for x, z in v.ring(2, 9, 4, 11):
            corner = x != 3 and z != 10
            if y > 4:
                t.set(x, y, z, pier if corner or y in (8, 12) else kit.AIR if y in (10, 11) else wall)
    v.floor_fill(t, 2, 9, 4, 11, 13, "minecraft:cut_red_sandstone")
    t.set(3, 9, 10, pier)
    for y in range(5, 9):
        t.set(3, y, 10, kit.AIR)
    # The front: the door in an arch, 2 windows and an awning.
    kit.jigsaw_door(t, 4, 2, "acacia", path="minecraft:smooth_sandstone")
    for x in (2, 6):
        v.window(t, x, 2, 2, "north")
    kit.awning(t, range(2, 7), 3, 1, ("yellow", "white"))
    for x in (1, 7):
        t.set(x, 1, 1, v.potted("cactus") if x == 1 else v.potted("dead_bush"))
    for z in (5, 8):
        v.window(t, 1, 2, z, "west", height=2)
        v.window(t, 7, 2, z, "east", height=2)
    # Inside.
    oven(t, 6, 4, 9, "west")
    kit.crafting(t, 2, 4)
    kit.beds(t, (2, 10, "south"), (4, 10, "south"), (6, 10, "south"))
    kit.chest(t, 6, 8, "west")
    v.cloth_table(t, 2, 1, 7, "acacia", "minecraft:yellow_carpet")
    for z in (5, 8):
        kit.lamp(t, 4, z, 3, 1)
    v.house_sign(t, 7, 0)
    return t


def tile_house():
    """The tile house (Sunreach, 9 x 13): white walls under a low roof of red tiles, with its gable to the street. A
    pergola with a vine shades the yard in front of the door. 3 beds."""
    look = kit.Look("minecraft:sandstone", "minecraft:white_terracotta", "minecraft:stripped_acacia_log", kit.BRICK_ROOF,
                    None, floor="minecraft:smooth_sandstone", wood="acacia")
    t = v.open_ground(9, 14, 13)
    kit.house(t, look, 1, 4, 7, 12, 4, verge=(1, 0))
    kit.jigsaw_door(t, 4, 4, "acacia", path="minecraft:smooth_sandstone")
    for x in (2, 6):
        v.window(t, x, 2, 4, "north", shutters=None)
    t.set(4, 6, 4, "minecraft:glass_pane")
    v.window(t, 1, 2, 8, "west", shutters="acacia")
    v.window(t, 7, 2, 9, "east", shutters="acacia")
    # The pergola: posts and beams of acacia with leaves on them.
    v.floor_fill(t, 1, 1, 7, 3, 0, "minecraft:smooth_sandstone")
    for x in (1, 7):
        for y in (1, 2):
            t.set(x, y, 1, "minecraft:acacia_fence")
    for z in (1, 2):
        for x in range(1, 8):
            if z == 1 or x % 2:
                t.set(x, 3, z, "minecraft:stripped_acacia_log", {"axis": "x" if z == 1 else "z"})
    for x in (2, 6):
        t.set(x, 3, 2, "minecraft:azalea_leaves", {"distance": "7", "persistent": "true", "waterlogged": "false"})
        t.set(x, 1, 3, v.potted("red_tulip"))
    v.table(t, 2, 2, "minecraft:white_carpet")
    # Inside.
    hearth(t, 6, 6, "west")
    v.stack(t, 8, 6, 8, 6, 1, 9, lambda p: "minecraft:bricks")
    t.set(8, 10, 6, *v.LIT_CAMPFIRE)
    kit.crafting(t, 2, 5)
    kit.chest(t, 2, 7, "east")
    kit.beds(t, (2, 10, "south"), (4, 10, "south"), (6, 10, "south"))
    for z in (6, 9):
        kit.lamp(t, 4, z, 3, 1)
    v.house_sign(t, 6, 0)
    return t


def palm_house():
    """The palm house (Sunreach, 9 x 13): a small pink house with round corners stands behind a walled garden. The garden
    has a palm, a basin and flowers. A shade of cloth is on the roof. 2 beds."""
    rng = random.Random(3509)
    t = v.open_ground(9, 13, 13)
    pink, white = "minecraft:pink_terracotta", QUARTZ
    kit.flat_house(t, 0, 7, 8, 12, 4, pink, white, base="minecraft:terracotta", band=white,
                   roof="minecraft:smooth_sandstone")
    kit.parapet(t, 0, 7, 8, 12, 6, "merlons", white)
    kit.shade(t, 1, 8, 4, 11, 6, 8, ("magenta", "white"))
    # The garden behind its wall, with a gate of white posts.
    for x in range(0, 9):
        for z in range(1, 7):
            t.set(x, 0, z, *v.GRASS)
            if (x in (0, 8) or z == 1) and x != 4:
                t.set(x, 1, z, pink)
                t.set(x, 2, z, *v.slab("minecraft:smooth_quartz_slab"))
    for x in (3, 5):
        for y in (1, 2, 3):
            t.set(x, y, 1, white)
        t.set(x, 4, 1, *v.slab("minecraft:smooth_quartz_slab"))
    t.set(4, 4, 1, white)
    kit.jigsaw_door(t, 4, 7, "cherry", path="minecraft:smooth_sandstone")
    for x in (2, 6):
        v.window(t, x, 2, 7, "north")
    for x, side in ((0, "west"), (8, "east")):
        v.window(t, x, 2, 10, side)
    v.window(t, 4, 2, 12, "south")
    # The palm, the basin and the flowers.
    for y in range(1, 7):
        t.set(2, y, 4, "minecraft:jungle_log", v.LOG_Y)
    leaves = {"distance": "7", "persistent": "true", "waterlogged": "false"}
    for x, y, z in ((2, 7, 4), (1, 7, 4), (3, 7, 4), (2, 7, 3), (2, 7, 5), (1, 6, 3), (3, 6, 5), (1, 6, 5), (3, 6, 3)):
        t.set(x, y, z, "minecraft:jungle_leaves", leaves)
    t.set(6, 0, 4, "minecraft:water")
    for x, z in ((6, 5), (7, 5), (6, 2), (7, 3), (1, 2), (1, 5)):
        t.set(x, 1, z, v.flower(rng))
    # Inside.
    oven(t, 7, 11, 7, "west", white)
    kit.crafting(t, 6, 11)
    kit.beds(t, (1, 10, "south"), (3, 10, "south"))
    kit.chest(t, 1, 8, "east")
    kit.lamp(t, 2, 9, 3)
    kit.lamp(t, 6, 9, 3)
    v.house_sign(t, 7, 0)
    return t


# ---------------------------------------------------------------- Ashmark

def stepped_house():
    """The stepped house (Ashmark, 9 x 9): 2 storeys of red bricks with pale bands. The 2 gables go up in steps above a
    roof of slate. 4 beds."""
    rng = random.Random(3510)
    t = v.open_ground(9, 17, 9)
    brick, pale = "minecraft:bricks", v.OCHRE
    x0, z0, x1, z1 = 1, 2, 7, 8
    v.floor_fill(t, x0, z0, x1, z1, 0, "minecraft:spruce_planks")
    v.walls(t, x0, z0, x1, z1, 1, 8, lambda x, y, z, corner: "minecraft:stone_bricks" if y == 1
            else pale if y in (4, 8) else brick)
    v.floor_fill(t, x0 + 1, z0 + 1, x1 - 1, z1 - 1, 4, "minecraft:spruce_planks")
    v.gable_roof(t, x0 - 1, x1 + 1, z0 + 1, z1 - 1, 8, v.ROOF_TILES)
    # The gables: each step is 1 block over the roof, with a pale cap.
    for z in (z0, z1):
        for x in range(x0, x1 + 1):
            high = 8 + min(x - x0, x1 - x) + 2
            for y in range(9, high):
                t.set(x, y, z, brick)
            t.set(x, high, z, *v.slab("minecraft:smooth_sandstone_slab"))
        t.set(4, 10, z, "minecraft:glass_pane")
    kit.jigsaw_door(t, 4, z0, "dark_oak")
    for x in (3, 5):
        for y in (1, 2, 3):
            t.set(x, y, z0, pale)
    for x in (2, 6):
        v.window(t, x, 2, z0, "north")
        v.window(t, x, 6, z0, "north", shutters=None, sill="minecraft:smooth_sandstone_stairs")
        v.window(t, x, 6, z1, "south")
    v.window(t, 4, 6, z0, "north", height=2)
    for x, side in ((x0, "west"), (x1, "east")):
        v.window(t, x, 2, 4, side)
        v.window(t, x, 6, 6, side)
    flower_box(t, 1, 1, "red_tulip", "white_tulip")
    # Inside.
    v.loft_stair(t, 6, 4)
    for z in (4, 5):
        t.set(6, 4, z, kit.AIR)
    stove_pipe(t, rng, 0, 5, 13)
    hearth(t, 2, 5, "east")
    kit.crafting(t, 2, 4)
    kit.barrel(t, 2, 7)
    kit.beds(t, (4, 6, "south"), (6, 7, "west"))
    kit.beds(t, (2, 6, "south"), (4, 6, "south"), y=5)
    kit.chest(t, 2, 3, "south", y=5)
    kit.lamp(t, 4, 4, 2)
    kit.lamp(t, 4, 5, 6, 1)
    v.house_sign(t, 6, 0)
    return t


def straw_cottage():
    """The straw cottage (Ashmark, 9 x 9): low white walls between dark posts, below a wide roof of straw. A blue door is
    in the middle, between 2 beds of flowers. 2 beds."""
    rng = random.Random(3511)
    t = v.open_ground(9, 12, 9)
    v.floor_fill(t, 1, 3, 6, 7, 0, "minecraft:spruce_planks")
    v.walls(t, 1, 3, 6, 7, 1, 3, lambda x, y, z, corner: (v.DARK_LOG, v.LOG_Y) if corner
            else v.rubble(rng) if y == 1 else (v.DARK_LOG, {"axis": "x" if z in (3, 7) else "z"}) if y == 3 else v.DAUB)
    kit.thatch(t, 2, 8, 0, 7, 3, along="x", ridge=kit.DARK_ROOF)
    for x in (1, 6):
        v.gable_wall(t, 2, 8, x, 3, 1, lambda p: (v.DARK_LOG, v.LOG_Y) if p[2] == 5 else (v.DAUB, None), along="x")
    kit.jigsaw_door(t, 4, 3, "warped")
    for x in (2, 5):
        v.window(t, x, 2, 3, "north")
    v.window(t, 1, 2, 5, "west")
    v.window(t, 3, 2, 7, "south")
    flower_box(t, 0, 1, "poppy", "cornflower", "oxeye_daisy")
    flower_box(t, 6, 1, "oxeye_daisy", "poppy", "cornflower")
    # Inside.
    stove_pipe(t, rng, 8, 5, 8)
    t.set(7, 1, 5, "minecraft:cobblestone")
    t.set(7, 2, 5, "minecraft:cobblestone_slab", {"type": "bottom", "waterlogged": "false"})
    hearth(t, 5, 5, "west")
    kit.crafting(t, 5, 4)
    kit.beds(t, (2, 5, "south"), (4, 5, "south"))
    kit.chest(t, 2, 4, "east")
    kit.lamp(t, 4, 5, 3, 1)
    v.house_sign(t, 6, 0)
    return t


def turret_house():
    """The turret house (Ashmark, 9 x 9): a cottage of gray stone under a red roof with its eaves to the street. A
    turret with a high pointed roof of green copper stands at its corner. 2 beds."""
    rng = random.Random(3512)
    look = kit.Look("minecraft:cobblestone", "minecraft:stone_bricks", v.STRIPPED, kit.BRICK_ROOF, None,
                    "minecraft:stone_bricks")
    t = v.open_ground(9, 17, 9)
    kit.house(t, look, 1, 4, 7, 8, 4, along="x", out=(1, 0), verge=(1, 0))
    # The turret: 3 x 3, full of stone, with a pointed roof of 2 blocks for each step.
    for y in range(1, 9):
        for x in (1, 2, 3):
            for z in (1, 2, 3):
                t.set(x, y, z, "minecraft:polished_andesite" if y in (4, 8) else v.stone_mix(rng))
    for y in (5, 6):
        t.set(2, y, 1, "minecraft:light_blue_stained_glass")
    t.set(2, 2, 1, "minecraft:light_blue_stained_glass")
    stair, half, full = v.COPPER_ROOF
    ring = {(x, z) for x in range(0, 5) for z in range(0, 5)}
    for x, z in sorted(ring):
        if x in (0, 4) or z in (0, 4):
            t.set(x, 9, z, *v.slab(half))
    for y in (9, 10, 11):
        for x in (1, 2, 3):
            for z in (1, 2, 3):
                if y < 11 or x == 2 or z == 2:
                    t.set(x, y, z, full)
    for y in (12, 13):
        t.set(2, y, 2, full)
    t.set(2, 14, 2, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
    kit.jigsaw_door(t, 5, 4, "spruce")
    v.window(t, 6, 2, 4, "north", shutters=None)
    v.window(t, 7, 2, 6, "east")
    v.window(t, 1, 2, 6, "west")
    v.window(t, 4, 2, 8, "south")
    flower_box(t, 6, 2, "red_tulip", "allium")
    # Inside.
    stove_pipe(t, rng, 8, 7, 9)
    hearth(t, 6, 7, "west")
    kit.crafting(t, 6, 6)
    kit.beds(t, (2, 6, "south"), (4, 6, "south"))
    kit.chest(t, 2, 5, "east")
    kit.lamp(t, 4, 6, 3, 1)
    v.house_sign(t, 7, 0)
    return t


def twin_house():
    """The twin house (Ashmark, 9 x 9): 2 narrow houses with a common wall, one yellow and one white, each with its own
    door and its own steep gable. 4 beds."""
    rng = random.Random(3513)
    t = v.open_ground(9, 16, 9)
    for x0, paint in ((0, "minecraft:yellow_terracotta"), (4, v.DAUB)):
        look = kit.Look("minecraft:cobblestone", paint, v.DARK_LOG, kit.DARK_ROOF if x0 else kit.BRICK_ROOF, None, paint)
        kit.house(t, look, x0, 2, x0 + 4, 7, 5, rise=2, out=(0, 0), verge=(1, 1))
    for x0, wood in ((0, "spruce"), (4, "dark_oak")):
        x = x0 + 2
        v.wood_door(t, x, 1, 2, "north", wood)
        v.path_to_door(t, x, 2)
        v.window(t, x, 7, 2, "north")
        v.window(t, x, 2, 7, "south")
        v.window(t, x, 7, 7, "south")
        kit.beds(t, (x - 1, 5, "south"), (x + 1, 5, "south"))
        kit.chest(t, x - 1, 3, "east")
        kit.lamp(t, x, 5, 3, 1)
    for x in range(2, 7):
        t.set(x, 0, 0, "minecraft:dirt_path")
    kit.entrance(t, 2, 2)
    kit.crafting(t, 3, 3)
    hearth(t, 7, 3, "west")
    v.window(t, 0, 2, 4, "west")
    v.window(t, 8, 2, 4, "east")
    v.stack(t, 4, 8, 4, 8, 1, 12, lambda p: v.rubble(rng))
    v.house_sign(t, 8, 0)
    return t


HOMES = {"valeholm": (red_cabin, loft_house, stave_house, straw_farm),
         "sunreach": (white_house, tower_house, wind_house, tile_house, palm_house),
         "ashmark": (stepped_house, straw_cottage, turret_house, twin_house)}
for _culture, _builds in HOMES.items():
    for _build in _builds:
        v.CATALOGUE[f"home_{_build.__name__}"] = v.CataloguePiece(
            "home", lambda build=_build: kit.finish(build()), {"houses": 1},
            (v.BASE_STYLE if _culture == v.BASE_CULTURE else _culture,), _culture)
