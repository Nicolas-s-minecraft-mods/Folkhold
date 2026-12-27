"""The forges of Valeholm and Sunreach. Each builder makes 2 buildings: the house-workshop of the blacksmith (2 beds and
the job sign), and the forge of the village (no bed and the forge sign)."""
import functools

import village as v
from trades import kit

BLACKSTONE = "minecraft:polished_blackstone_bricks"


def work_blocks(t, blast, smithing, grind, facing):
    """The blast furnace, the smithing table and the grindstone, each at (x, z), with their front in a direction."""
    t.set(blast[0], 1, blast[1], "minecraft:blast_furnace", {"facing": facing, "lit": "false"})
    t.set(smithing[0], 1, smithing[1], "minecraft:smithing_table")
    kit.grindstone(t, *grind)


def hammer_forge(home):
    """The hammer forge (Valeholm, 9 x 13): a giant hammer of stone stands at the street. Behind it, a high steep roof
    covers an open smithy and a dark house. The stack of the hearth goes up at the side of the roof."""
    look = kit.Look("minecraft:cobbled_deepslate", v.DARK_STRIPPED, v.STRIPPED, kit.TUFF_ROOF, kit.SPRUCE_ROOF,
                    "minecraft:spruce_planks", logs=True)
    t = v.open_ground(9, 16, 13)
    v.floor_fill(t, 0, 0, 8, 7, 0, lambda p: "minecraft:cobblestone" if (p[0] * 2 + p[1]) % 5 else "minecraft:gravel")
    ridge = kit.house(t, look, 3, 8, 7, 12, 4, rise=2, verge=(4, 0))
    # The open smithy: the roof goes 4 blocks to the street, on 2 carved posts and a beam.
    for x in (3, 7):
        v.log_post(t, x, 4, 1, 4)
        v.log_beam(t, x, 5, x, 7, 4)
    v.log_beam(t, 4, 4, 6, 4, 4)
    kit.horns(t, 5, ridge, 4)
    v.window(t, 5, 6, 12, "south")
    # The hearth and its stack, out of the line of the roof.
    v.stack(t, 0, 6, 1, 7, 1, 12, lambda p: "minecraft:cobbled_deepslate" if (p[0] + p[1] + p[2]) % 4
            else "minecraft:deepslate_bricks")
    t.set(1, 1, 6, *v.LIT_CAMPFIRE)
    t.set(1, 2, 6, "minecraft:iron_bars")
    t.set(2, 1, 7, "minecraft:lava_cauldron")
    # The giant hammer.
    v.log_post(t, 1, 2, 1, 4)
    for x in (0, 1, 2):
        for y in (5, 6):
            t.set(x, y, 2, "minecraft:chiseled_deepslate" if x == 1 else "minecraft:polished_deepslate")
    t.set(1, 7, 2, v.STRIPPED, v.LOG_Y)
    # The smithy.
    t.set(4, 1, 5, "minecraft:anvil", {"facing": "north"})
    t.set(7, 1, 5, *v.WATER_CAULDRON)
    kit.materials(t, ((0, 4, 2, "minecraft:coal_block"), (0, 5, 1, "minecraft:raw_iron_block")))
    kit.jigsaw_door(t, 5, 8, path="minecraft:stone_bricks")
    for x, side in ((3, "west"), (7, "east")):
        v.window(t, x, 3, 10, side)
    # Inside.
    work_blocks(t, (4, 9), (3, 7), (7, 6), "east")
    if home:
        kit.beds(t, (4, 10, "south"), (6, 10, "south"))
    kit.chest(t, 6, 9, "west")
    kit.barrel(t, 7, 7)
    kit.lamp(t, 5, 10, 3, 3)
    kit.lamp(t, 5, 4, 2)
    v.forge_signs(t, 7, home)
    return t


def fire_tower_forge(home):
    """The fire tower forge (Sunreach, 9 x 13): a round furnace of black stone with bands of copper stands beside an open
    court. A striped shade covers the anvil. The house behind has red walls and black merlons."""
    t = v.open_ground(9, 15, 13, ground=("minecraft:cut_red_sandstone", None))
    red = "minecraft:red_sandstone"
    kit.flat_house(t, 0, 7, 8, 12, 4, red, BLACKSTONE, base=BLACKSTONE, band="minecraft:waxed_cut_copper",
                   floor="minecraft:smooth_red_sandstone")
    kit.parapet(t, 0, 7, 8, 12, 6, "merlons", BLACKSTONE)
    # The furnace: a round base, a narrow neck and the fire on its top.
    for x in range(0, 4):
        for z in range(2, 6):
            corner = x in (0, 3) and z in (2, 5)
            for y in range(1, 6):
                if not corner:
                    t.set(x, y, z, "minecraft:waxed_cut_copper" if y in (3, 5) else BLACKSTONE)
    v.stack(t, 1, 3, 2, 4, 6, 10, lambda p: "minecraft:waxed_cut_copper" if p[1] == 10 else BLACKSTONE)
    for x in (1, 2):
        t.set(x, 1, 2, "minecraft:blast_furnace", {"facing": "north", "lit": "true"})
        t.set(x, 2, 2, "minecraft:iron_bars")
    # The court: the anvil under the shade, the water and the coal.
    kit.shade(t, 5, 2, 8, 5, 1, 4, ("orange", "black"))
    t.set(6, 1, 3, "minecraft:anvil", {"facing": "east"})
    t.set(7, 1, 5, *v.WATER_CAULDRON)
    kit.materials(t, ((0, 6, 1, "minecraft:coal_block"), (1, 6, 1, "minecraft:raw_copper_block")))
    kit.jigsaw_door(t, 4, 7, "acacia", path="minecraft:smooth_sandstone")
    for x in (2, 6):
        v.window(t, x, 2, 7, "north")
        v.window(t, x, 3, 12, "south")
    for x, side in ((0, "west"), (8, "east")):
        v.window(t, x, 2, 10, side)
    # Inside.
    work_blocks(t, (1, 8), (1, 9), (8, 3), "east")
    if home:
        kit.beds(t, (3, 10, "south"), (5, 10, "south"))
    kit.chest(t, 7, 8, "west")
    kit.barrel(t, 7, 9)
    kit.lamp(t, 4, 9, 3)
    v.forge_signs(t, 7, home)
    return t


for _culture, _build in (("valeholm", hammer_forge), ("sunreach", fire_tower_forge)):
    _name = _build.__name__.removesuffix("_forge")
    v.CATALOGUE[f"blacksmith_{_name}"] = kit.trade("forge", functools.partial(_build, True), "blacksmith", _culture)
    v.CATALOGUE[f"forge_{_name}"] = v.CataloguePiece(
        "forge", lambda build=_build: kit.finish(build(False)), {"houses": 2}, (_culture,), _culture)
    v.CATALOGUE_WEIGHTS[(_culture, "house_forge")] = {"houses": 1}
