"""The houses of the jobs of the hides and the cloth: the tanner, the dyer and the weaver.

The goods hang in the wind: the hides in the open loft of the tanner, the wet cloths of the dyer on high beams, and the
rugs of the weaver. The colors of the goods are the accents of the houses.
"""
import random

import village as v
from trades import kit

TANNER = ("tanner", "minecraft:leather")
DYER = ("dyer", "minecraft:red_dye")
WEAVER = ("weaver", "minecraft:white_carpet")
HIDES = ("brown", "orange", "white", "brown", "light_gray", "brown")


def drying_loft():
    """The drying loft (Ashmark, 9 x 9): the upper floor is open to the wind, and the hides hang from its beams over the
    street. The ground floor is of stone, with the vats and the scraping log in front of it."""
    post = v.SPRUCE_LOG
    rng = random.Random(2301)
    t = v.open_ground(9, 13, 9)
    v.floor_fill(t, 0, 0, 8, 3, 0, lambda p: rng.choice(("minecraft:coarse_dirt", "minecraft:cobblestone",
                                                        "minecraft:dirt_path")))
    v.floor_fill(t, 1, 4, 7, 8, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (4, 8)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 4, 7, 8, 1, 3, lambda x, y, z, corner: "minecraft:cobblestone" if y == 1 or corner
            else "minecraft:stone_bricks")
    v.floor_fill(t, 0, 3, 8, 8, 4, "minecraft:spruce_planks")
    for x in range(0, 9):
        t.set(x, 4, 3, v.STRIPPED, {"axis": "x"})
    # The loft: posts, beams, low rails on the sides and boards at the back.
    for x in (0, 4, 8):
        v.log_post(t, x, 3, 5, 7, post)
        v.log_post(t, x, 8, 5, 7, post)
    for x in (1, 2, 3, 5, 6, 7):
        t.set(x, 7, 3, post, {"axis": "x"})
        for y in (5, 6, 7):
            t.set(x, y, 8, "minecraft:spruce_planks")
    for x in (0, 8):
        for z in range(4, 8):
            t.set(x, 7, z, post, {"axis": "z"})
            t.set(x, 5, z, "minecraft:spruce_fence")
    kit.cloths(t, [(x, 3) for x in (1, 2, 3, 5, 6, 7)], 6, HIDES, drop=(2, 1, 2, 2, 1, 2))
    kit.cloths(t, [(8, 5), (8, 6), (0, 5), (0, 6)], 6, ("white", "brown"), drop=(1, 2, 2, 1))
    for z, layer in ((2, 7), (3, 8), (4, 9), (5, 10)):
        for x in range(0, 9):
            roof = kit.SPRUCE_ROOF if x in (0, 8) else kit.DARK_ROOF
            t.set(x, layer, z, roof[0], v.stairs("south"))
            if z > 2:
                t.set(x, layer, 11 - z, roof[0], v.stairs("north"))
            if 3 < z:
                for back in (z, 11 - z):
                    if x in (0, 8):
                        for y in range(8, layer):
                            t.set(x, y, back, "minecraft:spruce_planks")
    kit.jigsaw_door(t, 4, 4)
    for x in (2, 6):
        v.window(t, x, 2, 4, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 6, side)
    # The yard: 2 vats, the cauldron, and the scraping log.
    kit.vat(t, 7, 2)
    kit.vat(t, 8, 2)
    t.set(6, 1, 2, "minecraft:cauldron")
    for x in (0, 1):
        t.set(x, 1, 2, v.STRIPPED, {"axis": "x"})
    t.set(1, 2, 2, "minecraft:brown_carpet")
    kit.barrel(t, 2, 2)
    kit.lamp(t, 2, 3, 2)
    kit.lamp(t, 6, 3, 2)
    kit.beds(t, (2, 6, "south"), (6, 6, "south"))
    kit.chest(t, 4, 7, "north")
    kit.lamp(t, 4, 6, 2)
    v.job_sign_on(t, 5, 1, 0, *TANNER)
    return t


