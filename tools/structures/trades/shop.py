"""The houses of the jobs with a shop: the papermaker, the fletcher, the tinker and the pastry cook.

The front shows the goods: books and sheets, targets, lanterns, or cakes. Each job keeps its own colors in the 3
cultures: white and paper for the papermaker, green copper for the tinker, brown with white icing for the pastry
cook."""
import random

import village as v
from trades import kit

PAPERMAKER = "papermaker"
FLETCHER = "fletcher"
TINKER = "tinker"
PASTRY_COOK = "pastry_cook"
QUARTZ_ROOF = ("minecraft:smooth_quartz_stairs", "minecraft:smooth_quartz_slab", "minecraft:smooth_quartz")
ORANGE_COPPER = "minecraft:waxed_cut_copper"
GREEN_COPPER = "minecraft:waxed_oxidized_cut_copper"
SHELF = "minecraft:bookshelf"


def lectern(t, x, z, facing="north"):
    t.set(x, 1, z, "minecraft:lectern", {"facing": facing, "has_book": "false", "powered": "false"})


def bench(t, x, z, goods=None, props=None, wood="spruce", y=1):
    """A bench of the shop: a top slab, with the goods on it."""
    t.set(x, y, z, f"minecraft:{wood}_slab", {"type": "top", "waterlogged": "false"})
    if goods:
        t.set(x, y + 1, z, goods, props)


def candle_cake(t, x, z, color="white"):
    """A cake on a bench: a candle cake, that a villager does not eat."""
    bench(t, x, z, f"minecraft:{color}_candle_cake", {"lit": "false"})


def target(t, x, z, y=2):
    """A target on a bale of hay."""
    for level in range(1, y):
        t.set(x, level, z, "minecraft:hay_block", v.LOG_Y)
    t.set(x, y, z, "minecraft:target", {"power": "0"})


def standing_lantern(t, x, y, z):
    t.set(x, y, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})


def rod(t, x, y, z):
    """The vane of the tinker on a ridge or a dome."""
    t.set(x, y, z, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})


def book_house():
    """The book house (Ashmark, 9 x 9): a front of bricks with a stepped gable, and a bay window full of books. The
    sheets dry on a line at its front and on a line at its side."""
    look = kit.Look("minecraft:stone_bricks", "minecraft:bricks", "minecraft:bricks", kit.DARK_ROOF, None)
    t = v.open_ground(9, 15, 9)
    v.floor_fill(t, 0, 0, 8, 2, 0, lambda p: "minecraft:stone_bricks" if p[0] in (4, 5) else v.GRASS)
    kit.house(t, look, 1, 3, 7, 8, 4, rise=2, out=(0, 0), verge=(0, 0))
    # The stepped gable: the front wall goes 1 block over the roof, with a slab of stone on each step.
    for x in range(1, 8):
        high = 6 + 2 * min(x - 1, 7 - x)
        for y in range(5, high + 1):
            if t.get(x, y, 3) is not None:
                t.set(x, y, 3, "minecraft:bricks")
        t.set(x, high + 1, 3, *v.slab("minecraft:stone_brick_slab"))
    for y in (6, 7):
        for x in (3, 4, 5):
            t.set(x, y, 3, "minecraft:glass_pane")
    for x in (3, 4, 5):
        t.set(x, 8, 3, "minecraft:stone_bricks")
    t.set(4, 10, 3, "minecraft:glass_pane")
    # The bay window: books behind the glass, with a small roof.
    for x in (1, 2, 3):
        t.set(x, 1, 2, "minecraft:stone_bricks")
        for y in (2, 3):
            t.set(x, y, 2, "minecraft:glass_pane")
            t.set(x, y, 3, SHELF)
        t.set(x, 4, 2, "minecraft:dark_oak_stairs", v.stairs("south"))
    kit.jigsaw_door(t, 5, 3, "dark_oak", path="minecraft:stone_bricks")
    v.window(t, 6, 2, 3, "north")
    t.set(5, 3, 3, "minecraft:stone_bricks")
    # The line of the sheets, along the east side.
    for z in (1, 7):
        v.log_post(t, 8, z, 1, 4, v.DARK_STRIPPED)
    v.log_beam(t, 8, 1, 8, 7, 5, v.DARK_STRIPPED)
    kit.cloths(t, [(8, z) for z in range(2, 7)], 4, ("white",), drop=(2, 1, 2, 1, 2))
    v.log_post(t, 5, 1, 4, 5, v.DARK_STRIPPED)
    v.log_beam(t, 5, 1, 8, 1, 5, v.DARK_STRIPPED)
    kit.cloths(t, [(6, 1), (7, 1)], 4, ("white",), drop=(1, 2))
    kit.vat(t, 7, 2)
    v.window(t, 1, 2, 6, "west")
    # Inside.
    lectern(t, 2, 4, "south")
    kit.vat(t, 6, 4)
    t.set(3, 1, 4, "minecraft:crafting_table")
    kit.beds(t, (2, 6, "south"), (6, 6, "south"))
    t.set(4, 1, 7, SHELF)
    t.set(4, 2, 7, SHELF)
    kit.barrel(t, 7, 1)
    kit.lamp(t, 4, 5, 3, 2)
    v.job_sign_on(t, 6, 1, 0, PAPERMAKER)
    return t


