"""Helpers of the schematic families: the states of the common blocks and the parts of a building.

The coordinates are the coordinates of the template: x to the east, y up, z to the south. The front of a schematic is
the row z = 0 (see checks.py).
"""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "structures"))
import village  # noqa: E402

# The side of a block that is opposite to a side.
OPPOSITE = village.TOWARD


def mc(name):
    return f"minecraft:{name}"


def log(t, x, y, z, wood, axis="y"):
    t.set(x, y, z, mc(f"{wood}_log"), {"axis": axis})


def stairs(t, x, y, z, block, facing, half="bottom"):
    t.set(x, y, z, block, {"facing": facing, "half": half, "shape": "straight", "waterlogged": "false"})


def slab(t, x, y, z, block, kind="bottom"):
    t.set(x, y, z, block, {"type": kind, "waterlogged": "false"})


def door(t, x, y, z, wood, facing, hinge="left"):
    """A wooden door of 2 blocks with its lower half at x y z. The player who goes in looks to facing."""
    for half, dy in (("lower", 0), ("upper", 1)):
        t.set(x, y + dy, z, mc(f"{wood}_door"), {"facing": facing, "half": half, "hinge": hinge, "open": "false",
                                                  "powered": "false"})


def bed(t, x, y, z, color, facing):
    """A bed with its foot at x y z and its head 1 block to facing."""
    dx, dz = village.SIDES[facing]
    t.set(x, y, z, mc(f"{color}_bed"), {"facing": facing, "part": "foot", "occupied": "false"})
    t.set(x + dx, y, z + dz, mc(f"{color}_bed"), {"facing": facing, "part": "head", "occupied": "false"})


def furnace(t, x, y, z, facing):
    t.set(x, y, z, mc("furnace"), {"facing": facing, "lit": "false"})


def chest(t, x, y, z, facing, kind="single"):
    t.set(x, y, z, mc("chest"), {"facing": facing, "type": kind, "waterlogged": "false"})


def double_chest(t, x, y, z, facing):
    """A double chest with its left half at x y z. The right half is on the clockwise side of facing, as
    ChestBlock.getConnectedDirection for a left half."""
    chest(t, x, y, z, facing, "left")
    dx, dz = village.SIDES[OPPOSITE[village.LEFT[facing]]]
    chest(t, x + dx, y, z + dz, facing, "right")


def barrel(t, x, y, z, facing):
    t.set(x, y, z, mc("barrel"), {"facing": facing, "open": "false"})


def wall_torch(t, x, y, z, facing):
    """A torch on the wall behind it: facing points away from the wall."""
    t.set(x, y, z, mc("wall_torch"), {"facing": facing})


def torch(t, x, y, z):
    t.set(x, y, z, mc("torch"))


def gate(t, x, y, z, wood, facing):
    t.set(x, y, z, mc(f"{wood}_fence_gate"), {"facing": facing, "in_wall": "false", "open": "false",
                                               "powered": "false"})


def pane(t, x, y, z):
    """A glass pane. village.connect gives it its connections."""
    t.set(x, y, z, mc("glass_pane"), {})


def fence(t, x, y, z, wood):
    """A fence. village.connect gives it its connections."""
    t.set(x, y, z, mc(f"{wood}_fence"), {})


def gable_roof_x(t, x1, x2, z1, z2, y, stair, ridge, gable, gables=None):
    """A gable roof with its ridge along x, from z1 (front) to z2 (back), from the layer y up. Each step goes 1 block
    in and 1 layer up. The gable walls at the 2 values of gables (default: x1 and x2) get the block gable under the
    stairs. An odd depth gets a ridge row of the block ridge."""
    gables = gables or (x1, x2)
    k = 0
    while z1 + k <= z2 - k:
        front, back = z1 + k, z2 - k
        for x in range(x1, x2 + 1):
            if front == back:
                t.set(x, y + k, front, ridge)
            else:
                stairs(t, x, y + k, front, stair, "south")
                stairs(t, x, y + k, back, stair, "north")
        for x in gables:
            for z in range(front + 1, back):
                t.set(x, y + k, z, gable)
        k += 1
    return y + k


def gable_roof_z(t, x1, x2, z1, z2, y, stair, ridge, gable, gables=None):
    """A gable roof with its ridge along z, from x1 (west) to x2 (east), from the layer y up. The gable walls at the 2
    values of gables (default: z1 and z2) get the block gable under the stairs. An odd width gets a ridge row of the
    block ridge."""
    gables = gables or (z1, z2)
    k = 0
    while x1 + k <= x2 - k:
        west, east = x1 + k, x2 - k
        for z in range(z1, z2 + 1):
            if west == east:
                t.set(west, y + k, z, ridge)
            else:
                stairs(t, west, y + k, z, stair, "east")
                stairs(t, east, y + k, z, stair, "west")
        for z in gables:
            for x in range(west + 1, east):
                t.set(x, y + k, z, gable)
        k += 1
    return y + k


def connect(t):
    """Gives each fence and pane the state of its neighbors (see village.connect)."""
    return village.connect(t)