def hide_racks():
    """The hide racks (Valeholm, 9 x 17): 2 high racks of logs carry the hides along the path. The house behind has
    walls of dark round logs under a thick roof of straw."""
    bark = v.SPRUCE_LOG
    rng = random.Random(2302)
    t = v.open_ground(9, 14, 17)
    v.floor_fill(t, 0, 0, 8, 8, 0, lambda p: rng.choice(("minecraft:coarse_dirt", "minecraft:podzol",
                                                        "minecraft:gravel")))
    v.floor_fill(t, 1, 9, 7, 16, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (9, 16)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 9, 7, 16, 1, 3, lambda x, y, z, corner: "minecraft:cobblestone" if y == 1
            else (bark, {"axis": "x" if z in (9, 16) else "z"}))
    top = kit.thatch(t, 0, 8, 8, 16, 4, ridge=kit.DARK_ROOF)
    for z in (9, 16):
        t.set(1, 4, z, bark, {"axis": "x"})
        t.set(7, 4, z, bark, {"axis": "x"})
        v.gable_wall(t, 0, 8, z, 3, 1, lambda p: (v.STRIPPED, v.LOG_Y))
        v.gable_wall(t, 0, 8, z, 4, 1, lambda p: (v.STRIPPED, v.LOG_Y))
    kit.horns(t, 4, top, 8, "dark_oak")
    kit.jigsaw_door(t, 4, 9)
    for x in (2, 6):
        v.window(t, x, 2, 9, "north", shutters="dark_oak" if x == 2 else None)
    v.window(t, 4, 5, 9, "north")
    # The racks, along the 2 sides of the path.
    for x, tops in ((1, (3, 2, 3)), (7, (2, 3, 2))):
        for z in (1, 5):
            v.log_post(t, x, z, 1, 6, bark)
        v.log_beam(t, x, 1, x, 5, 5, v.STRIPPED)
        kit.cloths(t, [(x, z) for z in (2, 3, 4)], 4, HIDES[1:] if x == 1 else HIDES, drop=tops)
    for x in (0, 2, 6, 8):
        for z in (1, 5):
            t.set(x, 5, z, v.STRIPPED, {"axis": "x"})
    # The vats between the racks and the house, under the eave.
    for z in (6, 7):
        kit.vat(t, 0, z)
    t.set(2, 1, 8, "minecraft:cauldron")
    kit.barrel(t, 8, 7)
    kit.barrel(t, 7, 7)
    t.set(7, 2, 7, "minecraft:brown_carpet")
    kit.beds(t, (2, 14, "south"), (6, 14, "south"))
    kit.chest(t, 2, 11, "east")
    t.set(6, 1, 11, "minecraft:furnace", {"facing": "west", "lit": "false"})
    kit.barrel(t, 4, 15)
    kit.lamp(t, 4, 12, 3, 2)
    v.job_sign_on(t, 5, 1, 0, *TANNER)
    return t


def vat_court():
    """The court of the vats (Sunreach, 9 x 13): a raised floor with round vats of tan, white and brown on the 2 sides
    of the path. The hides dry on the edge of the flat roof."""
    t = v.open_ground(9, 11, 13, ground=("minecraft:smooth_sandstone", None))
    kit.flat_house(t, 1, 6, 7, 12, 4, "minecraft:smooth_sandstone", "minecraft:mud_bricks",
                   base="minecraft:mud_bricks", band="minecraft:mud_bricks", roof="minecraft:packed_mud")
    kit.parapet(t, 1, 6, 7, 12, 6, "wall", "minecraft:smooth_sandstone")
    for x in (2, 3, 5, 6):
        t.set(x, 7, 6, "minecraft:mud_brick_slab", {"type": "bottom", "waterlogged": "false"})
    # The hides on the edge of the roof: they hang over the front wall.
    kit.cloths(t, [(x, 5) for x in (1, 2, 6, 7)], 6, ("brown", "orange", "white", "brown"), drop=(3, 2, 2, 3))
    # The raised vats: rims of mud bricks, and a liquid of another color in each vat.
    colors = iter(("orange_terracotta", "white_terracotta", "brown_terracotta", "yellow_terracotta"))
    for x0, inner in ((0, 2), (6, 6)):
        for x in range(x0, x0 + 3):
            for z in range(1, 5):
                t.set(x, 1, z, "minecraft:mud_brick_slab", {"type": "bottom", "waterlogged": "false"})
        for z in (1, 3):
            t.set(inner, 1, z, *v.WATER_CAULDRON)
            t.set(x0 + 1, 1, z + 1, f"minecraft:{next(colors)}")
    t.set(2, 1, 3, "minecraft:cauldron")
    kit.jigsaw_door(t, 4, 6, "acacia", path="minecraft:mud_bricks")
    kit.awning(t, (3, 4, 5), 3, 5, ("orange", "white"))
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 9, side)
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.barrel(t, 2, 7)
    kit.barrel(t, 3, 7)
    kit.chest(t, 6, 7, "west")
    kit.lamp(t, 4, 9, 3)
    v.job_sign_on(t, 5, 1, 0, *TANNER)
    return t