def birch_hall():
    """The birch hall (Valeholm, 9 x 17): walls of birch logs under a steep dark roof. The sheets of paper dry on the
    shelves of 2 open racks at the street."""
    look = kit.Look("minecraft:cobblestone", "minecraft:birch_log", v.DARK_STRIPPED, kit.DARK_ROOF, kit.SPRUCE_ROOF,
                    "minecraft:birch_planks", logs=True)
    t = v.open_ground(9, 15, 17)
    top = kit.house(t, look, 1, 9, 7, 15, 4, rise=2)
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if "birch" in name)
    kit.horns(t, 4, top - 1, 8)
    kit.jigsaw_door(t, 4, 9, "dark_oak")
    for x in (2, 6):
        v.window(t, x, 2, 9, "north", height=2)
    for x in (3, 5):
        v.window(t, x, 6, 9, "north", height=2)
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 12, side)
    # The racks: 2 shelves with sheets between 4 posts, and a small roof.
    for x0 in (0, 6):
        for x in (x0, x0 + 2):
            for z in (2, 6):
                for y in range(1, 5):
                    t.set(x, y, z, "minecraft:birch_fence")
        for x in range(x0, x0 + 3):
            for z in range(1, 8):
                t.set(x, 5, z, *v.slab(kit.DARK_ROOF[1], "top" if x == x0 + 1 else "bottom"))
        for z in (3, 4, 5):
            for y in (1, 3):
                t.set(x0 + 1, y, z, *v.slab("minecraft:birch_slab", "top"))
                t.set(x0 + 1, y + 1, z, "minecraft:white_carpet")
    for x in (2, 6):
        kit.vat(t, x, 7)
    # Inside.
    lectern(t, 4, 14)
    kit.beds(t, (2, 13, "south"), (6, 13, "south"))
    kit.crafting(t, 2, 11)
    kit.barrel(t, 2, 12)
    for y in (1, 2):
        t.set(6, y, 11, SHELF)
        t.set(6, y, 10, SHELF)
    kit.lamp(t, 4, 12, 3, 3)
    kit.lamp(t, 8, 7, 2)
    v.job_sign_on(t, 5, 1, 0, PAPERMAKER)
    return t


