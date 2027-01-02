"""The windmills inside a village, one for each of the 3 cultures. An import registers them in the CATALOGUE of village.py.

Each windmill is the home and the job post of its miller: 2 beds stand next to the millstone. The windmills of the land
outside the palisade (MILL_FORMS in village.py) have no beds and no job sign."""
import dataclasses
import random

import village as v
from trades import kit
from watermills import MILLER, mill

# The blocks of the smock mill that the Valeholm mill replaces: red boards on field stones. The sails (z = 0) stay.
NORSE = {"minecraft:dark_oak_planks": "minecraft:mangrove_planks",
         "minecraft:stripped_spruce_log": "minecraft:stripped_mangrove_log",
         "minecraft:stone_bricks": "minecraft:mossy_cobblestone"}
SUN = dataclasses.replace(v.SUN_LAND, roof="minecraft:waxed_oxidized_cut_copper_stairs",
                          roof_slab="minecraft:waxed_oxidized_cut_copper_slab")
MID = v.MILL_SPAN // 2


def home(t, path):
    """Makes a mill with a door in the column MID the home of a miller: the entrance from the street, the job sign and the
    2 beds."""
    kit.entrance(t, MID, 2, path)
    t.set(MID + 2, 1, 0, kit.AIR)
    v.job_sign(t, MID + 2, 1, 0, MILLER)
    kit.beds(t, (MID - 1, 7, "south"), (MID + 1, 5, "north"))
    return t


def smock_windmill():
    """The smock windmill (Ashmark, 13 x 12): an octagon of dark boards on a base of stone, with a gallery around it."""
    return home(v.smock_mill(v.LAND), "minecraft:gravel")


def red_windmill():
    """The red windmill (Valeholm, 13 x 12): an octagon of red boards on a base of field stones, with a gallery around it."""
    t = v.smock_mill(v.NORSE_LAND)
    for pos, ((name, props), nbt) in list(t.blocks.items()):
        if name in NORSE and pos[2] > 1:
            t.blocks[pos] = ((NORSE[name], props), nbt)
    return home(t, "minecraft:gravel")


def white_windmill():
    """The white windmill (Sunreach, 13 x 12): a round white tower on a base of sandstone, which gets narrower over a band
    of blue. The cap is of green copper, and the sails have a stripe of orange."""
    rng = random.Random(1361)
    t = v.open_ground(v.MILL_SPAN, 21, 12)
    lower = {(MID - 4 + dx, 2 + dz) for dx, dz in v.octagon(9)}
    upper = {(MID - 3 + dx, 3 + dz) for dx, dz in v.octagon(7)}
    edge, top = v.ring_of(lower), v.ring_of(upper)
    for x, z in lower:
        t.set(x, 0, z, SUN.base(rng) if (x, z) in edge else SUN.room_floor)
    for y in range(1, 8):
        for x, z in edge:
            t.set(x, y, z, "minecraft:cut_sandstone" if y < 3 else "minecraft:calcite")
    for x, z in lower:
        if (x, z) not in upper or (x, z) in top:
            t.set(x, 8, z, "minecraft:smooth_sandstone_slab", {"type": "bottom", "waterlogged": "false"})
    for y in range(8, 14):
        for x, z in top:
            t.set(x, y, z, "minecraft:waxed_oxidized_cut_copper" if y in (8, 13) else "minecraft:calcite")
    v.cone_cap(t, MID, 6, 14, 9, SUN)
    v.mill_sails(t, MID, 12, 0, SUN)
    for z in (1, 2):
        t.set(MID, 12, z, "minecraft:stripped_spruce_log", {"axis": "z"})
    v.wood_door(t, MID, 1, 2, "north", "acacia")
    kit.awning(t, range(MID - 1, MID + 2), 3, 1, ("orange", "white"))
    for y in (4, 10):
        for x in (MID - 4, MID + 4) if y == 4 else (MID - 3, MID + 3):
            t.set(x, y, 6, SUN.window)
    t.set(MID, 5, 2, SUN.window)
    # Inside: the millstone, the grain and the flour. The middle stays free for the scaffolding of the builders.
    t.set(MID - 2, 1, 6, "minecraft:grindstone", {"face": "floor", "facing": "east"})
    kit.barrel(t, MID + 2, 7)
    kit.barrel(t, MID + 2, 8)
    t.set(MID + 2, 2, 7, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    t.set(MID, 1, 9, "minecraft:hay_block", v.LOG_Y)
    t.set(MID - 3, 1, 1, "minecraft:hay_block", v.LOG_Y)
    kit.barrel(t, MID - 4, 1)
    return home(t, "minecraft:smooth_sandstone")


v.CATALOGUE["smock_windmill"] = mill(smock_windmill, v.BASE_CULTURE, {"jobs": 1})
v.CATALOGUE["red_windmill"] = mill(red_windmill, "valeholm", {"jobs": 1})
v.CATALOGUE["white_windmill"] = mill(white_windmill, "sunreach", {"jobs": 1})