def cloth_gallery():
    """The cloth gallery (Ashmark, 9 x 9): a high beam on posts goes across the street front, and the dyed cloths hang
    from it over the vats. The house behind has white daub and a steep roof."""
    look = kit.Look("minecraft:cobblestone", v.DAUB, v.DARK_STRIPPED, kit.DARK_ROOF, kit.SPRUCE_ROOF)
    t = v.open_ground(9, 14, 9)
    v.floor_fill(t, 0, 1, 8, 3, 0, lambda p: "minecraft:cobblestone" if (p[0] * 2 + p[1]) % 3 else "minecraft:gravel")
    kit.house(t, look, 1, 4, 7, 8, 3, rise=2, out=(1, 1), verge=(0, 0))
    # The gallery: 4 posts, a beam at the layer 5, and the cloths under it. The path stays free.
    for x in (0, 8):
        v.log_post(t, x, 1, 1, 6, look.post)
        for z in (2, 3):
            t.set(x, 5, z, look.post, {"axis": "z"})
    v.log_beam(t, 0, 1, 8, 1, 5, look.post)
    kit.cloths(t, [(x, 1) for x in range(1, 8)], 4, ("red", "yellow", "blue", "orange", "green", "purple", "red"),
               drop=(2, 1, 2, 1, 2, 1, 2))
    for x in (0, 8):
        kit.cloths(t, [(x, 2), (x, 3)], 4, ("orange", "blue") if x else ("yellow", "red"), drop=(1, 2))
    kit.jigsaw_door(t, 4, 4, "dark_oak")
    for x in (2, 6):
        v.window(t, x, 2, 4, "north")
        t.set(x, 1, 3, ("minecraft:potted_poppy", "minecraft:potted_cornflower")[x == 6])
    for y in (6, 7):
        t.set(3, y, 4, "minecraft:glass_pane")
        t.set(5, y, 4, "minecraft:glass_pane")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 6, side)
    for x in (1, 7):
        kit.vat(t, x, 2)
    t.set(7, 1, 3, "minecraft:potted_dandelion")
    kit.loom(t, 1, 3)
    kit.beds(t, (2, 6, "south"), (6, 6, "south"))
    for y, color in ((1, "red"), (2, "yellow")):
        t.set(4, y, 7, f"minecraft:{color}_wool")
    kit.barrel(t, 2, 5)
    kit.lamp(t, 4, 6, 3, 1)
    v.job_sign_on(t, 5, 1, 0, *DYER)
    return t