def paper_terrace():
    """The paper terrace (Sunreach, 9 x 13): a white house with a porch of 3 arches and niches of books. The sheets
    dry on lines on the flat roof, in the sun."""
    t = v.open_ground(9, 12, 13, ground=("minecraft:smooth_sandstone", None))
    kit.flat_house(t, 1, 6, 7, 12, 4, "minecraft:calcite", "minecraft:calcite", base="minecraft:cut_sandstone",
                   roof="minecraft:smooth_sandstone")
    kit.parapet(t, 1, 6, 7, 12, 6, "edge", "minecraft:cut_sandstone_slab")
    # The porch: 4 columns, 3 arches and a flat roof.
    for x in (0, 3, 5, 8):
        v.log_post(t, x, 3, 1, 3, "minecraft:quartz_pillar")
        for z in range(3, 6):
            t.set(x, 4, z, "minecraft:calcite")
    for x in range(0, 9):
        t.set(x, 4, 3, "minecraft:calcite")
        for z in range(3, 6):
            t.set(x, 5, z, "minecraft:cut_sandstone_slab", {"type": "bottom", "waterlogged": "false"})
            if t.get(x, 4, z) == kit.AIR:
                t.set(x, 4, z, "minecraft:cut_sandstone_slab", {"type": "top", "waterlogged": "false"})
    for x, side in ((1, "west"), (2, "east"), (6, "west"), (7, "east")):
        t.set(x, 3, 3, "minecraft:smooth_quartz_stairs", v.stairs(side, "top"))
    kit.jigsaw_door(t, 4, 6, "birch", path="minecraft:cut_sandstone")
    for x in (2, 6):
        for y in (2, 3):
            t.set(x, y, 6, SHELF)
    # The lines on the roof.
    for x in (2, 6):
        for z in (7, 11):
            for y in (6, 7, 8):
                t.set(x, y, z, "minecraft:birch_fence")
    for z in (7, 11):
        for x in range(2, 7):
            t.set(x, 9, z, "minecraft:stripped_birch_log", {"axis": "x"})
    for z in (7, 11):
        kit.cloths(t, [(x, z) for x in (3, 4, 5)], 8, ("white",), drop=(2, 1, 2))
    kit.vat(t, 1, 2)
    kit.vat(t, 7, 2)
    for x in (0, 8):
        t.set(x, 1, 1, "minecraft:potted_bamboo")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 9, side)
    lectern(t, 4, 11)
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.crafting(t, 2, 8)
    kit.barrel(t, 6, 8)
    kit.barrel(t, 1, 5)
    kit.lamp(t, 4, 9, 3)
    kit.lamp(t, 4, 4, 2)
    v.job_sign_on(t, 5, 1, 0, PAPERMAKER)
    return t


def arrow_lane():
    """The arrow lane (Ashmark, 9 x 9): a shooting lane goes along the street, with 3 targets under a small roof at its
    end. The house of the fletcher has light boards between dark timbers, and an open window with a bench."""
    look = kit.Look("minecraft:cobblestone", "minecraft:birch_planks", v.DARK_STRIPPED, kit.DARK_ROOF, kit.SPRUCE_ROOF)
    t = v.open_ground(9, 13, 9)
    kit.house(t, look, 1, 5, 7, 8, 4, along="x", rise=2, out=(1, 0), posts=((3, 5), (5, 5)))
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if "birch" in name)
    kit.jigsaw_door(t, 4, 5, "dark_oak")
    for x in (2, 6):
        v.window(t, x, 2, 5, "north", height=2)
    v.window(t, 4, 2, 8, "south")
    # The lane on the row 2: the targets in the west, and the stand of the archer in the east.
    # The first target stands at the street.
    for z, y in ((0, 2), (1, 3), (2, 2)):
        target(t, 0, z, y)
    v.log_post(t, 0, 0, 3, 4, v.DARK_STRIPPED)
    v.log_post(t, 0, 3, 1, 4, v.DARK_STRIPPED)
    for z in range(0, 4):
        t.set(0, 5, z, *v.slab(kit.DARK_ROOF[1]))
        t.set(1, 4, z, *v.slab(kit.DARK_ROOF[1], "top"))
    v.log_beam(t, 0, 1, 0, 2, 4, v.DARK_STRIPPED)
    for x in range(1, 8):
        t.set(x, 0, 2, "minecraft:coarse_dirt")
    t.set(8, 1, 1, "minecraft:birch_fence")
    t.set(8, 1, 3, "minecraft:birch_fence")
    t.set(8, 2, 3, "minecraft:potted_bamboo")
    bench(t, 6, 3, "minecraft:potted_bamboo")
    bench(t, 7, 3, "minecraft:white_carpet")
    kit.materials(t, ((8, 0, 1, "minecraft:gravel"), ))
    t.set(3, 1, 4, "minecraft:fletching_table")
    kit.barrel(t, 2, 4)
    kit.beds(t, (3, 7, "west"), (5, 7, "east"))
    kit.chest(t, 4, 7, "north")
    kit.lamp(t, 4, 6, 3, 2)
    v.job_sign_on(t, 5, 1, 0, FLETCHER)
    return t


