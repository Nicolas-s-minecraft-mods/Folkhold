"""The banks of the catalogue. An import registers them in the CATALOGUE of village.py.

Each bank keeps the vault of the plain bank (see bank in village.py): the walls and the ceiling of bank wall blocks, the
counter and the 4 bank chests. The front, the roof and the gold color on it are different in each culture."""

import village as v
from trades import kit

GOLD = "minecraft:yellow_terracotta"
# The layer of the ceiling of the vault.
CEILING = 6


def vault(height):
    """The vault of the plain bank in a template of a height, with a free front row and nothing over its ceiling."""
    plain = v.bank()
    t = v.open_ground(9, height, 9)
    for (x, y, z), entry in plain.blocks.items():
        if y == 0 or z > 1 and y <= CEILING:
            t.blocks[(x, y, z)] = entry
    return t


def front(t, wood, path):
    """The door, the lights at its sides and the bank sign on a board over it."""
    v.wood_door(t, 4, 1, 2, "north", wood)
    kit.entrance(t, 4, 2, path)
    v.building_sign(t, 4, 3, 1, "bank", form="board", size="large")
    for x in (2, 6):
        t.set(x, 4, 1, *v.wall_torch("north"))


def temple_bank():
    """The bank with columns (Ashmark, 9 x 9): 4 pale columns carry a gable with a gold coin in it, in front of the dark
    vault. The roof is of red tiles."""
    t = vault(14)
    pale = "minecraft:polished_diorite"
    v.floor_fill(t, 0, 0, 8, 1, 0, "minecraft:polished_andesite")
    front(t, "dark_oak", "minecraft:polished_andesite")
    for x in (0, 2, 6, 8):
        t.set(x, 1, 0, "minecraft:polished_andesite")
        for y in (2, 3, 4, 5):
            t.set(x, y, 0, "minecraft:quartz_pillar", v.LOG_Y)
    v.floor_fill(t, 0, 0, 8, 1, CEILING, pale)
    ridge = v.gable_roof(t, 0, 8, 0, 8, CEILING + 1, v.TILE_ROOF)
    for z in (0, 8):
        v.gable_wall(t, 0, 8, z, CEILING + 1, 1, lambda p: (pale, None))
        for x in range(1, 8):
            if t.get(x, CEILING + 1, z) == kit.AIR:
                t.set(x, CEILING + 1, z, pale)
    for x, y in ((4, 8), (4, 9), (3, 8), (5, 8)):
        t.set(x, y, 0, GOLD)
    kit.lamp(t, 4, 4, CEILING + 1)
    return t


def hoard_bank():
    """The bank of the hoard (Valeholm, 9 x 9): a steep roof of dark shingles with gold edges stands on the vault. Carved
    posts frame the front, and a round shield of gold is in the gable."""
    t = vault(18)
    post, plank = "minecraft:stripped_dark_oak_log", "minecraft:spruce_planks"
    v.floor_fill(t, 0, 0, 8, 1, 0, "minecraft:spruce_planks")
    front(t, "spruce", "minecraft:spruce_planks")
    for x in (0, 8):
        v.log_post(t, x, 1, 1, CEILING, post)
    v.log_beam(t, 1, 1, 7, 1, CEILING, post)
    top = v.gable_roof(t, 0, 8, 0, 8, CEILING + 1, kit.DARK_ROOF, 2, hollow_ridge=True)
    edge = ("minecraft:bamboo_mosaic_stairs", "minecraft:bamboo_mosaic_slab", "minecraft:bamboo_mosaic")
    for row in (0, 8):
        v.gable_roof(t, 0, 8, row, row, CEILING + 1, edge, 2, hollow_ridge=True)
    v.solid_ridge(t, 4, top, 0, 8, kit.DARK_ROOF[2])
    for row in (0, 8):
        v.solid_ridge(t, 4, top, row, row, edge[2])
    for z in (1, 8):
        v.gable_wall(t, 0, 8, z, CEILING + 1, 2, lambda p: (plank, None), hollow_ridge=True)
        for x in range(1, 8):
            if t.get(x, CEILING + 1, z) == kit.AIR:
                t.set(x, CEILING + 1, z, plank)
    for x, y in ((3, 10), (4, 9), (5, 10), (4, 11), (4, 10)):
        t.set(x, y, 1, GOLD)
    kit.horns(t, 4, top - 1, 0, "bamboo")
    for z in (4, 6):
        kit.lamp(t, 4, z, CEILING + 1, 2)
    return t


def dome_bank():
    """The bank with a gold dome (Sunreach, 9 x 9): a white parapet and a gold dome stand on the dark vault. The door is in
    a high white portal with a pointed arch."""
    t = vault(15)
    white = "minecraft:smooth_quartz"
    v.floor_fill(t, 0, 0, 8, 1, 0, "minecraft:smooth_sandstone")
    front(t, "acacia", "minecraft:smooth_sandstone")
    for x in (1, 2, 6, 7):
        for y in range(1, 9):
            t.set(x, y, 1, white if x in (2, 6) else GOLD if y in (1, 6) else white)
    for x in (3, 4, 5):
        for y in (6, 7, 8):
            t.set(x, y, 1, GOLD if y == 7 else white)
    for x, side in ((3, "west"), (5, "east")):
        t.set(x, 6, 1, "minecraft:smooth_quartz_stairs", v.stairs(side, "top"))
    t.set(4, 9, 1, white)
    for x, z in v.ring(0, 2, 8, 8):
        t.set(x, CEILING + 1, z, white)
        if (x + z) % 2 == 0:
            t.set(x, CEILING + 2, z, white)
    v.dome(t, v.disc(4, 5, 2.3), CEILING + 1, lambda p: white if p[1] == CEILING + 1 else GOLD, rises=(3, 1),
           cap="minecraft:waxed_copper_block")
    kit.lamp(t, 4, 5, CEILING + 1)
    return t


for _name, _build, _culture in (("bank_temple", temple_bank, "ashmark"), ("bank_hoard", hoard_bank, "valeholm"),
                                ("bank_dome", dome_bank, "sunreach")):
    _style = v.BASE_STYLE if _culture == v.BASE_CULTURE else _culture
    v.CATALOGUE[_name] = v.CataloguePiece("bank", lambda build=_build: kit.finish(build()), {"bank": 1}, (_style,),
                                          _culture, type="bank")
    v.CATALOGUE_WEIGHTS[(_style, "bank")] = {"bank": 0}