def red_house():
    """The red house (Valeholm, 9 x 17): boards with a red paint, white corners and a dark roof. In the yard, the cloths
    hang from 2 masts with yards, as the sails of a ship. The flowers of the dyes grow along the fence."""
    look = kit.Look("minecraft:cobblestone", "minecraft:mangrove_planks", "minecraft:stripped_birch_log", kit.DARK_ROOF,
                    kit.BIRCH_ROOF)
    t = v.open_ground(9, 14, 17)
    kit.house(t, look, 1, 9, 7, 15, 3, rise=2)
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if "birch" in name)
    kit.jigsaw_door(t, 4, 9, "dark_oak")
    for x in (2, 6):
        v.window(t, x, 2, 9, "north")
    v.window(t, 3, 5, 9, "north")
    v.window(t, 5, 5, 9, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 12, side, shutters="birch")
    # The masts with 2 yards each, and the cloths.
    for x, colors in ((1, ("red", "yellow", "blue", "orange")), (7, ("green", "purple", "yellow", "red"))):
        v.log_post(t, x, 3, 1, 8, v.STRIPPED)
        for side in (x - 1, x + 1):
            for y in (4, 7):
                t.set(side, y, 3, v.STRIPPED, {"axis": "x"})
        kit.cloths(t, [(x - 1, 3), (x + 1, 3)], 6, colors[:2])
        kit.cloths(t, [(x - 1, 3), (x + 1, 3)], 3, colors[2:], drop=(1, 2))
    # The vats and the beds of flowers.
    for x in (0, 8):
        for z in range(1, 8):
            t.set(x, 0, z, *v.GRASS)
            t.set(x, 1, z, v.FLOWERS[(z // 3) % 3])
    for x, z in ((2, 6), (6, 6), (6, 7)):
        kit.vat(t, x, z)
    kit.loom(t, 2, 7)
    kit.beds(t, (2, 13, "south"), (6, 13, "south"))
    for x, y, color in ((6, 1, "red"), (6, 2, "yellow"), (5, 1, "blue")):
        t.set(x, y, 10, f"minecraft:{color}_wool")
    kit.barrel(t, 2, 11)
    kit.chest(t, 4, 14, "north")
    kit.lamp(t, 4, 12, 3, 3)
    v.job_sign_on(t, 5, 1, 0, *DYER)
    return t


def color_court():
    """The color court (Sunreach, 9 x 13): a white house with a dome of green copper. Lines of cloths go across the
    court from wall to wall, over round vats of red, yellow and blue."""
    t = v.open_ground(9, 11, 13, ground=("minecraft:smooth_sandstone", None))
    kit.flat_house(t, 1, 7, 7, 12, 4, "minecraft:calcite", "minecraft:calcite",
                   base="minecraft:waxed_oxidized_cut_copper", band="minecraft:waxed_oxidized_cut_copper",
                   roof="minecraft:smooth_sandstone")
    kit.parapet(t, 1, 7, 7, 12, 6, "merlons", "minecraft:calcite")
    v.dome(t, v.disc(4, 10, 2.3), 6, "minecraft:waxed_oxidized_cut_copper", rises=(2,))
    kit.lamp(t, 4, 10, 6)
    # The side walls of the court, and 2 beams with the cloths.
    for x in (0, 8):
        for z in range(1, 7):
            for y in range(1, 6 if z in (1, 6) else 2):
                t.set(x, y, z, "minecraft:waxed_oxidized_cut_copper" if y == 1 else "minecraft:calcite")
        for z in (2, 3, 4, 5):
            t.set(x, 5, z, "minecraft:stripped_acacia_log", {"axis": "z"})
    for z in (1, 4):
        for x in range(1, 8):
            t.set(x, 5, z, "minecraft:stripped_acacia_log", {"axis": "x"})
        t.set(0, 5, z, "minecraft:calcite")
        t.set(8, 5, z, "minecraft:calcite")
    kit.cloths(t, [(x, 1) for x in range(1, 8)], 4, ("red", "red", "yellow", "yellow", "orange", "orange", "red"),
               drop=(2, 1, 1, 0, 1, 1, 2))
    kit.cloths(t, [(x, 4) for x in range(1, 8)], 4, ("blue", "purple", "blue", "light_blue", "light_blue", "purple",
                                                     "blue"), drop=(2, 1, 1, 0, 1, 1, 2))
    for x, z, color in ((2, 3, "red"), (6, 3, "yellow")):
        for dx, dz in ((0, 0), (0, -1), (0, 1), (-1, 0), (1, 0)):
            t.set(x + dx, 1, z + dz, "minecraft:smooth_sandstone_slab", {"type": "bottom", "waterlogged": "false"})
        t.set(x, 1, z, f"minecraft:{color}_terracotta")
    kit.vat(t, 2, 6)
    kit.vat(t, 6, 6)
    kit.jigsaw_door(t, 4, 7, "acacia", path="minecraft:waxed_oxidized_cut_copper")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 10, side)
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.loom(t, 2, 8, "east")
    for y, color in ((1, "red"), (2, "blue")):
        t.set(6, y, 8, f"minecraft:{color}_wool")
    kit.barrel(t, 4, 11)
    kit.lamp(t, 4, 9, 3)
    for x, flower in ((1, "poppy"), (7, "cornflower")):
        t.set(x, 1, 6, f"minecraft:potted_{flower}")
    v.job_sign_on(t, 5, 1, 0, *DYER)
    return t


def loom_house():
    """The loom house (Ashmark, 9 x 9): the upper floor stands out over the street, with a wide window for the light of
    the looms. Rugs hang from the beam under it. White daub, dark timber and a roof of red tiles."""
    look = kit.Look("minecraft:stone_bricks", v.DAUB, v.DARK_STRIPPED, kit.BRICK_ROOF, kit.DARK_ROOF)
    t = v.open_ground(9, 15, 9)
    v.floor_fill(t, 1, 4, 7, 8, 0, lambda p: look.base if p[0] in (1, 7) or p[1] in (4, 8) else look.floor)
    v.walls(t, 1, 4, 7, 8, 1, 3, lambda x, y, z, corner: (look.post, v.LOG_Y) if corner
            else look.base if y < 3 else look.wall)
    kit.house(t, look, 1, 3, 7, 8, 7, along="z", rise=1, y0=5, posts=((3, 3), (5, 3)), verge=(1, 0))
    for x, z in v.ring(1, 3, 7, 8):
        t.set(x, 4, z, look.post, {"axis": "x" if z in (3, 8) else "z"})
    for x in range(1, 8):
        t.set(x, 5, 3, look.wall)
    # The window of the looms: 5 wide and 2 high, with a sill.
    for x in range(2, 7):
        for y in (5, 6):
            t.set(x, y, 3, "minecraft:glass_pane")
        t.set(x, 7, 3, look.post, {"axis": "x"})
    for x in (1, 7):
        t.set(x, 3, 3, "minecraft:dark_oak_stairs", v.stairs("south", "top"))
        t.set(x, 5, 3, look.wall)
        t.set(x, 6, 3, look.wall)
    v.window(t, 4, 9, 3, "north")
    kit.jigsaw_door(t, 4, 4, "dark_oak", path="minecraft:cobblestone")
    for x in (2, 6):
        v.window(t, x, 2, 4, "north")
    # The rugs under the beam, and the bench with cloth in front of the wall.
    kit.cloths(t, [(2, 3), (6, 3)], 3, ("red", "light_blue"), drop=1)
    for x, color in ((0, "white"), (1, "red"), (7, "light_blue"), (8, "white")):
        t.set(x, 1, 2, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
        t.set(x, 2, 2, f"minecraft:{color}_carpet")
    for x in (1, 7):
        v.window(t, x, 6, 6, "west" if x == 1 else "east", shutters="dark_oak")
    # Inside: the looms and the workbench on the ground floor, the beds on the upper floor.
    kit.loom(t, 2, 7)
    kit.loom(t, 3, 7)
    kit.crafting(t, 2, 5)
    kit.barrel(t, 4, 7)
    v.loft_stair(t, 6, 5)
    for y, z in ((1, 6), (1, 7), (2, 7)):
        t.set(6, y, z, "minecraft:spruce_planks")
    t.set(5, 1, 7, "minecraft:white_wool")
    kit.beds(t, (2, 6, "south"), (4, 6, "south"), y=5)
    kit.lamp(t, 4, 5, 6)
    kit.lamp(t, 3, 5, 2)
    v.job_sign_on(t, 5, 1, 0, *WEAVER)
    return t


def great_loom():
    """The great loom (Valeholm, 9 x 17): a loom as high as the eave stands in the yard, with a half-made cloth of
    white, red and gray bands. The long house behind has white daub and a roof of turf."""
    rng = random.Random(2308)
    post = v.SPRUCE_LOG
    t = v.open_ground(9, 13, 17)
    v.floor_fill(t, 4, 0, 5, 8, 0, "minecraft:dirt_path")
    v.floor_fill(t, 1, 9, 7, 16, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (9, 16)
                 else "minecraft:spruce_planks")
    v.walls(t, 1, 9, 7, 16, 1, 3, lambda x, y, z, corner: (post, v.LOG_Y) if corner or x in (3, 5)
            else "minecraft:cobblestone" if y == 1 else v.DAUB)
    top = v.turf_roof(t, rng, 0, 8, 8, 16, 3, plants=0.25)
    for z in (9, 16):
        v.gable_wall(t, 0, 8, z, 3, 1, lambda p: (post, v.LOG_Y) if p[0] in (2, 4, 6) else (v.DAUB, None))
    kit.horns(t, 4, top, 8)
    kit.jigsaw_door(t, 4, 9)
    for x in (2, 6):
        v.window(t, x, 2, 9, "north")
    # The loom: 2 posts, 2 beams and the cloth, with the threads (fences) under the last band.
    for x in (0, 4):
        v.log_post(t, x, 3, 1, 6, post)
    for x in range(0, 5):
        t.set(x, 6, 3, v.STRIPPED, {"axis": "x"})
    for y, color in ((5, "white"), (4, "red"), (3, "white"), (2, "gray")):
        for x in (1, 2, 3):
            t.set(x, y, 3, f"minecraft:{'orange' if x == 2 and color == 'red' else color}_wool")
    for x in (1, 2, 3):
        t.set(x, 1, 3, "minecraft:iron_bars")
    t.set(4, 1, 3, post, v.LOG_Y)
    # Bales of wool and a bench.
    for x, z, high, color in ((8, 2, 1, "white"), (8, 3, 2, "white"), (8, 4, 1, "red"), (7, 3, 1, "gray")):
        for y in range(1, high + 1):
            t.set(x, y, z, f"minecraft:{color}_wool")
    v.chair(t, 2, 1, 5, "south")
    kit.loom(t, 2, 11, "east")
    kit.loom(t, 2, 12, "east")
    kit.crafting(t, 6, 11)
    kit.barrel(t, 6, 12)
    kit.beds(t, (2, 14, "south"), (6, 14, "south"))
    t.set(4, 1, 13, "minecraft:red_carpet")
    kit.chest(t, 4, 15, "north")
    kit.lamp(t, 4, 12, 3, 1)
    v.job_sign_on(t, 6, 1, 0, *WEAVER)
    return t


def shade_court():
    """The court of the shades (Sunreach, 9 x 13): long cloths go from the roof down to the posts at the street, in 3
    steps and in 3 colors. The rugs for sale lie on the ground under them."""
    t = v.open_ground(9, 11, 13, ground=("minecraft:smooth_sandstone", None))
    kit.flat_house(t, 1, 7, 7, 12, 4, "minecraft:white_terracotta", "minecraft:magenta_terracotta",
                   base="minecraft:magenta_terracotta", roof="minecraft:smooth_sandstone")
    kit.parapet(t, 1, 7, 7, 12, 6, "edge", "minecraft:smooth_sandstone_slab")
    # The shades: 3 strips of cloth, each strip in 3 steps from the wall to the street.
    for x0, color in ((0, "purple"), (3, "white"), (6, "magenta")):
        for x in range(x0, x0 + 3):
            for z, y in ((6, 5), (5, 5), (4, 5), (3, 4), (2, 4), (1, 4)):
                t.set(x, y, z, f"minecraft:{color}_wool")
    for x in (0, 8):
        for z, y in ((1, 3), (4, 4)):
            for level in range(1, y + 1):
                t.set(x, level, z, "minecraft:acacia_fence")
    kit.jigsaw_door(t, 4, 7, "acacia", path="minecraft:magenta_terracotta")
    for x in (2, 6):
        v.window(t, x, 2, 7, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 10, side)
    # The rugs, the bales and the looms in the shade.
    for x, colors in ((1, ("red", "orange", "red")), (2, ("orange", "red", "orange")), (6, ("blue", "white", "blue")),
                      (7, ("white", "blue", "white"))):
        for z, color in zip((2, 3, 4), colors):
            t.set(x, 1, z, f"minecraft:{color}_carpet")
    for y, color in ((1, "white"), (2, "magenta")):
        t.set(0, y, 5, f"minecraft:{color}_wool")
    kit.loom(t, 2, 6)
    kit.loom(t, 6, 6)
    kit.lamp(t, 4, 3, 2)
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.crafting(t, 2, 8)
    kit.barrel(t, 6, 8)
    kit.chest(t, 4, 11, "north")
    kit.lamp(t, 4, 9, 3)
    v.job_sign_on(t, 5, 1, 0, *WEAVER)
    return t


for _culture, _builds in (("ashmark", (drying_loft, cloth_gallery, loom_house)),
                          ("valeholm", (hide_racks, red_house, great_loom)),
                          ("sunreach", (vat_court, color_court, shade_court))):
    for _job, _build in zip(("tanner", "dyer", "weaver"), _builds):
        v.CATALOGUE[f"{_job}_{_build.__name__}"] = kit.trade(_job, _build, _job, _culture)