def archer_hall():
    """The hall of the archers (Valeholm, 9 x 17): a roofed stand at the street looks over a grass lane with 3
    targets. A palisade closes the lane on the 2 sides. The house behind has dark logs and a gray roof."""
    look = kit.Look("minecraft:cobblestone", v.SPRUCE_LOG, v.STRIPPED, kit.TUFF_ROOF, logs=True)
    t = v.open_ground(9, 15, 17)
    top = kit.house(t, look, 1, 10, 7, 15, 4, rise=2)
    kit.horns(t, 4, top - 1, 9)
    kit.jigsaw_door(t, 4, 10)
    for x in (2, 6):
        v.window(t, x, 2, 10, "north")
    v.window(t, 3, 6, 10, "north")
    v.window(t, 5, 6, 10, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 13, side)
    # The targets at the end of the lane, and the palisade.
    for x, y in ((1, 2), (2, 3), (7, 2)):
        target(t, x, 8, y)
    for x in (0, 8):
        for z in range(3, 9):
            for y in range(1, 3 + z % 2):
                t.set(x, y, z, v.SPRUCE_LOG, v.LOG_Y)
    # The stand: 4 posts and a gray roof across the street front.
    for x in (0, 8):
        for z in (1, 3):
            v.log_post(t, x, z, 1, 4, v.STRIPPED)
    for x in range(0, 9):
        t.set(x, 4, 1, v.STRIPPED, {"axis": "x"})
        t.set(x, 5, 1, kit.TUFF_ROOF[0], v.stairs("south"))
        t.set(x, 5, 3, kit.TUFF_ROOF[0], v.stairs("north"))
        t.set(x, 5, 2, kit.TUFF_ROOF[2])
        t.set(x, 6, 2, *v.slab(kit.TUFF_ROOF[1]))
    for x in (1, 2, 6, 7):
        bench(t, x, 3, ("minecraft:potted_bamboo", "minecraft:white_carpet")[x % 2])
    kit.lamp(t, 2, 2, 2)
    kit.lamp(t, 6, 2, 2)
    kit.materials(t, ((7, 6, 1, "minecraft:gravel"), (7, 5, 1, "minecraft:gravel")))
    t.set(2, 1, 11, "minecraft:fletching_table")
    kit.barrel(t, 6, 11)
    kit.beds(t, (2, 13, "south"), (6, 13, "south"))
    kit.chest(t, 4, 14, "north")
    kit.lamp(t, 4, 12, 3, 3)
    v.job_sign_on(t, 5, 1, 0, FLETCHER)
    return t


def target_court():
    """The court of the targets (Sunreach, 9 x 13): a wall with arrow slits closes the court on the west side, and
    targets stand along it. A tower with a high top stands on the corner of the red house."""
    red = "minecraft:cut_red_sandstone"
    t = v.open_ground(9, 13, 13, ground=("minecraft:smooth_red_sandstone", None))
    v.floor_fill(t, 0, 1, 5, 5, 0, "minecraft:sandstone")
    kit.flat_house(t, 1, 6, 7, 12, 4, "minecraft:smooth_red_sandstone", red, base=red,
                   band="minecraft:smooth_sandstone",
                   roof="minecraft:smooth_red_sandstone")
    kit.parapet(t, 1, 6, 7, 12, 6, "merlons", "minecraft:smooth_red_sandstone")
    # The tower on the front corner.
    for x, z in v.ring(5, 6, 7, 8):
        for y in range(5, 9):
            t.set(x, y, z, "minecraft:smooth_red_sandstone" if y != 8 else "minecraft:smooth_sandstone")
    v.floor_fill(t, 5, 6, 7, 8, 9, "minecraft:smooth_red_sandstone")
    for x, z in v.ring(5, 6, 7, 8):
        if (x + z) % 2:
            t.set(x, 10, z, red)
    for y in (6, 7):
        t.set(6, y, 6, kit.AIR)
        t.set(6, y, 7, kit.AIR)
    t.set(6, 8, 7, *v.HANGING_LANTERN)
    # The wall and the targets.
    for z in range(1, 6):
        for y in range(1, 4 if z % 2 else 3):
            t.set(0, y, z, red)
    for z, y in ((2, 2), (4, 3)):
        target(t, 1, z, y)
    kit.jigsaw_door(t, 4, 6, "acacia", path="minecraft:sandstone")
    kit.awning(t, (3, 4, 5), 3, 5, ("green", "white"))
    v.window(t, 2, 3, 6, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 10, side)
    bench(t, 7, 5, "minecraft:potted_bamboo", wood="acacia")
    bench(t, 7, 4, "minecraft:white_carpet", wood="acacia")
    t.set(8, 1, 5, "minecraft:fletching_table")
    kit.materials(t, ((8, 2, 1, "minecraft:gravel"),))
    kit.beds(t, (2, 10, "south"), (6, 10, "south"))
    kit.barrel(t, 2, 7)
    kit.chest(t, 4, 11, "north")
    kit.lamp(t, 4, 9, 3)
    v.job_sign_on(t, 6, 1, 0, FLETCHER)
    return t


