"""Category 1: starter bases. All the schematics have the tier early (see docs/research/schematics-pack.md).

The roofs have an overhang of 1 block on each side. The layer 0 is a floor of cobblestone under all the roof, thus
the box of the schematic has no air at the layer of the ground.
"""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "structures"))
import nbt  # noqa: E402
from catalogue import Schematic  # noqa: E402
from families import _build as b  # noqa: E402

COBBLE = b.mc("cobblestone")
# The wood of the roof for the wood of the walls: a darker wood gives a contrast.
ROOF_WOOD = {"oak": "spruce", "spruce": "dark_oak"}


def walls(t, x1, x2, z1, z2, top, w, posts=(), base=None):
    """The walls of a box from the layer 1 to the layer top: logs at the corners and at the posts (positions on the
    walls), planks elsewhere. With a base block, the layer 1 of the planks is this block."""
    for y in range(1, top + 1):
        for x in range(x1, x2 + 1):
            for z in range(z1, z2 + 1):
                if not (x in (x1, x2) or z in (z1, z2)):
                    continue
                if (x in (x1, x2) and z in (z1, z2)) or (x, z) in posts:
                    b.log(t, x, y, z, w)
                elif y == 1 and base:
                    t.set(x, y, z, base)
                else:
                    t.set(x, y, z, b.mc(f"{w}_planks"))


def shelter():
    """Day-one shelter: walls of 7 x 7 with log corners, a gable roof of spruce stairs. A bed, a crafting table, a
    furnace and a chest. Only wood and cobblestone, and glass panes for 3 windows."""
    w = "oak"
    t = nbt.Template(9, 9, 9)
    t.fill(0, 0, 0, 8, 0, 8, COBBLE)
    walls(t, 1, 7, 1, 7, 3, w)
    b.door(t, 4, 1, 1, w, "south")
    for x, z in ((1, 4), (7, 4), (4, 7)):
        b.pane(t, x, 2, z)
    b.gable_roof_x(t, 0, 8, 0, 8, 4, b.mc("spruce_stairs"), b.mc("spruce_planks"), b.mc(f"{w}_planks"), (1, 7))
    b.bed(t, 2, 1, 5, "red", "south")
    t.set(6, 1, 6, b.mc("crafting_table"))
    b.furnace(t, 6, 1, 5, "west")
    b.chest(t, 6, 1, 4, "west")
    b.wall_torch(t, 4, 3, 6, "north")
    b.wall_torch(t, 4, 3, 2, "south")
    b.wall_torch(t, 5, 2, 0, "north")
    return b.connect(t)


def cottage(w):
    """Starter cottage: walls of 9 x 11 with a cobblestone base course and log posts, a gable roof along the depth.
    2 beds, a crafting table, 2 furnaces and 2 double chests."""
    t = nbt.Template(11, 11, 13)
    t.fill(0, 0, 0, 10, 0, 12, COBBLE)
    walls(t, 1, 9, 1, 11, 4, w, posts={(1, 6), (9, 6)}, base=COBBLE)
    b.door(t, 5, 1, 1, w, "south")
    for y in (2, 3):
        for x, z in ((1, 3), (1, 4), (1, 8), (1, 9), (9, 3), (9, 4), (9, 8), (9, 9), (3, 1), (7, 1), (3, 11),
                     (7, 11)):
            b.pane(t, x, y, z)
    r = ROOF_WOOD[w]
    b.gable_roof_z(t, 0, 10, 0, 12, 5, b.mc(f"{r}_stairs"), b.mc(f"{r}_planks"), b.mc(f"{w}_planks"), (1, 11))
    b.bed(t, 2, 1, 9, "brown", "south")
    b.bed(t, 4, 1, 9, "brown", "south")
    t.set(2, 1, 3, b.mc("crafting_table"))
    b.furnace(t, 8, 1, 2, "west")
    b.furnace(t, 8, 1, 3, "west")
    b.double_chest(t, 8, 1, 10, "west")
    b.double_chest(t, 8, 1, 8, "west")
    b.wall_torch(t, 5, 3, 10, "north")
    b.wall_torch(t, 2, 3, 6, "east")
    b.wall_torch(t, 8, 3, 5, "west")
    b.wall_torch(t, 5, 3, 2, "south")
    b.wall_torch(t, 6, 3, 0, "north")
    return b.connect(t)


def compound():
    """Small fenced compound, 23 x 24: the oak starter cottage at the back, a field of 9 x 9 and a pen of 9 x 9 in
    front, a fence around all, and an open entrance with 2 log posts and torches. The ground is grass, with a path
    from the entrance to the door."""
    w = "oak"
    t = nbt.Template(23, 11, 24)
    t.fill(0, 0, 0, 22, 0, 23, b.mc("grass_block"), {"snowy": "false"})
    for (x, y, z), (key, data) in cottage(w).blocks.items():
        t.blocks[(x + 6, y, z + 10)] = (key, data)
    for i in range(24):
        for x, z in ((i, 0), (i, 23), (0, i), (22, i)):
            if 0 <= x < 23 and (x, 1, z) not in t.blocks:
                b.fence(t, x, 1, z, w)
    # The entrance: no fence on the path, a log post with a torch on each side.
    del t.blocks[(11, 1, 0)]
    for x in (10, 12):
        b.log(t, x, 1, 0, w)
        b.log(t, x, 2, 0, w)
        b.torch(t, x, 3, 0)
    for z in range(0, 10):
        t.set(11, 0, z, b.mc("dirt_path"))
    # The field: farmland around one water block.
    t.fill(1, 0, 1, 9, 0, 9, b.mc("farmland"), {"moisture": "7"})
    t.set(5, 0, 5, b.mc("water"), {"level": "0"})
    # The pen: a fence with a gate on the side of the path.
    for i in range(13, 22):
        for x, z in ((i, 1), (i, 9), (13, i - 12), (21, i - 12)):
            b.fence(t, x, 1, z, w)
    del t.blocks[(13, 1, 5)]
    b.gate(t, 13, 1, 5, w, "east")
    return b.connect(t)


SCHEMATICS = [
    Schematic("starter/shelter", "early", shelter, "starter.shelter"),
    Schematic("starter/cottage_oak", "early", lambda: cottage("oak"), "starter.cottage", (("wood", "wood.oak"),)),
    Schematic("starter/cottage_spruce", "early", lambda: cottage("spruce"), "starter.cottage",
              (("wood", "wood.spruce"),)),
    Schematic("starter/compound", "early", compound, "starter.compound"),
]
