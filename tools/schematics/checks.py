"""The checks of the survival rules of the schematics pack (see docs/research/schematics-pack.md, "Survival rules").

A schematic is an nbt.Template. The layer 0 is the ground. The front of the schematic is the row z = 0, and a walk
starts on this row at the layer 1. A position with no block is air: Litematica places air there.

The checks use the block shapes, the light and the walk of tools/structures/village.py.
"""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "structures"))
import tiers  # noqa: E402
import village  # noqa: E402

SIDES = ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1))
CROPS = ("minecraft:wheat", "minecraft:carrots", "minecraft:potatoes", "minecraft:beetroots",
         "minecraft:pumpkin_stem", "minecraft:melon_stem")
# The light that a crop needs to grow.
CROP_LIGHT = 9
# Water hydrates a farmland block at this horizontal distance or less, at the layer of the farmland or 1 layer above.
WATER_REACH = 4


def block_light(t):
    """The block light at each position of the template, from the lights of the template only. A position with no
    block is air and lets the light through."""
    light = {}
    queue = []
    for pos in t.blocks:
        level = village.light_of(village.state_at(t, *pos))
        if level > 0:
            light[pos] = level
            queue.append(pos)
    while queue:
        nxt = []
        for (x, y, z) in queue:
            level = light[(x, y, z)] - 1
            if level <= 0:
                continue
            for dx, dy, dz in SIDES:
                n = (x + dx, y + dy, z + dz)
                if (t.inside(*n) and light.get(n, 0) < level
                        and village.lets_light(village.state_at(t, *n))):
                    light[n] = level
                    nxt.append(n)
        queue = nxt
    return light


def covered(t, x, y, z):
    """True if a block is above the position, at most 4 layers above the head of a mob of 2 blocks."""
    return village.covered(t, x, y, z)


def dark_places(t):
    """The places in the building where a monster of 2 blocks can spawn with a block light of 0: a free position and
    a free position above it, on a block with a full top face, under a block (see covered)."""
    light = block_light(t)
    sx, sy, sz = t.size
    places = []
    for y in range(1, sy - 1):
        for z in range(sz):
            for x in range(sx):
                state = village.state_at(t, x, y, z)
                if (village.collision(*state) == () and not village.light_of(state)
                        and not state[0].startswith("minecraft:water")
                        and village.collision(*village.state_at(t, x, y + 1, z)) == ()
                        and village.top_is_full(village.state_at(t, x, y - 1, z))
                        and light.get((x, y, z), 0) < 1 and covered(t, x, y, z)):
                    places.append((x, y, z))
    return places


def unreachable(t):
    """The beds and the work blocks that a walk from the front row does not reach (see village.unreachable)."""
    return village.unreachable(t)


def unsupported(t):
    """The attached blocks with no block on the side of their support (see village.unsupported)."""
    return village.unsupported(t)


def dry_farmland(t):
    """The farmland blocks with no water at WATER_REACH blocks or less, at the same layer or 1 layer above."""
    water = {pos for pos, ((name, _), _) in t.blocks.items() if name == "minecraft:water"}
    dry = []
    for (x, y, z), ((name, _), _) in sorted(t.blocks.items()):
        if name != "minecraft:farmland":
            continue
        if not any((x + dx, y + dy, z + dz) in water for dx in range(-WATER_REACH, WATER_REACH + 1)
                   for dz in range(-WATER_REACH, WATER_REACH + 1) for dy in (0, 1)):
            dry.append((x, y, z))
    return dry


def dark_crops(t):
    """The crops under a roof with a block light lower than CROP_LIGHT: they do not grow at night."""
    light = block_light(t)
    return sorted(pos for pos, ((name, _), _) in t.blocks.items()
                  if name in CROPS and covered(t, *pos) and light.get(pos, 0) < CROP_LIGHT)


def problems(t, tier):
    """All the problems of a schematic of a tier, as texts. An empty list: the schematic follows the rules."""
    out = [f"material: {p}" for p in tiers.too_high(t, tier)]
    out += [f"dark place {p}" for p in dark_places(t)]
    out += [f"no walk to {p}" for p in unreachable(t)]
    out += [f"no support for {p}" for p in unsupported(t)]
    out += [f"dry farmland {p}" for p in dry_farmland(t)]
    out += [f"dark crop {p}" for p in dark_crops(t)]
    return out