def lantern_shop():
    """The lantern shop (Ashmark, 9 x 9): a house with a roof of green copper. The shop window is open to the street,
    and lanterns hang in it at 3 levels, under an awning of copper."""
    look = kit.Look("minecraft:stone_bricks", v.DAUB, v.DARK_STRIPPED, v.COPPER_ROOF, kit.DARK_ROOF)
    t = v.open_ground(9, 15, 9)
    v.floor_fill(t, 0, 0, 8, 2, 0, lambda p: "minecraft:stone_bricks" if (p[0] + p[1]) % 4 else "minecraft:andesite")
    top = kit.house(t, look, 1, 3, 7, 8, 4, rise=2, posts=((5, 3),), verge=(1, 0))
    rod(t, 4, top + 1, 2)
    t.set(4, top, 5, GREEN_COPPER)
    # The shop window: x 2..4, with a counter, and the awning.
    for x in (2, 3, 4):
        t.set(x, 1, 3, "minecraft:dark_oak_planks")
        for y in (2, 3):
            t.set(x, y, 3, kit.AIR)
        t.set(x, 4, 2, GREEN_COPPER + "_stairs", v.stairs("south"))
    kit.lamp(t, 2, 3, 2)
    kit.lamp(t, 4, 3, 2)
    kit.lamp(t, 3, 3, 2, 1)
    kit.jigsaw_door(t, 6, 3, "dark_oak", path="minecraft:stone_bricks")
    for x in (3, 5):
        v.window(t, x, 6, 3, "north", height=2)
    v.window(t, 1, 2, 6, "west")
    v.window(t, 7, 2, 6, "east")
    # The goods at the street.
    t.set(0, 1, 2, "minecraft:waxed_copper_block")
    t.set(0, 2, 2, "minecraft:waxed_copper_bulb", {"lit": "false", "powered": "false"})
    t.set(1, 1, 2, "minecraft:cauldron")
    t.set(8, 1, 2, "minecraft:waxed_copper_block")
    standing_lantern(t, 8, 2, 2)
    t.set(2, 1, 5, "minecraft:smithing_table")
    kit.crafting(t, 4, 7)
    kit.barrel(t, 6, 5)
    kit.beds(t, (2, 6, "south"), (6, 6, "south"))
    kit.lamp(t, 4, 6, 3, 2)
    v.job_sign_on(t, 7, 1, 0, TINKER)
    return t


def lantern_tree():
    """The lantern tree (Valeholm, 9 x 17): a high post with arms carries lanterns over the yard, and lights the
    street at night. The house behind has a steep roof of green copper and a stove with a chimney."""
    look = kit.Look("minecraft:cobblestone", v.STRIPPED, v.SPRUCE_LOG, v.COPPER_ROOF, logs=True)
    rng = random.Random(2412)
    t = v.open_ground(9, 15, 17)
    v.floor_fill(t, 0, 0, 8, 8, 0, lambda p: rng.choice(("minecraft:gravel", "minecraft:cobblestone", v.GRASS,
                                                        v.GRASS)))
    top = kit.house(t, look, 1, 9, 7, 15, 4, rise=2)
    kit.horns(t, 4, top - 1, 8)
    kit.jigsaw_door(t, 5, 9)
    v.window(t, 3, 2, 9, "north", height=2)
    v.window(t, 3, 6, 9, "north", height=2)
    v.window(t, 5, 6, 9, "north", height=2)
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 12, side)
    # The tree: a post with 4 arms on 2 levels, and a lantern at the end of each arm.
    v.log_post(t, 2, 4, 1, 8, v.SPRUCE_LOG)
    for y, reach in ((7, 1), (5, 2)):
        for dx, dz in v.SIDES.values():
            for k in range(1, reach + 1):
                t.set(2 + dx * k, y, 4 + dz * k, v.STRIPPED, {"axis": "x" if dx else "z"})
            t.set(2 + dx * reach, y - 1, 4 + dz * reach, *v.HANGING_LANTERN)
    rod(t, 2, 9, 4)
    # The work bench under a small roof on the east side.
    for z in (3, 7):
        v.log_post(t, 8, z, 1, 3, v.SPRUCE_LOG)
    for z in range(3, 8):
        t.set(8, 4, z, *v.slab(GREEN_COPPER + "_slab"))
        t.set(7, 4, z, *v.slab(GREEN_COPPER + "_slab"))
    t.set(8, 1, 4, "minecraft:smithing_table")
    bench(t, 8, 5)
    standing_lantern(t, 8, 2, 5)
    t.set(8, 1, 6, "minecraft:waxed_copper_block")
    t.set(8, 2, 6, "minecraft:waxed_copper_bulb", {"lit": "false", "powered": "false"})
    v.stack(t, 7, 14, 7, 14, 1, 10, "minecraft:cobblestone")
    t.set(6, 1, 14, "minecraft:furnace", {"facing": "west", "lit": "false"})
    kit.beds(t, (2, 13, "south"), (4, 13, "south"))
    kit.crafting(t, 2, 11)
    kit.barrel(t, 6, 11)
    kit.chest(t, 6, 13, "west")
    kit.lamp(t, 4, 11, 3, 3)
    v.job_sign_on(t, 6, 1, 0, TINKER)
    return t


def copper_dome():
    """The copper dome (Sunreach, 9 x 13): a dome of bright copper on a house of mud bricks. A row of lanterns hangs
    in the 3 arches at the street."""
    t = v.open_ground(9, 13, 13, ground=("minecraft:mud_bricks", None))
    kit.flat_house(t, 1, 5, 7, 11, 4, "minecraft:mud_bricks", "minecraft:mud_bricks", base="minecraft:cut_sandstone",
                   band="minecraft:smooth_sandstone", roof="minecraft:smooth_sandstone")
    kit.parapet(t, 1, 5, 7, 11, 6, "edge", "minecraft:smooth_sandstone_slab")
    v.floor_fill(t, 3, 7, 5, 9, 5, kit.AIR)
    top = v.dome(t, v.disc(4, 8, 2.3), 6, ORANGE_COPPER, rises=(2, 1))
    rod(t, 4, top + 1, 8)
    # The 3 arches at the street.
    for x in (0, 3, 5, 8):
        for y in range(1, 5):
            t.set(x, y, 2, "minecraft:mud_bricks" if y > 1 else "minecraft:cut_sandstone")
    for x in range(0, 9):
        t.set(x, 5, 2, "minecraft:smooth_sandstone")
        for z in (3, 4):
            t.set(x, 5, z, ORANGE_COPPER + "_slab", {"type": "bottom", "waterlogged": "false"})
        if t.get(x, 4, 2) == kit.AIR:
            t.set(x, 4, 2, "minecraft:mud_bricks")
    for x in (1, 2, 6, 7):
        kit.lamp(t, x, 2, 2, x % 2)
        bench(t, x, 3, wood="acacia")
    t.set(2, 2, 3, "minecraft:waxed_copper_bulb", {"lit": "false", "powered": "false"})
    t.set(6, 2, 3, "minecraft:waxed_copper_block")
    kit.jigsaw_door(t, 4, 5, "acacia", path="minecraft:smooth_sandstone")
    for x in (2, 6):
        v.window(t, x, 3, 5, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 8, side)
    t.set(2, 1, 6, "minecraft:smithing_table")
    kit.crafting(t, 6, 6)
    kit.barrel(t, 4, 10)
    kit.beds(t, (2, 9, "south"), (6, 9, "south"))
    kit.lamp(t, 4, 8, 4, 2)
    v.job_sign_on(t, 5, 1, 0, TINKER)
    return t


def gingerbread_house():
    """The gingerbread house (Ashmark, 9 x 9): brown walls, a chocolate roof and white icing on each edge. Cakes stand
    on the counters of the shop window under a pink and white awning."""
    look = kit.Look("minecraft:smooth_quartz", "minecraft:packed_mud", "minecraft:stripped_cherry_log", kit.DARK_ROOF,
                    QUARTZ_ROOF)
    t = v.open_ground(9, 15, 9)
    kit.house(t, look, 1, 3, 7, 8, 4, rise=2, verge=(1, 0))
    for x in (2, 3, 5, 6):
        t.set(x, 1, 3, "minecraft:smooth_quartz")
        t.set(x, 2, 3, kit.AIR)
        t.set(x, 3, 3, kit.AIR)
    for x, color in ((2, "pink"), (3, "white"), (5, "red"), (6, "yellow")):
        t.set(x, 2, 3, f"minecraft:{color}_candle_cake", {"lit": "false"})
    kit.awning(t, (1, 2, 3, 4, 5, 6, 7), 3, 2, ("pink", "white"))
    kit.jigsaw_door(t, 4, 3, "cherry", path="minecraft:smooth_quartz")
    for y in (7,):
        for x in (3, 5):
            v.window(t, x, y, 3, "north")
    v.stack(t, 7, 6, 7, 6, 1, 10, lambda p: "minecraft:bricks")
    v.window(t, 1, 2, 6, "west")
    for x in (0, 8):
        t.set(x, 1, 2, "minecraft:pumpkin")
    t.set(1, 1, 2, "minecraft:potted_pink_tulip")
    t.set(7, 1, 2, "minecraft:potted_pink_tulip")
    t.set(6, 1, 6, "minecraft:smoker", {"facing": "west", "lit": "true"})
    kit.crafting(t, 6, 5)
    kit.barrel(t, 6, 7)
    kit.beds(t, (2, 6, "south"), (4, 6, "south"))
    kit.lamp(t, 4, 5, 3, 2)
    v.job_sign_on(t, 6, 1, 0, PASTRY_COOK)
    return t


def icing_cabin():
    """The icing cabin (Valeholm, 9 x 17): a cabin of dark logs with a thick white roof, as a cake with sugar. A round
    oven smokes in the yard, and the cakes cool on a bench along the path."""
    look = kit.Look("minecraft:cobblestone", v.SPRUCE_LOG, v.STRIPPED, QUARTZ_ROOF, kit.SPRUCE_ROOF, logs=True)
    t = v.open_ground(9, 15, 17)
    top = kit.house(t, look, 1, 9, 7, 15, 4, rise=2)
    kit.notches(t, 1, 9, 7, 15, 1, 4, v.STRIPPED)
    kit.horns(t, 4, top - 1, 8)
    kit.jigsaw_door(t, 4, 9, "cherry", path="minecraft:cobblestone")
    for x in (2, 6):
        v.window(t, x, 2, 9, "north", shutters="cherry" if x == 2 else None)
    v.window(t, 3, 6, 9, "north")
    v.window(t, 5, 6, 9, "north")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 2, 12, side)
    v.oven_dome(t, v.disc(1.5, 4.5, 2.2), lambda p: "minecraft:cobblestone" if p[1] == 1 else "minecraft:bricks",
                (1, 3, "north"), (1, 5), 7, rises=(2, 1))
    for z, color in ((3, "pink"), (4, "white"), (5, "red")):
        candle_cake(t, 7, z, color)
    for z in (2, 6):
        v.log_post(t, 8, z, 1, 3, v.STRIPPED)
    for z in range(1, 8):
        t.set(8, 4, z, *v.slab(QUARTZ_ROOF[1]))
        t.set(7, 4, z, *v.slab(QUARTZ_ROOF[1]))
    for z in (3, 4, 5):
        t.set(8, 1, z, "minecraft:pumpkin" if z != 4 else "minecraft:hay_block")
    kit.crafting(t, 6, 11)
    kit.barrel(t, 6, 10)
    t.set(2, 1, 11, "minecraft:smoker", {"facing": "east", "lit": "false"})
    kit.beds(t, (2, 13, "south"), (6, 13, "south"))
    kit.chest(t, 4, 14, "north")
    kit.lamp(t, 4, 12, 3, 3)
    v.job_sign_on(t, 5, 1, 0, PASTRY_COOK)
    return t


def cake_dome():
    """The cake dome (Sunreach, 9 x 13): a dome in rings of white and pink on a pink house, with a flat red
    top, as a cake with a cherry. The counters stand in the shade of a pink and white awning."""
    t = v.open_ground(9, 13, 13, ground=("minecraft:smooth_sandstone", None))
    kit.flat_house(t, 1, 5, 7, 11, 4, "minecraft:pink_terracotta", "minecraft:smooth_quartz",
                   base="minecraft:smooth_quartz", band="minecraft:smooth_quartz", roof="minecraft:smooth_sandstone")
    v.floor_fill(t, 3, 7, 5, 9, 5, kit.AIR)
    kit.parapet(t, 1, 5, 7, 11, 6, "edge", "minecraft:smooth_quartz_slab")
    top = v.dome(t, v.disc(4, 8, 2.9), 6, lambda p: "minecraft:smooth_quartz" if p[1] % 2 else
                 "minecraft:pink_terracotta", rises=(2, 1))
    # The top is flat: a builder in the house does not reach a block above it.
    t.set(4, top, 8, kit.AIR)
    v.floor_fill(t, 3, 7, 5, 9, top - 1, "minecraft:red_concrete")
    kit.jigsaw_door(t, 4, 5, "cherry", path="minecraft:smooth_quartz")
    for x in (2, 3, 5, 6):
        for y in (2, 3):
            t.set(x, y, 5, kit.AIR)
    for x, color in ((2, "pink"), (3, "white"), (5, "yellow"), (6, "red")):
        t.set(x, 2, 5, f"minecraft:{color}_candle_cake", {"lit": "false"})
    kit.awning(t, range(1, 8), 4, 4, ("pink", "white"), depth=2)
    for x in (1, 7):
        for y in (1, 2, 3):
            t.set(x, y, 3, "minecraft:cherry_fence")
    for x, z in ((0, 4), (8, 4), (8, 3)):
        t.set(x, 1, z, "minecraft:pumpkin")
    v.cloth_table(t, 2, 1, 2, "cherry", "minecraft:pink_carpet")
    v.chair(t, 1, 1, 2, "west", "cherry")
    v.cloth_table(t, 7, 1, 2, "cherry", "minecraft:white_carpet")
    for x, side in ((1, "west"), (7, "east")):
        v.window(t, x, 3, 8, side)
    t.set(6, 1, 7, "minecraft:smoker", {"facing": "west", "lit": "true"})
    kit.crafting(t, 2, 7)
    kit.barrel(t, 4, 10)
    kit.beds(t, (2, 9, "south"), (6, 9, "south"))
    kit.lamp(t, 3, 8, 4, 1)
    v.job_sign_on(t, 5, 1, 0, PASTRY_COOK)
    return t


for _culture, _builds in (("ashmark", (book_house, arrow_lane, lantern_shop, gingerbread_house)),
                          ("valeholm", (birch_hall, archer_hall, lantern_tree, icing_cabin)),
                          ("sunreach", (paper_terrace, target_court, copper_dome, cake_dome))):
    for _job, _build in zip(("papermaker", "fletcher", "tinker", "pastry_cook"), _builds):
        v.CATALOGUE[f"{_job}_{_build.__name__}"] = kit.trade(_job, _build, _job, _culture)
