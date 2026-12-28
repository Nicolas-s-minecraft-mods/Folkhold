#!/usr/bin/env python3
"""Generate the structure files of the faction village and the data files of its structure.

Output:
- world/src/main/resources/data/folkhold_world/structure/village/*.nbt: the pieces of the village structure.
- world/src/main/resources/data/folkhold_world/structure/village/<variant>/*.nbt: the pieces of the other biome
  variants (see VARIANTS).
- world/src/main/resources/data/folkhold_world/structure/village/<culture>/[<variant>/]*.nbt: the pieces of the style
  of a culture (see STYLES), with the same biome variants.
- world/src/main/resources/data/folkhold_world/worldgen/: the structure (structure/village.json), the template pools
  (template_pool/village/) and the processor lists (processor_list/village/) of each variant.
- world/src/main/resources/data/folkhold_world/tags/worldgen/biome/has_village.json: the biomes of the village, from
  the biomes of the variants.
- world/src/gametest/resources/data/folkhold_world/structure/village/center.nbt: the compound of the GameTests.

    python3 tools/structures/village.py

The village structure (type folkhold_world:fortified_village) places the pieces of the plan of its tier (the street
pieces and the buildings on their plots, see VillagePlan), then it adds the palisade, the towers and the gates around
them. The jigsaw connectors give the positions of the plots and the pools of the pieces. Pieces:
- plaza.nbt: the start piece. The village heart, 4 braziers, the alarm bell, the hall sign, the quest board and lamp
  posts. 4 jigsaw connectors for the streets: the street to the north has the plot of the bank.
- street.nbt, street_bank.nbt, street_end.nbt: the parts of a street. The paths follow the terrain. A segment has a
  plot on each side, and a connector for the end of the street. The end has a lamp post on each edge. The plan places
  the first house-workshops on the plots of the first piece of the street to the south.
- street_next.nbt, street_cross.nbt, street_side.nbt: the pieces of the planned streets, in the pools
  village/streets_next and village/streets_side (see street_cross). The connectors of the other pieces do not target
  these pools.
- house_*.nbt: houses for the plots. Each house has a porch row (z = 0) with its jigsaw connector.
- bank.nbt: the village bank. Its walls and its chests resist explosions.
- job_<id>.nbt: the building of a job (see JOBS), in the pool village/jobs. Each building has the job sign of its job.
- job_<id>_step2.nbt, job_<id>_step3.nbt: the steps of a house-workshop that grows in place, with a second and a third
  storey (see add_storey), in the pools village/jobs_step2 and village/jobs_step3.
- cliff_house_2.nbt, cliff_house_3.nbt: the cliff houses of 2 and 3 storeys, in the pool village/cliff_houses (see
  cliff_house). The back wall stands against a rock face, and each storey has its own door.
- market.nbt: the market square, in the pool village/market. It takes the plot of one house, and it has the market
  sign in front of the market post (see market).
- tower.nbt: a tower of the palisade, with the stair along the palisade. The outside of the template is to the west
  and to the north: the shape of a corner tower. The towers between the corners use the same template.
- gate.nbt: a gate of 3 blocks in the palisade. The outside of the template is to the north.
The palisade comes from code: it follows the terrain.
- cave/*.nbt: the pieces of the cave village (see CAVE_PIECES): the main hall (plaza.nbt), the tunnels of the
  streets, the tunnel and the gate of the entrance, and a carved room for each building. The variant of the cave
  village in the structure has the pieces of the folder cave (see cave_variant).
  The shell of rock of a cave piece comes from the processor folkhold_world:rock_shell (see ROCK_SHELL).

The compound of the GameTests (center.nbt) is a village in one piece: palisade, 4 corner towers, 2 gates, paths, a
plaza with the village heart and 4 house plots.

Conventions: y = 0 is the ground layer (foundations, floors, paths). y = 1 is the first layer above ground.
The compound gets a foundation of FOUNDATION layers under its ground layer (see with_foundation).
"""
import dataclasses
import functools
import json
import math
import multiprocessing
import os
import random
import sys
from collections.abc import Callable

sys.path.insert(0, os.path.dirname(__file__))
from nbt import Template, read_template  # noqa: E402

ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "world", "src")
DATA = os.path.join(ROOT, "main", "resources", "data", "folkhold_world")
OUT = os.path.join(DATA, "structure", "village")
WORLDGEN = os.path.join(DATA, "worldgen")
TEST_OUT = os.path.join(ROOT, "gametest", "resources", "data", "folkhold_world", "structure", "village")

# The namespace of the structure, the pools and the jigsaw names, and the namespace of the Folkhold blocks.
NS = "folkhold_world"
BLOCKS = "folkhold_blocks"
WATCH_POST = f"{BLOCKS}:watch_post"
HEART = f"{BLOCKS}:village_heart"
HOUSE_POOL = f"{NS}:village/houses"
BANK_POOL = f"{NS}:village/bank"
BANK_CHEST = f"{BLOCKS}:bank_chest"
BANK_WALL = f"{BLOCKS}:bank_wall"
PLOT = f"{NS}:plot"
HOUSE_FRONT = f"{NS}:house_front"
# The jigsaw names and the pools of the streets.
STREET = f"{NS}:street"
STREET_NEXT = f"{NS}:street_next"
PLAZA_EXIT = f"{NS}:plaza_exit"
STREET_ENDS_POOL = f"{NS}:village/street_ends"
# The pools of the planned streets (see street_cross). No connector of the jigsaw layout targets them.
NEXT_STREETS_POOL = f"{NS}:village/streets_next"
SIDE_STREETS_POOL = f"{NS}:village/streets_side"
FIRST_STREETS_POOL = f"{NS}:village/streets_first"
BANK_STREETS_POOL = f"{NS}:village/streets_bank"
# The village heart gives the banner of the faction to each banner of the village.
BANNER = "minecraft:white_banner"
WALL_BANNER = "minecraft:white_wall_banner"

LOG_Y = {"axis": "y"}


def stairs(facing, half="bottom"):
    return {"facing": facing, "half": half, "shape": "straight", "waterlogged": "false"}


def wall_torch(facing):
    """A wall torch. facing: the direction of the torch, away from the block that holds it."""
    return "minecraft:wall_torch", {"facing": facing}


# ---------------------------------------------------------------- shapes of the connected blocks

# A template stores the block state, and the game does not update the shape of a block from a template. connect gives
# each fence, wall and pane of a template the state that the game gives it from its neighbors (FenceBlock, WallBlock,
# IronBarsBlock). Variant.apply calls it after the block replacement of the variant.
SIDES = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
# The side on the left of a direction (Direction.getCounterClockWise), and the opposite side of a side.
LEFT = {"north": "west", "west": "south", "south": "east", "east": "north"}
TOWARD = {"north": "south", "south": "north", "west": "east", "east": "west"}
AIR = ("minecraft:air", {})


def is_fence(name):
    return name.endswith("_fence")


def is_gate(name):
    return name.endswith("_fence_gate")


def is_wall(name):
    """True for a block of the tag minecraft:walls. A block of a mod with a name in _wall (bank_wall) is not a wall."""
    return name.startswith("minecraft:") and name.endswith("_wall")


def is_pane(name):
    """True for an IronBarsBlock: the glass panes and the iron bars."""
    return name.endswith("_pane") or name.endswith("iron_bars")


def box(x1, y1, z1, x2, y2, z2):
    """A box of a collision shape, in 1/16 of a block (Block.box)."""
    return x1, y1, z1, x2, y2, z2


FULL = (box(0, 0, 0, 16, 16, 16),)
# The blocks with no collision shape (plants, torches, banners, signs, rails, pressure plates, cobwebs).
NO_COLLISION = ("minecraft:air", "minecraft:cave_air", "minecraft:allium", "minecraft:cornflower",
                "minecraft:dandelion", "minecraft:oxeye_daisy", "minecraft:poppy", "minecraft:fern", "minecraft:short_grass",
                "minecraft:brown_mushroom", "minecraft:red_mushroom", "minecraft:wheat", "minecraft:carrots",
                "minecraft:potatoes", "minecraft:beetroots", "minecraft:attached_melon_stem",
                "minecraft:attached_pumpkin_stem", "minecraft:sugar_cane", "minecraft:sweet_berry_bush",
                "minecraft:cobweb", "minecraft:rail", "minecraft:torch", "minecraft:wall_torch")
NO_COLLISION_SUFFIXES = ("_banner", "_sign", "_pressure_plate", "_sapling")
# The blocks with a shape that is not full and that has no full face, with the boxes that touch the bottom of the
# block. These boxes give the bottom face of the block (see covers). A block with no box here has no box on its
# bottom face.
PARTIAL = {
    "minecraft:chest": (box(1, 0, 1, 15, 14, 15),),
    "minecraft:anvil": (box(2, 0, 2, 14, 4, 14),),
    "minecraft:decorated_pot": (box(1, 0, 1, 15, 16, 15),),
    "minecraft:flower_pot": (box(5, 0, 5, 11, 6, 11),),
    "minecraft:campfire": (box(0, 0, 0, 16, 7, 16),),
    "minecraft:stonecutter": (box(0, 0, 0, 16, 9, 16),),
    "minecraft:farmland": (box(0, 0, 0, 16, 15, 16),),
    "minecraft:dirt_path": (box(0, 0, 0, 16, 15, 16),),
    "minecraft:cake": (box(1, 0, 1, 15, 8, 15),),
    "minecraft:lectern": (box(0, 0, 0, 16, 2, 16), box(4, 2, 4, 12, 14, 12)),
    "minecraft:candle_cake": (box(1, 0, 1, 15, 8, 15),),
    "minecraft:cauldron": (), "minecraft:water_cauldron": (), "minecraft:grindstone": (),
    "minecraft:bell": (), "minecraft:chain": (), "minecraft:lightning_rod": (), "minecraft:cocoa": (),
    "folkhold_blocks:brazier": (box(1, 0, 1, 15, 24, 15),),
    "folkhold_blocks:quest_board": (),
}
# The doors: the box of a door by its facing, when it is closed (DoorBlock).
DOOR = {"south": box(0, 0, 0, 16, 16, 3), "north": box(0, 0, 13, 16, 16, 16),
        "west": box(13, 0, 0, 16, 16, 16), "east": box(0, 0, 0, 3, 16, 16)}


def half_box(side, y1, y2, also=None):
    """The box of the half of a block on a side, from y1 to y2. also: a second side, for the quarter of the block on
    the 2 sides."""
    x1, z1, x2, z2 = 0, 0, 16, 16
    for s in (side, also):
        if s == "north":
            z2 = 8
        elif s == "south":
            z1 = 8
        elif s == "west":
            x2 = 8
        elif s == "east":
            x1 = 8
    return box(x1, y1, z1, x2, y2, z2)


def cross(post, arm, props, height):
    """The collision shape of a fence, a pane or a wall (CrossCollisionBlock, WallBlock): a post of 2 * post in the
    middle, and an arm of 2 * arm to each connected side."""
    lo, hi, alo, ahi = 8 - post, 8 + post, 8 - arm, 8 + arm
    arms = {"north": box(alo, 0, 0, ahi, height, ahi), "south": box(alo, 0, alo, ahi, height, 16),
            "west": box(0, 0, alo, ahi, height, ahi), "east": box(alo, 0, alo, 16, height, ahi)}
    boxes = [box(lo, 0, lo, hi, height, hi)] if props.get("up", "true") == "true" else []
    return tuple(boxes + [arms[side] for side in SIDES if props.get(side, "false") not in ("false", "none")])


def collision(name, props):
    """The collision shape of a block state, as boxes (see box), as in the game (getCollisionShape). For the blocks of
    the templates, it also gives the full faces (isFaceSturdy) and the bottom face under which a wall side is tall
    (WallBlock). A block that the rules do not know is a full block."""
    if is_wall(name):
        return cross(4, 3, props, 24)
    if is_fence(name):
        return cross(2, 2, props, 24)
    if is_pane(name):
        return cross(1, 1, props, 16)
    if is_gate(name):
        if props.get("open") == "true":
            return ()
        return (box(0, 0, 6, 16, 24, 10) if props["facing"] in ("north", "south") else box(6, 0, 0, 10, 24, 16),)
    if name.endswith("_slab"):
        return {"bottom": (box(0, 0, 0, 16, 8, 16),), "top": (box(0, 8, 0, 16, 16, 16),)}.get(props["type"], FULL)
    if name.endswith("_stairs"):
        facing, shape = props["facing"], props.get("shape", "straight")
        y1, y2 = (8, 16) if props["half"] == "bottom" else (0, 8)
        slab = box(0, 0, 0, 16, 8, 16) if props["half"] == "bottom" else box(0, 8, 0, 16, 16, 16)
        left, right = LEFT[facing], TOWARD[LEFT[facing]]
        steps = {"straight": [half_box(facing, y1, y2)],
                 "outer_left": [half_box(facing, y1, y2, left)], "outer_right": [half_box(facing, y1, y2, right)],
                 "inner_left": [half_box(facing, y1, y2), half_box(left, y1, y2)],
                 "inner_right": [half_box(facing, y1, y2), half_box(right, y1, y2)]}[shape]
        return (slab, *steps)
    if name.endswith("_door"):
        facing = props["facing"]
        if props["open"] == "true":
            facing = LEFT[facing] if props["hinge"] == "right" else TOWARD[LEFT[facing]]
        return (DOOR[facing],)
    if name.endswith("_carpet"):
        return (box(0, 0, 0, 16, 1, 16),)
    if name.endswith("_bed"):
        return (box(0, 0, 0, 3, 3, 3), box(0, 0, 13, 3, 3, 16), box(13, 0, 0, 16, 3, 3), box(13, 0, 13, 16, 3, 16))
    if name == "minecraft:lantern":
        if props.get("hanging") == "true":
            return (box(5, 1, 5, 11, 8, 11), box(6, 8, 6, 10, 10, 10))
        return (box(5, 0, 5, 11, 7, 11), box(6, 7, 6, 10, 9, 10))
    if name == "minecraft:composter":
        return tuple(box(*b) for b in ((0, 0, 0, 16, 2, 16), (0, 0, 0, 2, 16, 16), (14, 0, 0, 16, 16, 16),
                                       (0, 0, 0, 16, 16, 2), (0, 0, 14, 16, 16, 16)))
    if name.startswith("folkhold_blocks:building_sign_") or name == "folkhold_blocks:job_sign":
        if props.get("form", "post") != "post":
            return ()
        return (box(0, 0, 6, 16, 24, 10) if props["facing"] in ("north", "south") else box(6, 0, 0, 10, 24, 16),)
    if name in PARTIAL:
        return PARTIAL[name]
    if name.startswith("minecraft:potted_"):
        return PARTIAL["minecraft:flower_pot"]
    if name in NO_COLLISION or name.endswith(NO_COLLISION_SUFFIXES):
        return ()
    return FULL


def face(boxes, side):
    """The cells (1/16 x 1/16) of a face of a block that its boxes cover. side: north, south, west, east or down."""
    cells = set()
    for x1, y1, z1, x2, y2, z2 in boxes:
        y2 = min(y2, 16)
        if side == "down" and y1 == 0:
            cells.update((x, z) for x in range(x1, x2) for z in range(z1, z2))
        elif side == "north" and z1 == 0 or side == "south" and z2 == 16:
            cells.update((x, y) for x in range(x1, x2) for y in range(y1, y2))
        elif side == "west" and x1 == 0 or side == "east" and x2 == 16:
            cells.update((z, y) for z in range(z1, z2) for y in range(y1, y2))
    return cells


def is_sturdy(state, side):
    """True if the face of a block on a side is full (BlockState.isFaceSturdy with SupportType.FULL)."""
    return len(face(collision(*state), side)) == 16 * 16


def is_exception(name):
    """True for the blocks that a fence, a wall or a pane does not connect to (Block.isExceptionForConnection)."""
    return (name.endswith("_leaves") or name.endswith("shulker_box")
            or name in ("minecraft:barrier", "minecraft:carved_pumpkin", "minecraft:jack_o_lantern",
                        "minecraft:melon", "minecraft:pumpkin"))


# The test boxes of a wall on the bottom face of the block above it (WallBlock): the post and the 4 sides.
WALL_TESTS = {None: (7, 7, 9, 9), "north": (7, 0, 9, 9), "south": (7, 7, 9, 16), "west": (0, 7, 9, 9),
              "east": (7, 7, 16, 9)}
# The blocks over a wall that raise its post (the block tag minecraft:wall_post_override).
WALL_POST_OVERRIDE = ("minecraft:torch", "minecraft:soul_torch", "minecraft:redstone_torch", "minecraft:tripwire")


def raises_post(name):
    """True for a block of the tag minecraft:wall_post_override: the standing torches, the tripwire, the standing and
    wall signs (not the hanging signs), the banners and the pressure plates."""
    if not name.startswith("minecraft:"):
        return False
    return (name in WALL_POST_OVERRIDE or name.endswith("_banner") or name.endswith("_pressure_plate")
            or name.endswith("_sign") and not name.endswith("_hanging_sign"))


def covers(above, side=None):
    """True if the bottom face of the block above a wall covers the test box of a side of the wall (side), or of its
    post (no side), as in the game (WallBlock.isCovered). above is the name and the properties of the block above the
    wall. A full face (a full block, a bottom slab, a carpet) covers all the test boxes."""
    x1, z1, x2, z2 = WALL_TESTS[side]
    cells = face(collision(*above), "down")
    return all((x, z) in cells for x in range(x1, x2) for z in range(z1, z2))


def connects(block, other, side):
    """True if a fence, a wall or a pane (block: its name) connects to the block on a side (other: the name and the
    properties of the neighbor)."""
    name, props = other
    sturdy = not is_exception(name) and is_sturdy(other, TOWARD[side])
    if is_pane(block):
        return sturdy or is_pane(name) or is_wall(name)
    # A fence gate connects across its sides (FenceGateBlock.connectsToDirection).
    gate = is_gate(name) and (props["facing"] in ("north", "south")) == (side in ("west", "east"))
    if is_wall(block):
        return sturdy or is_wall(name) or is_pane(name) or gate
    # A wooden fence connects to a wooden fence, and the nether brick fence to the nether brick fence.
    same = is_fence(name) and ("nether_brick" in name) == ("nether_brick" in block)
    return sturdy or same or gate


def state_at(t, x, y, z):
    """The name and the properties of a block of the template, as in the generation: a position with no block is air,
    and a jigsaw block is its final state. A structure void (the shell of a cave piece, see ROCK_SHELL) is air: the
    builders and the tests of the shapes skip it."""
    entry = t.blocks.get((x, y, z))
    if not entry:
        return AIR
    (name, props), nbt = entry
    if name == "minecraft:structure_void":
        return AIR
    if name == "minecraft:jigsaw":
        final, _, rest = nbt["final_state"].partition("[")
        return final, dict(part.split("=") for part in rest.rstrip("]").split(",") if part)
    return name, dict(props)


def wall_state(t, x, y, z, name):
    """The state of a wall from its neighbors (WallBlock.updateShape): the sides, then the post."""
    above = state_at(t, x, y + 1, z)
    props = {}
    for side, (dx, dz) in SIDES.items():
        joined = connects(name, state_at(t, x + dx, y, z + dz), side)
        props[side] = ("tall" if covers(above, side) else "low") if joined else "none"
    none = {side: props[side] == "none" for side in SIDES}
    if is_wall(above[0]) and above[1]["up"] == "true":
        up = True
    elif all(none.values()) or none["north"] != none["south"] or none["east"] != none["west"]:
        up = True
    elif props["north"] == props["south"] == "tall" or props["east"] == props["west"] == "tall":
        up = False
    else:
        up = raises_post(above[0]) or covers(above)
    props["up"] = "true" if up else "false"
    return props


def connect(t):
    """Gives each fence, wall and pane of the template the state that the game gives it from its neighbors in the
    template. A position with no block is air. The walls go from the top to the bottom: the shape of a wall depends on
    the wall above it."""
    shaped = sorted((pos for pos, ((name, _), _) in t.blocks.items()
                     if is_fence(name) or is_wall(name) or is_pane(name)), key=lambda p: (-p[1], p))
    for x, y, z in shaped:
        (name, old), nbt = t.blocks[(x, y, z)]
        if is_wall(name):
            props = wall_state(t, x, y, z, name)
        else:
            props = {side: "true" if connects(name, state_at(t, x + dx, y, z + dz), side) else "false"
                     for side, (dx, dz) in SIDES.items()}
        props["waterlogged"] = dict(old).get("waterlogged", "false")
        t.set(x, y, z, name, props, nbt)
    return t


def cobble(rng):
    return "minecraft:mossy_cobblestone" if rng.random() < 0.2 else "minecraft:cobblestone"


# ---------------------------------------------------------------- center (walled compound)

SIZE = 39
HEIGHT = 14
MID = SIZE // 2  # 19
GATE = range(MID - 1, MID + 2)  # 18..20
TOWER = 5
# The platform of a tower: the archer post is in this layer, and the archer stands on it.
PLATFORM_Y = 7
# The corner posts of a tower go up to this layer. The roof starts above it.
POST_TOP_Y = 10


def tower(t, rng, tx, tz):
    """Corner tower of 5 x 5 blocks with its lower corner at (tx, tz).

    - The base: a cobblestone course, then spruce planks, with a spruce log at each corner. The corner logs go up to
      the roof. A beam of stripped spruce logs is around the platform.
    - The platform: the archer post in the middle, a low parapet of slabs (the archer shoots over it), and a roof of
      dark oak on the corner posts.
    - The stair: 2 rows of stairs along the palisade, from the ground of the compound to an opening in the parapet
      (see tower_stair). Mobs walk up the stairs with no jump.
    - A small room in the base, with a door to the compound.
    """
    west_side = tx == 0
    north_side = tz == 0
    inner_x = tx + TOWER - 1 if west_side else tx
    # The 2 rows of the stair, next to the palisade, and the row of the door, away from the stair.
    stair_rows = (tz + 1, tz + 2) if north_side else (tz + 3, tz + 2)
    door_z = tz + 3 if north_side else tz + 1
    for dx in range(TOWER):
        for dz in range(TOWER):
            x, z = tx + dx, tz + dz
            t.set(x, 0, z, cobble(rng))
            ring = dx in (0, TOWER - 1) or dz in (0, TOWER - 1)
            corner = dx in (0, TOWER - 1) and dz in (0, TOWER - 1)
            for y in range(1, PLATFORM_Y):
                if corner:
                    t.set(x, y, z, "minecraft:spruce_log", LOG_Y)
                elif ring:
                    t.set(x, y, z, cobble(rng) if y <= 2 else "minecraft:spruce_planks")
                else:
                    t.set(x, y, z, "minecraft:air")
            if corner:
                for y in range(PLATFORM_Y, POST_TOP_Y + 1):
                    t.set(x, y, z, "minecraft:spruce_log", LOG_Y)
                continue
            if ring:
                axis = "x" if dz in (0, TOWER - 1) else "z"
                t.set(x, PLATFORM_Y, z, "minecraft:stripped_spruce_log", {"axis": axis})
                # Low parapet: the archer shoots over it.
                t.set(x, PLATFORM_Y + 1, z, "minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"})
            else:
                t.set(x, PLATFORM_Y, z, "minecraft:spruce_planks")
                t.set(x, PLATFORM_Y + 1, z, "minecraft:air")
            for y in range(PLATFORM_Y + 2, POST_TOP_Y + 1):
                t.set(x, y, z, "minecraft:air")
    tower_roof(t, tx, tz)
    # Arrow slits in the two outer faces.
    outer_x = tx if west_side else tx + TOWER - 1
    outer_z = tz if north_side else tz + TOWER - 1
    t.set(outer_x, 4, tz + 1, "minecraft:air")
    t.set(outer_x, 4, tz + 3, "minecraft:air")
    t.set(tx + 2, 4, outer_z, "minecraft:air")
    # Door to the compound (2 blocks high) in the inner face along x, and a barrel in the room.
    t.set(inner_x, 1, door_z, "minecraft:air")
    t.set(inner_x, 2, door_z, "minecraft:air")
    t.set(tx + 2, 1, stair_rows[0], "minecraft:barrel", {"facing": "up", "open": "false"})
    tower_stair(t, rng, inner_x, west_side, stair_rows)
    # Archer post in the middle of the platform: the archer stands on it.
    t.set(tx + 2, PLATFORM_Y, tz + 2, WATCH_POST)
    # Light of the room, under the archer post.
    t.set(tx + 2, PLATFORM_Y - 1, tz + 2, "minecraft:lantern", {"hanging": "true", "waterlogged": "false"})
    # Light of the platform: a lantern under the roof, in the inner corner (the archer shoots to the outside).
    lamp_x = tx + 3 if west_side else tx + 1
    lamp_z = tz + 3 if north_side else tz + 1
    t.set(lamp_x, POST_TOP_Y + 1, lamp_z, "minecraft:lantern", {"hanging": "true", "waterlogged": "false"})
    # Light above the door, on the side of the compound.
    door_side = "east" if west_side else "west"
    t.set(inner_x + (1 if west_side else -1), 3, door_z, *wall_torch(door_side))


def roof_stairs(dx, dz, low, high):
    """The dark oak stairs of a ring of a pyramid roof, at (dx, dz) of the ring from low to high.

    Each stair faces the middle of the roof. A corner of the ring is an outer corner: its high quarter is toward the
    middle.
    """
    west, east, north, south = dx == low, dx == high, dz == low, dz == high
    if north and west:
        facing, shape = "south", "outer_left"
    elif north and east:
        facing, shape = "south", "outer_right"
    elif south and west:
        facing, shape = "north", "outer_right"
    elif south and east:
        facing, shape = "north", "outer_left"
    elif west:
        facing, shape = "east", "straight"
    elif east:
        facing, shape = "west", "straight"
    elif north:
        facing, shape = "south", "straight"
    else:
        facing, shape = "north", "straight"
    return "minecraft:dark_oak_stairs", {"facing": facing, "half": "bottom", "shape": shape, "waterlogged": "false"}


def tower_roof(t, tx, tz):
    """Pyramid roof of dark oak on the corner posts of a tower: a ring of 5 x 5, then a ring of 3 x 3 around a slab.

    The slab is in the middle of the top ring, not above it: a builder on a scaffolding in the tower reaches it.
    """
    for ring in range(2):
        y = POST_TOP_Y + 1 + ring
        low, high = ring, TOWER - 1 - ring
        for dx in range(low, high + 1):
            for dz in range(low, high + 1):
                if dx in (low, high) or dz in (low, high):
                    t.set(tx + dx, y, tz + dz, *roof_stairs(dx, dz, low, high))
                else:
                    t.set(tx + dx, y, tz + dz, "minecraft:air")
    t.set(tx + 2, POST_TOP_Y + 2, tz + 2, "minecraft:dark_oak_slab", {"type": "bottom", "waterlogged": "false"})
    t.set(tx + 2, POST_TOP_Y + 3, tz + 2, "minecraft:air")


# The number of stairs from the ground of the compound to the platform of a tower.
STAIR_STEPS = PLATFORM_Y


def tower_stair(t, rng, inner_x, west_side, rows):
    """Straight stair of 2 rows along the palisade, from the ground of the compound to the platform of a tower.

    The stair k (1 to STAIR_STEPS) is in layer k, on a base of cobblestone and spruce planks. The highest stair is
    next to the tower, and an opening in the parapet leads to the platform. Mobs walk up the stairs with no jump,
    and nothing is above the stairs. A path is at the foot of the stair.
    """
    toward = -1 if west_side else 1
    facing = "west" if west_side else "east"
    for z in rows:
        for k in range(1, STAIR_STEPS + 1):
            x = inner_x - toward * (STAIR_STEPS + 1 - k)
            for y in range(1, k):
                t.set(x, y, z, cobble(rng) if y == 1 else "minecraft:spruce_planks")
            t.set(x, k, z, "minecraft:spruce_stairs", stairs(facing))
            for y in range(k + 1, k + 4):
                t.set(x, y, z, "minecraft:air")
        t.set(inner_x - toward * (STAIR_STEPS + 1), 0, z, "minecraft:dirt_path")
        # The opening in the parapet, above the beam of the platform.
        t.set(inner_x, PLATFORM_Y + 1, z, "minecraft:air")


def in_tower_stair(x, z):
    """True if (x, z) is under a stair of a tower: no torch on the palisade there."""
    rows = (1, 2, SIZE - 3, SIZE - 2)
    span = range(TOWER, TOWER + STAIR_STEPS)
    return z in rows and (x in span or SIZE - 1 - x in span)


def palisade_column(t, rng, x, z, pointed):
    t.set(x, 0, z, cobble(rng))
    for y in range(1, 5):
        t.set(x, y, z, "minecraft:spruce_log", LOG_Y)
    if pointed:
        t.set(x, 5, z, "minecraft:spruce_fence")


def gate(t, rng, z, facing):
    """Gate of 3 blocks in the wall at line z, with fence gates and a lintel."""
    for x in GATE:
        t.set(x, 0, z, "minecraft:dirt_path")
        t.set(x, 1, z, "minecraft:spruce_fence_gate",
              {"facing": facing, "in_wall": "false", "open": "false", "powered": "false"})
        t.set(x, 2, z, "minecraft:air")
        t.set(x, 3, z, "minecraft:air")
        t.set(x, 4, z, "minecraft:spruce_planks")
        t.set(x, 5, z, "minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"})
    for x in (GATE[0] - 1, GATE[-1] + 1):
        t.set(x, 0, z, cobble(rng))
        for y in range(1, 6):
            t.set(x, y, z, "minecraft:stripped_spruce_log", LOG_Y)
        t.set(x, 6, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})


def lamp_post(t, x, z):
    t.set(x, 1, z, "minecraft:spruce_fence")
    t.set(x, 2, z, "minecraft:spruce_fence")
    t.set(x, 3, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})


def palisade_torches(t):
    """Wall torches on the inner face of the palisade, between the towers and the gates, not under the stairs."""
    for i in range(TOWER + 2, SIZE - TOWER - 1, 6):
        if i in GATE or i in (GATE[0] - 1, GATE[-1] + 1):
            continue
        if not in_tower_stair(i, 1):
            t.set(i, 3, 1, *wall_torch("south"))
            t.set(i, 3, SIZE - 2, *wall_torch("north"))
        t.set(1, 3, i, *wall_torch("east"))
        t.set(SIZE - 2, 3, i, *wall_torch("west"))


def with_margin(t, margin):
    """A copy of the template, moved by the margin in x and z, in a template that is larger by 2 × margin."""
    sx, sy, sz = t.size
    out = Template(sx + 2 * margin, sy, sz + 2 * margin)
    for (x, y, z), entry in t.blocks.items():
        out.blocks[(x + margin, y, z + margin)] = entry
    return out


FOUNDATION = 3
SOLID_GROUND = ("minecraft:cobblestone", "minecraft:mossy_cobblestone", "minecraft:stone_bricks",
                "minecraft:chiseled_stone_bricks")


def with_foundation(t, margin):
    """A copy of the template on a foundation of FOUNDATION layers, under the compound (not under the margin).

    The ground layer of the compound becomes complete: grass blocks between the paths and the buildings. Under
    the ground layer, the foundation is dirt, and cobblestone under the stone blocks (walls, towers, plaza). The
    foundation fills the holes of the terrain under the village. The structure starts FOUNDATION blocks lower, so
    the ground layer stays at the level of the terrain.
    """
    sx, sy, sz = t.size
    out = Template(sx, sy + FOUNDATION, sz)
    for (x, y, z), entry in t.blocks.items():
        out.blocks[(x, y + FOUNDATION, z)] = entry
    for x in range(margin, sx - margin):
        for z in range(margin, sz - margin):
            ground = out.get(x, FOUNDATION, z)
            if ground is None:
                out.set(x, FOUNDATION, z, "minecraft:grass_block", {"snowy": "false"})
            below = "minecraft:cobblestone" if ground in SOLID_GROUND else "minecraft:dirt"
            for y in range(FOUNDATION):
                out.set(x, y, z, below)
    return out


def outer_banners(t):
    """Wall banners on the outer face of the palisade. t is the template with a margin of 1 block."""
    last = SIZE + 1  # the margin line on the far side
    spots = [GATE[0] - 1, GATE[-1] + 1, 10, SIZE - 11]
    for i in spots:
        c = i + 1  # palisade coordinate in the template with the margin
        t.set(c, 4, 0, WALL_BANNER, {"facing": "north"})
        t.set(c, 4, last, WALL_BANNER, {"facing": "south"})
    for i in (10, MID, SIZE - 11):
        c = i + 1
        t.set(0, 4, c, WALL_BANNER, {"facing": "west"})
        t.set(last, 4, c, WALL_BANNER, {"facing": "east"})


def path_block(rng):
    roll = rng.random()
    if roll < 0.1:
        return "minecraft:gravel"
    if roll < 0.2:
        return "minecraft:coarse_dirt"
    return "minecraft:dirt_path"


def center():
    rng = random.Random(1)
    t = Template(SIZE, HEIGHT, SIZE)
    # Clear the inside: trees and terrain above ground.
    t.fill(1, 1, 1, SIZE - 2, HEIGHT - 1, SIZE - 2, "minecraft:air")

    # Palisade between the towers.
    for i in range(TOWER, SIZE - TOWER):
        pointed = i % 2 == 0
        for (x, z) in ((i, 0), (i, SIZE - 1), (0, i), (SIZE - 1, i)):
            palisade_column(t, rng, x, z, pointed)

    for tx in (0, SIZE - TOWER):
        for tz in (0, SIZE - TOWER):
            tower(t, rng, tx, tz)

    gate(t, rng, 0, "north")
    gate(t, rng, SIZE - 1, "south")

    # Paths: north-south through the gates, east-west to the house plots.
    for z in range(1, SIZE - 1):
        for x in GATE:
            t.set(x, 0, z, path_block(rng))
    for x in range(TOWER, SIZE - TOWER):
        for z in GATE:
            t.set(x, 0, z, path_block(rng))

    # Plaza with the village heart and 4 braziers.
    lo, hi = MID - 5, MID + 5
    for x in range(lo, hi + 1):
        for z in range(lo, hi + 1):
            border = x in (lo, hi) or z in (lo, hi)
            t.set(x, 0, z, "minecraft:stone_bricks" if border else cobble(rng))
    t.set(MID, 0, MID, "minecraft:chiseled_stone_bricks")
    t.set(MID, 1, MID, HEART)
    # Alarm bell on the plaza, next to the paths. The heart rings it in an alert.
    t.set(MID - 4, 0, MID - 2, "minecraft:stone_bricks")
    t.set(MID - 4, 1, MID - 2, "minecraft:bell", {"attachment": "floor", "facing": "north", "powered": "false"})
    for dx in (-3, 3):
        for dz in (-3, 3):
            t.set(MID + dx, 0, MID + dz, "minecraft:stone_bricks")
            t.set(MID + dx, 1, MID + dz, f"{BLOCKS}:brazier", {"lit": "false"})

    # Village hall sign on the plaza, between the heart and the north gate, out of the paths.
    building_sign(t, MID + 2, 1, MID - 4, "hall")
    # Quest board at the west end of the east-west path, facing east to the plaza: 3 columns x 3 rows across the
    # path. The columns go in the clockwise direction of the facing (south for east).
    for column in range(3):
        for row in range(3):
            t.set(TOWER - 1, 1 + row, MID - 1 + column, f"{BLOCKS}:quest_board",
                  {"facing": "east", "column": str(column), "row": str(row), "papers": "0"})
    for (x, z) in ((MID - 2, 7), (MID + 2, 7), (MID - 2, SIZE - 8), (MID + 2, SIZE - 8),
                   (7, MID - 2), (7, MID + 2), (SIZE - 8, MID - 2), (SIZE - 8, MID + 2)):
        lamp_post(t, x, z)
    palisade_torches(t)

    # House plots: jigsaw connectors next to the north-south path. Houses go into the free space.
    for z in (9, SIZE - 10):
        west_pool = BANK_POOL if z == 9 else HOUSE_POOL
        t.jigsaw(MID - 2, 1, z, "west_up", PLOT, HOUSE_FRONT, west_pool, "minecraft:air")
        t.jigsaw(MID + 2, 1, z, "east_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
    t = with_margin(t, 1)
    outer_banners(t)
    return with_foundation(t, 1)


# ---------------------------------------------------------------- pieces of the village structure

PLAZA = 15
PLAZA_MID = PLAZA // 2  # 7
PLAZA_HEIGHT = 6
# The streets are 5 blocks wide: a path of 3 blocks between two edges of terrain.
STREET_WIDTH = 5
STREET_LENGTH = 13
STREET_END_LENGTH = 5
# A house is 9 blocks wide: 4 blocks on each side of its connector.
HOUSE_HALF_WIDTH = 4


def plaza():
    """The start piece: the plaza of the village heart, with a connector for a street on each side."""
    rng = random.Random(11)
    t = Template(PLAZA, PLAZA_HEIGHT, PLAZA)
    t.fill(0, 1, 0, PLAZA - 1, PLAZA_HEIGHT - 1, PLAZA - 1, "minecraft:air")
    lo, hi = 2, PLAZA - 3
    for x in range(PLAZA):
        for z in range(PLAZA):
            if lo <= x <= hi and lo <= z <= hi:
                border = x in (lo, hi) or z in (lo, hi)
                t.set(x, 0, z, "minecraft:stone_bricks" if border else cobble(rng))
            elif abs(x - PLAZA_MID) <= 1 or abs(z - PLAZA_MID) <= 1:
                t.set(x, 0, z, path_block(rng))
            else:
                t.set(x, 0, z, "minecraft:grass_block", {"snowy": "false"})
    t.set(PLAZA_MID, 0, PLAZA_MID, "minecraft:chiseled_stone_bricks")
    t.set(PLAZA_MID, 1, PLAZA_MID, HEART)
    # Alarm bell, next to the street to the west. The heart rings it in an alert.
    t.set(PLAZA_MID - 4, 0, PLAZA_MID - 2, "minecraft:stone_bricks")
    t.set(PLAZA_MID - 4, 1, PLAZA_MID - 2, "minecraft:bell",
          {"attachment": "floor", "facing": "north", "powered": "false"})
    for dx in (-3, 3):
        for dz in (-3, 3):
            t.set(PLAZA_MID + dx, 0, PLAZA_MID + dz, "minecraft:stone_bricks")
            t.set(PLAZA_MID + dx, 1, PLAZA_MID + dz, f"{BLOCKS}:brazier", {"lit": "false"})
    building_sign(t, PLAZA_MID + 2, 1, PLAZA_MID - 4, "hall")
    # Quest board in the south-east part of the plaza, facing west to the heart: 3 columns x 3 rows. The columns go
    # in the clockwise direction of the facing (north for west).
    for column in range(3):
        for row in range(3):
            t.set(hi, 1 + row, hi - column, f"{BLOCKS}:quest_board",
                  {"facing": "west", "column": str(column), "row": str(row), "papers": "0"})
    for (x, z) in ((1, 1), (PLAZA - 2, 1), (1, PLAZA - 2)):
        lamp_post(t, x, z)
    # The connectors of the streets, in the middle of each side. The street to the north has the plot of the bank. The
    # plan places the first house-workshops on the plots of the street to the south.
    last = PLAZA - 1
    t.jigsaw(PLAZA_MID, 0, 0, "north_up", PLAZA_EXIT, STREET, BANK_STREETS_POOL, "minecraft:dirt_path")
    t.jigsaw(PLAZA_MID, 0, last, "south_up", PLAZA_EXIT, STREET, FIRST_STREETS_POOL, "minecraft:dirt_path")
    t.jigsaw(0, 0, PLAZA_MID, "west_up", PLAZA_EXIT, STREET, FIRST_STREETS_POOL, "minecraft:dirt_path")
    t.jigsaw(last, 0, PLAZA_MID, "east_up", PLAZA_EXIT, STREET, FIRST_STREETS_POOL, "minecraft:dirt_path")
    return t


def street_path(t, rng, length):
    """The path of a street: 3 blocks wide, between two edges where the terrain stays."""
    for z in range(length):
        for x in range(1, STREET_WIDTH - 1):
            t.set(x, 0, z, path_block(rng))


def street(bank=False, next_street=False):
    """A segment of street along z, with a plot on each side and a connector for the end of the street.

    The segment follows the terrain (projection terrain_matching). The segment to the north has the plot of the bank
    on its west side. The other plots target the pool of the houses: the plan chooses the building of each plot (see
    VillagePlanPieces). With next_street, the connector at the end of the segment targets the pool streets_next: the
    street continues (see street_cross).
    """
    rng = random.Random(12 if bank else 13)
    t = Template(STREET_WIDTH, 4, STREET_LENGTH)
    street_path(t, rng, STREET_LENGTH)
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:dirt_path")
    t.jigsaw(mid, 0, STREET_LENGTH - 1, "south_up", STREET_NEXT, STREET,
             NEXT_STREETS_POOL if next_street else STREET_ENDS_POOL, "minecraft:dirt_path")
    # The plots are near the end of the segment: the houses of 2 streets side by side do not touch.
    plot_z = STREET_LENGTH - 1 - HOUSE_HALF_WIDTH
    west = BANK_POOL if bank else HOUSE_POOL
    t.jigsaw(0, 1, plot_z, "west_up", PLOT, HOUSE_FRONT, west, "minecraft:air")
    t.jigsaw(STREET_WIDTH - 1, 1, plot_z, "east_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
    # A lamp post at the far end, on the east edge.
    lamp_post(t, STREET_WIDTH - 1, STREET_LENGTH - 1)
    return t


def street_end():
    """The end of a street: a short path with a lamp post on each edge. It has no connector for another segment.

    The village structure adds the path from the end of the street to the gate.
    """
    rng = random.Random(14)
    t = Template(STREET_WIDTH, 4, STREET_END_LENGTH)
    street_path(t, rng, STREET_END_LENGTH)
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:dirt_path")
    lamp_post(t, 0, STREET_END_LENGTH - 1)
    lamp_post(t, STREET_WIDTH - 1, STREET_END_LENGTH - 1)
    return t


# The pieces of the planned streets. The frontage of a style is the width of its widest home along the street, and its
# depth is the depth of its deepest home: 9 and 9 for the pieces of all the cultures and the maritime pieces, 13 and 13
# for Sunreach, 17 and 17 for Valeholm (see PIECES and STYLES). The 2 ends of a crossroad and the end of a side street
# have PLOT_MARGIN blocks with no home next to them. The homes on the plots of a street segment go past its ends:
# - A home of 13 blocks (Sunreach) on the plot z = 8 of a segment of 13 blocks covers z = 2..14: 2 blocks past the end.
# - A side long house (17 blocks) on a Norse segment of 21 blocks: on the plot z = 6, it covers z = -2..14, 2 blocks
#   before the start. On the plot z = 16, it covers z = 8..24, 4 blocks past the end.
# Thus the plan of the village obeys these rules for the Norse segments:
# - No side long house on the plot z = 16 of a segment with a piece after it.
# - A side long house on the plot z = 6 of a segment and a home on the plot z = 16 of the same segment overlap: the
#   segment uses only one of the 2 plots on that side. A side long house on the plot z = 6 also goes into the piece
#   before the segment: that piece has no home in its last 2 blocks.
PLOT_MARGIN = 2


def street_cross(frontage):
    """A crossroad: a street along z with a side street to the west and to the east, and a plot in each corner.

    - The street has 2 arms of frontage + PLOT_MARGIN blocks, and the crossing (STREET_WIDTH blocks) between them. The
      path of the side streets goes through the 2 edges of the crossing.
    - A plot on each side of each arm, next to the crossing (4 plots): a home of the full frontage of the style does
      not go in front of the crossing. The margin at the 2 ends keeps the homes of the next pieces away.
    - Connectors: the start of the street to the north (STREET), the next street to the south (pool streets_next),
      and the 2 side streets to the west and to the east (pool streets_side).
    """
    arm = frontage + PLOT_MARGIN
    length = 2 * arm + STREET_WIDTH
    rng = random.Random(17)
    t = Template(STREET_WIDTH, 4, length)
    street_path(t, rng, length)
    for z in range(arm + 1, arm + STREET_WIDTH - 1):
        for x in (0, STREET_WIDTH - 1):
            t.set(x, 0, z, path_block(rng))
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:dirt_path")
    t.jigsaw(mid, 0, length - 1, "south_up", STREET_NEXT, STREET, NEXT_STREETS_POOL, "minecraft:dirt_path")
    t.jigsaw(0, 0, arm + mid, "west_up", STREET_NEXT, STREET, SIDE_STREETS_POOL, "minecraft:dirt_path")
    t.jigsaw(STREET_WIDTH - 1, 0, arm + mid, "east_up", STREET_NEXT, STREET, SIDE_STREETS_POOL, "minecraft:dirt_path")
    for z in (arm - 1 - frontage // 2, arm + STREET_WIDTH + frontage // 2):
        t.jigsaw(0, 1, z, "west_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
        t.jigsaw(STREET_WIDTH - 1, 1, z, "east_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
    lamp_post(t, 0, arm)
    lamp_post(t, STREET_WIDTH - 1, arm + STREET_WIDTH - 1)
    return t


def street_side(depth):
    """The start of a side street, from a side of a crossroad: depth + PLOT_MARGIN blocks with no plot. The homes of
    the crossroad (depth blocks deep) are on its 2 sides. The connector at the end targets the pool streets_next. A
    lamp post is at the end, on the east edge."""
    rng = random.Random(18)
    length = depth + PLOT_MARGIN
    t = Template(STREET_WIDTH, 4, length)
    street_path(t, rng, length)
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:dirt_path")
    t.jigsaw(mid, 0, length - 1, "south_up", STREET_NEXT, STREET, NEXT_STREETS_POOL, "minecraft:dirt_path")
    lamp_post(t, STREET_WIDTH - 1, length - 1)
    return t


# The tower piece: the tower of 5 x 5 blocks and its stair of STAIR_STEPS stairs and a path, along the north side.
TOWER_PIECE_LENGTH = TOWER + STAIR_STEPS + 1


def tower_piece():
    """A tower of the palisade with its stair. The outside of the template is to the west and to the north.

    The village structure turns the template for each side. The palisade continues along the north side of the
    stair (z = 0, from x = TOWER) and, at a corner, along the west side of the tower (x = 0, from z = TOWER).
    """
    rng = random.Random(15)
    t = Template(TOWER_PIECE_LENGTH, HEIGHT, TOWER)
    tower(t, rng, 0, 0)
    return t


GATE_WIDTH = 5
GATE_DEPTH = 3
GATE_HEIGHT = 7


def gate_piece():
    """A gate of 3 blocks in the palisade, with its 2 posts. The outside of the template is to the north (z = 0).

    The palisade line is z = 1. The path goes through the gate, from z = 0 to z = 2.
    """
    rng = random.Random(16)
    t = Template(GATE_WIDTH, GATE_HEIGHT, GATE_DEPTH)
    line = 1
    for x in range(1, GATE_WIDTH - 1):
        for z in range(GATE_DEPTH):
            t.set(x, 0, z, "minecraft:dirt_path")
            for y in range(1, 4):
                t.set(x, y, z, "minecraft:air")
        t.set(x, 1, line, "minecraft:spruce_fence_gate",
              {"facing": "north", "in_wall": "false", "open": "false", "powered": "false"})
        t.set(x, 4, line, "minecraft:spruce_planks")
        t.set(x, 5, line, "minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"})
    for x in (0, GATE_WIDTH - 1):
        t.set(x, 0, line, cobble(rng))
        for y in range(1, 6):
            t.set(x, y, line, "minecraft:stripped_spruce_log", LOG_Y)
        t.set(x, 6, line, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    return t


# ---------------------------------------------------------------- stone wall

# The stone wall of a village of the village tier and higher: the tower, the gate and the columns of the palisade in
# stone. A stone piece has the shape of its wooden piece: the same blocks with a collision shape, the same stairs and
# the same watch post. Thus the builders change a wooden piece into its stone piece block by block, and the archers,
# the villagers and the raiders walk on it as on the wooden piece. The biome variants change the stone: stone bricks,
# sandstone in the desert and mud bricks in the swamp.
#
# The stone of each culture (STONE_STYLES) gives the replacement of each wooden block of the tower and the gate:
# - a name: the block with the same properties.
# - a pair (name, ()): a block with no properties (see plain).
# - a function of the position and the properties: it gives the pair (name, properties).
# The other blocks stay: the cobblestone base, the fence gates, the dark oak roof, the lights and the watch post.
STONE = {
    "minecraft:spruce_log": ("minecraft:stone_bricks", ()),
    "minecraft:stripped_spruce_log": ("minecraft:stone_bricks", ()),
    "minecraft:spruce_planks": "minecraft:stone_bricks",
    "minecraft:spruce_slab": "minecraft:stone_brick_slab",
    "minecraft:spruce_stairs": "minecraft:stone_brick_stairs",
}


def norse_beam(_pos, props):
    """A stripped spruce log of a Valeholm stone piece: a post (axis y) is mossy stone bricks, and a beam (axis x or z)
    stays a beam of timber."""
    if dict(props).get("axis") == "y":
        return "minecraft:mossy_stone_bricks", ()
    return "minecraft:stripped_spruce_log", props


def norse_rubble(pos, _props):
    """A plank of a Valeholm stone piece: cobblestone, with some mossy cobblestone. The choice depends on the position
    only: each run of the script gives the same blocks."""
    x, y, z = pos
    mossy = random.Random(x * 1009 + y * 101 + z).random() < 0.3
    return ("minecraft:mossy_cobblestone" if mossy else "minecraft:cobblestone"), ()


# Valeholm: walls of rubble (cobblestone and mossy cobblestone), posts and corners of mossy stone bricks, beams of
# stripped spruce logs under the parapet, and slabs and stairs of mossy cobblestone. The roof of dark oak stays.
NORSE_STONE = {
    "minecraft:spruce_log": ("minecraft:mossy_stone_bricks", ()),
    "minecraft:stripped_spruce_log": norse_beam,
    "minecraft:spruce_planks": norse_rubble,
    "minecraft:spruce_slab": "minecraft:mossy_cobblestone_slab",
    "minecraft:spruce_stairs": "minecraft:mossy_cobblestone_stairs",
}


def sun_beam(_pos, props):
    """A stripped spruce log of a Sunreach stone piece: a post (axis y) is cut sandstone, and a beam (axis x or z) is
    a band of terracotta."""
    if dict(props).get("axis") == "y":
        return "minecraft:cut_sandstone", ()
    return "minecraft:terracotta", ()


# Sunreach: walls of smooth sandstone on a base of sandstone, pillars of cut sandstone at the corners and at the gate,
# a band of terracotta under the parapet, and slabs, stairs and the roof of smooth sandstone. The roof keeps the
# shape of the pyramid roof of the tower.
SUN_STONE = {
    "minecraft:cobblestone": "minecraft:sandstone",
    "minecraft:mossy_cobblestone": "minecraft:sandstone",
    "minecraft:spruce_log": ("minecraft:cut_sandstone", ()),
    "minecraft:stripped_spruce_log": sun_beam,
    "minecraft:spruce_planks": "minecraft:smooth_sandstone",
    "minecraft:spruce_slab": "minecraft:smooth_sandstone_slab",
    "minecraft:spruce_stairs": "minecraft:smooth_sandstone_stairs",
    "minecraft:dark_oak_stairs": "minecraft:smooth_sandstone_stairs",
    "minecraft:dark_oak_slab": "minecraft:smooth_sandstone_slab",
}
STONE_STYLES = {None: STONE, "valeholm": NORSE_STONE, "sunreach": SUN_STONE}
# The blocks of a stone column of the palisade of each culture: the block in place of the logs, the block in place
# of the fence of the point and the block of the base (see village_settings).
STONE_COLUMNS = {
    None: ("minecraft:stone_bricks", "minecraft:stone_brick_wall", "minecraft:cobblestone"),
    "valeholm": ("minecraft:mossy_stone_bricks", "minecraft:mossy_cobblestone_wall", "minecraft:cobblestone"),
    "sunreach": ("minecraft:smooth_sandstone", "minecraft:sandstone_wall", "minecraft:sandstone"),
}


def stone(t, culture=None):
    """The template in stone: each block of the stone of the culture (see STONE_STYLES) changes to its stone block."""
    blocks = STONE_STYLES[culture]
    out = Template(*t.size)
    for pos, ((name, props), nbt) in t.blocks.items():
        new = blocks.get(name, name)
        if callable(new):
            new_name, new_props = new(pos, props)
            out.blocks[pos] = ((new_name, tuple(new_props)), nbt)
        else:
            out.blocks[pos] = ((new[0], ()) if isinstance(new, tuple) else (new, props), nbt)
    return out


def stone_tower_piece(culture=None):
    """The stone tower: the tower of the palisade (see tower_piece) in the stone of the culture."""
    return stone(tower_piece(), culture)


def stone_gate_piece(culture=None):
    """The stone gate: the gate of the palisade (see gate_piece) in the stone of the culture, with its wooden fence
    gates."""
    return stone(gate_piece(), culture)


def stone_pieces(culture):
    """The stone pieces of a culture with a stone of its own, for its style in STYLES."""
    return {"stone/tower": functools.partial(stone_tower_piece, culture),
            "stone/gate": functools.partial(stone_gate_piece, culture)}


def check_stone_pieces():
    """Each stone piece of each culture has the shape of its wooden piece: at each position, the two blocks have the
    same collision shape (see collision). Stairs and slabs keep their properties."""
    for culture in STONE_STYLES:
        for wooden, stone_piece in ((tower_piece(), stone_tower_piece(culture)),
                                    (gate_piece(), stone_gate_piece(culture))):
            assert wooden.size == stone_piece.size
            assert wooden.blocks.keys() == stone_piece.blocks.keys()
            for pos, ((name, props), _) in wooden.blocks.items():
                (other, other_props), _ = stone_piece.blocks[pos]
                same = collision(name, dict(props)) == collision(other, dict(other_props))
                assert same, f"The stone block {other} of {culture or 'base'} at {pos} has another shape than {name}"


# ---------------------------------------------------------------- houses

W = 9   # x: 0..8
D = 9   # z: 0 = porch, 1..8 = body
H = 10


def building_sign(t, x, y, z, kind, facing="north", form="post", size=None):
    """The building sign of a kind (see tools/pixvox/building_signs.py). The form of the frame (see
    tools/pixvox/sign_frames.py): "post" on the ground, "wall" on an arm out of a wall (the facing points away from the
    wall), "hanging" under the block above. The post form is the default state of the block: the template has no form
    property for it. The size (see SIGN_SIZES): "small", "standard" or "large". With no size, the template has no
    size property. The culture of the piece gives the frame (see framed)."""
    t.set(x, y, z, f"{BLOCKS}:building_sign_{kind}", {"facing": facing, **({"form": form} if form != "post" else {}),
                                                     **({"size": size} if size else {})})


def house_shell(rng, wall_lower, wall_upper, sign, door=True, wide_front=False, depth=D):
    """Timber frame house: cobblestone base, frame of stripped spruce logs, gable roof over the porch.

    The building sign of the kind stands on the porch, next to the east porch post. With no sign kind, the porch has
    no sign. The body goes from z = 1 to z = depth - 1. A depth less than D leaves the back of the plot empty.
    """
    t = Template(W, H, D)
    t.fill(0, 1, 0, W - 1, H - 1, D - 1, "minecraft:air")
    # Porch and floor.
    for x in range(W):
        t.set(x, 0, 0, "minecraft:cobblestone" if x in (0, W - 1) else "minecraft:spruce_planks")
        for z in range(1, depth):
            edge = x in (0, W - 1) or z in (1, depth - 1)
            t.set(x, 0, z, cobble(rng) if edge else "minecraft:spruce_planks")
    # Walls.
    for x in range(W):
        for z in range(1, depth):
            if not (x in (0, W - 1) or z in (1, depth - 1)):
                continue
            corner = x in (0, W - 1) and z in (1, depth - 1)
            for y in range(1, 5):
                if corner or y == 4:
                    t.set(x, y, z, "minecraft:stripped_spruce_log",
                          LOG_Y if corner else {"axis": "x" if z in (1, depth - 1) else "z"})
                elif y == 1:
                    t.set(x, y, z, wall_lower(rng))
                else:
                    t.set(x, y, z, wall_upper(rng))
    # Windows.
    for z in (3, 6):
        if z < depth - 1:
            t.set(0, 2, z, "minecraft:glass_pane")
            t.set(W - 1, 2, z, "minecraft:glass_pane")
    for x in (2, 6):
        t.set(x, 2, depth - 1, "minecraft:glass_pane")
    # Front opening.
    mid = W // 2
    if wide_front:
        for x in (mid - 1, mid, mid + 1):
            for y in (1, 2, 3):
                t.set(x, y, 1, "minecraft:air")
    elif door:
        t.set(mid, 1, 1, "minecraft:spruce_door",
              {"facing": "north", "half": "lower", "hinge": "left", "open": "false", "powered": "false"})
        t.set(mid, 2, 1, "minecraft:spruce_door",
              {"facing": "north", "half": "upper", "hinge": "left", "open": "false", "powered": "false"})
        t.set(mid, 3, 1, "minecraft:stripped_spruce_log", {"axis": "x"})
    # Porch posts.
    for x in (0, W - 1):
        for y in range(1, 5):
            t.set(x, y, 0, "minecraft:spruce_fence")
    # Porch light: 2 wall torches on the front wall.
    for x in (mid - 2, mid + 2):
        t.set(x, 3, 0, *wall_torch("north"))
    # Gable roof (ridge along z), over the porch.
    for step in range(5):
        y = 5 + step
        left, right = step, W - 1 - step
        for z in range(depth):
            if left < right:
                t.set(left, y, z, "minecraft:dark_oak_stairs", stairs("east"))
                t.set(right, y, z, "minecraft:dark_oak_stairs", stairs("west"))
            elif left == right:
                t.set(left, y, z, "minecraft:dark_oak_slab", {"type": "bottom", "waterlogged": "false"})
        # Gable walls under the roof, at the front and the back of the body.
        for x in range(left + 1, right):
            for z in (1, depth - 1):
                t.set(x, y, z, wall_upper(rng))
    if sign:
        building_sign(t, W - 2, 1, 0, sign)
    # Jigsaw connector in the porch, facing out (north).
    t.jigsaw(mid, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def calcite(_rng):
    return "minecraft:calcite"


def lantern(t, x, y, z):
    t.set(x, y, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})


def bed(t, x, z_foot, color="blue", facing="south"):
    """A bed with the foot at (x, z_foot) and the head 1 block in the direction of facing: toward the back wall for
    "south", toward the east wall for "east"."""
    dx, dz = SIDES[facing]
    t.set(x, 1, z_foot, f"minecraft:{color}_bed", {"facing": facing, "part": "foot", "occupied": "false"})
    t.set(x + dx, 1, z_foot + dz, f"minecraft:{color}_bed", {"facing": facing, "part": "head", "occupied": "false"})


def cottage():
    rng = random.Random(2)
    t = house_shell(rng, cobble, calcite, "house")
    # 3 beds: each bed gives a place to an inhabitant of the village. A free floor block between 2 beds lets a
    # villager walk to the head of each bed.
    for x in (1, 3, 5):
        bed(t, x, 6, "red")
    t.set(6, 1, 7, "minecraft:crafting_table")
    t.set(7, 1, 6, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(4, 0, 4, "minecraft:spruce_planks")
    t.set(4, 1, 4, "minecraft:red_carpet")
    t.set(7, 1, 2, "minecraft:flower_pot")
    lantern(t, 1, 1, 2)
    lantern(t, 7, 1, 7)
    return t


def barracks():
    rng = random.Random(3)
    t = house_shell(rng, cobble, lambda r: "minecraft:spruce_planks", "barracks")
    for x in (1, 3, 5, 7):
        bed(t, x, 6, "blue")
    t.set(7, 1, 2, "minecraft:barrel", {"facing": "up", "open": "false"})
    t.set(1, 1, 2, BANNER, {"rotation": "4"})
    lantern(t, 4, 1, 4)
    return t


# The job sign of the blacksmith, on its house-workshop (the piece job_blacksmith).
BLACKSMITH = ("blacksmith", "minecraft:anvil")


def forge(home=False):
    """The forge: an open front, an anvil, a blast furnace, a furnace, a smithing table, a grindstone (the work block
    of the vanilla weaponsmith) and a water cauldron to cool the metal. The building sign of the forge stands next to
    the east porch post. The forge has no beds and no job sign: it is a building of the village, not a home with a job
    post.

    With home, the forge is the house-workshop of the blacksmith (the piece job_blacksmith): the building sign is the
    house sign, the job sign stands next to the west porch post, and 2 beds stand on the side walls (see home_beds)."""
    rng = random.Random(4)
    t = house_shell(rng, cobble, cobble, "house" if home else "forge", wide_front=True)
    if home:
        job_sign(t, 1, 1, 0, *BLACKSMITH)
    t.set(2, 1, 5, "minecraft:anvil", {"facing": "east"})
    t.set(5, 1, 7, "minecraft:blast_furnace", {"facing": "north", "lit": "false"})
    t.set(6, 1, 7, "minecraft:furnace", {"facing": "north", "lit": "false"})
    t.set(7, 1, 7, "minecraft:smithing_table")
    t.set(1, 1, 7, "minecraft:grindstone", {"face": "floor", "facing": "north"})
    t.set(7, 1, 3, "minecraft:water_cauldron", {"level": "3"})
    lantern(t, 1, 1, 2)
    if home:
        home_beds(t, (1, 4), (7, 4))
    return t


def storehouse():
    rng = random.Random(5)
    t = house_shell(rng, cobble, lambda r: "minecraft:spruce_planks", "storehouse")
    # Each barrel has a free floor block next to it: a villager can walk to it.
    for (x, z) in ((1, 7), (2, 6), (1, 6), (6, 6), (7, 6)):
        t.set(x, 1, z, "minecraft:barrel", {"facing": "up", "open": "false"})
    for (x, z) in ((6, 7), (7, 7), (5, 7)):
        t.set(x, 1, z, "minecraft:hay_block", LOG_Y)
    t.set(6, 2, 7, "minecraft:hay_block", LOG_Y)
    t.set(1, 1, 3, "minecraft:composter", {"level": "0"})
    lantern(t, 4, 1, 4)
    return t


def bank():
    """The bank: a small stone treasury, different from the houses.

    - Walls, flat roof and crenellated parapet of bank wall blocks: they resist explosions.
    - Front portico (z = 0..1) with two columns, an entablature and the bank sign.
    - Door in the middle of the front wall, narrow windows with iron bars.
    - Inside: a counter with iron bars (the teller windows) and the vault with the 4 bank chests on the back wall.
    """
    t = Template(W, H, D)
    t.fill(0, 1, 0, W - 1, H - 1, D - 1, "minecraft:air")
    front, back = 2, D - 1
    roof = 6
    # Floors: the portico, then the hall of the bank.
    for x in range(W):
        for z in range(0, front):
            t.set(x, 0, z, "minecraft:polished_deepslate")
        for z in range(front, D):
            edge = x in (0, W - 1) or z in (front, back)
            t.set(x, 0, z, BANK_WALL if edge else "minecraft:deepslate_tiles")
    # Walls and flat roof.
    for x in range(W):
        for z in range(front, D):
            if x in (0, W - 1) or z in (front, back):
                for y in range(1, roof):
                    t.set(x, y, z, BANK_WALL)
            t.set(x, roof, z, BANK_WALL)
    # Crenellated parapet.
    for x in range(W):
        for z in range(front, D):
            if (x in (0, W - 1) or z in (front, back)) and (x + z) % 2 == 0:
                t.set(x, roof + 1, z, BANK_WALL)
    # Door and windows.
    mid = W // 2
    t.set(mid, 1, front, "minecraft:dark_oak_door",
          {"facing": "north", "half": "lower", "hinge": "left", "open": "false", "powered": "false"})
    t.set(mid, 2, front, "minecraft:dark_oak_door",
          {"facing": "north", "half": "upper", "hinge": "left", "open": "false", "powered": "false"})
    for x in (2, W - 3):
        t.set(x, 2, front, "minecraft:iron_bars")
        t.set(x, 3, front, "minecraft:iron_bars")
    for z in (4, 6):
        for x in (0, W - 1):
            t.set(x, 2, z, "minecraft:iron_bars")
            t.set(x, 3, z, "minecraft:iron_bars")
    # Portico: two columns, the entablature, the parapet edge, lights and banners.
    for x in (1, W - 2):
        t.set(x, 1, 0, "minecraft:chiseled_deepslate")
        for y in range(2, roof - 1):
            t.set(x, y, 0, "minecraft:polished_basalt", LOG_Y)
    for x in range(W):
        for z in range(0, front):
            t.set(x, roof - 1, z, "minecraft:polished_deepslate")
        t.set(x, roof, 0, "minecraft:deepslate_tile_slab", {"type": "bottom", "waterlogged": "false"})
        t.set(x, roof, 1, "minecraft:deepslate_tile_slab", {"type": "bottom", "waterlogged": "false"})
    for x in (2, W - 3):
        t.set(x, roof - 2, 1, "minecraft:lantern", {"hanging": "true", "waterlogged": "false"})
    for x in (mid - 1, mid + 1):
        t.set(x, 3, 1, WALL_BANNER, {"facing": "north"})
    building_sign(t, W - 3, 1, 0, "bank")
    # Inside: carpet to the counter, the counter with the teller windows, the vault.
    for z in range(front + 1, 5):
        t.set(mid, 1, z, "minecraft:red_carpet")
    for x in range(1, W - 1):
        if x != mid:
            t.set(x, 1, 5, "minecraft:polished_deepslate_slab", {"type": "top", "waterlogged": "false"})
            t.set(x, 2, 5, "minecraft:iron_bars")
    for x in (2, 3, 5, 6):
        t.set(x, 1, back - 1, BANK_CHEST)
    lantern(t, 1, 1, front + 1)
    lantern(t, W - 2, 1, front + 1)
    t.set(mid, roof - 1, 6, "minecraft:lantern", {"hanging": "true", "waterlogged": "false"})
    # Jigsaw connector in the portico, facing out (north).
    t.jigsaw(mid, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


# ---------------------------------------------------------------- Valeholm style (Norse)

# A deep long house: the gable end and the door face the street (z = 0 is the porch), the body goes deep into the plot.
LW = 9    # x: 0..8
LD = 17   # z: 0 = porch, 1..16 = body
LH = 16
# A side long house: the long side and the door face the street (z = 0 is the porch), the body goes along the street.
SL = 17   # x: 0..16
SD = 10   # z: 0 = porch, 1..9 = body
# The walls go up to this layer. The roof starts above it.
LONG_WALL_TOP = 3
# A Norse street: a segment of 21 blocks with 2 plots on each side, for the long houses.
NORSE_STREET_LENGTH = 21
NORSE_PLOTS = (6, 16)
# A short Norse street for small ground: a segment of 13 blocks with 1 plot on each side (StreetStyle.shortSegment).
NORSE_SHORT_LENGTH = 13
NORSE_SHORT_PLOTS = (8,)


def steep_roof_top(across, width):
    """The layer of the top block of a steep roof over a row across the house: the roof goes up by 2 blocks for each
    block to the ridge."""
    k = min(across, width - 1 - across)
    return LONG_WALL_TOP + 2 + 2 * k


def unlit_campfire(facing="north"):
    return "minecraft:campfire", {"facing": facing, "lit": "false", "signal_fire": "false", "waterlogged": "false"}


def long_house_shell(rng, sign, wall_lower, door=True, wide_front=False, depth=LD, hearth=True):
    """A deep Norse long house: a base of cobblestone, walls of horizontal spruce logs between posts of stripped spruce
    logs, a steep roof of dark oak with a ridge along the house, and carved horns at the ends of the ridge.

    The building sign of the kind stands on the porch, next to the east porch post. With hearth, a hearth of stone
    bricks is in the middle of the body, with a campfire that is not lit. The body goes from z = 1 to z = depth - 1. A
    depth less than LD leaves the back of the plot empty.

    The ridge is a row of planks with no slab on it, and the middle horn stands on these planks. A builder stands on a
    scaffolding in the house to place the ridge (see ConstructionPlanner). A slab on the ridge has no position to stand
    for a builder: a builder does not stand on the 1-block strips of the roof stairs.
    """
    t = Template(LW, LH, LD)
    t.fill(0, 1, 0, LW - 1, LH - 1, LD - 1, "minecraft:air")
    mid = LW // 2
    # Porch and floor.
    for x in range(LW):
        t.set(x, 0, 0, "minecraft:cobblestone" if x in (0, LW - 1) else "minecraft:spruce_planks")
        for z in range(1, depth):
            edge = x in (0, LW - 1) or z in (1, depth - 1)
            t.set(x, 0, z, cobble(rng) if edge else "minecraft:spruce_planks")
    # Walls: posts at the corners and every 4 blocks along the sides, logs between them.
    for x in range(LW):
        for z in range(1, depth):
            side = x in (0, LW - 1)
            end = z in (1, depth - 1)
            if not (side or end):
                continue
            post = (side and end) or (side and (z - 1) % 4 == 0) or (end and x == mid)
            for y in range(1, LONG_WALL_TOP + 1):
                if post:
                    t.set(x, y, z, "minecraft:stripped_spruce_log", LOG_Y)
                elif y == 1:
                    t.set(x, y, z, wall_lower(rng))
                else:
                    t.set(x, y, z, "minecraft:spruce_log", {"axis": "z" if side else "x"})
    # Small windows on the sides.
    for z in (3, 7, 11, 15):
        if z < depth - 1:
            for x in (0, LW - 1):
                t.set(x, 2, z, "minecraft:glass_pane")
    # Front opening.
    if wide_front:
        for x in (mid - 1, mid, mid + 1):
            for y in (1, 2):
                t.set(x, y, 1, "minecraft:air")
    elif door:
        t.set(mid, 1, 1, "minecraft:spruce_door",
              {"facing": "north", "half": "lower", "hinge": "left", "open": "false", "powered": "false"})
        t.set(mid, 2, 1, "minecraft:spruce_door",
              {"facing": "north", "half": "upper", "hinge": "left", "open": "false", "powered": "false"})
        t.set(mid, 3, 1, "minecraft:stripped_spruce_log", {"axis": "x"})
    # Porch posts.
    for x in (0, LW - 1):
        for y in range(1, LONG_WALL_TOP + 1):
            t.set(x, y, 0, "minecraft:spruce_fence")
    # Porch light: 2 wall torches on the front wall.
    for x in (mid - 2, mid + 2):
        t.set(x, 2, 0, *wall_torch("north"))
    # Steep roof (ridge along z), over the porch.
    for x in range(LW):
        top = steep_roof_top(x, LW)
        for z in range(depth):
            t.set(x, top - 1, z, "minecraft:dark_oak_planks")
            if x != mid:
                t.set(x, top, z, "minecraft:dark_oak_stairs", stairs("east" if x < mid else "west"))
        # Gable walls under the roof, at the front and the back of the body.
        if 0 < x < LW - 1:
            for y in range(LONG_WALL_TOP + 1, top - 1):
                for z in (1, depth - 1):
                    t.set(x, y, z, "minecraft:spruce_planks")
    # Carved horns at the 2 ends of the ridge.
    for z in (0, depth - 1):
        for x in (mid - 1, mid + 1):
            t.set(x, steep_roof_top(x, LW) + 1, z, "minecraft:spruce_fence")
            t.set(x, steep_roof_top(x, LW) + 2, z, "minecraft:spruce_fence")
        t.set(mid, steep_roof_top(mid, LW), z, "minecraft:spruce_fence")
    # Long hearth in the middle of the body, and a lantern under the ridge.
    middle = depth // 2
    if hearth:
        for z in range(middle - 2, middle + 3):
            t.set(mid, 0, z, "minecraft:stone_bricks")
        t.set(mid, 1, middle, *unlit_campfire())
    t.set(mid, steep_roof_top(mid, LW) - 2, middle + 4 if hearth else middle, "minecraft:lantern",
          {"hanging": "true", "waterlogged": "false"})
    building_sign(t, LW - 2, 1, 0, sign)
    # Jigsaw connector in the porch, facing out (north).
    t.jigsaw(mid, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def side_house_shell(rng, sign, wall_lower):
    """A side Norse long house: the same walls and roof as a deep long house, with the ridge along the street and the
    door in the middle of the long side. A small porch with 2 posts is in front of the door. The hearth is in the
    middle of the body, along the ridge. The ridge is a row of planks with no slab on it, as on a deep long house.
    """
    t = Template(SL, LH, SD)
    t.fill(0, 1, 1, SL - 1, LH - 1, SD - 1, "minecraft:air")
    mid = SL // 2
    ridge = (SD + 1) // 2   # the body is z = 1..SD - 1
    # Porch in front of the door.
    for x in range(mid - 3, mid + 4):
        t.set(x, 0, 0, "minecraft:cobblestone" if x in (mid - 3, mid + 3) else "minecraft:spruce_planks")
        for y in range(1, 4):
            t.set(x, y, 0, "minecraft:air")
    # Floor.
    for x in range(SL):
        for z in range(1, SD):
            edge = x in (0, SL - 1) or z in (1, SD - 1)
            t.set(x, 0, z, cobble(rng) if edge else "minecraft:spruce_planks")
    # Walls.
    for x in range(SL):
        for z in range(1, SD):
            long_side = z in (1, SD - 1)
            end = x in (0, SL - 1)
            if not (long_side or end):
                continue
            post = (long_side and end) or (long_side and x % 4 == 0) or (end and z == ridge)
            for y in range(1, LONG_WALL_TOP + 1):
                if post:
                    t.set(x, y, z, "minecraft:stripped_spruce_log", LOG_Y)
                elif y == 1:
                    t.set(x, y, z, wall_lower(rng))
                else:
                    t.set(x, y, z, "minecraft:spruce_log", {"axis": "x" if long_side else "z"})
    # Windows on the long sides.
    for x in (2, 6, SL - 7, SL - 3):
        for z in (1, SD - 1):
            if x not in (mid - 1, mid, mid + 1):
                t.set(x, 2, z, "minecraft:glass_pane")
    # Door in the middle of the front side.
    t.set(mid, 1, 1, "minecraft:spruce_door",
          {"facing": "north", "half": "lower", "hinge": "left", "open": "false", "powered": "false"})
    t.set(mid, 2, 1, "minecraft:spruce_door",
          {"facing": "north", "half": "upper", "hinge": "left", "open": "false", "powered": "false"})
    t.set(mid, 3, 1, "minecraft:stripped_spruce_log", {"axis": "x"})
    for x in (mid - 3, mid + 3):
        for y in range(1, LONG_WALL_TOP + 1):
            t.set(x, y, 0, "minecraft:spruce_fence")
    for x in (mid - 2, mid + 2):
        t.set(x, 2, 0, *wall_torch("north"))
    # Steep roof (ridge along x). The eave goes over the porch.
    for z in range(1, SD):
        top = steep_roof_top(z - 1, SD - 1)
        for x in range(SL):
            t.set(x, top - 1, z, "minecraft:dark_oak_planks")
            if z != ridge:
                t.set(x, top, z, "minecraft:dark_oak_stairs", stairs("south" if z < ridge else "north"))
        if 1 < z < SD - 1:
            for y in range(LONG_WALL_TOP + 1, top - 1):
                for x in (0, SL - 1):
                    t.set(x, y, z, "minecraft:spruce_planks")
    for x in range(SL):
        t.set(x, LONG_WALL_TOP + 1, 0, "minecraft:dark_oak_stairs", stairs("south"))
    # Carved horns at the 2 ends of the ridge.
    for x in (0, SL - 1):
        for z in (ridge - 1, ridge + 1):
            t.set(x, steep_roof_top(z - 1, SD - 1) + 1, z, "minecraft:spruce_fence")
            t.set(x, steep_roof_top(z - 1, SD - 1) + 2, z, "minecraft:spruce_fence")
        t.set(x, steep_roof_top(ridge - 1, SD - 1), ridge, "minecraft:spruce_fence")
    # Long hearth along the ridge.
    for x in range(mid - 3, mid + 4):
        t.set(x, 0, ridge, "minecraft:stone_bricks")
    t.set(mid, 1, ridge, *unlit_campfire("east"))
    t.set(mid + 4, steep_roof_top(ridge - 1, SD - 1) - 2, ridge, "minecraft:lantern",
          {"hanging": "true", "waterlogged": "false"})
    building_sign(t, mid + 2, 1, 0, sign)
    # Jigsaw connector in the porch, facing out (north).
    t.jigsaw(mid, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def norse_cottage():
    rng = random.Random(12)
    t = long_house_shell(rng, "house", cobble)
    # 3 beds: each bed gives a place to an inhabitant of the village.
    for x in (1, 2, LW - 2):
        bed(t, x, LD - 4, "blue")
    t.set(LW - 2, 1, 3, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(1, 1, 3, "minecraft:crafting_table")
    t.set(LW - 2, 1, 9, "minecraft:barrel", {"facing": "up", "open": "false"})
    t.set(1, 1, 9, "minecraft:loom", {"facing": "east"})
    lantern(t, 1, 1, 6)
    return t


def norse_cottage_side():
    rng = random.Random(22)
    t = side_house_shell(rng, "house", cobble)
    # 3 beds along the back wall, with a free floor block next to the head of each bed.
    for x in (2, 4, SL - 3):
        bed(t, x, SD - 3, "blue")
    t.set(1, 1, 2, "minecraft:crafting_table")
    t.set(SL - 2, 1, 2, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(SL - 2, 1, SD - 2, "minecraft:barrel", {"facing": "up", "open": "false"})
    lantern(t, 1, 1, SD - 2)
    return t


def norse_barracks():
    rng = random.Random(13)
    t = long_house_shell(rng, "barracks", cobble)
    for x in (1, 2, LW - 3, LW - 2):
        bed(t, x, LD - 4, "red")
    for z in (3, 5):
        t.set(1, 1, z, "minecraft:barrel", {"facing": "up", "open": "false"})
    t.set(LW - 2, 1, 3, BANNER, {"rotation": "4"})
    for z in (6, 10):
        t.set(1, 1, z, "minecraft:spruce_fence")
        t.set(LW - 2, 1, z, "minecraft:spruce_fence")
    lantern(t, 1, 1, 8)
    return t


def norse_forge():
    rng = random.Random(14)
    t = long_house_shell(rng, "forge", cobble, wide_front=True)
    forge_tools(t, LW, LD)
    return t


def forge_tools(t, width, depth):
    """The tools of a forge in a house of width x depth blocks with an open front: an anvil, a blast furnace, a
    furnace, a smithing table, a grindstone (the work block of the vanilla weaponsmith), a water cauldron and a
    lantern. The Valeholm forge (norse_forge) and the blacksmith of the styles (style_smithy) use these tools. The
    places of the beds of a house-workshop (the beds of WorkshopStyle) stay free."""
    t.set(2, 1, 4, "minecraft:anvil", {"facing": "east"})
    t.set(width - 2, 1, depth - 3, "minecraft:blast_furnace", {"facing": "west", "lit": "false"})
    t.set(width - 2, 1, depth - 4, "minecraft:furnace", {"facing": "west", "lit": "false"})
    t.set(1, 1, depth - 3, "minecraft:smithing_table")
    t.set(1, 1, depth - 4, "minecraft:grindstone", {"face": "floor", "facing": "east"})
    t.set(width - 2, 1, 3, "minecraft:water_cauldron", {"level": "3"})
    lantern(t, 1, 1, 7)


def norse_storehouse():
    rng = random.Random(15)
    t = long_house_shell(rng, "storehouse", cobble)
    for z in range(LD - 6, LD - 1):
        t.set(1, 1, z, "minecraft:barrel", {"facing": "up", "open": "false"})
        t.set(LW - 2, 1, z, "minecraft:barrel", {"facing": "up", "open": "false"})
    for (x, z) in ((1, 3), (1, 4), (LW - 2, 3)):
        t.set(x, 1, z, "minecraft:hay_block", LOG_Y)
    t.set(1, 2, 3, "minecraft:hay_block", LOG_Y)
    t.set(LW - 2, 1, 4, "minecraft:composter", {"level": "0"})
    lantern(t, 1, 1, 7)
    return t


def norse_storehouse_side():
    rng = random.Random(25)
    t = side_house_shell(rng, "storehouse", cobble)
    for x in range(1, 6):
        t.set(x, 1, SD - 2, "minecraft:barrel", {"facing": "up", "open": "false"})
    for x in range(SL - 6, SL - 1):
        t.set(x, 1, SD - 2, "minecraft:hay_block", LOG_Y)
    t.set(1, 1, 2, "minecraft:composter", {"level": "0"})
    lantern(t, SL - 2, 1, 2)
    return t


def norse_street(bank=False, next_street=False):
    """A Norse street along z: a segment of NORSE_STREET_LENGTH blocks with 2 plots on each side (NORSE_PLOTS), for
    the long houses. The segment to the north has the plot of the bank on its west side, near the plaza. The other
    plots target the pool of the houses: the plan chooses the building of each plot (see VillagePlanPieces). With
    next_street, the connector at the end of the segment targets the pool streets_next (see street_cross)."""
    rng = random.Random(32 if bank else 33)
    t = Template(STREET_WIDTH, 4, NORSE_STREET_LENGTH)
    street_path(t, rng, NORSE_STREET_LENGTH)
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:dirt_path")
    t.jigsaw(mid, 0, NORSE_STREET_LENGTH - 1, "south_up", STREET_NEXT, STREET,
             NEXT_STREETS_POOL if next_street else STREET_ENDS_POOL, "minecraft:dirt_path")
    for i, z in enumerate(NORSE_PLOTS):
        west = BANK_POOL if bank and i == 0 else HOUSE_POOL
        t.jigsaw(0, 1, z, "west_up", PLOT, HOUSE_FRONT, west, "minecraft:air")
        t.jigsaw(STREET_WIDTH - 1, 1, z, "east_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
    lamp_post(t, STREET_WIDTH - 1, NORSE_PLOTS[0] + 5)
    lamp_post(t, 0, NORSE_STREET_LENGTH - 1)
    return t


def norse_short_street():
    """A short Norse street along z: a segment of NORSE_SHORT_LENGTH blocks with 1 plot on each side
    (NORSE_SHORT_PLOTS), for small ground. The plan puts it where the segment of NORSE_STREET_LENGTH blocks does not
    fit. The connector at the end of the segment targets the pool streets_next."""
    rng = random.Random(34)
    t = Template(STREET_WIDTH, 4, NORSE_SHORT_LENGTH)
    street_path(t, rng, NORSE_SHORT_LENGTH)
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:dirt_path")
    t.jigsaw(mid, 0, NORSE_SHORT_LENGTH - 1, "south_up", STREET_NEXT, STREET, NEXT_STREETS_POOL,
             "minecraft:dirt_path")
    for z in NORSE_SHORT_PLOTS:
        t.jigsaw(0, 1, z, "west_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
        t.jigsaw(STREET_WIDTH - 1, 1, z, "east_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
    lamp_post(t, STREET_WIDTH - 1, NORSE_SHORT_LENGTH - 1)
    return t

# ---------------------------------------------------------------- Sunreach style (desert and Mediterranean)

# A flat house: the door faces the street (z = 0 is the porch with its awning).
FW = 9    # x: 0..8
FD = 11   # z: 0 = porch, 1..10 = body
# A courtyard house: rooms around a courtyard open to the sky.
CW = 13   # x: 0..12
CD = 13   # z: 0 = porch, 1..12 = body
FH = 7
# The walls go up to this layer. The flat roof is the layer above it, and the parapet the layer above the roof.
FLAT_WALL_TOP = 3


def awning(t, mid):
    """A striped awning of wool over the porch, on 2 posts."""
    for x in range(mid - 2, mid + 3):
        t.set(x, FLAT_WALL_TOP, 0, "minecraft:orange_wool" if (x - mid) % 2 == 0 else "minecraft:white_wool")
    for x in (mid - 2, mid + 2):
        for y in range(1, FLAT_WALL_TOP):
            t.set(x, y, 0, "minecraft:spruce_fence")


def flat_house_shell(rng, sign, width, depth, wide_front=False, courtyard=False):
    """A Sunreach house: walls of smooth sandstone with pillars of cut sandstone at the corners, a band of terracotta,
    a flat roof with a parapet, small windows with iron bars and a striped awning over the door.

    With a courtyard, the rooms go around a courtyard open to the sky, with a basin in the middle: the inner walls have
    an opening on each side.
    """
    t = Template(width, FH, depth)
    t.fill(0, 1, 1, width - 1, FH - 1, depth - 1, "minecraft:air")
    mid = width // 2
    # Porch.
    for x in range(mid - 2, mid + 3):
        t.set(x, 0, 0, "minecraft:smooth_sandstone")
        for y in range(1, FLAT_WALL_TOP + 1):
            t.set(x, y, 0, "minecraft:air")
    # Floor.
    for x in range(width):
        for z in range(1, depth):
            edge = x in (0, width - 1) or z in (1, depth - 1)
            t.set(x, 0, z, "minecraft:sandstone" if edge else "minecraft:smooth_sandstone")
    # Outer walls.
    for x in range(width):
        for z in range(1, depth):
            if not (x in (0, width - 1) or z in (1, depth - 1)):
                continue
            corner = x in (0, width - 1) and z in (1, depth - 1)
            for y in range(1, FLAT_WALL_TOP + 1):
                if corner:
                    t.set(x, y, z, "minecraft:cut_sandstone")
                elif y == FLAT_WALL_TOP:
                    t.set(x, y, z, "minecraft:terracotta")
                else:
                    t.set(x, y, z, "minecraft:smooth_sandstone")
    # Courtyard: inner walls with an opening on each side, and a basin.
    inner = None
    if courtyard:
        inner = (4, 5, width - 5, depth - 5)   # min x, min z, max x, max z of the open court: rooms of 2 blocks
        x0, z0, x1, z1 = inner
        for x in range(x0 - 1, x1 + 2):
            for z in range(z0 - 1, z1 + 2):
                wall = x in (x0 - 1, x1 + 1) or z in (z0 - 1, z1 + 1)
                if not wall:
                    continue
                opening = x == (x0 + x1) // 2 or z == (z0 + z1) // 2
                for y in range(1, FLAT_WALL_TOP + 1):
                    if opening and y < FLAT_WALL_TOP:
                        continue
                    t.set(x, y, z, "minecraft:terracotta" if y == FLAT_WALL_TOP else "minecraft:smooth_sandstone")
        cx, cz = (x0 + x1) // 2, (z0 + z1) // 2
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                t.set(x, 0, z, "minecraft:cut_sandstone")
        t.set(cx, 0, cz, "minecraft:smooth_sandstone")
        t.set(cx, 1, cz, "minecraft:water_cauldron", {"level": "3"})
        for x, z in ((x0, z0), (x1, z1)):
            t.set(x, 1, z, "minecraft:potted_cactus")
    # Windows with iron bars.
    for z in range(3, depth - 2, 4):
        for x in (0, width - 1):
            t.set(x, 2, z, "minecraft:iron_bars")
    for x in (2, width - 3):
        t.set(x, 2, depth - 1, "minecraft:iron_bars")
    # Front opening.
    if wide_front:
        for x in (mid - 1, mid, mid + 1):
            for y in (1, 2):
                t.set(x, y, 1, "minecraft:air")
    else:
        t.set(mid, 1, 1, "minecraft:spruce_door",
              {"facing": "north", "half": "lower", "hinge": "left", "open": "false", "powered": "false"})
        t.set(mid, 2, 1, "minecraft:spruce_door",
              {"facing": "north", "half": "upper", "hinge": "left", "open": "false", "powered": "false"})
    awning(t, mid)
    # Flat roof and parapet. The courtyard stays open.
    for x in range(width):
        for z in range(1, depth):
            if inner and inner[0] <= x <= inner[2] and inner[1] <= z <= inner[3]:
                continue
            t.set(x, FLAT_WALL_TOP + 1, z, "minecraft:smooth_sandstone")
            if x in (0, width - 1) or z in (1, depth - 1):
                if (x + z) % 2 == 0:
                    t.set(x, FLAT_WALL_TOP + 2, z, "minecraft:sandstone_wall")
                else:
                    t.set(x, FLAT_WALL_TOP + 2, z, "minecraft:smooth_sandstone_slab",
                          {"type": "bottom", "waterlogged": "false"})
    # Lights: on the front wall, next to the door. An open front has no wall there: the torches go outside the awning.
    for x in ((mid - 3, mid + 3) if wide_front else (mid - 1, mid + 1)):
        t.set(x, 2, 0, *wall_torch("north"))
    # The house sign stands east of the awning: the awning leaves no space for a sign of 1.5 blocks under it.
    building_sign(t, mid + 3, 1, 0, sign)
    # Jigsaw connector in the porch, facing out (north).
    t.jigsaw(mid, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def sun_cottage():
    rng = random.Random(42)
    t = flat_house_shell(rng, "house", FW, FD)
    # 3 beds: each bed gives a place to an inhabitant of the village. A free floor block next to the head of each bed
    # lets a villager walk to it.
    for x in (1, 3, FW - 2):
        bed(t, x, FD - 3, "orange")
    t.set(1, 1, 2, "minecraft:crafting_table")
    t.set(FW - 2, 1, 2, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(1, 1, 5, "minecraft:decorated_pot", {"cracked": "false", "facing": "east", "waterlogged": "false"})
    t.set(FW - 2, 1, 5, "minecraft:flower_pot")
    lantern(t, 1, 1, 4)
    lantern(t, FW - 2, 1, 6)
    return t


def sun_cottage_courtyard():
    rng = random.Random(43)
    t = flat_house_shell(rng, "house", CW, CD, courtyard=True)
    # 3 beds in the back rooms, with a free floor block next to the head of each bed.
    for x in (1, 3, CW - 2):
        bed(t, x, CD - 3, "orange")
    t.set(1, 1, 2, "minecraft:crafting_table")
    t.set(CW - 2, 1, 2, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(1, 1, 6, "minecraft:decorated_pot", {"cracked": "false", "facing": "east", "waterlogged": "false"})
    lantern(t, 1, 1, 4)
    lantern(t, CW - 2, 1, 6)
    return t


def sun_barracks():
    rng = random.Random(44)
    t = flat_house_shell(rng, "barracks", CW, CD, courtyard=True)
    # A free floor block next to the head of each bed lets a villager walk to it.
    for x in (1, 3, CW - 4, CW - 2):
        bed(t, x, CD - 3, "red")
    t.set(1, 1, 2, "minecraft:barrel", {"facing": "up", "open": "false"})
    t.set(CW - 2, 1, 2, BANNER, {"rotation": "4"})
    t.set(1, 1, 6, "minecraft:barrel", {"facing": "up", "open": "false"})
    lantern(t, 1, 1, 4)
    lantern(t, CW - 2, 1, 6)
    return t


def sun_forge():
    rng = random.Random(45)
    t = flat_house_shell(rng, "forge", FW, FD, wide_front=True)
    t.set(2, 1, 4, "minecraft:anvil", {"facing": "east"})
    t.set(FW - 2, 1, FD - 2, "minecraft:blast_furnace", {"facing": "west", "lit": "false"})
    t.set(FW - 2, 1, FD - 3, "minecraft:furnace", {"facing": "west", "lit": "false"})
    t.set(1, 1, FD - 2, "minecraft:smithing_table")
    t.set(1, 1, FD - 3, "minecraft:grindstone", {"face": "floor", "facing": "east"})
    t.set(FW - 2, 1, 3, "minecraft:water_cauldron", {"level": "3"})
    lantern(t, 1, 1, 6)
    return t


def sun_storehouse():
    rng = random.Random(46)
    t = flat_house_shell(rng, "storehouse", CW, CD, courtyard=True)
    for x in range(1, 5):
        t.set(x, 1, CD - 2, "minecraft:barrel", {"facing": "up", "open": "false"})
    for x in range(CW - 5, CW - 1):
        t.set(x, 1, CD - 2, "minecraft:decorated_pot", {"cracked": "false", "facing": "north", "waterlogged": "false"})
    for z in (2, 3):
        t.set(1, 1, z, "minecraft:hay_block", LOG_Y)
    t.set(CW - 2, 1, 2, "minecraft:composter", {"level": "0"})
    lantern(t, 1, 1, 5)
    return t

# ---------------------------------------------------------------- maritime pieces

def weathered(rng):
    """The lower wall of a maritime building: mossy cobblestone and stone. The processor of the maritime variants
    replaces the stone by the mossy stone of Immersive Weathering, when the mod is present."""
    return "minecraft:mossy_cobblestone" if rng.random() < 0.6 else "minecraft:stone"


def planks(_rng):
    return "minecraft:spruce_planks"


def stone_base(t):
    """A row of stone slabs on the porch, between the posts: the quay of a maritime building."""
    for x in range(1, W - 1):
        if t.get(x, 0, 0) == "minecraft:spruce_planks":
            t.set(x, 0, 0, "minecraft:stone_slab", {"type": "double", "waterlogged": "false"})


def iron_windows(t):
    """Iron bars in the side windows: the processor of the maritime variants rusts them, when Immersive Weathering is
    present."""
    for z in (3, 6):
        t.set(0, 2, z, "minecraft:iron_bars")
        t.set(W - 1, 2, z, "minecraft:iron_bars")


def fishing_hut():
    """The home of a family of fishers: 2 beds, the barrels of the catch, a smoker and the nets on the walls. The job sign
    of the fisher stands next to the west porch post: the hut is also the building of the fisher."""
    rng = random.Random(21)
    t = house_shell(rng, weathered, planks, "house")
    iron_windows(t)
    # A free floor block between the 2 beds lets a villager walk to the head of each bed.
    for x in (1, 3):
        bed(t, x, 6, "cyan")
    t.set(7, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "false"})
    t.set(6, 1, 7, "minecraft:barrel", {"facing": "up", "open": "false"})
    t.set(7, 1, 5, "minecraft:barrel", {"facing": "up", "open": "false"})
    t.set(7, 1, 2, "minecraft:water_cauldron", {"level": "3"})
    # The nets: cobwebs high on the walls, over the free floor: on the back wall between the 2 beds and east of the
    # lantern, and on the west wall in front of the beds. A player on the floor walks under them. No net is over a bed
    # or another block that a player stands on.
    for x, z in ((2, 7), (5, 7), (1, 4)):
        t.set(x, 3, z, "minecraft:cobweb")
    lantern(t, 4, 1, 7)
    lantern(t, 1, 1, 2)
    stone_base(t)
    job_sign(t, 1, 1, 0, "fisher", "minecraft:cod")
    return t


def fish_market():
    """The fish market: an open hall with the stalls of the catch."""
    rng = random.Random(22)
    t = house_shell(rng, weathered, planks, "market", wide_front=True)
    iron_windows(t)
    # The stalls: a counter of slabs, with the barrels and the water tanks of the catch.
    for x in (1, 2, 6, 7):
        t.set(x, 1, 4, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    for x in (1, 7):
        t.set(x, 1, 5, "minecraft:water_cauldron", {"level": "3"})
    for (x, z) in ((1, 7), (2, 7), (6, 7), (7, 7)):
        t.set(x, 1, z, "minecraft:barrel", {"facing": "up", "open": "false"})
    t.set(4, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "false"})
    t.set(2, 1, 5, "minecraft:blue_carpet")
    t.set(6, 1, 5, "minecraft:blue_carpet")
    lantern(t, 4, 1, 4)
    stone_base(t)
    return t


def smokehouse():
    """The smokehouse: the smokers and the racks of the fish of the village."""
    rng = random.Random(23)
    t = house_shell(rng, weathered, weathered, "storehouse")
    iron_windows(t)
    for x in (2, 4, 6):
        t.set(x, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "false"})
    # The racks: chains from the roof beam, over the smokers.
    for x in (2, 4, 6):
        t.set(x, 3, 6, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    # The barrels in the back corners have a free floor block in front of them: a villager can walk to them.
    for (x, z) in ((1, 7), (7, 7), (1, 5), (7, 5)):
        t.set(x, 1, z, "minecraft:barrel", {"facing": "up", "open": "false"})
    t.set(1, 1, 2, "minecraft:composter", {"level": "0"})
    lantern(t, 4, 1, 3)
    stone_base(t)
    return t

# ---------------------------------------------------------------- job buildings

JOB_SIGN = f"{BLOCKS}:job_sign"
# A job building: a shed on the street (z = 0 is the porch, z = 1..SHED_DEPTH - 1 is the body) and a garden behind it,
# with a fence around the garden.
SHED_DEPTH = 5
GARDEN_Z = range(SHED_DEPTH, D - 1)
GARDEN_X = range(1, W - 1)
# The water of a field, in the middle of the garden.
WATER = (W // 2, SHED_DEPTH + 1)
GRASS = ("minecraft:grass_block", {"snowy": "false"})
FARMLAND = ("minecraft:farmland", {"moisture": "7"})


# The beds of a house-workshop: each job building is the home of a household that does the job. Each job building has
# HOME_BEDS beds, and each bed gives a place to an inhabitant of the village (see VillageBeds).
HOME_BEDS = 2
HOME_BED_COLOR = "brown"


def home_beds(t, *feet, facing="south"):
    """The HOME_BEDS beds of a house-workshop: the foot (x, z) of each bed, and the direction of its head. A foot
    (x, z, facing) gives the direction of its bed. A bed stands next to a free floor block, so that an inhabitant can
    go to it."""
    assert len(feet) == HOME_BEDS, feet
    for foot in feet:
        bed(t, foot[0], foot[1], HOME_BED_COLOR, foot[2] if len(foot) > 2 else facing)


def job_sign(t, x, y, z, job, icon, facing="north", emblem=None):
    """The job sign of a building: the job id (the name of the job file), the icon item and, for a building with an
    emblem that is not the emblem of the job, the emblem id (see JobSignBlockEntity)."""
    t.set(x, y, z, JOB_SIGN, {"facing": facing},
          {"id": JOB_SIGN, "job": job, "icon": icon, **({"emblem": emblem} if emblem else {})})


# The frame of the signs of the pieces of each culture (BuildingSignBlock.FRAME, see tools/pixvox/sign_frames.py). The
# other pieces keep the default frame "ashmark": their templates have no frame property.
SIGN_FRAMES = {"valeholm": "valeholm", "sunreach": "sunreach"}


def framed(t, culture, blades=True, others=()):
    """The template with the job sign and the home sign on an arm over the street (see street_blades, not for the
    cave pieces: blades False), with the frame of the culture on each job sign and building sign, and with the size of
    each sign (see sized). The others are the templates of the other steps of a home that grows in place (see
    step_family)."""
    if blades:
        street_blades(t, street_layer(t), culture, others)
    sized(t, street_layer(t))
    frame = SIGN_FRAMES.get(culture)
    if frame is None:
        return t
    for pos, ((name, props), nbt) in list(t.blocks.items()):
        if name == JOB_SIGN or name.startswith(f"{BLOCKS}:building_sign_"):
            t.blocks[pos] = ((name, tuple(sorted({**dict(props), "frame": frame}.items()))), nbt)
    return t


# The sizes of the signs (SignSize in the Java code): the scale of the frame and of the emblem.
SIGN_SIZES = {"small": 1.0, "standard": 1.6, "large": 2.5}
# The outline of each form of a sign that faces north, in pixels, and the fixed point of the form (SignGeometry in the
# Java code): keep the two in agreement.
SIGN_OUTLINES = {"post": (0, 0, 6, 18, 24, 10), "wall": (6, -4, -5, 10, 16, 16), "hanging": (0, -3, 6, 16, 16, 10),
                 "board": (0, 0, 12, 16, 16, 16)}
SIGN_PIVOTS = {"post": (0, 0, 8), "wall": (8, 16, 16), "hanging": (8, 16, 8), "board": (8, 0, 16)}
FACING_YROT = {"south": 0, "west": 90, "north": 180, "east": 270}


def sign_box(x, y, z, props):
    """The box of a sign at (x, y, z) with its block properties, in blocks: (min x, min y, min z, max x, max y, max z).
    The size scales the outline of the form around the fixed point of the form, then the facing turns it around the
    middle of the block (SignGeometry.frame in the Java code)."""
    props = dict(props)
    form = props.get("form", "post")
    scale = SIGN_SIZES[props.get("size", "small")]
    box = SIGN_OUTLINES[form]
    pivot = SIGN_PIVOTS[form]
    angle = math.radians(-((FACING_YROT[props.get("facing", "north")] + 180) % 360))
    cos, sin = math.cos(angle), math.sin(angle)
    xs, ys, zs = [], [], []
    for cx in (box[0], box[3]):
        for cy in (box[1], box[4]):
            for cz in (box[2], box[5]):
                px, py, pz = (pivot[i] + (c - pivot[i]) * scale for i, c in enumerate((cx, cy, cz)))
                px, pz = px / 16 - 0.5, pz / 16 - 0.5
                xs.append(x + 0.5 + px * cos + pz * sin)
                zs.append(z + 0.5 - px * sin + pz * cos)
                ys.append(y + py / 16)
    return min(xs), min(ys), min(zs), max(xs), max(ys), max(zs)


def sign_obstacle(name, props):
    """The boxes of a block that a sign must not cross, in 1/16 of a block: its collision shape, else the shape of a
    torch on a wall, else the full block (a plant, a carpet or another small block)."""
    props = dict(props)
    shape = collision(name, props)
    if shape != ():
        return shape
    if name in ("minecraft:wall_torch", "minecraft:soul_wall_torch", "minecraft:redstone_wall_torch"):
        return {"north": (box(5, 3, 11, 11, 13, 16),), "south": (box(5, 3, 0, 11, 13, 5),),
                "west": (box(11, 3, 5, 16, 13, 11),), "east": (box(0, 3, 5, 5, 13, 11),)}[props.get("facing", "north")]
    if name in ("minecraft:torch", "minecraft:soul_torch", "minecraft:redstone_torch"):
        return (box(6, 0, 6, 10, 10, 10),)
    return FULL


def sign_space_problems(t, ground):
    """The problems of the space of each sign of a template. A sign is larger than its block (see sign_box):
    - no block of the template, other than the sign, is in the box (see sign_obstacle): no wall, no torch, no flower;
    - the box stays in the template, except above it and on the side of the street (the facing of the sign);
    - a wall sign or a hanging sign leaves 2 free blocks under it: a villager and a player walk under it. Out of the
      template, the street is at the layer ground;
    - the box is not in the way to the door: the 2 blocks of the door connector (house_front) and the block above.
    A part of a block of at most 1/16 does not count: the post of a sign touches the next block."""
    problems = []
    eps = 1.0 / 16
    doors = [(px, py + dy, pz) for (px, py, pz), ((_name, _props), nbt) in t.blocks.items()
             if nbt is not None and nbt.get("id") == "minecraft:jigsaw" and nbt.get("name") == HOUSE_FRONT
             for dy in (0, 1)]
    for (x, y, z), ((name, props), _nbt) in sorted(t.blocks.items()):
        if name != JOB_SIGN and not name.startswith(f"{BLOCKS}:building_sign_"):
            continue
        p = dict(props)
        box = sign_box(x, y, z, props)
        lo = [math.floor(box[i] + eps) for i in range(3)]
        hi = [math.ceil(box[i + 3] - eps) - 1 for i in range(3)]
        for door in doors:
            if all(lo[i] <= door[i] <= hi[i] for i in range(3)):
                problems.append(f"sign {(x, y, z)} hangs in the way to the door at {door}")
        street = p.get("facing", "north")
        for bx in range(lo[0], hi[0] + 1):
            for by in range(lo[1], hi[1] + 1):
                for bz in range(lo[2], hi[2] + 1):
                    if (bx, by, bz) == (x, y, z):
                        continue
                    inside = 0 <= bx < t.size[0] and 0 <= by < t.size[1] and 0 <= bz < t.size[2]
                    if not inside and 0 <= bx < t.size[0] and 0 <= bz < t.size[2] and by >= t.size[1]:
                        continue
                    if not inside:
                        out = {"north": bz < 0, "south": bz >= t.size[2], "west": bx < 0, "east": bx >= t.size[0]}
                        if not out[street] or (bx < 0 or bx >= t.size[0]) and street in ("north", "south") \
                                or (bz < 0 or bz >= t.size[2]) and street in ("west", "east"):
                            problems.append(f"sign {(x, y, z)} goes out of the template at {(bx, by, bz)}")
                        continue
                    other = state_at(t, bx, by, bz)
                    if other[0] in ("minecraft:air", "minecraft:cave_air", "minecraft:structure_void"):
                        continue
                    for b in sign_obstacle(*other):
                        if all(box[i] + eps < (bx, by, bz)[i] + b[i + 3] / 16 and (bx, by, bz)[i] + b[i] / 16
                               < box[i + 3] - eps for i in range(3)):
                            problems.append(f"sign {(x, y, z)} goes into {other[0]} at {(bx, by, bz)}")
                            break
        if p.get("form", "post") == "post":
            continue
        for bx in range(lo[0], hi[0] + 1):
            for bz in range(lo[2], hi[2] + 1):
                floor = ground
                if 0 <= bx < t.size[0] and 0 <= bz < t.size[2]:
                    floor = 0
                    for by in range(min(hi[1], t.size[1] - 1), -1, -1):
                        if by < box[1] and collision(*state_at(t, bx, by, bz)) != ():
                            floor = by + 1
                            break
                if box[1] < floor + 2 - eps:
                    problems.append(f"sign {(x, y, z)} leaves {box[1] - floor:.2f} blocks under it at {(bx, bz)}")
    return problems


# The size of the sign of each building sign kind: the large facades get a large sign. The other kinds and the job
# signs get a standard sign. The job sign of the large stables (emblem stables) is large.
# The building type of a garrison building: its beds are not home beds (VillageBeds.GARRISON_TYPE).
GARRISON_TYPE = "barracks"
LARGE_SIGN_KINDS = {"tavern", "church", "market", "barracks", "stables", "town_hall"}
SIZE_ORDER = ("large", "standard", "small")


def default_sign_size(name, nbt):
    """The size of a sign with no size property: see LARGE_SIGN_KINDS."""
    if name.startswith(BUILDING_SIGN):
        return "large" if name[len(BUILDING_SIGN):] in LARGE_SIGN_KINDS else "standard"
    emblem = (nbt or {}).get("emblem", "")
    return "large" if emblem.endswith(":stables") else "standard"


def street_layer(t):
    """The layer of the street of a template: the layer of its door connector, else 1."""
    for (_x, y, _z), ((_name, _props), nbt) in t.blocks.items():
        if nbt is not None and nbt.get("id") == "minecraft:jigsaw" and nbt.get("name") == HOUSE_FRONT:
            return y
    return 1


def check_sign_space(t, path):
    """Stops the script when a sign larger than small has no space for its size (see sign_space_problems)."""
    sizes = {pos: dict(props).get("size", "small") for pos, ((name, props), _nbt) in t.blocks.items()
             if name == JOB_SIGN or name.startswith(BUILDING_SIGN)}
    problems = [p for p in sign_space_problems(t, street_layer(t))
                if sizes[tuple(int(v) for v in p.split("(", 1)[1].split(")", 1)[0].split(", "))] != "small"]
    if problems:
        raise SystemExit(f"{path}: {problems}")


def sized(t, ground=1):
    """The template with a size on each sign with no size property. The size is the default size of the sign (see
    default_sign_size), or the next smaller size when the sign has no space for it (see sign_space_problems). The
    street is at the layer ground. A post sign can also turn to the opposite facing: its post goes to the other side
    of its block, and its arm goes the other way. The two faces of the emblem show the same picture."""
    turn = {"north": "south", "south": "north", "east": "west", "west": "east"}
    for pos, ((name, props), nbt) in sorted(t.blocks.items()):
        if name != JOB_SIGN and not name.startswith(BUILDING_SIGN) or "size" in dict(props):
            continue
        facing = dict(props)["facing"]
        facings = (facing, turn[facing]) if dict(props).get("form", "post") == "post" else (facing,)
        sizes = SIZE_ORDER[SIZE_ORDER.index(default_sign_size(name, nbt)):]
        choice = None
        for size in sizes:
            for side in facings:
                t.blocks[pos] = ((name, tuple(sorted({**dict(props), "size": size, "facing": side}.items()))), nbt)
                if not [p for p in sign_space_problems(t, ground) if p.startswith(f"sign {pos} ")]:
                    choice = t.blocks[pos]
                    break
            if choice:
                break
        t.blocks[pos] = choice or ((name, tuple(sorted({**dict(props), "size": "small"}.items()))), nbt)
    return t


# A street blade: a job sign or a home sign in the wall form on the front wall, as the sign of a shop. The street is
# on the north side of a building piece (z < 0). The arm comes out of the wall toward the street, and the emblem hangs
# across the street: a player who walks along the street sees the two faces of the emblem. The arm is at BLADE_HEIGHT
# blocks over the street layer: the middle of a standard emblem is about 2.8 blocks over the street, and 2 blocks stay
# free under the sign. A lantern stands on the arm.
BLADE_HEIGHT = 3
# The rows from the street edge (z = 0) where the script looks for the front wall.
BLADE_DEPTH = 3
# The columns on each side of a blade that stay free at the height of the emblem: a porch post or a wall there hides
# the emblem from the street.
BLADE_CLEAR = 2
BLADE_LANTERN = ("minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
# The sign pole of a building with no front wall at the street: a fence of the wood of the frame of the culture, with
# a log at the top. The blade hangs from the log.
POLE_WOODS = {None: "dark_oak", "ashmark": "dark_oak", "valeholm": "spruce", "sunreach": "birch"}


def blade_hidden(t, x, y, z):
    """True when a block hides the emblem of a blade at (x, y, z) from a view along the street: a block with a
    collision box, or a sign, in the BLADE_CLEAR columns on each side of the sign, in the rows from the street edge to
    the sign, at the layers y - 1 and y (the emblem)."""
    for row in range(0, z + 1):
        for bx in range(x - BLADE_CLEAR, x + BLADE_CLEAR + 1):
            for by in (y - 1, y):
                if bx == x or not t.inside(bx, by, row):
                    continue
                state = state_at(t, bx, by, row)
                if collision(*state) != () or state[0] == JOB_SIGN or state[0].startswith(BUILDING_SIGN):
                    return True
    return False


def blade_fits(t, ground, origin, x, y, z, pole=None):
    """True when the sign at origin of the template t can move to a blade at (x, y, z), with the pole blocks
    (position: state) of a sign pole: the sign has the space of a standard sign (see sign_space_problems), no block
    hides the emblem (see blade_hidden), and the pole changes no walk to a bed or a work block (see unreachable). The
    template does not change."""
    if origin not in t.blocks:
        return False
    saved = dict(t.blocks)
    try:
        (name, props), nbt = t.blocks[origin]
        t.set(*origin, "minecraft:air")
        if pole and any(state_at(t, *p)[0] != "minecraft:air" for p in pole):
            return False
        if state_at(t, x, y, z)[0] != "minecraft:air" or blade_hidden(t, x, y, z):
            return False
        walks = unreachable(t) if pole else None
        put_blade(t, name, dict(props), nbt, x, y, z, pole)
        if [p for p in sign_space_problems(t, ground) if p.startswith(f"sign {(x, y, z)} ")]:
            return False
        return not pole or unreachable(t) == walks
    finally:
        t.blocks = saved


def put_blade(t, name, props, nbt, x, y, z, pole=None):
    """Puts a blade at (x, y, z), with the lantern on its arm when the block above is free, and with the pole blocks
    (position: state)."""
    t.set(x, y, z, name, {**{k: v for k, v in props.items() if k not in ("form", "size", "facing")},
                          "facing": "north", "form": "wall", "size": "standard"}, nbt)
    if t.inside(x, y + 1, z) and state_at(t, x, y + 1, z)[0] == "minecraft:air":
        t.set(x, y + 1, z, *BLADE_LANTERN)
    for p, state in (pole or {}).items():
        t.set(*p, *state)


def street_blades(t, ground, culture=None, others=()):
    """Moves the job sign of a house-workshop, or the home sign of a home, from its post to a street blade (see
    BLADE_HEIGHT). The home sign of a house-workshop stays on its post: 2 blades on one front hide each other. A
    piece with no door connector on the north side keeps its signs.

    The script tries the column of the door first, then the column of the sign, then the other columns from the door.
    In each column, the blade goes in the first free row in front of a full block (the front wall), in the BLADE_DEPTH
    rows from the street edge. The place is valid when it fits (see blade_fits). With no valid place on a wall, the
    blade hangs from a sign pole (see POLE_WOODS) in the row behind the street edge. With no valid place, the sign
    stays on its post. The others are the templates of the other steps of a home that grows in place (see home_step):
    a place is valid only when it fits in each step, so the sign does not move when the home grows.

    The lantern stands on the arm when the block above the sign is free. A job sign that is already on a wall gets the
    lantern on its arm when the block above is free."""
    names = {name for ((name, _props), _nbt) in t.blocks.values()}
    doors = [(x, y, z) for (x, y, z), ((_name, props), nbt) in t.blocks.items()
             if nbt is not None and nbt.get("id") == "minecraft:jigsaw" and nbt.get("name") == HOUSE_FRONT
             and z == 0 and dict(props)["orientation"].startswith("north")]
    if not doors:
        return t
    door = doors[0][0]
    y = ground + BLADE_HEIGHT
    wood = POLE_WOODS.get(culture, "dark_oak")
    templates = [t, *others]
    for origin, ((name, props), nbt) in sorted(t.blocks.items()):
        if name != JOB_SIGN and (name != BUILDING_SIGN + HOME_SIGN or JOB_SIGN in names):
            continue
        props = dict(props)
        x0, y0, z0 = origin
        form = props.get("form", "post")
        if form == "wall" and name == JOB_SIGN:
            if t.inside(x0, y0 + 1, z0) and state_at(t, x0, y0 + 1, z0)[0] == "minecraft:air":
                t.set(x0, y0 + 1, z0, *BLADE_LANTERN)
            continue
        if form != "post":
            continue
        columns = list(dict.fromkeys([door, x0] + sorted(range(t.size[0]), key=lambda c: (abs(c - door), c))))
        place = None
        for x in columns:
            for z in range(min(BLADE_DEPTH, t.size[2] - 1)):
                if not t.inside(x, y, z) or state_at(t, x, y, z)[0] != "minecraft:air":
                    break
                if collision(*state_at(t, x, y, z + 1)) != FULL:
                    continue
                if all(blade_fits(o, ground, origin, x, y, z) for o in templates):
                    place = (x, y, z, None)
                break
            if place:
                break
        if not place:
            for x in columns:
                pole = {(x, py, 1): (f"minecraft:{wood}_fence", {"east": "false", "north": "false", "south": "false",
                                                                 "waterlogged": "false", "west": "false"})
                        for py in range(ground, y)}
                pole[(x, y, 1)] = (f"minecraft:stripped_{wood}_log", {"axis": "y"})
                if t.inside(x, y + 1, 1) and collision(*state_at(t, x, ground - 1, 1)) != () \
                        and all(blade_fits(o, ground, origin, x, y, 0, pole) for o in templates):
                    place = (x, y, 0, pole)
                    break
        if place:
            t.set(*origin, "minecraft:air")
            put_blade(t, name, props, nbt, *place)
    return t


def step_family(v, name):
    """The templates of the other steps of the home of a piece of the variant v that grows in place (<home> and
    <home>_step<step>, see home_step), with the blocks of the variant. Empty for another piece."""
    family = [home := name.split("_step")[0]] + [f"{home}_step{step}" for step in HOME_STEPS]
    if family[-1] not in v.pieces:
        return []
    return [v.apply(v.pieces[other]() if other in STEP_NAMES else wall_beds(v.pieces[other]()))
            for other in family if other != name]


def block(entry):
    """The name and the properties of a block: a name alone, or a pair (name, properties)."""
    return entry if isinstance(entry, tuple) else (entry, None)


def job_building(rng, job, icon, ground, plants, work=("minecraft:composter", {"level": "0"})):
    """The house-workshop of a job of the fields and the gardens: a timber frame shed and a garden behind it.

    - The shed: the house shell (see house_shell) with a body of SHED_DEPTH - 1 rows, a door on the street and a back
      door to the garden. The job sign stands on the porch next to the west porch post, and the house sign next to the
      east porch post.
    - The work blocks: the work block of the vanilla profession of the job (a composter for the farmer) in the west
      half of the shed, and a barrel next to the door.
    - The home: 2 beds side by side in the east half of the shed, with the heads to the west. The path from the door to
      the back door (x = 4) goes along the heads of the beds.
    - The garden: ground(x, z) gives the ground block of each position, and plants(x, z) gives the block above it, or
      None. A fence goes around the garden, with a lantern on each back corner.
    """
    t = house_shell(rng, cobble, planks, "house", depth=SHED_DEPTH)
    mid = W // 2
    back = SHED_DEPTH - 1
    for y, half in ((1, "lower"), (2, "upper")):
        t.set(mid, y, back, "minecraft:spruce_door",
              {"facing": "south", "half": half, "hinge": "left", "open": "false", "powered": "false"})
    t.set(mid, 3, back, "minecraft:stripped_spruce_log", {"axis": "x"})
    t.set(1, 1, back - 1, *work)
    t.set(mid - 1, 1, 2, "minecraft:barrel", {"facing": "up", "open": "false"})
    # The lantern stands on the barrel: the head of each bed has a free floor block next to it.
    lantern(t, mid - 1, 2, 2)
    home_beds(t, (mid + 2, 2), (mid + 2, 3), facing="west")
    job_sign(t, 1, 1, 0, job, icon)
    for x in range(W):
        for z in range(SHED_DEPTH, D):
            if x in GARDEN_X and z in GARDEN_Z:
                t.set(x, 0, z, *block(ground(x, z)))
                plant = plants(x, z)
                if plant:
                    t.set(x, 1, z, *block(plant))
            else:
                t.set(x, 0, z, cobble(rng))
                t.set(x, 1, z, "minecraft:spruce_fence")
    for x in (0, W - 1):
        lantern(t, x, 2, D - 1)
    return t


# The water of a field: a waterlogged slab. The slab holds the water on uneven ground, and the foundation goes under
# it. Farmland and sugar cane get their water from the slab.
WATER_SLAB = ("minecraft:spruce_slab", {"type": "bottom", "waterlogged": "true"})


def field_ground(x, z, water=WATER):
    """Farmland around the water of the field, and a path of coarse dirt from the back door to the water: a builder
    stands on the path to add the water."""
    if (x, z) == water:
        return WATER_SLAB
    return "minecraft:coarse_dirt" if x == water[0] else FARMLAND


def crop(name, rng, top=7):
    """A crop of a random age, near the end of its growth."""
    return name, {"age": str(rng.randint(top - 3, top))}


def farm():
    """The building of the farmer: a field of wheat, carrots, potatoes and beetroots around the water, and hay bales
    in the shed."""
    rng = random.Random(51)
    rows = {1: "wheat", 2: "wheat", 3: "carrots", 5: "potatoes", 6: "beetroots", 7: "beetroots"}

    def plants(x, z):
        if x == WATER[0]:
            return None
        return crop(f"minecraft:{rows[x]}", rng, 3 if rows[x] == "beetroots" else 7)

    t = job_building(rng, "farmer", "minecraft:wheat", field_ground, plants)
    for (x, y) in ((1, 1), (2, 1), (1, 2)):
        t.set(x, y, 2, "minecraft:hay_block", LOG_Y)
    return t


def garden():
    """The building of the gardener: pumpkins and melons on their stems, sugar cane next to the water, and sweet
    berry bushes on the side edges, out of the path.

    The sugar cane is 1 block high, with no block next to it: a builder places it before the water, and no later
    block next to it makes it check its water.
    """
    rng = random.Random(52)
    mid, row = WATER
    stems = {(2, row - 1), (2, row + 1), (W - 3, row - 1), (W - 3, row + 1)}

    def ground(x, z):
        if x == mid:
            return field_ground(x, z)
        # A fruit on farmland makes the farmland dirt: the fruits stand on grass.
        return FARMLAND if (x, z) in stems else GRASS

    def plants(x, z):
        side = x - mid
        fruit = "pumpkin" if side < 0 else "melon"
        if z == row:
            if abs(side) == 3:
                return "minecraft:sweet_berry_bush", {"age": "3"}
            if abs(side) == 1:
                return "minecraft:sugar_cane", {"age": "0"}
            return None
        if abs(side) == 3:
            return f"minecraft:{fruit}"
        if abs(side) == 2:
            return f"minecraft:attached_{fruit}_stem", {"facing": "west" if side < 0 else "east"}
        return None

    t = job_building(rng, "gardener", "minecraft:pumpkin", ground, plants)
    t.set(1, 1, 2, "minecraft:pumpkin")
    t.set(2, 1, 2, "minecraft:melon")
    return t


def jungle_garden():
    """The building of the gardener of the jungle: cocoa pods on 2 posts of jungle logs, melons and ferns."""
    rng = random.Random(53)
    mid = W // 2
    posts = ((2, WATER[1]), (W - 3, WATER[1]))

    def ground(x, z):
        if (x, z) == WATER:
            return WATER_SLAB
        return FARMLAND if x == mid else GRASS

    def plants(x, z):
        if (x, z) == WATER:
            return None
        if (x, z) in posts:
            return "minecraft:jungle_log", LOG_Y
        if x == mid:
            return "minecraft:attached_melon_stem", {"facing": "west" if z < WATER[1] else "east"}
        if (x - mid, z - WATER[1]) in ((-1, -1), (1, 1)):
            return "minecraft:melon"
        if abs(x - mid) == 2:
            return None
        return "minecraft:fern" if rng.random() < 0.5 else None

    t = job_building(rng, "gardener_jungle", "minecraft:cocoa_beans", ground, plants)
    # The posts: 3 jungle logs high, with a cocoa pod on each side. A pod faces its log.
    for px, pz in posts:
        for y in (2, 3):
            t.set(px, y, pz, "minecraft:jungle_log", LOG_Y)
        for side, (dx, dz) in SIDES.items():
            t.set(px + dx, 2, pz + dz, "minecraft:cocoa", {"age": str(rng.randint(1, 2)), "facing": TOWARD[side]})
    t.set(1, 1, 2, "minecraft:melon")
    return t


FLOWERS = ("minecraft:dandelion", "minecraft:poppy", "minecraft:cornflower")


def forage_ground(x, z, width=W):
    """The ground of the yard of the forager in a building of this width: podzol in the west half, grass in the east
    half, and a path of coarse dirt in the middle."""
    if x == width // 2:
        return "minecraft:coarse_dirt"
    return "minecraft:podzol" if x < width // 2 else GRASS


def forage_plants(x, z, width=W):
    """The finds of the forager in a building of this width: mushrooms on the podzol and wild flowers on the grass."""
    if x == width // 2:
        return None
    if x < width // 2:
        return "minecraft:brown_mushroom" if (x + z) % 2 == 0 else "minecraft:red_mushroom"
    return FLOWERS[(x + z) % len(FLOWERS)]


def forager_hut():
    """The building of the forager: mushrooms on podzol, wild flowers on grass, and the finds in a barrel."""
    rng = random.Random(54)
    t = job_building(rng, "forager", "minecraft:red_mushroom", forage_ground, forage_plants)
    t.set(1, 1, 2, "minecraft:moss_block")
    t.set(2, 1, 2, "minecraft:barrel", {"facing": "up", "open": "false"})
    return t


def apiary():
    """The building of the beekeeper: 2 beehives among the flowers. A lit campfire under each hive gives the smoke that
    calms the bees."""
    rng = random.Random(55)
    hives = ((2, WATER[1]), (W - 3, WATER[1]))
    flowers = ("minecraft:dandelion", "minecraft:poppy", "minecraft:cornflower", "minecraft:oxeye_daisy",
               "minecraft:allium")

    def plants(x, z):
        if (x, z) in hives:
            return "minecraft:campfire", {"facing": "south", "lit": "true", "signal_fire": "false",
                                          "waterlogged": "false"}
        return flowers[rng.randrange(len(flowers))] if (x + z) % 2 == 0 else None

    t = job_building(rng, "beekeeper", "minecraft:honeycomb", lambda x, z: GRASS, plants)
    for x, z in hives:
        t.set(x, 2, z, "minecraft:beehive", {"facing": "south", "honey_level": str(rng.randint(2, 5))})
    return t


def job_house(rng, job, icon, wall_upper, beds, wide_front=False):
    """The house-workshop of a job in a house: the house shell with a door on the street, or an open shop front. The
    job sign stands on the porch next to the west porch post, and the house sign next to the east porch post. beds
    gives the foot of each bed of the home (see home_beds): the head is 1 block to the back wall."""
    t = house_shell(rng, cobble, wall_upper, "house", wide_front=wide_front)
    home_beds(t, *beds)
    job_sign(t, 1, 1, 0, job, icon)
    return t


def oven(t, x):
    """A brick oven on the back wall: a furnace in bricks, with a chimney of bricks through the roof."""
    z = D - 2
    t.set(x, 1, z, "minecraft:furnace", {"facing": "north", "lit": "false"})
    for dx in (-1, 0, 1):
        t.set(x + dx, 2, z, "minecraft:bricks")
        if dx:
            t.set(x + dx, 1, z, "minecraft:bricks")
    for y in range(3, H):
        t.set(x + 1, y, z, "minecraft:bricks")


BARREL = ("minecraft:barrel", {"facing": "up", "open": "false"})
TOP_SLAB = ("minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})


def bakery():
    """The building of the baker: a brick oven, a crafting table to knead the dough, barrels of flour, the wheat on
    hay bales and a cake on the counter."""
    rng = random.Random(56)
    t = job_house(rng, "baker", "minecraft:bread", planks, ((1, 3), (7, 3)))
    oven(t, 4)
    t.set(1, 1, 7, "minecraft:crafting_table")
    for x, z in ((1, 5), (2, 7)):
        t.set(x, 1, z, *BARREL)
    for x, y, z in ((7, 1, 7), (7, 1, 6), (7, 2, 7)):
        t.set(x, y, z, "minecraft:hay_block", LOG_Y)
    t.set(7, 1, 2, *TOP_SLAB)
    t.set(7, 2, 2, "minecraft:cake", {"bites": "0"})
    lantern(t, 1, 1, 2)
    return t


def pastry_shop():
    """The building of the pastry cook: an open shop front, a counter with cakes, a brick oven, pumpkins and barrels
    of sugar."""
    rng = random.Random(57)
    t = job_house(rng, "pastry_cook", "minecraft:pumpkin_pie", calcite, ((2, 5), (6, 4)), wide_front=True)
    oven(t, 4)
    # The counter behind the open front, with a free passage in the middle.
    for x in (1, 2, 6, 7):
        t.set(x, 1, 3, *TOP_SLAB)
    for x in (2, 6):
        t.set(x, 2, 3, "minecraft:candle_cake", {"lit": "false"})
    for x, y, z in ((1, 1, 7), (2, 1, 7), (1, 2, 7)):
        t.set(x, y, z, "minecraft:pumpkin")
    for x, z in ((7, 7), (7, 6)):
        t.set(x, 1, z, *BARREL)
    lantern(t, 1, 1, 5)
    return t


def butchery():
    """The building of the butcher: 2 smokers (the work block of the vanilla butcher), a block of coal, a chopping
    block, and a rack of chains on a beam across the room. The chains leave 2 blocks of space under them."""
    rng = random.Random(58)
    t = job_house(rng, "butcher", "minecraft:cooked_beef", planks, ((1, 4), (7, 4)))
    for x in (5, 6):
        t.set(x, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "false"})
    t.set(7, 1, 7, "minecraft:coal_block")
    for x in range(1, W - 1):
        t.set(x, 4, 5, "minecraft:stripped_spruce_log", {"axis": "x"})
    for x in (2, 3, 6):
        t.set(x, 3, 5, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(2, 1, 3, "minecraft:stripped_oak_log", LOG_Y)
    for x, z in ((1, 7), (1, 6)):
        t.set(x, 1, z, *BARREL)
    t.set(7, 1, 3, "minecraft:water_cauldron", {"level": "3"})
    lantern(t, 1, 1, 2)
    return t


def pen_gate(t, width, depth):
    """The gate of a pen: a fence gate in the middle of the back edge of the yard. A player brings animals into the
    pen through it. The animals and the villagers do not open a fence gate."""
    t.set(width // 2, 1, depth - 1, "minecraft:spruce_fence_gate",
          {"facing": "south", "in_wall": "false", "open": "false", "powered": "false"})


def ranch():
    """The building of the rancher: a shed with a smoker (the work block of the vanilla butcher) and a pen behind it,
    with hay and a water trough. The doors of the shed and the fence keep the animals in the pen.

    The template has no animals: a template with entities adds them again at each placement (the village structure
    and each construction of the builders). The heart of the village puts the animals into the pen (VillagePens in
    the world mod), and a player can bring animals into the pen through the gate of the pen (see pen_gate).
    """
    rng = random.Random(59)

    def ground(x, z):
        return "minecraft:coarse_dirt" if (x, z) == (W // 2, SHED_DEPTH) else GRASS

    def plants(x, z):
        # The hay and the trough are not next to the fence: a fence connects to a full block.
        if (x, z) == (2, SHED_DEPTH + 1):
            return "minecraft:hay_block", LOG_Y
        if (x, z) == (W - 3, SHED_DEPTH + 1):
            return "minecraft:water_cauldron", {"level": "3"}
        return None

    t = job_building(rng, "rancher", "minecraft:lead", ground, plants,
                     work=("minecraft:smoker", {"facing": "east", "lit": "false"}))
    t.set(1, 1, 2, "minecraft:hay_block", LOG_Y)
    pen_gate(t, W, D)
    return t


def fisher_hut():
    """The building of the fisher: a shed with barrels (the work block of the vanilla fisherman), the nets and a
    tub, and a yard with a pond for the live catch. The pond is a row of waterlogged slabs, with a path of coarse
    dirt next to it: a builder stands on the path to add the water."""
    rng = random.Random(60)
    pond = range(2, W - 2)
    row = D - 2

    def ground(x, z):
        if z == row and x in pond:
            return WATER_SLAB
        return "minecraft:coarse_dirt" if z == row - 1 or x == W // 2 else GRASS

    def plants(x, z):
        return BARREL if (x, z) in ((2, SHED_DEPTH), (W - 3, SHED_DEPTH)) else None

    t = job_building(rng, "fisher", "minecraft:cod", ground, plants, work=BARREL)
    t.set(1, 1, 2, "minecraft:water_cauldron", {"level": "3"})
    # The nets: cobwebs high on the east side wall, over the free floor next to the heads of the beds. A player on the
    # floor walks under them. No net is over a block that a player stands on (the barrel, the tub).
    for z in (2, 3):
        t.set(W - 2, 3, z, "minecraft:cobweb")
    return t


# The woods of the jobs of the wood: the wood of each job id.
LUMBERJACKS = {"lumberjack": "oak", **{f"lumberjack_{wood}": wood for wood in (
    "acacia", "birch", "cherry", "dark_oak", "jungle", "mangrove", "spruce")}}
SAWYERS = {"sawyer": "oak", "sawyer_spruce": "spruce"}
# The potted sapling of each wood: a sapling in a pot does not grow into a tree.
POTTED = {"mangrove": "minecraft:potted_mangrove_propagule"}


def job_material(t, x, y, z, name, props=None):
    """A block of the material of the job. The biome variants do not change it: the lumberjack of spruce keeps its
    spruce logs in the plains, and the mason keeps its stone bricks in the desert."""
    t.set(x, y, z, name, props)
    t.fixed.add((x, y, z))


def lumber_yard(job, wood):
    """The building of a lumberjack: the shed with a grindstone for the axes and a potted sapling, and a yard with
    piles of logs of the wood of the job and a chopping block.

    All the lumberjacks have this shape. Only the wood of the logs, of the chopping block and of the sapling changes.
    The yard has no sapling in the ground: a sapling grows into a tree.
    """
    log = f"minecraft:{wood}_log"
    rng = random.Random(61)

    def ground(x, z):
        return GRASS if x in (1, 2, W - 2) else "minecraft:coarse_dirt"

    t = job_building(rng, job, log, ground, lambda x, z: None,
                     work=("minecraft:grindstone", {"face": "floor", "facing": "north"}))
    t.set(1, 1, 2, POTTED.get(wood, f"minecraft:potted_{wood}_sapling"))
    # The west pile: 2 rows of logs along the fence, the row on the fence 2 logs high.
    for z in GARDEN_Z:
        for x, top in ((1, 2), (2, 1)):
            for y in range(1, top + 1):
                job_material(t, x, y, z, log, {"axis": "z"})
    # The chopping block: a log on its end. The split wood: stripped logs in the back corner.
    job_material(t, W - 3, 1, WATER[1], log, LOG_Y)
    for x, y in ((W - 3, 1), (W - 2, 1), (W - 2, 2)):
        job_material(t, x, y, D - 2, f"minecraft:stripped_{wood}_log", {"axis": "x"})
    t.set(W - 2, 1, SHED_DEPTH, POTTED.get(wood, f"minecraft:potted_{wood}_sapling"))
    return t


def sawmill(job, wood):
    """The building of a sawyer: a house with a saw bench (a stonecutter between the logs and the slabs), a pile of
    logs, a stack of planks, a crafting table and a barrel.

    All the sawyers have this shape. Only the wood of the logs, the planks and the slabs changes.
    """
    rng = random.Random(62)
    t = job_house(rng, job, f"minecraft:{wood}_planks", planks, ((2, 3), (6, 3)))
    bench = 5
    for x in (2, 3):
        job_material(t, x, 1, bench, f"minecraft:{wood}_log", {"axis": "x"})
    t.set(4, 1, bench, "minecraft:stonecutter", {"facing": "north"})
    for x in (5, 6):
        job_material(t, x, 1, bench, f"minecraft:{wood}_slab", {"type": "bottom", "waterlogged": "false"})
    # The logs to saw (west) and the planks (east) on the back wall. The middle of the room stays free.
    for x, y in ((1, 1), (2, 1), (3, 1), (1, 2), (2, 2)):
        job_material(t, x, y, D - 2, f"minecraft:{wood}_log", {"axis": "x"})
    for x, y, z in ((6, 1, D - 2), (7, 1, D - 2), (7, 2, D - 2), (7, 1, D - 3)):
        job_material(t, x, y, z, f"minecraft:{wood}_planks")
    t.set(1, 1, 3, "minecraft:crafting_table")
    t.set(W - 2, 1, 2, *BARREL)
    lantern(t, 1, 1, 2)
    lantern(t, W - 2, 1, 3)
    return t


def mine():
    """The building of the miner: the shed with a smithing table (the work block of the vanilla toolsmith), and a
    yard with a rock face at the back. A timber frame in the rock face makes the mouth of the mine, with a lantern under
    the beam. A rail goes from the back door to the mouth. A pile of cobblestone stands next to the rail.

    The rock face has stone, andesite and ores. The cobblestone of the pile stays cobblestone in all the variants.
    """
    rng = random.Random(63)
    mid = W // 2

    def ground(x, z):
        return "minecraft:coarse_dirt" if x == mid else "minecraft:gravel"

    def plants(x, z):
        return ("minecraft:rail", {"shape": "north_south", "waterlogged": "false"}) if x == mid else None

    t = job_building(rng, "miner", "minecraft:iron_pickaxe", ground, plants, work=("minecraft:smithing_table", None))
    rock = {1: ("minecraft:stone", "minecraft:andesite"), 2: ("minecraft:coal_ore", "minecraft:stone"),
            W - 3: ("minecraft:iron_ore", "minecraft:stone"), W - 2: ("minecraft:andesite", "minecraft:copper_ore")}
    for x, column in rock.items():
        for y, name in enumerate(column, 1):
            t.set(x, y, D - 2, name)
    # The mouth: 2 posts and a beam in the rock face, and the rock behind it in place of the back fence.
    for x in (mid - 1, mid + 1):
        for y in (1, 2):
            t.set(x, y, D - 2, "minecraft:spruce_log", LOG_Y)
    for x in (mid - 1, mid, mid + 1):
        t.set(x, 3, D - 2, "minecraft:spruce_log", {"axis": "x"})
        for y in (1, 2, 3):
            t.set(x, y, D - 1, "minecraft:stone")
    t.set(mid, 2, D - 2, "minecraft:lantern", {"hanging": "true", "waterlogged": "false"})
    for x, z in ((1, SHED_DEPTH), (2, SHED_DEPTH), (1, SHED_DEPTH + 1)):
        job_material(t, x, 1, z, "minecraft:cobblestone")
    t.set(1, 1, 2, *BARREL)
    return t


def dig_yard():
    """The building of the digger: the shed with a stonecutter (the work block of the vanilla mason), and a yard with
    heaps of sand, gravel, clay and dirt along the fence. A path of coarse dirt goes from the back door to the back
    fence."""
    rng = random.Random(64)
    heaps = {(1, D - 2): "sand", (2, D - 2): "sand", (1, D - 3): "sand", (3, D - 2): "gravel",
             (W - 4, D - 2): "clay", (W - 3, D - 2): "dirt", (W - 2, D - 2): "dirt", (W - 2, D - 3): "gravel"}

    def plants(x, z):
        return f"minecraft:{heaps[(x, z)]}" if (x, z) in heaps else None

    t = job_building(rng, "digger", "minecraft:iron_shovel", lambda x, z: "minecraft:coarse_dirt", plants,
                     work=("minecraft:stonecutter", {"facing": "east"}))
    t.set(1, 2, D - 2, "minecraft:sand")
    t.set(W - 2, 2, D - 2, "minecraft:dirt")
    t.set(1, 1, 2, *BARREL)
    return t


def stone_bricks(_rng):
    return "minecraft:stone_bricks"


def mason_workshop():
    """The building of the mason: a house of stone bricks with a stonecutter (the work block of the vanilla mason) and
    a block of stone to cut, a brick kiln on the back wall, and stacks of stone bricks, bricks, smooth stone and
    terracotta. The stacks of stone bricks stay stone bricks in all the variants."""
    rng = random.Random(65)
    t = job_house(rng, "mason", "minecraft:stone_bricks", stone_bricks, ((1, 4), (6, 4)))
    oven(t, 4)
    for x, y, z in ((1, 1, D - 2), (1, 2, D - 2), (2, 1, D - 2), (1, 1, D - 3)):
        job_material(t, x, y, z, "minecraft:stone_bricks")
    for x, y, z in ((W - 2, 1, D - 2), (W - 2, 2, D - 2)):
        t.set(x, y, z, "minecraft:bricks")
    t.set(W - 3, 1, D - 2, "minecraft:smooth_stone")
    t.set(W - 2, 1, D - 3, "minecraft:terracotta")
    t.set(2, 1, 4, "minecraft:stonecutter", {"facing": "east"})
    t.set(2, 1, 3, "minecraft:stone")
    t.set(W - 2, 1, 3, *BARREL)
    lantern(t, 1, 1, 2)
    lantern(t, W - 2, 1, 5)
    return t


# The metals of the smelters: the raw blocks of the ores, and the weighted pressure plate that shows the ingots.
SMELTERS = {
    "smelter": ("minecraft:iron_ingot", ("minecraft:raw_iron_block", "minecraft:raw_copper_block"),
                "minecraft:heavy_weighted_pressure_plate"),
    "gold_smelter": ("minecraft:gold_ingot", ("minecraft:raw_gold_block", "minecraft:raw_gold_block"),
                     "minecraft:light_weighted_pressure_plate"),
}


def smeltery(job):
    """The building of a smelter: a brick house with 2 blast furnaces (the work block of the vanilla armorer) and a
    furnace in a brick oven, the raw ore and a block of coal, a water cauldron to cool the metal, and the ingots on a
    counter. The smelter also makes glass: its building has a barrel of sand.

    All the smelters have this shape. Only the ore and the ingots change: the weighted pressure plates show the
    ingots (iron for the smelter, gold for the smelter of gold).
    """
    icon, ores, plate = SMELTERS[job]
    rng = random.Random(66)
    t = job_house(rng, job, icon, lambda r: "minecraft:bricks", ((1, 3), (7, 4)))
    oven(t, 4)
    for x in (2, W - 3):
        t.set(x, 1, D - 2, "minecraft:blast_furnace", {"facing": "north", "lit": "false"})
    for z, ore in zip((D - 2, D - 3), ores):
        t.set(1, 1, z, ore)
    t.set(1, 1, D - 4, "minecraft:coal_block")
    if job == "smelter":
        t.set(W - 2, 1, 2, *BARREL)
    t.set(W - 2, 1, D - 3, "minecraft:water_cauldron", {"level": "3"})
    for x in (W - 3, W - 2):
        t.set(x, 1, 3, *TOP_SLAB)
        t.set(x, 2, 3, plate, {"power": "0"})
    lantern(t, 1, 1, 2)
    return t


def tinker_workshop():
    """The building of the tinker: a house with a smithing table (the work block of the vanilla toolsmith), blocks of
    iron and copper, a crafting table, a short track of rails, and a counter with lanterns and a lightning rod (the
    goods of the job)."""
    rng = random.Random(67)
    t = job_house(rng, "tinker", "minecraft:bucket", planks, ((2, 5), (7, 2)))
    t.set(W - 3, 1, D - 2, "minecraft:smithing_table")
    t.set(1, 1, D - 2, "minecraft:iron_block")
    t.set(1, 2, D - 2, "minecraft:waxed_copper_block")
    t.set(1, 1, D - 3, "minecraft:waxed_copper_block")
    t.set(2, 1, D - 2, "minecraft:crafting_table")
    t.set(W - 2, 1, D - 2, *BARREL)
    for z in range(3, 6):
        t.set(1, 1, z, "minecraft:rail", {"shape": "north_south", "waterlogged": "false"})
    for x in (W - 3, W - 2):
        t.set(x, 1, 4, *TOP_SLAB)
    lantern(t, W - 3, 2, 4)
    t.set(W - 2, 2, 4, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
    lantern(t, 1, 1, 2)
    lantern(t, W - 2, 2, D - 2)
    return t


def fletcher_range():
    """The building of the fletcher: the shed with a fletching table (the work block of the vanilla fletcher), and a
    yard with 2 targets on hay bales and a heap of gravel (the flint of the arrows). A path of coarse dirt goes from
    the back door to the back fence. The targets and the hay bales are not next to the fence."""
    rng = random.Random(68)
    targets = (2, W - 3)
    row = SHED_DEPTH + 1

    def ground(x, z):
        return "minecraft:coarse_dirt" if x == W // 2 else GRASS

    def plants(x, z):
        if x in targets and z == row:
            return "minecraft:hay_block", LOG_Y
        return "minecraft:gravel" if (x, z) == (1, D - 2) else None

    t = job_building(rng, "fletcher", "minecraft:arrow", ground, plants, work=("minecraft:fletching_table", None))
    for x in targets:
        t.set(x, 2, row, "minecraft:target", {"power": "0"})
    t.set(1, 1, 2, *BARREL)
    return t


def carpenter_workshop():
    """The building of the carpenter: a house with 2 crafting tables, a bench of oak slabs, a stack of oak planks, and
    chests and barrels (the goods of the job). The oak planks and the oak slabs stay oak in all the variants."""
    rng = random.Random(69)
    t = job_house(rng, "carpenter", "minecraft:crafting_table", planks, ((2, 5), (6, 5)))
    t.set(2, 1, 4, "minecraft:crafting_table")
    t.set(W - 3, 1, 4, "minecraft:crafting_table")
    for x in (3, W - 2):
        job_material(t, x, 1, 4, "minecraft:oak_slab", {"type": "top", "waterlogged": "false"})
    for x, y, z in ((W - 2, 1, D - 2), (W - 2, 2, D - 2), (W - 3, 1, D - 2), (W - 2, 1, D - 3)):
        job_material(t, x, y, z, "minecraft:oak_planks")
    for x in (1, 2):
        t.set(x, 1, D - 2, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(W - 4, 1, D - 2, *BARREL)
    lantern(t, 1, 1, 2)
    lantern(t, W - 2, 1, 2)
    return t


def tannery():
    """The building of the tanner: the shed with a cauldron (the work block of the vanilla leatherworker), and a yard
    with 2 vats of water (water cauldrons) and a rack of fences with hides (brown carpets) on it. A path of coarse dirt
    goes from the back door to the back fence. The vats are not next to the fence."""
    rng = random.Random(70)
    vats = ((2, SHED_DEPTH + 1), (3, SHED_DEPTH + 1))
    rack = ((W - 3, SHED_DEPTH + 1), (W - 3, D - 2))

    def ground(x, z):
        return "minecraft:coarse_dirt" if x in (W // 2, W - 3) else GRASS

    def plants(x, z):
        if (x, z) in vats:
            return "minecraft:water_cauldron", {"level": "3"}
        return "minecraft:spruce_fence" if (x, z) in rack else None

    t = job_building(rng, "tanner", "minecraft:leather", ground, plants, work=("minecraft:cauldron", None))
    for x, z in rack:
        t.set(x, 2, z, "minecraft:brown_carpet")
    t.set(1, 1, 2, *BARREL)
    return t


LOOM = ("minecraft:loom", {"facing": "north"})
WATER_CAULDRON = ("minecraft:water_cauldron", {"level": "3"})


def sheepfold():
    """The building of the shepherd: the shed with a loom (the work block of the vanilla shepherd) and bales of wool,
    and a pen behind it with hay, a water trough and a salt lick (a block of calcite). The doors of the shed and the
    fence keep the sheep in the pen. The template has no animals (see ranch). The hay, the trough and the salt lick are
    not next to the fence."""
    rng = random.Random(71)
    row = SHED_DEPTH + 1

    def ground(x, z):
        return "minecraft:coarse_dirt" if (x, z) == (W // 2, SHED_DEPTH) else GRASS

    def plants(x, z):
        return {(2, row): ("minecraft:hay_block", LOG_Y), (W - 3, row): WATER_CAULDRON,
                (W // 2, row): "minecraft:calcite"}.get((x, z))

    t = job_building(rng, "shepherd", "minecraft:shears", ground, plants, work=LOOM)
    t.set(1, 1, 2, "minecraft:white_wool")
    t.set(1, 2, 2, "minecraft:white_wool")
    t.set(2, 1, 2, "minecraft:white_wool")
    pen_gate(t, W, D)
    return t


def weaving_house():
    """The building of the weaver: a house with 2 looms (the work block of the vanilla shepherd), stacks of white wool,
    a crafting table for the beds, a barrel, and a counter with rolls of cloth (white carpets)."""
    rng = random.Random(72)
    t = job_house(rng, "weaver", "minecraft:white_carpet", planks, ((1, 3), (2, 3)))
    for x in (2, W - 3):
        t.set(x, 1, D - 2, *LOOM)
    for x, y, z in ((1, 1, D - 2), (1, 2, D - 2), (1, 1, D - 3)):
        t.set(x, y, z, "minecraft:white_wool")
    t.set(W - 2, 1, D - 2, "minecraft:crafting_table")
    t.set(W - 2, 1, D - 4, *BARREL)
    for x in (W - 3, W - 2):
        t.set(x, 1, 4, *TOP_SLAB)
        t.set(x, 2, 4, "minecraft:white_carpet")
    lantern(t, 1, 1, 2)
    lantern(t, W - 2, 1, 2)
    return t


def dye_works():
    """The building of the dyer: the shed with a loom (the work block of the vanilla shepherd) and bales of dyed wool,
    and a yard with beds of dandelions, poppies and cornflowers (the colors of the dyes) and 2 dye vats (water
    cauldrons). A path of coarse dirt goes from the back door to the back fence. The vats are not next to the fence."""
    rng = random.Random(73)
    flowers = {1: "minecraft:dandelion", 2: "minecraft:poppy", W - 3: "minecraft:poppy", W - 2: "minecraft:cornflower"}
    vats = ((3, SHED_DEPTH + 1), (W - 4, SHED_DEPTH + 1))

    def ground(x, z):
        return "minecraft:coarse_dirt" if x == W // 2 else GRASS

    def plants(x, z):
        return WATER_CAULDRON if (x, z) in vats else flowers.get(x)

    t = job_building(rng, "dyer", "minecraft:red_dye", ground, plants, work=LOOM)
    t.set(1, 1, 2, "minecraft:red_wool")
    t.set(1, 2, 2, "minecraft:yellow_wool")
    t.set(2, 1, 2, "minecraft:blue_wool")
    return t


def paper_mill():
    """The building of the papermaker: a house with a lectern (the work block of the vanilla librarian), 2 vats of
    pulp (water cauldrons), barrels of sugar cane, a crafting table, bookshelves, and a counter with sheets of paper
    to dry (white carpets). The path from the door to the lectern stays free."""
    rng = random.Random(74)
    t = job_house(rng, "papermaker", "minecraft:paper", planks, ((1, 3, "east"), (7, 4)))
    t.set(W // 2, 1, D - 3, "minecraft:lectern", {"facing": "north", "has_book": "false", "powered": "false"})
    for x in (3, W - 4):
        t.set(x, 1, D - 2, *WATER_CAULDRON)
    for z in (D - 3, D - 4):
        t.set(1, 1, z, *BARREL)
    t.set(2, 1, D - 2, "minecraft:crafting_table")
    for x, y, z in ((W - 2, 1, D - 2), (W - 2, 2, D - 2), (W - 2, 1, D - 3)):
        t.set(x, y, z, "minecraft:bookshelf")
    for x in (1, 2):
        t.set(x, 1, 4, *TOP_SLAB)
        t.set(x, 2, 4, "minecraft:white_carpet")
    lantern(t, 1, 1, 2)
    lantern(t, W - 2, 1, 2)
    return t


# ---------------------------------------------------------------- homes that grow in place

# A house-workshop of the town and city tiers grows in place: the builders add a storey to it (see
# VillageGrowth). The piece of step 1 is the house-workshop of the job (HOME_BEDS beds). The piece of step 2 has a
# second storey and 4 beds, and the piece of step 3 has a third storey and 6 beds. Each step keeps the blocks of the
# step before at the same positions, except the roof and the blocks of the new stairs: the job sign, the house sign,
# the work blocks, the beds and the door do not move. Thus the builders add blocks and remove few. The pieces of the
# steps have the size of the plot of the step 1 piece and a greater height.
#
# The new storey has the walls of the storey below and the roof of the house on it (see add_storey). A stair in the
# storey below goes up to the new floor, through a hole in it. The style of the house gives the height of a storey
# (see StoreyStyle).
# The work blocks of the reach check (TemplateReach in the GameTests): the job sites of the vanilla professions, the
# containers and the work tables, the cauldrons and the anvils.
REACH_WORK_BLOCKS = {f"minecraft:{name}" for name in (
    "barrel", "chest", "trapped_chest", "crafting_table", "furnace", "blast_furnace", "smoker", "smithing_table",
    "grindstone", "loom", "lectern", "fletching_table", "stonecutter", "composter", "cartography_table",
    "brewing_stand", "cauldron", "water_cauldron", "lava_cauldron", "powder_snow_cauldron", "anvil", "chipped_anvil",
    "damaged_anvil")}
# A step between 2 positions of the reach walk: the 4 sides, as (dx, dz) and the facing of a stair that goes up there.
STEP_SIDES = (("north", 0, -1), ("south", 0, 1), ("west", -1, 0), ("east", 1, 0))


# The stairs and the positions of a bed that the search of a new storey tries at most: the search stays short, and the
# first positions along the walls fit in most homes.
STAIR_TRIALS = 400
BED_TRIALS = 8


@dataclasses.dataclass(frozen=True)
class StoreyStyle:
    """The storeys of the homes of a style.

    - wall_top: the layer of the top of the walls of the ground floor.
    - storey: the height of a storey. The floor of the new storey is at the layer storey (step 2) or 2 * storey
      (step 3), and its walls are the walls of the ground floor, storey blocks higher.
    - roof_at_floor: true for a flat roof on the walls: the roof is the floor of the new storey, and a copy of the roof
      goes on the new storey. Else the roof stands above the floor of the new storey, and goes up with the storey.
    - floor: the block of a new floor. stair, support: the block of a step of the stair, and the block under it.
    - porch: the block of a row over the porch at step 2, or None.
    """
    wall_top: int
    storey: int
    roof_at_floor: bool
    floor: str
    stair: str
    support: str
    porch: tuple | None


SLAB_ROW = ("minecraft:dark_oak_slab", {"type": "bottom", "waterlogged": "false"})
# The storeys of the base style (see house_shell): a beam at the top of the walls holds the floor of the new storey.
BASE_STOREY = StoreyStyle(4, 4, False, "minecraft:spruce_planks", "minecraft:spruce_stairs", "minecraft:spruce_planks",
                          SLAB_ROW)


# The blocks that a villager climbs when it moves against a block with its feet in them (the block tag
# minecraft:climbable). The path finder walks through them: it does not climb.
CLIMBABLE = ("minecraft:ladder", "minecraft:vine", "minecraft:scaffolding", "minecraft:weeping_vines",
             "minecraft:weeping_vines_plant", "minecraft:twisting_vines", "minecraft:twisting_vines_plant",
             "minecraft:cave_vines", "minecraft:cave_vines_plant")


def walk(state):
    """How a villager walks through a block or on it, as the path finder of a villager of the village (BlockKinds.walk
    and FolkNavigation): "through" a block with no collision, a carpet, a wooden door or a climbable block (see
    CLIMBABLE), "on" a block with a top of 1 block or lower, else "blocked". A closed trapdoor on the top half of a
    block is "blocked": a villager does not walk under it and does not jump onto it."""
    name, props = state
    if name in CLIMBABLE:
        return "through"
    if name.endswith("_trapdoor") and props.get("half") == "top" and props.get("open") == "false":
        return "blocked"
    boxes = collision(name, props)
    if not boxes or name.endswith("_carpet") or name.endswith("_door") and name != "minecraft:iron_door":
        return "through"
    return "blocked" if max(b[4] for b in boxes) > 16 else "on"


# The height of a villager, in blocks (the box of the vanilla villager). A villager stands only where the free height
# above its feet is this height or more (see free_height).
VILLAGER_HEIGHT = 1.95
# The part of a block under a villager that stands in its middle, in 1/16 of a block: the box of the villager is 0.6
# blocks wide.
VILLAGER_SPAN = (3.2, 12.8)


def body_shape(name, props):
    """The collision shape of a block for the free height of a villager (see free_height): the shape of the game, with
    the shape of a trapdoor (a plate of 3/16 of a block: at the bottom, at the top, or on a side when open)."""
    if name.endswith("_trapdoor"):
        if props.get("open") == "true":
            return ({"north": box(0, 0, 13, 16, 16, 16), "south": box(0, 0, 0, 16, 16, 3),
                     "west": box(13, 0, 0, 16, 16, 16), "east": box(0, 0, 0, 3, 16, 16)}[props["facing"]],)
        return (box(0, 13, 0, 16, 16, 16),) if props.get("half") == "top" else (box(0, 0, 0, 16, 3, 16),)
    return collision(name, props)


def under_villager(b):
    """True if a box of a shape is under the box of a villager that stands in the middle of the block."""
    low, high = VILLAGER_SPAN
    return b[0] < high and b[3] > low and b[2] < high and b[5] > low


def free_height(t, pos):
    """The free height above the feet of a villager at a position, in blocks. The feet stand on the top of the block
    below, or on the top of a thin block at the position (a carpet). The free height goes up to the lowest box above
    the feet in the 3 blocks from the position up (a slab, a trapdoor, a lantern, a full block). A villager is
    VILLAGER_HEIGHT blocks high: with less free height, it does not fit there."""
    x, y, z = pos
    tops = [b[4] / 16 - 1 for b in body_shape(*state_at(t, x, y - 1, z)) if under_villager(b)]
    tops += [b[4] / 16 for b in body_shape(*state_at(t, x, y, z)) if under_villager(b) and b[4] <= 16]
    feet = max(tops, default=-1.0)
    ceiling = 3.0
    for dy in (0, 1, 2):
        for b in body_shape(*state_at(t, x, y + dy, z)):
            if under_villager(b) and dy + b[4] / 16 > feet:
                ceiling = min(ceiling, max(dy + b[1] / 16, feet))
    return ceiling - feet


def reach_free(t, pos):
    """A villager walks through the block at the position: not a work block, not a bed (see TemplateReach.free)."""
    name, props = state_at(t, *pos)
    return name not in REACH_WORK_BLOCKS and not name.endswith("_bed") and walk((name, props)) == "through"


def unreachable(t, closed=()):
    """The work blocks and the bed heads of a template that a walk from the front row (z = 0, at the height of the
    connector, y = 1) does not reach, as TemplateReach.unreachable in the GameTests (see reach). The walk does not go
    through the closed positions."""
    reached = reach(t, closed)
    missing = []
    for (x, y, z), ((name, props), _) in t.blocks.items():
        if is_bed_head(name, props):
            if not near_head(reached, x, y, z, dict(props)["facing"]):
                missing.append(f"{name} {x} {y} {z}")
        elif name in REACH_WORK_BLOCKS and not near(reached, x, y, z):
            missing.append(f"{name} {x} {y} {z}")
    return sorted(missing)


def near(reached, x, y, z):
    """True if a reached position is next to the block, with the feet or the head at the layer of the block."""
    return any((x + dx, y, z + dz) in reached or (x + dx, y - 1, z + dz) in reached for _, dx, dz in STEP_SIDES)


def is_bed_head(name, props):
    return name.endswith("_bed") and dict(props).get("part") == "head"


def near_head(reached, x, y, z, facing):
    """True if a reached position is next to the head of a bed, with the feet at the layer of the bed, on one of the 3
    sides that are not the side of the foot. The facing of a bed goes from the foot to the head. The vanilla behavior
    SleepInBed starts at 2 blocks or less from the head: a villager at the foot of the bed does not lie down."""
    foot = next((-dx, -dz) for side, dx, dz in STEP_SIDES if side == facing)
    return any((x + dx, y, z + dz) in reached for _, dx, dz in STEP_SIDES if (dx, dz) != foot)


def check_bed_heads(t, name):
    """Each bed of a piece has a free position next to its head that a walk from the front row reaches (see
    near_head)."""
    heads = [(pos, dict(props)["facing"]) for pos, ((block, props), _) in t.blocks.items()
             if is_bed_head(block, props)]
    if not heads:
        return
    reached = reach(t)
    missing = sorted(pos for pos, facing in heads if not near_head(reached, *pos, facing))
    if missing:
        raise SystemExit(f"{name}: no free position next to the head of the beds {missing}")


def full_block(t, pos):
    """True for a block of a wall at a position: a block with a full collision box, or a block higher than 1 block (a
    fence). A bed is not a wall."""
    name, props = state_at(t, *pos)
    if name.endswith("_bed"):
        return False
    boxes = collision(name, props)
    return walk((name, props)) == "blocked" or any(
        b[0] <= 0 and b[1] <= 0 and b[2] <= 0 and b[3] >= 16 and b[4] >= 16 and b[5] >= 16 for b in boxes)


def against_wall(t, head, facing):
    """True if a bed stands against a wall: a wall block touches its head on the side of the facing, or wall blocks
    touch its foot and its head on the same long side."""
    dx, dz = SIDES[facing]
    x, y, z = head
    if full_block(t, (x + dx, y, z + dz)):
        return True
    return any(full_block(t, (x + sx, y, z + sz)) and full_block(t, (x - dx + sx, y, z - dz + sz))
               for sx, sz in ((dz, dx), (-dz, -dx)))


def bed_heads(t):
    """The position and the facing of the head of each bed of a template, in the order of the positions."""
    return sorted((pos, dict(props)["facing"]) for pos, ((block, props), _) in t.blocks.items()
                  if is_bed_head(block, props))


def roofed(t, x, y, z):
    """True if a block of the template is above the position: the position is in a building."""
    return any(state_at(t, x, top, z)[0] != "minecraft:air" for top in range(y + 2, t.size[1]))


def bed_cell_free(t, x, y, z):
    """True if a bed can stand at a position: air with air above it, a floor under it, in the building."""
    return (0 < x < t.size[0] - 1 and 0 < z < t.size[2] - 1 and state_at(t, x, y, z)[0] == "minecraft:air"
            and state_at(t, x, y + 1, z)[0] == "minecraft:air" and walk(state_at(t, x, y - 1, z)) == "on"
            and roofed(t, x, y, z))


def wall_beds(t):
    """Moves each bed that does not stand against a wall (see against_wall) to the nearest free position against a
    wall on its layer. The walk from the front row must reach each bed head and each work block after the move (see
    unreachable). A bed with no such position stays: check_bed_walls then stops the script. Returns the template."""
    for head, facing in bed_heads(t):
        if against_wall(t, head, facing):
            continue
        dx, dz = SIDES[facing]
        x, y, z = head
        foot = (x - dx, y, z - dz)
        old = {pos: t.blocks[pos] for pos in (foot, head)}
        for pos in old:
            t.set(*pos, "minecraft:air")
        options = []
        for nz in range(1, t.size[2] - 1):
            for nx in range(1, t.size[0] - 1):
                for side, sdx, sdz in STEP_SIDES:
                    new_head = (nx + sdx, y, nz + sdz)
                    if bed_cell_free(t, nx, y, nz) and bed_cell_free(t, *new_head) and against_wall(t, new_head,
                                                                                                    side):
                        distance = abs(nx - foot[0]) + abs(nz - foot[2])
                        options.append((distance, nz, nx, side, new_head))
        for _, nz, nx, side, new_head in sorted(options):
            t.set(nx, y, nz, *old[foot][0][0:1], dict(old[foot][0][1], facing=side))
            t.set(*new_head, *old[head][0][0:1], dict(old[head][0][1], facing=side))
            if not unreachable(t):
                break
            t.set(nx, y, nz, "minecraft:air")
            t.set(*new_head, "minecraft:air")
        else:
            t.blocks.update(old)
    return t


def check_bed_walls(t, name):
    """Each bed of a piece stands against a wall (see against_wall): a villager does not sleep in the middle of a
    room."""
    missing = [pos for pos, facing in bed_heads(t) if not against_wall(t, pos, facing)]
    if missing:
        raise SystemExit(f"{name}: the beds {missing} do not stand against a wall")


def reach(t, closed=()):
    """The positions of a template that a walk from the front row at the layer of the street reaches. A step goes 1 block to a side, at the same
    level or 1 block higher or lower. A step 1 block higher needs a free block 2 blocks above the start. The walk does
    not go on a bed: a villager can sleep in it. The walk does not go where a villager does not fit (see
    free_height), and not through the closed positions."""
    sx, sy, sz = t.size

    def standable(p):
        x, y, z = p
        below = state_at(t, x, y - 1, z)
        return (0 <= x < sx and 0 <= z < sz and reach_free(t, p) and reach_free(t, (x, y + 1, z))
                and walk(below) == "on" and not below[0].endswith("_bed") and free_height(t, p) >= VILLAGER_HEIGHT)

    reached = set()
    y = front_level(t)
    todo = [(x, y, 0) for x in range(sx) if reach_free(t, (x, y, 0)) and reach_free(t, (x, y + 1, 0))]
    reached.update(todo)
    while todo:
        x, y, z = todo.pop()
        for _, dx, dz in STEP_SIDES:
            for dy in (-1, 0, 1):
                nxt = (x + dx, y + dy, z + dz)
                if nxt not in reached and nxt not in closed and (dy <= 0 or reach_free(t, (x, y + 2, z))) and standable(nxt):
                    reached.add(nxt)
                    todo.append(nxt)
    return reached


def front_level(t):
    """The layer of the street of a template: the layer of the door connector on the north side, else 1."""
    for (_, y, z), ((name, _props), nbt) in t.blocks.items():
        if name == "minecraft:jigsaw" and z == 0 and nbt.get("name") == HOUSE_FRONT:
            return y
    return 1


def traps(t):
    """The places of a template where a villager can get and from where no walk leads out of the template, and the
    tops of the ladders with no way off them (see check_traps). As TemplateExits in the GameTests.

    The street is in front of the template, at the layer of the door connector (see front_level). The ground around
    the template is at the same layer. A villager gets into the template from each position of the edge at this
    layer. From a position, a villager gets to:

    - a position of the walk (see reach): a step 1 block to a side, at the same level or 1 block higher or lower,
      to a position where the villager fits (see free_height),
    - the end of a fall: a step to a side into a free space with no floor under it, and a fall down to a floor,
    - a climbable block (see CLIMBABLE) at its feet: a villager that pushes against a block there goes up. It climbs
      to the top of the climbable blocks and 1 block higher. At each level of the climb, it can step to a side onto
      a floor at the level of its feet, or fall to a side.

    A villager gets out of the template from a position next to the edge, at the layer of the street or 1 block
    higher or lower. Only the steps of the walk lead out: the path finder of a villager does not climb, and it does
    not plan a fall of 2 blocks or more into a pit (see FolkNavigation.FALL). A position where a villager can get and
    from where no walk leads out is a trap. The top of a climb with no step and no fall to a side is a trap too: the
    villager pushes against the blocks around it, climbs again and falls back, for ever."""
    sx, sy, sz = t.size
    ground = front_level(t)

    def inside(p):
        return 0 <= p[0] < sx and 0 <= p[1] < sy and 0 <= p[2] < sz

    def body(p):
        return inside(p) and reach_free(t, p) and reach_free(t, (p[0], p[1] + 1, p[2]))

    def floor(p):
        return walk(state_at(t, p[0], p[1] - 1, p[2]))

    def standable(p):
        return (body(p) and floor(p) == "on" and not state_at(t, p[0], p[1] - 1, p[2])[0].endswith("_bed")
                and free_height(t, p) >= VILLAGER_HEIGHT)

    def steps(p):
        x, y, z = p
        for _, dx, dz in STEP_SIDES:
            for dy in (-1, 0, 1):
                nxt = (x + dx, y + dy, z + dz)
                if (dy <= 0 or reach_free(t, (x, y + 2, z))) and standable(nxt):
                    yield nxt

    def fall(p):
        """The end of a fall from the free space p with no floor under it, or None."""
        if not body(p) or floor(p) != "through":
            return None
        x, y, z = p
        for low in range(y - 1, 0, -1):
            if not reach_free(t, (x, low, z)):
                return None
            below = floor((x, low, z))
            if below != "through":
                return (x, low, z) if below == "on" else None
        return None

    def sides(p, climbing):
        x, y, z = p
        for _, dx, dz in STEP_SIDES:
            nxt = (x + dx, y, z + dz)
            end = fall(nxt)
            if end:
                yield end
            if climbing and standable(nxt):
                yield nxt

    starts = {(x, ground, z) for x in range(sx) for z in range(sz)
              if (x in (0, sx - 1) or z in (0, sz - 1)) and body((x, ground, z))
              and (z == 0 or standable((x, ground, z)))}
    reached = set(starts)
    todo = sorted(starts)
    dead = set()
    while todo:
        pos = todo.pop()
        nxt = list(steps(pos)) + list(sides(pos, False))
        if state_at(t, *pos)[0] in CLIMBABLE:
            top = pos
            while state_at(t, *top)[0] in CLIMBABLE and body((top[0], top[1] + 1, top[2])):
                top = (top[0], top[1] + 1, top[2])
                nxt += list(sides(top, True))
            if not any(sides(top, True)):
                dead.add(top)
        for p in nxt:
            if p not in reached:
                reached.add(p)
                todo.append(p)

    def leaves(p):
        x, y, z = p
        return any(not inside((x + dx, ground, z + dz))
                   and (y - ground in (0, 1) or y == ground - 1 and reach_free(t, (x, y + 2, z)))
                   for _, dx, dz in STEP_SIDES)

    back = {}
    for pos in reached:
        for nxt in steps(pos):
            back.setdefault(nxt, []).append(pos)
    out = {p for p in reached if leaves(p)}
    todo = sorted(out)
    while todo:
        for p in back.get(todo.pop(), ()):
            if p not in out:
                out.add(p)
                todo.append(p)
    return sorted(reached - out), sorted(dead)


def in_parallel(work, items):
    """The results of work(item) for each item, in the order of the items. The processes are copies of this one: work
    can read the tables of the script, but its changes to them stay in its process. work is a function of a module, and
    the items and the results are simple data. A system with no fork does the work in this process."""
    if "fork" not in multiprocessing.get_all_start_methods():
        return [work(item) for item in items]
    sys.stdout.flush()
    with multiprocessing.get_context("fork").Pool() as pool:
        results = pool.map(functools.partial(guarded, work), items, chunksize=1)
    problems = [problem for _, problem in results if problem is not None]
    if problems:
        raise SystemExit("\n".join(problems))
    return [result for result, _ in results]


def guarded(work, item):
    """The result of work(item) and no problem, or no result and the message of the check that stops the script. A
    process of a pool must not stop: the pool then waits for its result with no end."""
    try:
        return work(item), None
    except SystemExit as problem:
        return None, str(problem)


def trap_problems(path):
    """The traps in the templates of a building file."""
    problems = []
    with open(path, encoding="utf-8") as f:
        meta = json.load(f)
    for template in [meta["structure"], *sorted(meta.get("variants", {}).values())]:
        cells, ladders = traps(read_template(os.path.join(DATA, "structure", *template.split(":")[1].split("/"))
                                             + ".nbt"))
        if cells or ladders:
            problems.append(f"{template}: trap positions {cells[:8]}{' ...' if len(cells) > 8 else ''}, "
                            f"tops of ladders with no way off {ladders}")
    return problems


def check_traps():
    """Each building file of the mod has no trap (see traps), in each template of the file: a villager that gets into
    a building can always walk out of it. The check reads the structure files. Each problem stops the script."""
    files = [os.path.join(folder, file) for folder, _, names in sorted(os.walk(BUILDINGS)) for file in sorted(names)
             if file.endswith(".json")]
    problems = [problem for found in in_parallel(trap_problems, files) for problem in found]
    if problems:
        raise SystemExit("A villager can get to a place in these buildings and not walk out:\n" + "\n".join(problems))


def bed_count(t):
    return sum(1 for (name, props), _ in t.blocks.values()
               if name.endswith("_bed") and dict(props).get("part") == "head")


def shell_depth(t, style):
    """The depth of the house of a house-workshop: the back wall is the last row with a full top of the walls. The
    yard behind a shed has no wall there."""
    width = t.size[0]
    rows = [z for z in range(1, t.size[2])
            if all(state_at(t, x, style.wall_top, z)[0] != "minecraft:air" for x in range(width))]
    return max(rows) + 1


def is_wall_block(name):
    """True for a block of a wall that the new storey copies: not air, not a door, not a work block."""
    return name != "minecraft:air" and "door" not in name and name not in REACH_WORK_BLOCKS


def stair_runs(t, style, base, depth, holes):
    """The stairs that go up from a storey to the new floor at the layer base: storey - 1 cells, each a side of the
    one before, then a cell of the new floor. t is the piece before the new storey. Each cell of the stair is free
    from the floor of the storey up to the new floor, and stands on the floor of the storey. The runs along the walls
    come first."""
    width = t.size[0]
    floor = base - style.storey
    count = style.storey - 1
    cells = [(x, z) for z in range(2, depth - 1) for x in range(1, width - 1)]

    def free(x, z):
        if (x, z) in holes or walk(state_at(t, x, floor, z)) != "on":
            return False
        if any(state_at(t, x, y, z)[0] != "minecraft:air" for y in range(floor + 1, base)):
            return False
        top = state_at(t, x, base, z)[0]
        return top == "minecraft:air" or top == style.floor

    def walls(x, z):
        return (x in (1, width - 2)) + (z in (2, depth - 2))

    runs = []

    def extend(run, facings):
        if len(run) == count + 1:
            land = run[-1]
            if land in cells and land not in holes:
                runs.append((-sum(walls(*c) for c in run[:-1]), tuple(run[:-1]), tuple(facings), land))
            return
        for facing, dx, dz in STEP_SIDES:
            nxt = (run[-1][0] + dx, run[-1][1] + dz)
            if nxt in run:
                continue
            if len(run) < count and not (nxt in cells and free(*nxt)):
                continue
            extend(run + [nxt], facings + [facing])

    for c1 in cells:
        if free(*c1):
            extend([c1], [])
    runs.sort()
    return [run[1:] for run in runs]


def add_storey(t, step, style):
    """The piece of a step of a home: the piece of the step before with a new storey on it (see StoreyStyle). The
    roof of the step before goes up on the new storey. The walls of the new storey are the walls of the ground floor,
    with a wall block in the place of a door, an opening or a work block. A chimney goes up through the new storey to
    the new roof. A stair in the storey below goes up to the new floor, and HOME_BEDS beds stand on it. The new storey
    of a house-workshop also has a job post (see place_post). A shed with no space for a stair gets its first stair in its yard (see
    yard_stairs). The stair, the beds and the post go to the first positions where a walk from the porch reaches each
    work block and each bed (see unreachable), with no trap (see traps)."""
    sx, sy, sz = t.size
    depth = shell_depth(t, style)
    base = style.storey * (step - 1)
    below = base - style.storey
    roof_from = base if style.roof_at_floor else base + 1
    out = Template(sx, sy + style.storey, sz)
    # The chimneys: a column of blocks in the house through the floor of the new storey.
    chimneys = {}
    for z in range(2, depth - 1):
        for x in range(1, sx - 1):
            here, above = state_at(t, x, base, z)[0], state_at(t, x, base + 1, z)[0]
            if here != "minecraft:air" and above != "minecraft:air":
                top = max(y for y in range(base, sy) if state_at(t, x, y, z)[0] != "minecraft:air")
                chimneys[(x, z)] = (t.blocks[(x, base + 1, z)], top)
    for pos, entry in t.blocks.items():
        if pos[1] <= base or pos[2] >= depth:
            out.blocks[pos] = entry
    out.fixed = {pos for pos in t.fixed if pos[1] <= base or pos[2] >= depth}
    out.fill(0, base + 1, 0, sx - 1, sy + style.storey - 1, depth - 1, "minecraft:air")
    # The roof goes up with the new storey.
    for (x, y, z), entry in t.blocks.items():
        if y >= roof_from and z < depth and (x, z) not in chimneys and entry[0][0] != "minecraft:air":
            if z > 0 or y > style.wall_top:
                out.blocks[(x, y + style.storey, z)] = entry
    if step == 2 and style.porch:
        for x in range(sx):
            out.set(x, style.wall_top + 1, 0, *style.porch)
    # The floor of the new storey.
    for z in range(2, depth - 1):
        for x in range(1, sx - 1):
            if state_at(out, x, base, z)[0] == "minecraft:air" and not style.roof_at_floor:
                out.set(x, base, z, style.floor)
    # The walls of the new storey: the walls of the ground floor. A door, an opening or a work block gets the block of
    # its row, and the first row gets the blocks of the second row.
    for x in range(sx):
        for z in range(1, depth):
            if not (x in (0, sx - 1) or z in (1, depth - 1)):
                continue
            for y in range(1, style.wall_top + 1):
                source = y + 1 if y == 1 and style.wall_top > 2 else y
                name = state_at(t, x, y, z)[0]
                corner = x in (0, sx - 1) and z in (1, depth - 1)
                entry = t.blocks.get((x, y if corner else source, z))
                if entry is None or not is_wall_block(entry[0][0]) or not is_wall_block(name):
                    entry = row_block(t, x, source, z, sx, depth)
                out.blocks[(x, base + y, z)] = entry
    front_windows(out, base, depth, style)
    if style.roof_at_floor:
        wall_courtyard(out, t, base, depth, style)
    # The chimneys go up through the new storey and the new roof.
    for (x, z), (entry, top) in chimneys.items():
        for y in range(base + 1, top + style.storey + 1):
            out.blocks[(x, y, z)] = entry
    taken = set(chimneys)
    for run, facings, land in stair_runs(t, style, base, depth, taken)[:STAIR_TRIALS]:
        trial = Template(*out.size)
        trial.blocks = dict(out.blocks)
        for height, (cell, facing) in enumerate(zip(run, facings), start=1):
            for y in range(below + 1, below + height):
                trial.set(cell[0], y, cell[1], style.support)
            trial.set(cell[0], below + height, cell[1], style.stair, stairs(facing))
            trial.set(cell[0], base, cell[1], "minecraft:air")
        # In a low storey, the head of a villager that steps onto the stair goes through the new floor: the cell
        # behind the first step also gets a hole.
        entry = {side: (dx, dz) for side, dx, dz in STEP_SIDES}[facings[0]]
        behind = (run[0][0] - entry[0], run[0][1] - entry[1])
        if below + 3 >= base:
            if behind in taken or state_at(trial, behind[0], base, behind[1])[0] != style.floor:
                continue
            trial.set(behind[0], base, behind[1], "minecraft:air")
        used = taken | set(run) | {land, behind}
        if unreachable(trial) or place_beds(trial, base, depth, used) is None:
            continue
        light_storey(trial, base, depth)
        if (not has_job(t) or place_post(trial, base, depth, used)) and not any(traps(trial)):
            trial.fixed = set(out.fixed)
            return trial
    if step == 2:
        for trial in yard_stairs(out, style, base, depth):
            if furnish_shed(trial, base, depth) and not any(traps(trial)):
                trial.fixed = set(out.fixed)
                return trial
    raise ValueError(f"no stair and no beds for the step {step}")


def is_window(name):
    return name.endswith(("_pane", "iron_bars"))


def front_windows(t, base, depth, style):
    """Puts windows in the front wall of a new storey with the floor at the layer base: the block and the layers of the
    windows of its side walls. A window is 2 blocks from each corner, and a wide front also has a window in the
    middle."""
    width = t.size[0]
    sides = {base + y: state_at(t, x, base + y, z) for y in range(1, style.wall_top + 1) for z in range(2, depth - 1)
             for x in (0, width - 1) if is_window(state_at(t, x, base + y, z)[0])}
    columns = (2, width // 2, width - 3) if width > W else (2, width - 3)
    for y, window in sides.items():
        for x in columns:
            t.set(x, y, 1, *window)


def wall_courtyard(t, before, base, depth, style):
    """Puts walls around the courtyard of a house on a new storey with the floor at the layer base: the courtyard stays
    open to the sky. The courtyard is the hole in the flat roof of the piece before. The walls are the walls of the
    ground floor, with a window with iron bars in the place of an opening."""
    court = {(x, z) for x in range(1, t.size[0] - 1) for z in range(2, depth - 1)
             if state_at(before, x, base, z)[0] == "minecraft:air"}
    for x, z in {(x + dx, z + dz) for x, z in court for dx in (-1, 0, 1) for dz in (-1, 0, 1)} - court:
        for y in range(1, style.wall_top + 1):
            entry = before.blocks[(x, y, z)]
            if is_wall_block(entry[0][0]):
                t.blocks[(x, base + y, z)] = entry
            else:
                t.set(x, base + y, z, "minecraft:iron_bars" if y == 2 else style.floor)


def door(t, x, y, z, facing, hinge="left"):
    """A spruce door of 2 blocks, with its lower half at (x, y, z)."""
    for half, dy in (("lower", 0), ("upper", 1)):
        t.set(x, y + dy, z, "minecraft:spruce_door",
              {"facing": facing, "half": half, "hinge": hinge, "open": "false", "powered": "false"})


def furnish_shed(t, base, depth):
    """Puts the beds, the job post and the lights on a new storey of a shed with the floor at the layer base. The beds
    stand side by side at the end of the room that is far from the door of the yard stair, with the feet to the end
    wall. The front wall and the back wall have no window at the height of the beds. The post stands in the front corner near this door. The cells between them along the front wall stay free: the
    stair to the next storey stands there. Returns False when the post has no place."""
    width = t.size[0]
    door_x = next(x for x in range(width) if state_at(t, x, base + 1, depth - 1)[0].endswith("_door"))
    corner, end, step, facing = ((1, width - 2, -1, "west") if door_x < width // 2 else (width - 2, 1, 1, "east"))
    for z in range(2, 2 + HOME_BEDS):
        for x, part in ((end, "foot"), (end + step, "head")):
            t.set(x, base + 1, z, f"minecraft:{HOME_BED_COLOR}_bed",
                  {"facing": facing, "part": part, "occupied": "false"})
    for z in range(2, 2 + HOME_BEDS):
        fill_window(t, (end, z), (end + step, z), base + 1, depth)
    cells = {(x, z) for x in range(1, width - 1) for z in range(2, depth - 1)}
    placed = place_post(t, base, depth, cells - {(corner, 2)})
    light_storey(t, base, depth)
    return placed


# The ground under a stair in a yard, in the place of farmland.
YARD_GROUND = "minecraft:coarse_dirt"


def yard_stairs(t, style, base, depth):
    """The pieces with a stair in the yard behind a shed, the best ones first. t is the piece with the new storey, with
    the floor at the layer base. The stair goes up from the yard along the back wall, to a door in the back wall of the
    new storey. The stair takes only cells with air or with plants: the cells with no plant come first. In a pen, the
    stair starts at the back door of the shed. A fence separates the pen from the stair and from a walkway that goes from
    the back door to the trough: no animal gets onto the stair, and no villager falls from the stair into the pen."""
    sx, _, sz = t.size
    back = depth - 1
    count = style.storey - 1
    doors = [x for x in range(sx) if state_at(t, x, 1, back)[0].endswith("_door")]
    pen = any(state_at(t, x, 1, sz - 1)[0].endswith("_fence_gate") for x in range(sx))
    reached = reach(t)

    def plant(x, z):
        name, props = state_at(t, x, 1, z)
        return name not in REACH_WORK_BLOCKS and name != "minecraft:air" and walk((name, props)) == "through" \
            or state_at(t, x, 2, z)[0] == "minecraft:cocoa"

    def free(x, z):
        return (0 < x < sx - 1 and back < z < sz - 1 and walk(state_at(t, x, 0, z)) == "on"
                and dict(state_at(t, x, 0, z)[1]).get("waterlogged") != "true"
                and (state_at(t, x, 1, z)[0] == "minecraft:air" or plant(x, z))
                and all(state_at(t, x, y, z)[0] in ("minecraft:air", "minecraft:cocoa") for y in range(2, base + 3)))

    options = []

    def extend(run, facings):
        """run: the cells of the stair from the top to the bottom, then the cell in front of the stair."""
        if len(run) == count + 1:
            entry = run[-1]
            if (entry[0], 1, entry[1]) in reached and (not pen or entry in [(x, depth) for x in doors]):
                walls = sum(x in (1, sx - 2) for x, _ in run[:-1])
                options.append((sum(plant(*cell) for cell in run), -walls, tuple(run), tuple(facings)))
            return
        for side, dx, dz in STEP_SIDES:
            cell = (run[-1][0] + dx, run[-1][1] + dz)
            if cell not in run and free(*cell):
                extend(run + [cell], facings + [TOWARD[side]])

    for x in range(1, sx - 1):
        if x not in doors and free(x, depth):
            extend([(x, depth)], ["north"])
    for _, _, run, facings in sorted(options):
        trial = Template(*t.size)
        trial.blocks = dict(t.blocks)
        *steps, entry = run
        for (x, z), facing, height in zip(steps, facings, range(count, 0, -1)):
            for y in range(1, height):
                trial.set(x, y, z, style.support)
            trial.set(x, height, z, style.stair, stairs(facing))
        for x, z in run:
            for y in range(1, base + 3):
                if state_at(trial, x, y, z) == state_at(t, x, y, z):
                    trial.set(x, y, z, "minecraft:air")
        for x, z in run:
            if state_at(t, x, 0, z)[0] == "minecraft:farmland":
                trial.set(x, 0, z, YARD_GROUND)
        door(trial, run[0][0], base + 1, back, "south")
        if pen:
            fence_off(trial, walkway(trial, entry, back) | set(steps), back, set(run))
        yield trial


def walkway(t, entry, back):
    """The cells of the yard of a pen from the cell in front of the back door to the nearest cell next to the work block
    of the yard (the trough)."""
    sx, _, sz = t.size
    work = {(x, z) for x in range(1, sx - 1) for z in range(back + 1, sz - 1)
            if state_at(t, x, 1, z)[0] in REACH_WORK_BLOCKS}
    paths = [[entry]]
    seen = {entry}
    while paths:
        path = paths.pop(0)
        x, z = path[-1]
        # The cells along the back wall come first: the walkway does not cut the pen into 2 parts.
        nexts = sorted(((x + dx, z + dz) for _, dx, dz in STEP_SIDES), key=lambda cell: cell[1])
        if work.intersection(nexts) or not work:
            return set(path)
        for cell in nexts:
            if cell not in seen and cell[1] > back and state_at(t, cell[0], 1, cell[1])[0] == "minecraft:air":
                seen.add(cell)
                paths.append(path + [cell])
    return {entry}


def fence_off(t, cells, back, stair):
    """Puts a fence on each cell of the yard next to the cells, out of the cells and of the stair. The fence stands on a
    block of the yard (the trough, a hay block, a salt lick): an animal jumps on such a block."""
    for x, z in cells:
        for _, dx, dz in STEP_SIDES:
            cell = (x + dx, z + dz)
            name = state_at(t, cell[0], 1, cell[1])[0]
            if cell not in cells | stair and cell[1] > back and not name.endswith("_fence"):
                t.set(cell[0], 1 if name == "minecraft:air" else 2, cell[1], "minecraft:spruce_fence")


def row_block(t, x, y, z, width, depth):
    """The most common wall block of the row of a wall at a layer: the block of a wall in the place of a door or an
    opening."""
    if z in (1, depth - 1) and x not in (0, width - 1):
        row = [(i, y, z) for i in range(1, width - 1)]
    else:
        row = [(x, y, i) for i in range(2, depth - 1)]
    counts = {}
    for pos in row:
        entry = t.blocks.get(pos)
        if entry and is_wall_block(entry[0][0]) and "pane" not in entry[0][0] and "bars" not in entry[0][0]:
            counts[entry] = counts.get(entry, 0) + 1
    if not counts:
        return (("minecraft:spruce_planks", ()), None)
    return max(sorted(counts, key=repr), key=counts.get)


def fill_window(t, foot, head, y, depth):
    """Puts wall blocks in the place of the windows along the long side of a bed at the layer y: the bed stands against
    a full wall (see against_wall), and the window starts above the bed."""
    width = t.size[0]
    for dx, dz in ((0, 1), (0, -1), (1, 0), (-1, 0)):
        side = [(x + dx, z + dz) for x, z in (foot, head)]
        if all(x in (0, width - 1) or z in (1, depth - 1) for x, z in side):
            for x, z in side:
                if not full_block(t, (x, y, z)):
                    t.blocks[(x, y, z)] = row_block(t, x, y, z, width, depth)
            return


def place_beds(t, base, depth, taken):
    """Places HOME_BEDS beds on the floor at the layer base, at the first positions where the walk from the porch
    reaches each bed head and each work block. The positions against a wall come first (see against_wall). A window next
    to a bed starts above the bed (see fill_window). Returns the template, or None when no position fits."""
    y = base + 1
    width = t.size[0]
    cells = [(x, z) for z in range(depth - 2, 1, -1) for x in range(1, width - 1)]
    for _ in range(HOME_BEDS):
        placed = False
        trials = 0
        reached = reach(t)
        # The positions against a wall come first (see against_wall).
        tries = [(foot, side) for wall in (True, False) for foot in cells for side in STEP_SIDES
                 if against_wall(t, (foot[0] + side[1], y, foot[1] + side[2]), side[0]) == wall]
        for foot, (facing, dx, dz) in tries:
            if trials >= BED_TRIALS:
                break
            head = (foot[0] + dx, foot[1] + dz)
            if head not in cells or foot in taken or head in taken:
                continue
            if any(state_at(t, c[0], y, c[1])[0] != "minecraft:air"
                   or state_at(t, c[0], y + 1, c[1])[0] != "minecraft:air"
                   or walk(state_at(t, c[0], base, c[1])) != "on" for c in (foot, head)):
                continue
            if not near_head(reached, head[0], y, head[1], facing):
                continue
            t.set(foot[0], y, foot[1], f"minecraft:{HOME_BED_COLOR}_bed",
                  {"facing": facing, "part": "foot", "occupied": "false"})
            t.set(head[0], y, head[1], f"minecraft:{HOME_BED_COLOR}_bed",
                  {"facing": facing, "part": "head", "occupied": "false"})
            trials += 1
            if not unreachable(t):
                if not against_wall(t, (head[0], y, head[1]), facing):
                    fill_window(t, foot, head, y, depth)
                taken |= {foot, head}
                placed = True
                break
            t.set(foot[0], y, foot[1], "minecraft:air")
            t.set(head[0], y, head[1], "minecraft:air")
        if not placed:
            return None
    return t


# The work blocks that are not the main work block of a job: the stores and the tables that many jobs have.
COMMON_WORK_BLOCKS = ("minecraft:barrel", "minecraft:chest", "minecraft:trapped_chest", "minecraft:crafting_table")


def has_job(t):
    """True if a home has a job sign: a house-workshop."""
    return any(name == JOB_SIGN for (name, _props), _ in t.blocks.values())


def main_work_block(t):
    """The name and the properties of the main work block of a house-workshop: its first work block that is not in
    COMMON_WORK_BLOCKS, else its first work block."""
    blocks = [state_at(t, *pos) for pos, ((name, _props), _) in sorted(t.blocks.items()) if name in REACH_WORK_BLOCKS]
    return next((state for state in blocks if state[0] not in COMMON_WORK_BLOCKS), blocks[0])


def place_post(t, base, depth, taken):
    """Places the job post of a new storey with the floor at the layer base: the main work block of the job (see
    main_work_block) against a wall, and a job sign on the wall above it. The post goes to the first position where
    the walk from the porch reaches each work block and each bed, and does not climb over the work block. Returns False
    when no position fits."""
    y = base + 1
    (sign, _), nbt = next(entry for _, entry in sorted(t.blocks.items()) if entry[0][0] == JOB_SIGN)
    work, props = main_work_block(t)
    for z in range(depth - 2, 1, -1):
        for x in range(1, t.size[0] - 1):
            if (x, z) in taken or walk(state_at(t, x, base, z)) != "on" \
                    or any(state_at(t, x, y + dy, z)[0] != "minecraft:air" for dy in (0, 1)):
                continue
            for side, dx, dz in STEP_SIDES:
                wall = (x + dx, y + 1, z + dz)
                if wall[0] not in (0, t.size[0] - 1) and wall[2] not in (1, depth - 1) \
                        or collision(*state_at(t, *wall)) != FULL:
                    continue
                t.set(x, y, z, work, {**props, "facing": TOWARD[side]} if props.get("facing") in TOWARD else props)
                t.set(x, y + 1, z, sign, {"facing": TOWARD[side], "form": "wall", "size": "small"}, dict(nbt))
                if not unreachable(t, {(x, y + 1, z)}):
                    return True
                for dy in (0, 1):
                    t.set(x, y + dy, z, "minecraft:air")
    return False


def light_storey(t, base, depth):
    """A wall torch on each side wall of the new storey, at the height of the head: no monster spawns in it."""
    y = base + 2
    width = t.size[0]
    for x, facing in ((1, "east"), (width - 2, "west")):
        for z in (depth // 2, depth // 2 - 1, depth // 2 + 1):
            if state_at(t, x, y, z)[0] == "minecraft:air" and state_at(t, x, y - 1, z)[0] == "minecraft:air":
                t.set(x, y, z, *wall_torch(facing))
                break


@functools.cache
def home_step(style_name, name, step):
    """The piece of a step of a home (see STEP_STYLES) in a style, or None when the home does not grow in place: no
    stair and no beds fit in it."""
    homes, style = STEP_STYLES[style_name]
    if step == 1:
        return wall_beds(homes[name]())
    before = home_step(style_name, name, step - 1)
    if before is None:
        return None
    try:
        return add_storey(before, step, style)
    except ValueError:
        return None


def check_home_step(style_name, home, step):
    """Stops the script when the piece of a step of a home changes a block of the step before below the new storey,
    or has not the beds and the job signs of its step, or has a work block or a bed with no walk from the porch. Each
    storey of a house-workshop has a job sign. Each step gives HOME_BEDS beds."""
    style = STEP_STYLES[style_name][1]
    before, grown = home_step(style_name, home, step - 1), home_step(style_name, home, step)
    base = style.storey * (step - 1)
    name = f"{style_name or 'base'} {home}_step{step}"
    for pos, entry in before.blocks.items():
        if pos[1] > base or entry[0][0] == "minecraft:air" or grown.blocks.get(pos) == entry:
            continue
        # Only the stair changes blocks of the step before: its steps and the hole in the new floor. A stair in the
        # yard also takes the place of plants and farmland. No work block changes.
        now = grown.blocks.get(pos, (("minecraft:air", ()), None))[0][0]
        yard = pos[2] >= shell_depth(before, style)
        if now not in (style.stair, style.support, "minecraft:air", YARD_GROUND) \
                or entry[0][0] in REACH_WORK_BLOCKS or pos[1] <= base - style.storey and not yard:
            raise SystemExit(f"{name} changes the block {entry[0][0]} at {pos}")
    signs = sum(1 for (block_name, _props), _nbt in grown.blocks.values() if block_name == JOB_SIGN)
    if signs != (step if has_job(before) else 0):
        raise SystemExit(f"{name} has {signs} job signs")
    if bed_count(grown) != bed_count(before) + HOME_BEDS:
        raise SystemExit(f"{name} has {bed_count(grown)} beds, and the step before has {bed_count(before)}")
    problems = unreachable(grown)
    if problems:
        raise SystemExit(f"{name}: no walk to {problems}")


# ---------------------------------------------------------------- house-workshops of the Valeholm style

# A Norse house-workshop is a deep long house of LW x LD blocks: it fits each plot of a Norse street, as a long house.
# The jobs of the fields, the gardens, the animals, the lumberjacks, the miner, the digger, the fletcher, the tanner,
# the shepherd and the dyer have a short long house on the street (z = 1..NORSE_SHED - 1) and a fenced yard behind it.
NORSE_SHED = 9
NORSE_YARD_Z = range(NORSE_SHED, LD - 1)
NORSE_YARD_X = range(1, LW - 1)
# The water of a Norse field, in the middle of the yard: it gives water to all the farmland of the yard.
NORSE_WATER = (LW // 2, NORSE_SHED + 3)
# The beds of a Norse long house: on the 2 side walls, behind the hearth, with the heads to the back wall.
NORSE_BEDS = ((1, 10), (LW - 2, 10))
COMPOSTER = ("minecraft:composter", {"level": "0"})


def norse_yard_workshop(rng, job, icon, ground, plants, work=COMPOSTER):
    """The house-workshop of a job with a yard in the Valeholm style (the beekeeper, the fisher, and the jobs with a
    yard of style_jobs: the farmer, the gardeners, the forager, the rancher, the lumberjacks, the miner, the digger,
    the fletcher, the tanner, the shepherd and the dyer): a short long house on the street and a fenced yard behind
    it.

    - The house: the long house shell (see long_house_shell) with no hearth, a door on the street and a back door to
      the yard. The job sign stands on the porch next to the west porch post, and the house sign next to the east
      porch post.
    - The work blocks: the work block of the vanilla profession of the job in the west back corner, and a barrel next
      to the door.
    - The home: 2 beds side by side in the east half, with the heads to the east. The path from the door to the back
      door (x = 4) goes along the feet of the beds.
    - The yard: ground(x, z) gives the ground block of each position, and plants(x, z) gives the block above it, or
      None. A fence goes around the yard, with a lantern on each back corner.

    The caller adds the blocks of the job.
    """
    t = long_house_shell(rng, "house", cobble, depth=NORSE_SHED, hearth=False)
    mid = LW // 2
    back = NORSE_SHED - 1
    for y, half in ((1, "lower"), (2, "upper")):
        t.set(mid, y, back, "minecraft:spruce_door",
              {"facing": "south", "half": half, "hinge": "left", "open": "false", "powered": "false"})
    t.set(mid, 3, back, "minecraft:stripped_spruce_log", {"axis": "x"})
    t.set(1, 1, back - 1, *work)
    t.set(mid - 1, 1, 2, *BARREL)
    lantern(t, LW - 2, 1, 2)
    home_beds(t, (mid + 1, back - 3), (mid + 1, back - 2), facing="east")
    job_sign(t, 1, 1, 0, job, icon)
    for x in range(LW):
        for z in range(NORSE_SHED, LD):
            if x in NORSE_YARD_X and z in NORSE_YARD_Z:
                t.set(x, 0, z, *block(ground(x, z)))
                plant = plants(x, z)
                if plant:
                    t.set(x, 1, z, *block(plant))
            else:
                t.set(x, 0, z, cobble(rng))
                t.set(x, 1, z, "minecraft:spruce_fence")
    for x in (0, LW - 1):
        lantern(t, x, 2, LD - 1)
    return t


def norse_apiary():
    """The Valeholm building of the beekeeper: 2 beehives on stands of stripped logs among the flowers, and a path of
    coarse dirt. The yard has no campfire: a campfire burns, and the heart takes it as a brazier."""
    rng = random.Random(65)
    mid, row = NORSE_WATER
    hives = ((2, row), (LW - 3, row))
    flowers = FLOWERS + ("minecraft:oxeye_daisy", "minecraft:allium")

    def ground(x, z):
        return "minecraft:coarse_dirt" if x == mid else GRASS

    def plants(x, z):
        if (x, z) in hives:
            return "minecraft:stripped_spruce_log", LOG_Y
        if x == mid or (x + z) % 2:
            return None
        return flowers[rng.randrange(len(flowers))]

    t = norse_yard_workshop(rng, "beekeeper", "minecraft:honeycomb", ground, plants)
    for x, z in hives:
        t.set(x, 2, z, "minecraft:beehive", {"facing": "south", "honey_level": str(rng.randint(2, 5))})
    t.set(1, 1, 2, *BARREL)
    return t


def norse_fisher_hut():
    """The Valeholm building of the fisher: a house with barrels (the work block of the vanilla fisherman) and a tub,
    and a yard with a pond for the live catch. The pond is a row of waterlogged slabs, with a path of coarse dirt next
    to it: a builder stands on the path to add the water."""
    rng = random.Random(67)
    pond = range(2, LW - 2)
    row = LD - 3

    def ground(x, z):
        if z == row and x in pond:
            return WATER_SLAB
        return "minecraft:coarse_dirt" if z == row - 1 or x == LW // 2 else GRASS

    def plants(x, z):
        return BARREL if (x, z) in ((2, NORSE_SHED), (LW - 3, NORSE_SHED)) else None

    t = norse_yard_workshop(rng, "fisher", "minecraft:cod", ground, plants, work=BARREL)
    t.set(1, 1, 2, *WATER_CAULDRON)
    return t


def norse_workshop(rng, job, icon, beds=NORSE_BEDS, wide_front=False, wall_lower=cobble):
    """The house-workshop of a job in a Valeholm long house (the baker, the pastry cook, the butcher, and the jobs
    with no yard of style_jobs: the sawyers, the mason, the smelters, the blacksmith, the tinker, the carpenter, the
    weaver and the papermaker): the long house shell with the hearth (see long_house_shell), a door on the street or
    an open shop front. wall_lower gives the blocks of the lowest layer of the walls. The job sign stands on the porch
    next to the west porch post, and the house sign next to the east porch post. beds gives the foot of each bed of the
    home (see home_beds): the beds stand on the side walls behind the hearth (NORSE_BEDS). The caller adds the blocks
    of the job."""
    t = long_house_shell(rng, "house", wall_lower, wide_front=wide_front)
    home_beds(t, *beds)
    job_sign(t, 1, 1, 0, job, icon)
    return t


def norse_oven(t):
    """A brick oven on the back wall of a long house: a furnace in bricks, with a chimney of bricks through the steep
    roof. The chimney takes the place of the roof blocks, so the roof has no hole. The oven is east of the middle: the
    chimney does not touch the carved horns of the ridge."""
    x, z = LW // 2 + 1, LD - 2
    t.set(x, 1, z, "minecraft:furnace", {"facing": "north", "lit": "false"})
    for dx in (-1, 0, 1):
        t.set(x + dx, 2, z, "minecraft:bricks")
        if dx:
            t.set(x + dx, 1, z, "minecraft:bricks")
    for y in range(3, steep_roof_top(x + 1, LW) + 2):
        t.set(x + 1, y, z, "minecraft:bricks")


def norse_bakery():
    """The Valeholm building of the baker: a brick oven, a crafting table to knead the dough, barrels of flour, the
    wheat on hay bales and a cake on the counter."""
    rng = random.Random(68)
    t = norse_workshop(rng, "baker", "minecraft:bread")
    norse_oven(t)
    t.set(1, 1, LD - 2, "minecraft:crafting_table")
    for x, z in ((1, LD - 4), (2, LD - 2)):
        t.set(x, 1, z, *BARREL)
    for x, y, z in ((LW - 2, 1, LD - 2), (LW - 2, 1, LD - 3), (LW - 2, 2, LD - 3)):
        t.set(x, y, z, "minecraft:hay_block", LOG_Y)
    t.set(LW - 2, 1, 4, *TOP_SLAB)
    t.set(LW - 2, 2, 4, "minecraft:cake", {"bites": "0"})
    lantern(t, 1, 1, 2)
    return t


def norse_pastry_shop():
    """The Valeholm building of the pastry cook: an open shop front, a counter with cakes, a brick oven, pumpkins and
    barrels of sugar."""
    rng = random.Random(69)
    t = norse_workshop(rng, "pastry_cook", "minecraft:pumpkin_pie", wide_front=True)
    norse_oven(t)
    # The counter behind the open front, with a free passage in the middle.
    for x in (1, 2, LW - 3, LW - 2):
        t.set(x, 1, 3, *TOP_SLAB)
    for x in (2, LW - 3):
        t.set(x, 2, 3, "minecraft:candle_cake", {"lit": "false"})
    for x, y in ((1, 1), (2, 1), (2, 2)):
        t.set(x, y, LD - 2, "minecraft:pumpkin")
    for z in (LD - 3, LD - 4):
        t.set(LW - 2, 1, z, *BARREL)
    lantern(t, 1, 1, 5)
    return t


def norse_butchery():
    """The Valeholm building of the butcher: 2 smokers (the work block of the vanilla butcher), a block of coal, a
    chopping block, and a rack of chains on a beam across the room. The chains leave 2 blocks of space under them."""
    rng = random.Random(70)
    t = norse_workshop(rng, "butcher", "minecraft:cooked_beef")
    for x in (5, 6):
        t.set(x, 1, LD - 2, "minecraft:smoker", {"facing": "north", "lit": "false"})
    t.set(LW - 2, 1, LD - 2, "minecraft:coal_block")
    for x in range(1, LW - 1):
        t.set(x, 4, 12, "minecraft:stripped_spruce_log", {"axis": "x"})
    for x in (2, 3, 6):
        t.set(x, 3, 12, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(2, 1, 4, "minecraft:stripped_oak_log", LOG_Y)
    for z in (LD - 2, LD - 3):
        t.set(1, 1, z, *BARREL)
    t.set(LW - 2, 1, 4, *WATER_CAULDRON)
    lantern(t, 1, 1, 2)
    return t


# ---------------------------------------------------------------- house-workshops of the styles of the cultures

RAIL = ("minecraft:rail", {"shape": "north_south", "waterlogged": "false"})


@dataclasses.dataclass(frozen=True)
class SmelteryLayout:
    """The places of the blocks of a smeltery of a style (see style_smeltery). The back row is the row in front of the
    back wall.

    - furnaces: the x of the 2 blast furnaces on the back row.
    - ore_x: the x of the 2 blocks of raw ore on the back row and the row in front of it.
    - coal: (x, z) of the block of coal.
    - cauldron: (x, z) of the water cauldron. The barrel of sand of the smelter is 1 block in front of it (z - 1).
    - lanterns: (x, y, z) of each lantern after the lantern next to the door.
    """
    furnaces: tuple[int, int]
    ore_x: int
    coal: tuple[int, int]
    cauldron: tuple[int, int]
    lanterns: tuple[tuple[int, int, int], ...]


@dataclasses.dataclass(frozen=True)
class WorkshopStyle:
    """The style of the house-workshops of a culture (VALEHOLM, SUNREACH): the values that the builders of the styles
    (see style_jobs) take from the style.

    - width, depth: the size of a piece along the street and away from the street.
    - shed: the first row of the yard of a house-workshop with a yard. The house is z = 1..shed - 1.
    - water: (x, z) of the water of a field, in the middle of the yard.
    - seed: the builders add it to their seeds, so that each style has its own random blocks.
    - yard_workshop(rng, job, icon, ground, plants, work): the house and the yard of a job with a yard.
    - workshop(rng, job, icon, beds, wide_front, wall_lower): the house of a job with no yard.
    - oven(t): a brick oven with a chimney on the back wall of a house with no yard.
    - beds: the foot of each home bed of a house with no yard (see home_beds).
    - sawmill_lantern: (x, y, z) of the lantern of a sawmill after the lantern next to the door.
    - mason_cutter: (x, z) of the stonecutter of the mason. The block of stone to cut is in front of it (z - 1).
    - mason_lantern: (x, y, z) of the lantern of the mason after the lantern next to the door.
    - smeltery: the places of the blocks of a smeltery (see SmelteryLayout).
    """
    width: int
    depth: int
    shed: int
    water: tuple[int, int]
    seed: int
    yard_workshop: Callable[..., Template]
    workshop: Callable[..., Template]
    oven: Callable[[Template], None]
    beds: tuple[tuple[int, int], ...]
    sawmill_lantern: tuple[int, int, int]
    mason_cutter: tuple[int, int]
    mason_lantern: tuple[int, int, int]
    smeltery: SmelteryLayout


def style_farm(s):
    """The building of the farmer in the style s: a field of wheat, carrots, potatoes and beetroots around the water,
    and hay bales in the house."""
    rng = random.Random(s.seed + 61)
    rows = {1: "wheat", 2: "wheat", 3: "carrots", 5: "potatoes", 6: "beetroots", 7: "beetroots"}

    def plants(x, z):
        if x == s.water[0]:
            return None
        return crop(f"minecraft:{rows[x]}", rng, 3 if rows[x] == "beetroots" else 7)

    t = s.yard_workshop(rng, "farmer", "minecraft:wheat", functools.partial(field_ground, water=s.water), plants)
    for x, y in ((1, 1), (2, 1), (1, 2)):
        t.set(x, y, 2, "minecraft:hay_block", LOG_Y)
    return t


def style_garden(s):
    """The building of the gardener in the style s: 2 rows of pumpkins and melons on their stems, and sugar cane next
    to the water. The sugar cane is 1 block high, with no block next to it (see garden)."""
    rng = random.Random(s.seed + 62)
    mid, row = s.water
    stems = (row - 2, row + 2)

    def ground(x, z):
        if x == mid:
            return field_ground(x, z, s.water)
        return FARMLAND if abs(x - mid) == 2 and z in stems else GRASS

    def plants(x, z):
        side = x - mid
        if z == row and abs(side) == 1:
            return "minecraft:sugar_cane", {"age": "0"}
        if z not in stems:
            return None
        fruit = "pumpkin" if side < 0 else "melon"
        if abs(side) == 3:
            return f"minecraft:{fruit}"
        if abs(side) == 2:
            return f"minecraft:attached_{fruit}_stem", {"facing": "west" if side < 0 else "east"}
        return None

    t = s.yard_workshop(rng, "gardener", "minecraft:pumpkin", ground, plants)
    t.set(1, 1, 2, "minecraft:pumpkin")
    t.set(2, 1, 2, "minecraft:melon")
    return t


def style_jungle_garden(s):
    """The building of the gardener of the jungle in the style s: cocoa pods on 2 posts of jungle logs, 2 melons on
    their stems next to the water, and ferns along the sides of the yard."""
    rng = random.Random(s.seed + 63)
    mid, row = s.water
    posts = ((2, row), (s.width - 3, row))
    melons = {(mid, row - 1): "west", (mid, row + 1): "east"}

    def ground(x, z):
        if (x, z) == s.water:
            return WATER_SLAB
        if x == mid:
            return FARMLAND if (x, z) in melons else "minecraft:coarse_dirt"
        return GRASS

    def plants(x, z):
        if (x, z) in posts:
            return "minecraft:jungle_log", LOG_Y
        if (x, z) in melons:
            return "minecraft:attached_melon_stem", {"facing": melons[(x, z)]}
        if (x - mid, z - row) in ((-1, -1), (1, 1)):
            return "minecraft:melon"
        if abs(x - mid) == 3 and z != row:
            return "minecraft:fern" if rng.random() < 0.5 else None
        return None

    t = s.yard_workshop(rng, "gardener_jungle", "minecraft:cocoa_beans", ground, plants)
    # The posts: 3 jungle logs high, with a cocoa pod on each side. A pod faces its log.
    for px, pz in posts:
        for y in (2, 3):
            t.set(px, y, pz, "minecraft:jungle_log", LOG_Y)
        for side, (dx, dz) in SIDES.items():
            t.set(px + dx, 2, pz + dz, "minecraft:cocoa", {"age": str(rng.randint(1, 2)), "facing": TOWARD[side]})
    t.set(1, 1, 2, "minecraft:melon")
    return t


def style_forager_hut(s):
    """The building of the forager in the style s: mushrooms on podzol, wild flowers on grass (see forage_plants),
    and the finds in a barrel."""
    rng = random.Random(s.seed + 64)
    t = s.yard_workshop(rng, "forager", "minecraft:red_mushroom", functools.partial(forage_ground, width=s.width),
                        functools.partial(forage_plants, width=s.width))
    t.set(1, 1, 2, *BARREL)
    t.set(2, 1, 2, "minecraft:moss_block")
    return t


def style_ranch(s):
    """The building of the rancher in the style s: a house with a smoker (the work block of the vanilla butcher) and a
    pen behind it, with hay and a water trough. The doors of the house and the edge of the yard keep the animals in
    the pen. The template has no animals (see ranch)."""
    rng = random.Random(s.seed + 66)
    row = s.shed + 2
    # A hay bale in the first row of the pen, and a hay bale in the back row of a deep pen. The hay and the trough are
    # not next to the edge of the yard: a fence or a wall connects to a full block.
    hay = {(2, row)} | ({(2, s.depth - 3)} if s.depth - 3 > row + 1 else set())

    def ground(x, z):
        return "minecraft:coarse_dirt" if (x, z) == (s.width // 2, s.shed) else GRASS

    def plants(x, z):
        if (x, z) in hay:
            return "minecraft:hay_block", LOG_Y
        if (x, z) == (s.width - 3, row):
            return WATER_CAULDRON
        return None

    t = s.yard_workshop(rng, "rancher", "minecraft:lead", ground, plants,
                        work=("minecraft:smoker", {"facing": "east", "lit": "false"}))
    t.set(1, 1, 2, "minecraft:hay_block", LOG_Y)
    pen_gate(t, s.width, s.depth)
    return t


def style_lumber_yard(s, job, wood):
    """The building of a lumberjack in the style s: a house with a grindstone for the axes and a potted sapling, and a
    yard with a pile of logs of the wood of the job along the west side, a chopping block and the split wood (see
    lumber_yard).

    All the lumberjacks have this shape. Only the wood of the logs, of the chopping block and of the sapling changes.
    """
    log = f"minecraft:{wood}_log"
    sapling = POTTED.get(wood, f"minecraft:potted_{wood}_sapling")
    rng = random.Random(s.seed + 71)

    def ground(x, z):
        return GRASS if x in (1, 2, s.width - 2) else "minecraft:coarse_dirt"

    t = s.yard_workshop(rng, job, log, ground, lambda x, z: None,
                        work=("minecraft:grindstone", {"face": "floor", "facing": "north"}))
    t.set(1, 1, 2, sapling)
    # The west pile: 2 rows of logs along the side of the yard, the row on the side 2 logs high.
    for z in range(s.shed + 1, s.depth - 2):
        for x, top in ((1, 2), (2, 1)):
            for y in range(1, top + 1):
                job_material(t, x, y, z, log, {"axis": "z"})
    # The chopping block: a log on its end. The split wood: stripped logs in the east back corner.
    job_material(t, s.width - 3, 1, s.water[1], log, LOG_Y)
    for x, y in ((s.width - 3, 1), (s.width - 2, 1), (s.width - 2, 2)):
        job_material(t, x, y, s.depth - 2, f"minecraft:stripped_{wood}_log", {"axis": "x"})
    t.set(s.width - 2, 1, s.shed, sapling)
    return t


def style_sawmill(s, job, wood):
    """The building of a sawyer in the style s: a house with a saw bench across the room behind the beds (a
    stonecutter between the logs and the slabs), a pile of logs and a stack of planks on the back wall, a crafting
    table and a barrel (see sawmill).

    All the sawyers have this shape. Only the wood of the logs, the planks and the slabs changes.
    """
    rng = random.Random(s.seed + 72)
    t = s.workshop(rng, job, f"minecraft:{wood}_planks", s.beds)
    w, back = s.width, s.depth - 2
    bench = s.depth - 4
    for x in (2, 3):
        job_material(t, x, 1, bench, f"minecraft:{wood}_log", {"axis": "x"})
    t.set(4, 1, bench, "minecraft:stonecutter", {"facing": "north"})
    for x in (5, 6):
        job_material(t, x, 1, bench, f"minecraft:{wood}_slab", {"type": "bottom", "waterlogged": "false"})
    # The logs to saw (west) and the planks (east) on the back wall. The passages at the ends of the bench stay free.
    for x, y in ((1, 1), (2, 1), (3, 1), (1, 2), (2, 2)):
        job_material(t, x, y, back, f"minecraft:{wood}_log", {"axis": "x"})
    for x, y, z in ((w - 3, 1, back), (w - 2, 1, back), (w - 2, 2, back), (w - 2, 1, back - 1)):
        job_material(t, x, y, z, f"minecraft:{wood}_planks")
    t.set(1, 1, 3, "minecraft:crafting_table")
    t.set(w - 2, 1, 2, *BARREL)
    lantern(t, 1, 1, 2)
    lantern(t, *s.sawmill_lantern)
    return t


def style_mine(s):
    """The building of the miner in the style s: a house with a smithing table (the work block of the vanilla
    toolsmith), and a yard with a rock face at the back (see mine). A timber frame in the rock face makes the mouth of
    the mine, with a lantern under the beam. A rail goes from the back door to the mouth. A pile of cobblestone stands
    next to the rail. The cobblestone of the pile stays cobblestone in all the variants."""
    rng = random.Random(s.seed + 73)
    w = s.width
    mid = w // 2
    face = s.depth - 2

    def ground(x, z):
        return "minecraft:coarse_dirt" if x == mid else "minecraft:gravel"

    def plants(x, z):
        return RAIL if x == mid else None

    t = s.yard_workshop(rng, "miner", "minecraft:iron_pickaxe", ground, plants,
                        work=("minecraft:smithing_table", None))
    # The rock face: 3 blocks high, with stone at its foot on the 2 sides.
    rock = {1: ("minecraft:stone", "minecraft:andesite", "minecraft:stone"),
            2: ("minecraft:coal_ore", "minecraft:stone", "minecraft:andesite"),
            w - 3: ("minecraft:iron_ore", "minecraft:stone", "minecraft:stone"),
            w - 2: ("minecraft:andesite", "minecraft:copper_ore", "minecraft:stone")}
    for x, column in rock.items():
        for y, name in enumerate(column, 1):
            t.set(x, y, face, name)
    for x in (1, w - 2):
        t.set(x, 1, face - 1, "minecraft:stone")
    # The mouth: 2 posts and a beam in the rock face, and the rock behind it in place of the back edge of the yard.
    for x in (mid - 1, mid + 1):
        for y in (1, 2):
            t.set(x, y, face, "minecraft:spruce_log", LOG_Y)
    for x in (mid - 1, mid, mid + 1):
        t.set(x, 3, face, "minecraft:spruce_log", {"axis": "x"})
        for y in (1, 2, 3):
            t.set(x, y, s.depth - 1, "minecraft:stone")
    t.set(mid, 2, face, "minecraft:lantern", {"hanging": "true", "waterlogged": "false"})
    for x, z in ((1, s.shed), (2, s.shed), (1, s.shed + 1)):
        job_material(t, x, 1, z, "minecraft:cobblestone")
    t.set(1, 1, 2, *BARREL)
    return t


def style_dig_yard(s):
    """The building of the digger in the style s: a house with a stonecutter (the work block of the vanilla mason),
    and a yard with heaps of sand, gravel, clay and dirt along the sides (see dig_yard). A heap of clay and a heap of
    sand stand in the row in front of the middle of the yard. A path of coarse dirt goes from the back door to the back
    of the yard."""
    rng = random.Random(s.seed + 74)
    w, back = s.width, s.depth - 2
    front = s.water[1] - 1
    heaps = {(1, back): "sand", (2, back): "sand", (1, back - 1): "sand", (3, back): "gravel",
             (w - 4, back): "clay", (w - 3, back): "dirt", (w - 2, back): "dirt", (w - 2, back - 1): "gravel",
             (1, front): "clay", (w - 2, front): "sand"}

    def plants(x, z):
        return f"minecraft:{heaps[(x, z)]}" if (x, z) in heaps else None

    t = s.yard_workshop(rng, "digger", "minecraft:iron_shovel", lambda x, z: "minecraft:coarse_dirt", plants,
                        work=("minecraft:stonecutter", {"facing": "east"}))
    t.set(1, 2, back, "minecraft:sand")
    t.set(w - 2, 2, back, "minecraft:dirt")
    t.set(1, 1, 2, *BARREL)
    return t


def style_mason(s):
    """The building of the mason in the style s: a house with a stonecutter (the work block of the vanilla mason) and
    a block of stone to cut in front of it, a brick kiln with a chimney (the oven of the style), and stacks of stone
    bricks, bricks, smooth stone and terracotta on the back wall (see mason_workshop). In a long house, the lowest layer
    of the walls is stone bricks. The stacks of stone bricks stay stone bricks in all the variants."""
    rng = random.Random(s.seed + 75)
    t = s.workshop(rng, "mason", "minecraft:stone_bricks", s.beds, wall_lower=stone_bricks)
    s.oven(t)
    w, back = s.width, s.depth - 2
    for x, y, z in ((1, 1, back), (1, 2, back), (2, 1, back), (1, 1, back - 1)):
        job_material(t, x, y, z, "minecraft:stone_bricks")
    for y in (1, 2):
        t.set(w - 2, y, back, "minecraft:bricks")
    t.set(w - 2, 1, back - 1, "minecraft:smooth_stone")
    t.set(w - 2, 1, back - 2, "minecraft:terracotta")
    cx, cz = s.mason_cutter
    t.set(cx, 1, cz, "minecraft:stonecutter", {"facing": "east"})
    t.set(cx, 1, cz - 1, "minecraft:stone")
    t.set(w - 2, 1, 3, *BARREL)
    lantern(t, 1, 1, 2)
    lantern(t, *s.mason_lantern)
    return t


def style_smeltery(s, job):
    """The building of a smelter in the style s: a house with 2 blast furnaces (the work block of the vanilla armorer)
    next to a furnace in a brick oven with a chimney (the oven of the style), the raw ore and a block of coal, a water
    cauldron to cool the metal, and the ingots on a counter (see smeltery). In a long house, the lowest layer of the
    walls is bricks. The smelter also makes glass: its building has a barrel of sand in front of the cauldron.

    All the smelters have this shape. Only the ore and the ingots change.
    """
    icon, ores, plate = SMELTERS[job]
    rng = random.Random(s.seed + 76)
    layout = s.smeltery
    t = s.workshop(rng, job, icon, s.beds, wall_lower=lambda r: "minecraft:bricks")
    s.oven(t)
    back = s.depth - 2
    for x in layout.furnaces:
        t.set(x, 1, back, "minecraft:blast_furnace", {"facing": "north", "lit": "false"})
    for z, ore in zip((back, back - 1), ores):
        t.set(layout.ore_x, 1, z, ore)
    t.set(layout.coal[0], 1, layout.coal[1], "minecraft:coal_block")
    cx, cz = layout.cauldron
    t.set(cx, 1, cz, *WATER_CAULDRON)
    if job == "smelter":
        t.set(cx, 1, cz - 1, *BARREL)
    for x in (s.width - 3, s.width - 2):
        t.set(x, 1, 3, *TOP_SLAB)
        t.set(x, 2, 3, plate, {"power": "0"})
    lantern(t, 1, 1, 2)
    for pos in layout.lanterns:
        lantern(t, *pos)
    return t


def style_smithy(s):
    """The building of the blacksmith in the style s: a forge (see forge_tools) as a house-workshop, with an open
    front."""
    rng = random.Random(s.seed + 77)
    t = s.workshop(rng, *BLACKSMITH, s.beds, wide_front=True)
    forge_tools(t, s.width, s.depth)
    return t


def style_tinker(s):
    """The building of the tinker in the style s: a house with a smithing table (the work block of the vanilla
    toolsmith), blocks of iron and copper, a crafting table, a barrel, a short track of rails, and a counter with a
    lantern and a lightning rod (the goods of the job). See tinker_workshop."""
    rng = random.Random(s.seed + 78)
    t = s.workshop(rng, "tinker", "minecraft:bucket", s.beds)
    w, back = s.width, s.depth - 2
    t.set(w - 3, 1, back, "minecraft:smithing_table")
    t.set(1, 1, back, "minecraft:iron_block")
    t.set(1, 2, back, "minecraft:waxed_copper_block")
    t.set(1, 1, back - 1, "minecraft:waxed_copper_block")
    t.set(2, 1, back, "minecraft:crafting_table")
    t.set(w - 2, 1, back, *BARREL)
    # The track: 3 rails at most along the west wall. It stops in front of the west bed.
    for z in range(3, min(6, s.beds[0][1])):
        t.set(1, 1, z, *RAIL)
    for x in (w - 3, w - 2):
        t.set(x, 1, 4, *TOP_SLAB)
    lantern(t, w - 3, 2, 4)
    t.set(w - 2, 2, 4, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
    lantern(t, 1, 1, 2)
    lantern(t, w - 2, 1, back - 2)
    return t


def style_fletcher_range(s):
    """The building of the fletcher in the style s: a house with a fletching table (the work block of the vanilla
    fletcher), and a yard with 2 targets on hay bales at the back and a heap of gravel (the flint of the arrows). A path
    of coarse dirt goes from the back door to the back of the yard. The targets are not next to the edge of the yard
    (see fletcher_range)."""
    rng = random.Random(s.seed + 79)
    targets = (2, s.width - 3)
    row = s.depth - 3

    def ground(x, z):
        return "minecraft:coarse_dirt" if x == s.width // 2 else GRASS

    def plants(x, z):
        if x in targets and z == row:
            return "minecraft:hay_block", LOG_Y
        return "minecraft:gravel" if (x, z) == (1, s.depth - 2) else None

    t = s.yard_workshop(rng, "fletcher", "minecraft:arrow", ground, plants, work=("minecraft:fletching_table", None))
    for x in targets:
        t.set(x, 2, row, "minecraft:target", {"power": "0"})
    t.set(1, 1, 2, *BARREL)
    return t


def style_carpenter(s):
    """The building of the carpenter in the style s: a house with 2 crafting tables and a bench of oak slabs near the
    door, a stack of oak planks, 2 chests and a barrel on the back wall (see carpenter_workshop). The oak planks and the
    oak slabs stay oak in all the variants."""
    rng = random.Random(s.seed + 80)
    t = s.workshop(rng, "carpenter", "minecraft:crafting_table", s.beds)
    w, back = s.width, s.depth - 2
    for x in (2, w - 3):
        t.set(x, 1, 4, "minecraft:crafting_table")
    for x in (3, w - 2):
        job_material(t, x, 1, 4, "minecraft:oak_slab", {"type": "top", "waterlogged": "false"})
    for x, y, z in ((w - 2, 1, back), (w - 2, 2, back), (w - 3, 1, back), (w - 2, 1, back - 1)):
        job_material(t, x, y, z, "minecraft:oak_planks")
    for x in (2, 3):
        t.set(x, 1, back, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(1, 1, back, *BARREL)
    lantern(t, 1, 1, 2)
    lantern(t, w - 2, 1, 2)
    return t


def style_tannery(s):
    """The building of the tanner in the style s: a house with a cauldron (the work block of the vanilla
    leatherworker), and a yard with 2 vats of water (water cauldrons) and a rack of fences with hides (brown carpets)
    on it. A path of coarse dirt goes from the back door to the back of the yard. The vats and the rack are not next to
    the edge of the yard (see tannery): the rack has 3 fences, or 2 fences in a short yard."""
    rng = random.Random(s.seed + 81)
    vats = ((2, s.shed + 2), (3, s.shed + 2))
    rack = tuple((s.width - 3, z) for z in range(s.shed + 2, min(s.shed + 5, s.depth - 2)))

    def ground(x, z):
        return "minecraft:coarse_dirt" if x == s.width // 2 else GRASS

    def plants(x, z):
        if (x, z) in vats:
            return WATER_CAULDRON
        return "minecraft:spruce_fence" if (x, z) in rack else None

    t = s.yard_workshop(rng, "tanner", "minecraft:leather", ground, plants, work=("minecraft:cauldron", None))
    for x, z in rack:
        t.set(x, 2, z, "minecraft:brown_carpet")
    t.set(1, 1, 2, *BARREL)
    return t


def style_sheepfold(s):
    """The building of the shepherd in the style s: a house with a loom (the work block of the vanilla shepherd) and
    bales of wool, and a pen behind it with 2 hay bales, a water trough and a salt lick (a block of calcite) in the
    first row and in the back row of the pen. The doors of the house and the edge of the yard keep the sheep in the
    pen. The template has no animals (see ranch). The hay, the trough and the salt lick are not next to the edge of
    the yard."""
    rng = random.Random(s.seed + 82)
    row, last = s.shed + 2, s.depth - 3
    pen = {(2, row): ("minecraft:hay_block", LOG_Y), (2, last): ("minecraft:hay_block", LOG_Y),
           (s.width - 3, row): WATER_CAULDRON, (s.width - 3, last): "minecraft:calcite"}

    def ground(x, z):
        return "minecraft:coarse_dirt" if (x, z) == (s.width // 2, s.shed) else GRASS

    t = s.yard_workshop(rng, "shepherd", "minecraft:shears", ground, lambda x, z: pen.get((x, z)), work=LOOM)
    t.set(1, 1, 2, "minecraft:white_wool")
    t.set(1, 2, 2, "minecraft:white_wool")
    t.set(2, 1, 2, "minecraft:white_wool")
    pen_gate(t, s.width, s.depth)
    return t


def style_weaving_house(s):
    """The building of the weaver in the style s: a house with 2 looms (the work block of the vanilla shepherd) and
    stacks of white wool on the back wall, a crafting table for the beds, a barrel, and a counter with rolls of cloth
    (white carpets) near the door (see weaving_house)."""
    rng = random.Random(s.seed + 83)
    t = s.workshop(rng, "weaver", "minecraft:white_carpet", s.beds)
    w, back = s.width, s.depth - 2
    for x in (2, w - 3):
        t.set(x, 1, back, *LOOM)
    for x, y, z in ((1, 1, back), (1, 2, back), (1, 1, back - 1)):
        t.set(x, y, z, "minecraft:white_wool")
    t.set(w - 2, 1, back, "minecraft:crafting_table")
    t.set(w - 2, 1, back - 2, *BARREL)
    for x in (w - 3, w - 2):
        t.set(x, 1, 4, *TOP_SLAB)
        t.set(x, 2, 4, "minecraft:white_carpet")
    lantern(t, 1, 1, 2)
    lantern(t, w - 2, 1, 2)
    return t


def style_dye_works(s):
    """The building of the dyer in the style s: a house with a loom (the work block of the vanilla shepherd) and bales
    of dyed wool, and a yard with beds of dandelions, poppies and cornflowers (the colors of the dyes) along the sides
    and 2 dye vats (water cauldrons). A path of coarse dirt goes from the back door to the back of the yard. The vats
    are not next to the edge of the yard (see dye_works)."""
    rng = random.Random(s.seed + 84)
    w = s.width
    flowers = {1: "minecraft:dandelion", 2: "minecraft:poppy", w - 3: "minecraft:poppy", w - 2: "minecraft:cornflower"}
    vats = ((3, s.shed + 2), (w - 4, s.shed + 2))

    def ground(x, z):
        return "minecraft:coarse_dirt" if x == w // 2 else GRASS

    def plants(x, z):
        return WATER_CAULDRON if (x, z) in vats else flowers.get(x)

    t = s.yard_workshop(rng, "dyer", "minecraft:red_dye", ground, plants, work=LOOM)
    t.set(1, 1, 2, "minecraft:red_wool")
    t.set(1, 2, 2, "minecraft:yellow_wool")
    t.set(2, 1, 2, "minecraft:blue_wool")
    return t


def style_paper_mill(s):
    """The building of the papermaker in the style s: a house with a lectern (the work block of the vanilla librarian)
    between 2 vats of pulp (water cauldrons), barrels of sugar cane, a crafting table, bookshelves, and a counter with
    sheets of paper to dry (white carpets) near the door (see paper_mill). A free block stays next to each work
    block."""
    rng = random.Random(s.seed + 85)
    t = s.workshop(rng, "papermaker", "minecraft:paper", s.beds)
    w, back = s.width, s.depth - 2
    mid = w // 2
    t.set(mid, 1, back - 1, "minecraft:lectern", {"facing": "north", "has_book": "false", "powered": "false"})
    for x in (mid - 1, mid + 1):
        t.set(x, 1, back, *WATER_CAULDRON)
    t.set(1, 1, back, "minecraft:crafting_table")
    for z in (back - 1, back - 2):
        t.set(1, 1, z, *BARREL)
    for x, y, z in ((w - 2, 1, back), (w - 2, 2, back), (w - 2, 1, back - 1)):
        t.set(x, y, z, "minecraft:bookshelf")
    for x in (1, 2):
        t.set(x, 1, 4, *TOP_SLAB)
        t.set(x, 2, 4, "minecraft:white_carpet")
    lantern(t, 1, 1, 2)
    lantern(t, w - 2, 1, 2)
    return t


def style_jobs(s):
    """The house-workshops of the style s from the builders of the styles, by job: all the jobs of JOBS except the
    beekeeper, the fisher, the baker, the pastry cook and the butcher. Each style has builders of its own for these
    5 jobs."""
    return {
        "farmer": functools.partial(style_farm, s),
        "gardener": functools.partial(style_garden, s),
        "gardener_jungle": functools.partial(style_jungle_garden, s),
        "forager": functools.partial(style_forager_hut, s),
        "rancher": functools.partial(style_ranch, s),
        **{job: functools.partial(style_lumber_yard, s, job, wood) for job, wood in LUMBERJACKS.items()},
        **{job: functools.partial(style_sawmill, s, job, wood) for job, wood in SAWYERS.items()},
        "miner": functools.partial(style_mine, s),
        "digger": functools.partial(style_dig_yard, s),
        "mason": functools.partial(style_mason, s),
        **{job: functools.partial(style_smeltery, s, job) for job in SMELTERS},
        "blacksmith": functools.partial(style_smithy, s),
        "tinker": functools.partial(style_tinker, s),
        "fletcher": functools.partial(style_fletcher_range, s),
        "carpenter": functools.partial(style_carpenter, s),
        "tanner": functools.partial(style_tannery, s),
        "shepherd": functools.partial(style_sheepfold, s),
        "weaver": functools.partial(style_weaving_house, s),
        "dyer": functools.partial(style_dye_works, s),
        "papermaker": functools.partial(style_paper_mill, s),
    }


# The Valeholm style of the house-workshops: Norse long houses of LW x LD blocks (see WorkshopStyle).
VALEHOLM = WorkshopStyle(
    width=LW, depth=LD, shed=NORSE_SHED, water=NORSE_WATER, seed=0, yard_workshop=norse_yard_workshop,
    workshop=norse_workshop, oven=norse_oven, beds=NORSE_BEDS,
    sawmill_lantern=(LW - 2, 1, 4), mason_cutter=(2, 4), mason_lantern=(LW - 2, 1, 6),
    smeltery=SmelteryLayout(furnaces=(2, 3), ore_x=1, coal=(1, LD - 4), cauldron=(LW - 2, LD - 3), lanterns=()))

# The house-workshops of the Valeholm style, by job: each job of JOBS has a piece of the style.
NORSE_JOBS = {
    **style_jobs(VALEHOLM),
    "beekeeper": norse_apiary,
    "fisher": norse_fisher_hut,
    "baker": norse_bakery,
    "pastry_cook": norse_pastry_shop,
    "butcher": norse_butchery,
}


# ---------------------------------------------------------------- house-workshops of the Sunreach style

# A Sunreach house-workshop is FW blocks wide, as the flat houses of the style, and CD blocks deep, as the courtyard
# houses of the style. The farmer, the gardeners, the forager, the beekeeper, the rancher, the fisher, the lumberjacks,
# the miner, the digger, the fletcher, the tanner, the shepherd and the dyer have a flat house on the street
# (z = 1..SUN_SHED - 1) and a walled yard behind it.
SUN_SHED = 7
SUN_YARD_Z = range(SUN_SHED, CD - 1)
SUN_YARD_X = range(1, FW - 1)
# The water of a Sunreach field, in the middle of the yard: it gives water to all the farmland of the yard.
SUN_WATER = (FW // 2, SUN_SHED + 2)
# The low wall around a Sunreach yard. The wall connects to its neighbors as in the game (see connect).
SUN_WALL = "minecraft:sandstone_wall"


def sun_workshop_shell(rng, depth=CD, wide_front=False):
    """The shell of a Sunreach house-workshop: the flat house shell (see flat_house_shell) with a body from z = 1 to
    z = depth - 1, in a template of FW x FH x CD blocks. The house sign stands on the porch east of the door, and the
    job sign of the caller west of the door."""
    shell = flat_house_shell(rng, "house", FW, depth, wide_front=wide_front)
    t = Template(FW, FH, CD)
    t.fill(0, 1, 0, FW - 1, FH - 1, CD - 1, "minecraft:air")
    t.blocks.update(shell.blocks)
    return t


def sun_yard_workshop(rng, job, icon, ground, plants, work=COMPOSTER):
    """The house-workshop of a job with a yard in the Sunreach style (the beekeeper, the fisher, and the jobs with a
    yard of style_jobs: the farmer, the gardeners, the forager, the rancher, the lumberjacks, the miner, the digger,
    the fletcher, the tanner, the shepherd and the dyer): a flat house on the street and a walled yard behind it.

    - The house: the flat house shell with a door on the street and a back door to the yard. The job sign stands on
      the porch west of the door, and the house sign east of the door.
    - The work blocks: the work block of the vanilla profession of the job in the west back corner, and a barrel next
      to the door.
    - The home: 2 beds side by side in the east half, with the heads to the east. The path from the door to the back
      door (x = 4) goes along the feet of the beds.
    - The yard: ground(x, z) gives the ground block of each position, and plants(x, z) gives the block above it, or
      None. A low sandstone wall goes around the yard, with a lantern on a pillar at each back corner.

    The caller adds the blocks of the job.
    """
    t = sun_workshop_shell(rng, SUN_SHED)
    mid = FW // 2
    back = SUN_SHED - 1
    for y, half in ((1, "lower"), (2, "upper")):
        t.set(mid, y, back, "minecraft:spruce_door",
              {"facing": "south", "half": half, "hinge": "left", "open": "false", "powered": "false"})
    t.set(1, 1, back - 1, *work)
    t.set(mid - 1, 1, 2, *BARREL)
    lantern(t, FW - 2, 1, 2)
    home_beds(t, (mid + 1, back - 3), (mid + 1, back - 2), facing="east")
    job_sign(t, mid - 3, 1, 0, job, icon)
    for x in range(FW):
        for z in range(SUN_SHED, CD):
            if x in SUN_YARD_X and z in SUN_YARD_Z:
                t.set(x, 0, z, *block(ground(x, z)))
                plant = plants(x, z)
                if plant:
                    t.set(x, 1, z, *block(plant))
            else:
                t.set(x, 0, z, "minecraft:sandstone")
                pillar = x in (0, FW - 1) and z == CD - 1
                t.set(x, 1, z, "minecraft:cut_sandstone" if pillar else SUN_WALL)
    for x in (0, FW - 1):
        lantern(t, x, 2, CD - 1)
    return t


DECORATED_POT = ("minecraft:decorated_pot", {"cracked": "false", "facing": "south", "waterlogged": "false"})


def sun_apiary():
    """The Sunreach building of the beekeeper: 2 beehives on the ground among the flowers, a path of coarse dirt, and
    pots of honey in the house. A walk in the yard reaches each hive. The yard has no campfire: a campfire burns, and
    the heart takes it as a brazier."""
    rng = random.Random(85)
    mid, row = SUN_WATER
    hives = ((2, row), (FW - 3, row))
    flowers = FLOWERS + ("minecraft:oxeye_daisy", "minecraft:allium")

    def ground(x, z):
        return "minecraft:coarse_dirt" if x == mid else GRASS

    def plants(x, z):
        if (x, z) in hives:
            return "minecraft:beehive", {"facing": "south", "honey_level": str(rng.randint(2, 5))}
        if x == mid or (x + z) % 2:
            return None
        return flowers[rng.randrange(len(flowers))]

    t = sun_yard_workshop(rng, "beekeeper", "minecraft:honeycomb", ground, plants)
    for x in (1, 2):
        t.set(x, 1, 2, *DECORATED_POT)
    return t


def sun_fisher_hut():
    """The Sunreach building of the fisher: a house with barrels (the work block of the vanilla fisherman) and a tub,
    and a yard with a pond for the live catch. The pond is a row of waterlogged slabs, with a path of coarse dirt next
    to it: a builder stands on the path to add the water."""
    rng = random.Random(87)
    pond = range(2, FW - 2)
    row = CD - 2

    def ground(x, z):
        if z == row and x in pond:
            return WATER_SLAB
        return "minecraft:coarse_dirt" if z == row - 1 or x == FW // 2 else GRASS

    def plants(x, z):
        return BARREL if (x, z) in ((2, SUN_SHED), (FW - 3, SUN_SHED)) else None

    t = sun_yard_workshop(rng, "fisher", "minecraft:cod", ground, plants, work=BARREL)
    t.set(1, 1, 2, *WATER_CAULDRON)
    # The nets: cobwebs high on the side wall, over the free floor between the tub and the barrel. A player on the
    # floor walks under them. No net is over a block that a player stands on (the barrel, the tub).
    for z in (3, 4):
        t.set(1, 3, z, "minecraft:cobweb")
    return t


def sun_workshop(rng, job, icon, beds, wide_front=False, wall_lower=None):
    """The house-workshop of a job in a Sunreach flat house of FW x CD blocks (the baker, the pastry cook, the butcher,
    and the jobs with no yard of style_jobs: the sawyers, the mason, the smelters, the blacksmith, the tinker, the
    carpenter, the weaver and the papermaker), with a door on the street or an open shop front. The job sign
    stands on the porch west of the door, and the house sign east of the door. beds gives the foot of each bed of the
    home (see home_beds): the head is 1 block to the back wall. The walls of a flat house have no lower layer of other
    blocks: the workshop does not use wall_lower. The caller adds the blocks of the job."""
    t = sun_workshop_shell(rng, wide_front=wide_front)
    home_beds(t, *beds)
    job_sign(t, FW // 2 - 3, 1, 0, job, icon)
    return t


def sun_oven(t):
    """A brick oven on the back wall of a Sunreach house: a furnace in bricks, with a chimney of bricks through the
    flat roof."""
    x, z = FW // 2, CD - 2
    t.set(x, 1, z, "minecraft:furnace", {"facing": "north", "lit": "false"})
    for dx in (-1, 0, 1):
        t.set(x + dx, 2, z, "minecraft:bricks")
        if dx:
            t.set(x + dx, 1, z, "minecraft:bricks")
    for y in range(3, FH):
        t.set(x + 1, y, z, "minecraft:bricks")


def sun_bakery():
    """The Sunreach building of the baker: a brick oven, a crafting table to knead the dough, barrels of flour, the
    wheat on hay bales, pots of grain and a cake on the counter."""
    rng = random.Random(88)
    t = sun_workshop(rng, "baker", "minecraft:bread", ((1, 3), (FW - 2, 3)))
    sun_oven(t)
    t.set(1, 1, CD - 2, "minecraft:crafting_table")
    for x, z in ((1, CD - 4), (2, CD - 2)):
        t.set(x, 1, z, *BARREL)
    for x, y, z in ((FW - 2, 1, CD - 2), (FW - 2, 1, CD - 3), (FW - 2, 2, CD - 2)):
        t.set(x, y, z, "minecraft:hay_block", LOG_Y)
    for z in (6, 7):
        t.set(FW - 2, 1, z, *DECORATED_POT)
    t.set(FW - 2, 1, 2, *TOP_SLAB)
    t.set(FW - 2, 2, 2, "minecraft:cake", {"bites": "0"})
    lantern(t, 1, 1, 2)
    lantern(t, 1, 1, 7)
    return t


def sun_pastry_shop():
    """The Sunreach building of the pastry cook: an open shop front, a counter with cakes, a brick oven, pumpkins and
    barrels of sugar."""
    rng = random.Random(89)
    t = sun_workshop(rng, "pastry_cook", "minecraft:pumpkin_pie", ((1, 5), (FW - 2, 5)), wide_front=True)
    sun_oven(t)
    # The counter behind the open front, with a free passage in the middle.
    for x in (1, 2, FW - 3, FW - 2):
        t.set(x, 1, 3, *TOP_SLAB)
    for x in (2, FW - 3):
        t.set(x, 2, 3, "minecraft:candle_cake", {"lit": "false"})
    for x, y in ((1, 1), (2, 1), (1, 2)):
        t.set(x, y, CD - 2, "minecraft:pumpkin")
    for z in (CD - 2, CD - 3):
        t.set(FW - 2, 1, z, *BARREL)
    lantern(t, 1, 1, 8)
    lantern(t, FW - 2, 1, 8)
    return t


def sun_butchery():
    """The Sunreach building of the butcher: 2 smokers (the work block of the vanilla butcher), a block of coal, a
    chopping block, and a rack of chains under the roof. The chains leave 2 blocks of space under them."""
    rng = random.Random(90)
    t = sun_workshop(rng, "butcher", "minecraft:cooked_beef", ((1, 4), (FW - 2, 4)))
    for x in (5, 6):
        t.set(x, 1, CD - 2, "minecraft:smoker", {"facing": "north", "lit": "false"})
    t.set(FW - 2, 1, CD - 2, "minecraft:coal_block")
    for x in (2, 3, 6):
        t.set(x, FLAT_WALL_TOP, 8, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(2, 1, 3, "minecraft:stripped_oak_log", LOG_Y)
    for z in (CD - 2, CD - 3):
        t.set(1, 1, z, *BARREL)
    t.set(FW - 2, 1, 3, *WATER_CAULDRON)
    lantern(t, 1, 1, 2)
    lantern(t, 1, 1, 7)
    return t


# The beds of a Sunreach workshop with no yard of style_jobs (the sawyers, the mason, the smelters, the blacksmith, the
# tinker, the carpenter, the weaver and the papermaker): on the 2 side walls, in the middle of the room. The front of
# the room stays free for the counter and the tools, and the back of the room for the work.
SUN_CRAFT_BEDS = ((1, 5), (FW - 2, 5))

# The Sunreach style of the house-workshops: flat houses of FW x CD blocks (see WorkshopStyle).
SUNREACH = WorkshopStyle(
    width=FW, depth=CD, shed=SUN_SHED, water=SUN_WATER, seed=20, yard_workshop=sun_yard_workshop,
    workshop=sun_workshop, oven=sun_oven, beds=SUN_CRAFT_BEDS,
    sawmill_lantern=(FW - 2, 1, 3), mason_cutter=(2, 3), mason_lantern=(FW - 2, 1, 8),
    smeltery=SmelteryLayout(furnaces=(1, 2), ore_x=FW - 2, coal=(FW - 3, CD - 2), cauldron=(FW - 2, CD - 4),
                            lanterns=((1, 1, 8),)))

# The house-workshops of the Sunreach style, by job: each job of JOBS has a piece of the style.
SUNREACH_JOBS = {
    **style_jobs(SUNREACH),
    "beekeeper": sun_apiary,
    "fisher": sun_fisher_hut,
    "baker": sun_bakery,
    "pastry_cook": sun_pastry_shop,
    "butcher": sun_butchery,
}


# ---------------------------------------------------------------- market

# The market square takes the plot of one house. x goes along the street, z goes away from the street: z = 0 is the
# street side, with the jigsaw connector house_front in the middle. Each layout has:
# - size: (width along the street, depth).
# - post: (x, z) of the market post, in the middle of the free part of the square.
# - stalls: (x, z, facing) of each stall: the corner with the lowest x and z, and the direction of the counter.
# The caravan yard is in the corner at the west of the street side (see caravan_yard).
MARKET_LAYOUTS = {
    # Base, Sunreach and maritime streets: 15 blocks along the street, 9 blocks deep (the depth of a house of 9 x 9).
    "wide": {
        "size": (15, 9),
        "post": (7, 4),
        "stalls": ((1, 5, "east"), (11, 1, "west"), (11, 5, "west")),
    },
    # Valeholm streets: 9 blocks along the street, 15 blocks deep (inside the space of a long house of 9 x 17).
    "deep": {
        "size": (9, 15),
        "post": (4, 7),
        "stalls": ((1, 11, "north"), (5, 11, "north")),
    },
}
MARKET_HEIGHT = 6
# The wool of the awning of each stall, in the order of the stalls of the layout.
AWNINGS = ("red", "yellow", "blue", "lime")
# The direction of a counter: the step (dx, dz) from the middle of the stall to the counter.
COUNTER_SIDES = {"east": (1, 0), "west": (-1, 0), "north": (0, -1)}


@dataclasses.dataclass(frozen=True)
class MarketStyle:
    """The materials of the market square of a style.

    - paving, border: the blocks of the square and of its border, from rng.
    - post, post_base: the market post (a block of the tag folkhold_world:market_posts) and the block under it.
    - stall: the function that builds a stall (x0, z0, facing, color: see stall).
    - lamp: the block of the post of a lamp at a corner of the square.
    """
    paving: Callable
    border: Callable
    post: tuple
    post_base: str
    stall: Callable
    lamp: tuple


def stall(t, x0, z0, facing, color):
    """A stall of 3 x 3 blocks: 4 fence posts at the corners, an awning of wool stripes, a counter of a top slab with a
    lantern on it, and a barrel in the middle of the stall.

    The counter is in the middle of the side of the stall in the direction facing. The barrel is not next to a post:
    a fence connects to a barrel."""
    for x in (x0, x0 + 2):
        for z in (z0, z0 + 2):
            for y in (1, 2):
                t.set(x, y, z, "minecraft:spruce_fence")
    awning_stripes(t, x0, z0, facing, color)
    stall_counter(t, x0, z0, facing, TOP_SLAB)


def awning_stripes(t, x0, z0, facing, color):
    """The awning of wool of a stall: a white stripe from the counter to the back of the stall, in the middle."""
    dx, dz = COUNTER_SIDES[facing]
    for x in range(x0, x0 + 3):
        for z in range(z0, z0 + 3):
            stripe = (x == x0 + 1) if dx == 0 else (z == z0 + 1)
            t.set(x, 3, z, f"minecraft:{'white' if stripe else color}_wool")


def stall_counter(t, x0, z0, facing, counter):
    """The counter of a stall, with a lantern on it, and the barrel in the middle of the stall."""
    dx, dz = COUNTER_SIDES[facing]
    mx, mz = x0 + 1, z0 + 1
    t.set(mx + dx, 1, mz + dz, *counter)
    lantern(t, mx + dx, 2, mz + dz)
    t.set(mx, 1, mz, *BARREL)


def norse_stall(t, x0, z0, facing, _color):
    """A Norse stall: 4 carved posts of stripped spruce logs, a roof of a long house (dark oak stairs and a ridge of
    planks along the direction of the counter, with a carved horn at each end of the ridge), and a timber counter."""
    for x in (x0, x0 + 2):
        for z in (z0, z0 + 2):
            for y in (1, 2):
                t.set(x, y, z, "minecraft:stripped_spruce_log", LOG_Y)
    dx, dz = COUNTER_SIDES[facing]
    for i in range(3):
        for j in range(3):
            # i goes across the ridge, j along it.
            x, z = (x0 + i, z0 + j) if dx == 0 else (x0 + j, z0 + i)
            if i == 1:
                t.set(x, 3, z, "minecraft:dark_oak_planks")
            else:
                low = ("east" if i == 0 else "west") if dx == 0 else ("south" if i == 0 else "north")
                t.set(x, 3, z, "minecraft:dark_oak_stairs", stairs(low))
    for j in (0, 2):
        x, z = (x0 + 1, z0 + j) if dx == 0 else (x0 + j, z0 + 1)
        t.set(x, 4, z, "minecraft:spruce_fence")
    stall_counter(t, x0, z0, facing, TOP_SLAB)


SUN_COUNTER = ("minecraft:smooth_sandstone_slab", {"type": "top", "waterlogged": "false"})


def sun_stall(t, x0, z0, facing, color):
    """A Sunreach stall: 4 pillars of cut sandstone, an awning of wool stripes and a counter of smooth sandstone."""
    for x in (x0, x0 + 2):
        for z in (z0, z0 + 2):
            for y in (1, 2):
                t.set(x, y, z, "minecraft:cut_sandstone")
    awning_stripes(t, x0, z0, facing, color)
    stall_counter(t, x0, z0, facing, SUN_COUNTER)


def sun_paving(rng):
    return "minecraft:sandstone" if rng.random() < 0.25 else "minecraft:smooth_sandstone"


MARKET_STYLES = {
    None: MarketStyle(paving=cobble, border=lambda _rng: "minecraft:stone_bricks",
                      post=("minecraft:stripped_spruce_log", LOG_Y), post_base="minecraft:chiseled_stone_bricks",
                      stall=stall, lamp=("minecraft:spruce_fence", None)),
    "valeholm": MarketStyle(paving=cobble, border=lambda _rng: "minecraft:spruce_planks",
                            post=("minecraft:stripped_spruce_log", LOG_Y), post_base="minecraft:mossy_cobblestone",
                            stall=norse_stall, lamp=("minecraft:stripped_spruce_log", LOG_Y)),
    "sunreach": MarketStyle(paving=sun_paving, border=lambda _rng: "minecraft:terracotta",
                            post=("minecraft:cut_sandstone", None), post_base="minecraft:chiseled_sandstone",
                            stall=sun_stall, lamp=("minecraft:sandstone_wall", None)),
}


def caravan_yard(t):
    """The caravan yard: the corner at the west of the street side (x = 0 to 3, z = 1 to 3), out of the middle of the
    square. The mules come in from the street.

    - A hitching rail of 3 fences on the west edge (x = 0), with a lantern on each end.
    - The place of the mules: x = 1 and 2, z = 1 to 3.
    - A water trough (a water cauldron) and a hay bale at x = 3. They are not next to a fence."""
    for z in (1, 2, 3):
        t.set(0, 1, z, "minecraft:spruce_fence")
    for z in (1, 3):
        lantern(t, 0, 2, z)
    t.set(3, 1, 1, *WATER_CAULDRON)
    t.set(3, 1, 3, "minecraft:hay_block", LOG_Y)


def market(layout, culture=None):
    """The market square: the place where the workers of the village trade, and where a caravan stops. It takes the
    plot of one house (see MARKET_LAYOUTS). The style of a culture (see MARKET_STYLES) gives its materials and its
    stalls: the positions of the post, of the stalls and of the caravan yard are the same in all the styles.

    - The square is paved: cobblestone with a border of stone bricks. It is open on all the sides, and the side on the
      street (z = 0) is free.
    - The market post stands in the free middle of the square: a log with a lantern on it, on chiseled stone bricks.
      The market sign stands on the street side of the post and faces the street. The heart finds the market by this
      sign: the market post is behind it (tag folkhold_world:market_posts).
    - The stalls (see stall) along the sides of the free middle. The counters face the middle.
    - The free middle: 7 x 7 blocks around the market post, for the workers.
    - The caravan yard in a corner of the street side (see caravan_yard).
    - A lamp post at each corner.
    """
    spec = MARKET_LAYOUTS[layout]
    style = MARKET_STYLES[culture]
    width, depth = spec["size"]
    rng = random.Random(81)
    t = Template(width, MARKET_HEIGHT, depth)
    t.fill(0, 1, 0, width - 1, MARKET_HEIGHT - 1, depth - 1, "minecraft:air")
    for x in range(width):
        for z in range(depth):
            border = x in (0, width - 1) or z in (0, depth - 1)
            t.set(x, 0, z, style.border(rng) if border else style.paving(rng))
    px, pz = spec["post"]
    t.set(px, 0, pz, style.post_base)
    for y in (1, 2, 3):
        t.set(px, y, pz, *style.post)
    lantern(t, px, 4, pz)
    building_sign(t, px, 1, pz - 1, "market")
    for (x0, z0, facing), color in zip(spec["stalls"], AWNINGS):
        style.stall(t, x0, z0, facing, color)
    caravan_yard(t)
    for x, z in ((0, 0), (width - 1, 0), (0, depth - 1), (width - 1, depth - 1)):
        for y in (1, 2):
            t.set(x, y, z, *style.lamp)
        lantern(t, x, 3, z)
    t.jigsaw(width // 2, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


# ---------------------------------------------------------------- fields and mills

# The pieces of the land outside the palisade: the fields and the windmill. The growth builds them outside the palisade
# (pools village/fields and village/mills of each variant). The front of a piece is z = 0: a row of ground with the
# building sign, the gate and the door. The pieces have no jigsaw connector.


@dataclasses.dataclass(frozen=True)
class LandStyle:
    """The materials of the fields and of the windmill of a culture (see LAND). The biome variants replace these
    blocks as in the other pieces (see Variant).

    - fence, gate: the fence around a field and the fence gate on its front side.
    - post: the block of the 4 corner posts of the fence of a field, under the lanterns: a fence, or a full block.
      The fence connects to the full faces of a full block: the fence has no gap.
    - water: the waterlogged slab of the water of a field (see WATER_SLAB).
    - crops: the crops of the style in place of the crops of the layout (see FieldLayout), for example
      {"carrots": "beetroots"}.
    - path: the ground of the front row and of the paths of a field.
    - base(rng): a block of the base course of the windmill.
    - wall, logs, corner: the walls of the windmill and its corner logs (axis y). With logs, the wall block is a log
      along its wall: axis x on the front and the back walls, axis z on the side walls.
    - floor: the floor of the room of the windmill.
    - band: the block of the top layer of the walls of the windmill (a band under the roof), or None for the wall.
    - window: the block of the windows of the windmill.
    - roof_shape: the roof of the windmill (see MILL_ROOFS):
      - "pyramid": rings of the stairs roof (see roof_stairs) with the slab roof_slab in the top ring.
      - "steep": the steep roof of a long house (see steep_mill_roof), with gable walls of roof_wall, a ridge of
        roof_ridge and carved horns of frame at the 2 ends of the ridge. The roof has no slab.
      - "flat": a flat roof of roof_wall with a parapet of the wall parapet and the slab roof_slab (see
        flat_mill_roof).
    - awning: the 2 wools of the stripes of an awning over the door of the windmill, or None for no awning.
    - frame, cloth: the arms of the sails (a fence block) and the cloth of the sails. With stripe, the cloth of each
      arm has a stripe of this block in its middle.
    """
    fence: str
    gate: str
    path: str
    base: Callable[[random.Random], str]
    wall: str
    corner: str
    roof: str
    roof_slab: str
    frame: str
    cloth: str
    post: str | None = None
    water: tuple[str, dict[str, str]] = WATER_SLAB
    crops: dict[str, str] = dataclasses.field(default_factory=dict)
    logs: bool = False
    floor: str | None = None
    band: str | None = None
    window: str = "minecraft:glass_pane"
    roof_shape: str = "pyramid"
    roof_wall: str = "minecraft:spruce_planks"
    roof_ridge: str = "minecraft:dark_oak_planks"
    parapet: str = "minecraft:sandstone_wall"
    awning: tuple[str, str] | None = None
    stripe: str | None = None

    @property
    def corner_post(self):
        return self.post or self.fence

    @property
    def room_floor(self):
        return self.floor or self.wall


LAND = LandStyle(
    fence="minecraft:spruce_fence",
    gate="minecraft:spruce_fence_gate",
    path="minecraft:coarse_dirt",
    base=cobble,
    wall="minecraft:spruce_planks",
    corner="minecraft:spruce_log",
    roof="minecraft:dark_oak_stairs",
    roof_slab="minecraft:dark_oak_slab",
    frame="minecraft:spruce_fence",
    cloth="minecraft:white_wool",
)
# Valeholm: corner posts of mossy cobblestone on the fences of the fields, rows of beetroots in place of the carrots,
# and a windmill with walls of horizontal spruce logs on a base of rubble, posts of stripped spruce logs at the
# corners and the steep roof of a long house with carved horns.
NORSE_LAND = dataclasses.replace(
    LAND,
    post="minecraft:mossy_cobblestone",
    crops={"carrots": "beetroots"},
    wall="minecraft:spruce_log",
    logs=True,
    corner="minecraft:stripped_spruce_log",
    floor="minecraft:spruce_planks",
    roof_shape="steep",
)
# Sunreach: fences of sandstone walls with corner pillars of cut sandstone, water in channels of smooth sandstone
# slabs, and a windmill with walls of smooth sandstone on a base of sandstone, pillars of cut sandstone at the
# corners, a band of terracotta under a flat roof with a parapet, windows with iron bars, a striped awning of wool over
# the door and sails with a stripe of orange wool.
SUN_LAND = dataclasses.replace(
    LAND,
    fence="minecraft:sandstone_wall",
    post="minecraft:cut_sandstone",
    water=("minecraft:smooth_sandstone_slab", {"type": "bottom", "waterlogged": "true"}),
    base=lambda _rng: "minecraft:sandstone",
    wall="minecraft:smooth_sandstone",
    corner="minecraft:cut_sandstone",
    floor="minecraft:smooth_sandstone",
    band="minecraft:terracotta",
    window="minecraft:iron_bars",
    roof_shape="flat",
    roof_wall="minecraft:smooth_sandstone",
    roof_slab="minecraft:smooth_sandstone_slab",
    awning=("minecraft:orange_wool", "minecraft:white_wool"),
    stripe="minecraft:orange_wool",
)


@dataclasses.dataclass(frozen=True)
class FieldLayout:
    """The size of a field, the places of its water and of its paths.

    - width: the size along the front side, with the fence.
    - waters: the x of each block of water, on the middle row of the field. Each block of farmland is 4 blocks or less
      from a block of water on the X axis and on the Z axis: the farmland stays wet.
    - paths: the x of each path from the front to the back of the field. Each crop is 2 blocks or less from a path or
      from the outside of the fence on the X axis: a builder reaches it (see Reach.DEFAULT in the core mod).
    - rows: the crop of each x of the field, from x = 1. A row of beetroots has the top age 3.
    """
    width: int
    waters: tuple[int, ...]
    paths: tuple[int, ...]
    rows: tuple[str, ...]


# The depth of a field: the front row (z = 0), the fence (z = 1 and z = FIELD_DEPTH - 1) and 9 rows of farmland. The
# middle row has the water. The first row inside the fence is a path from the gate to the paths of the field.
FIELD_DEPTH = 12
FIELD_MIDDLE = 6
FIELD_FIRST_ROW = 2
FIELD_HEIGHT = 3
FIELDS = {
    "small": FieldLayout(11, (5,), (3, 7), ("wheat", "wheat", "wheat", "carrots", "carrots", "carrots", "wheat",
                                            "potatoes", "potatoes")),
    "large": FieldLayout(17, (4, 12), (3, 8, 13), ("wheat", "wheat", "wheat", "wheat", "wheat", "beetroots",
                                                   "wheat", "wheat", "wheat", "carrots", "wheat", "wheat", "wheat",
                                                   "wheat", "wheat")),
}


def field(style, size):
    """A field of wheat and other crops (see FIELDS), with a fence around it.

    - The front row (z = 0): the ground of the style, the farm sign next to the gate.
    - The fence: on the edges of the field (z = 1 to FIELD_DEPTH - 1), with a fence gate in the middle of the front
      side and a lantern on each corner post.
    - The farmland: the crops of the rows of the layout, near the end of their growth. The water of each column of
      water is a waterlogged slab in the middle row (see WATER_SLAB).
    - The paths: the first row inside the fence goes from the gate to each path of the layout, and each path goes to
      the back fence. A builder stands on a path to place the crops and the water, and a player walks along the paths.
    """
    spec = FIELDS[size]
    width = spec.width
    if len(spec.rows) != width - 2:
        raise SystemExit(f"The field {size} needs a crop for each of its {width - 2} columns")
    rng = random.Random(91 + width)
    mid = width // 2
    t = Template(width, FIELD_HEIGHT, FIELD_DEPTH)
    t.fill(0, 1, 0, width - 1, FIELD_HEIGHT - 1, FIELD_DEPTH - 1, "minecraft:air")
    waters = {(x, FIELD_MIDDLE) for x in spec.waters}
    first = range(min(spec.paths + (mid,)), max(spec.paths + (mid,)) + 1)
    for x in range(width):
        t.set(x, 0, 0, style.path if x == mid else GRASS[0], None if x == mid else GRASS[1])
        for z in range(1, FIELD_DEPTH):
            edge = x in (0, width - 1) or z in (1, FIELD_DEPTH - 1)
            if edge:
                t.set(x, 0, z, *GRASS)
                t.set(x, 1, z, style.fence)
            elif (x, z) in waters:
                t.set(x, 0, z, *style.water)
            elif x in spec.paths or (z == FIELD_FIRST_ROW and x in first):
                t.set(x, 0, z, style.path)
            else:
                t.set(x, 0, z, *FARMLAND)
                name = style.crops.get(spec.rows[x - 1], spec.rows[x - 1])
                t.set(x, 1, z, *crop(f"minecraft:{name}", rng, 3 if name == "beetroots" else 7))
    t.set(mid, 1, 1, style.gate, {"facing": "north", "in_wall": "false", "open": "false", "powered": "false"})
    for x in (0, width - 1):
        for z in (1, FIELD_DEPTH - 1):
            t.set(x, 1, z, style.corner_post)
            lantern(t, x, 2, z)
    building_sign(t, mid + 2, 1, 0, "farm")
    return t


# The windmill: a tower of MILL_BODY x MILL_BODY blocks behind the front row, with its sails on the front side.
MILL_WIDTH = 9
MILL_BODY = 7
MILL_DEPTH = MILL_BODY + 1
# The top layer of the walls, the layer of the hub of the sails, and the length of an arm of the sails.
MILL_WALL_TOP = 9
MILL_HUB_Y = 9
MILL_ARM = 4
MILL_HEIGHT = MILL_WALL_TOP + 5
# The height of a windmill with a steep roof: the ridge is 2 blocks higher for each block from the walls, and the
# carved horns are 2 blocks above the roof.
STEEP_MILL_HEIGHT = MILL_WALL_TOP + 2 + 2 * (MILL_BODY // 2) + 1
# The layer of the awning over the door of a windmill: above the door, under the lowest arm of the sails.
MILL_AWNING_Y = 3


def steep_mill_top(x):
    """The layer of the top block of the steep roof of a windmill over the column x of the tower (see
    steep_roof_top): 2 blocks higher for each block from the side walls."""
    k = min(x - 1, MILL_BODY - x)
    return MILL_WALL_TOP + 2 + 2 * k


def steep_mill_roof(t, style):
    """The steep roof of a long house on the windmill (see long_house_shell): the ridge goes from the front to the
    back. Each column of the tower has a block of roof_ridge under a stair of the roof. The middle column is the
    ridge, with no stair on it: a builder on a scaffolding in the room places it. The gable walls fill the front and
    the back under the roof, and the carved horns stand on the 2 ends of the ridge."""
    mid = MILL_WIDTH // 2
    z0, z1 = 1, MILL_DEPTH - 1
    for x in range(1, MILL_WIDTH - 1):
        top = steep_mill_top(x)
        for z in range(z0, z1 + 1):
            t.set(x, top - 1, z, style.roof_ridge)
            if x != mid:
                t.set(x, top, z, style.roof, stairs("east" if x < mid else "west"))
        if 1 < x < MILL_WIDTH - 2:
            for y in range(MILL_WALL_TOP + 1, top - 1):
                for z in (z0, z1):
                    t.set(x, y, z, style.roof_wall)
    for z in (z0, z1):
        for x in (mid - 1, mid + 1):
            t.set(x, steep_mill_top(x) + 1, z, style.frame)
            t.set(x, steep_mill_top(x) + 2, z, style.frame)
        t.set(mid, steep_mill_top(mid), z, style.frame)


def pyramid_mill_roof(t, style):
    """The pyramid roof of the windmill: rings of stairs from the top of the walls, and a slab in the middle of the
    top ring. The slab is not above the ring: a builder on a scaffolding in the room reaches it."""
    x0 = z0 = 1
    for ring in range(MILL_BODY // 2):
        y = MILL_WALL_TOP + 1 + ring
        low, high = ring, MILL_BODY - 1 - ring
        for dx in range(low, high + 1):
            for dz in range(low, high + 1):
                if dx in (low, high) or dz in (low, high):
                    t.set(x0 + dx, y, z0 + dz, style.roof, roof_stairs(dx, dz, low, high)[1])
    t.set(MILL_WIDTH // 2, MILL_WALL_TOP + MILL_BODY // 2, z0 + MILL_BODY // 2, style.roof_slab,
          {"type": "bottom", "waterlogged": "false"})


def flat_mill_roof(t, style):
    """The flat roof of a Sunreach house on the windmill (see flat_house_shell): a layer of roof_wall on the walls,
    and a parapet of walls and slabs on its edges. A builder on a scaffolding in the room places the roof."""
    y = MILL_WALL_TOP + 1
    for x in range(1, MILL_WIDTH - 1):
        for z in range(1, MILL_DEPTH):
            t.set(x, y, z, style.roof_wall)
            if x in (1, MILL_WIDTH - 2) or z in (1, MILL_DEPTH - 1):
                if (x + z) % 2 == 0:
                    t.set(x, y + 1, z, style.parapet)
                else:
                    t.set(x, y + 1, z, style.roof_slab, {"type": "bottom", "waterlogged": "false"})


# The roof of a windmill for each roof shape of a land style, and the height of the template.
MILL_ROOFS = {"pyramid": (pyramid_mill_roof, MILL_HEIGHT), "steep": (steep_mill_roof, STEEP_MILL_HEIGHT),
              "flat": (flat_mill_roof, MILL_HEIGHT)}


def windmill(style):
    """The windmill: the mill of the grain of the fields.

    - The tower: a base course of the style, walls of the style with a log at each corner, a door in the middle of
      the front wall and windows on the sides. The band of the style is the top layer of the walls. The roof has the
      roof shape of the style (see MILL_ROOFS). An awning of the style is over the door.
    - The room: the grindstone of the miller on the floor, barrels of flour and hay bales, and a lantern on a barrel.
    - The sails: 4 arms of fences around the hub (a log on the front wall, axis z), in the front row. Each arm has a
      cloth of 3 blocks on one side, as the blades of a windmill. The lowest arm ends above the door.
    - The mill sign stands on the front row, east of the door.
    """
    rng = random.Random(97)
    mid = MILL_WIDTH // 2
    roof, height = MILL_ROOFS[style.roof_shape]
    t = Template(MILL_WIDTH, height, MILL_DEPTH)
    t.fill(0, 1, 0, MILL_WIDTH - 1, height - 1, MILL_DEPTH - 1, "minecraft:air")
    x0, x1 = 1, MILL_WIDTH - 2
    z0, z1 = 1, MILL_DEPTH - 1
    for x in range(MILL_WIDTH):
        t.set(x, 0, 0, style.path if x == mid else GRASS[0], None if x == mid else GRASS[1])
        for z in range(z0, z1 + 1):
            inside = x0 < x < x1 and z0 < z < z1
            if not x0 <= x <= x1:
                t.set(x, 0, z, *GRASS)
                continue
            t.set(x, 0, z, style.room_floor if inside else style.base(rng))
            if inside:
                continue
            corner = x in (x0, x1) and z in (z0, z1)
            along = {"axis": "x" if z in (z0, z1) else "z"} if style.logs else None
            for y in range(1, MILL_WALL_TOP + 1):
                if corner:
                    t.set(x, y, z, style.corner, LOG_Y if style.corner.endswith("_log") else None)
                elif y == 1:
                    t.set(x, y, z, style.base(rng))
                elif y == MILL_WALL_TOP and style.band:
                    t.set(x, y, z, style.band)
                else:
                    t.set(x, y, z, style.wall, along)
    roof(t, style)
    # The door, and the windows on the sides and at the back.
    for y, half in ((1, "lower"), (2, "upper")):
        t.set(mid, y, z0, "minecraft:spruce_door",
              {"facing": "north", "half": half, "hinge": "left", "open": "false", "powered": "false"})
    for y in (3, 6):
        for z in (z0 + 2, z1 - 2):
            t.set(x0, y, z, style.window)
            t.set(x1, y, z, style.window)
        t.set(mid, y, z1, style.window)
    if style.awning:
        for x in range(mid - 1, mid + 2):
            t.set(x, MILL_AWNING_Y, 0, style.awning[(x - mid) % 2])
    # The room: the grindstone, the flour and the grain.
    # The middle of the room stays free for the scaffolding of the builders under the top of the roof.
    t.set(mid - 2, 1, z0 + 3, "minecraft:grindstone", {"face": "floor", "facing": "east"})
    t.set(x0 + 1, 1, z1 - 1, *BARREL)
    t.set(x0 + 1, 1, z1 - 2, *BARREL)
    t.set(x1 - 1, 1, z1 - 1, "minecraft:hay_block", LOG_Y)
    t.set(x1 - 1, 2, z1 - 1, "minecraft:hay_block", LOG_Y)
    t.set(x1 - 1, 1, z1 - 2, "minecraft:hay_block", LOG_Y)
    lantern(t, x0 + 1, 2, z1 - 1)
    # The sails: the hub, the arms and the cloth. Each cloth is on the side of its arm in the order of the rotation.
    t.set(mid, MILL_HUB_Y, 0, "minecraft:stripped_spruce_log", {"axis": "z"})
    for step in range(1, MILL_ARM + 1):
        t.set(mid, MILL_HUB_Y + step, 0, style.frame)
        t.set(mid, MILL_HUB_Y - step, 0, style.frame)
        t.set(mid + step, MILL_HUB_Y, 0, style.frame)
        t.set(mid - step, MILL_HUB_Y, 0, style.frame)
        if step > 1:
            cloth = style.stripe if style.stripe and step == 3 else style.cloth
            t.set(mid + 1, MILL_HUB_Y + step, 0, cloth)
            t.set(mid - 1, MILL_HUB_Y - step, 0, cloth)
            t.set(mid + step, MILL_HUB_Y - 1, 0, cloth)
            t.set(mid - step, MILL_HUB_Y + 1, 0, cloth)
    building_sign(t, mid + 2, 1, 0, "mill")
    return t


# The windmills of the catalogue: 3 forms for the land of a village (pool mills): a tower mill, a post mill and a
# smock mill. Each mill has 4 sails that turn to the street side, a hoist over the door, sacks of grain (hay bales and
# barrels) and the millstone (a grindstone) inside. The sails span 13 blocks: the template is wider than the tower.
MILL_SPAN = 13
MILL_SAIL = 6


def octagon(size):
    """The positions (dx, dz) of a filled octagon of an odd size: a square with cut corners."""
    cut = size // 3
    out = set()
    for dx in range(size):
        for dz in range(size):
            a, b = min(dx, size - 1 - dx), min(dz, size - 1 - dz)
            if a + b >= cut:
                out.add((dx, dz))
    return out


def ring_of(cells):
    """The edge positions of a set of positions: a position with a side that is not in the set."""
    return {(x, z) for (x, z) in cells if any((x + dx, z + dz) not in cells for _, dx, dz in STEP_SIDES)}


def mill_sails(t, hx, hy, z, style, arm=MILL_SAIL):
    """The 4 sails around the hub at (hx, hy, z), in the plane z. Each sail is a spar (a log) with a cloth of 2 blocks
    on the side of the rotation, and a frame of the style at its root and at its tip."""
    t.set(hx, hy, z, "minecraft:stripped_spruce_log", {"axis": "z"})
    # (spar direction, cloth direction): up with the cloth to the east, then a quarter turn each.
    for (sx, sy), (cx, cy) in (((0, 1), (1, 0)), ((1, 0), (0, -1)), ((0, -1), (-1, 0)), ((-1, 0), (0, 1))):
        for k in range(1, arm + 1):
            px, py = hx + sx * k, hy + sy * k
            t.set(px, py, z, "minecraft:stripped_spruce_log", {"axis": "y" if sx == 0 else "x"})
            if k >= 2:
                stripe = style.stripe if style.stripe and k == arm // 2 + 1 else style.cloth
                t.set(px + cx, py + cy, z, stripe)
                t.set(px + 2 * cx, py + 2 * cy, z, style.frame if k in (2, arm) else style.cloth)


def mill_hoist(t, x, y, z_wall, style):
    """The sack hoist over the door: a beam out of the wall at the layer y, a chain and a hay bale on it."""
    t.set(x, y, z_wall - 1, "minecraft:stripped_spruce_log", {"axis": "z"})
    t.set(x, y - 1, z_wall - 1, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(x, y - 2, z_wall - 1, "minecraft:hay_block", LOG_Y)


def cone_cap(t, cx, cz, y, size, style):
    """A pyramid cap of the roof stairs of the style, from a ring of size (odd) at the layer y to a slab in the middle
    of the top ring. Returns the layer of the slab."""
    level = y
    while size >= 3:
        low, high = 0, size - 1
        x0, z0 = cx - size // 2, cz - size // 2
        for dx in range(size):
            for dz in range(size):
                if dx in (low, high) or dz in (low, high):
                    name, props = roof_stairs(dx, dz, low, high)
                    t.set(x0 + dx, level, z0 + dz, style.roof, props)
        size -= 2
        level += 1
    # The slab is in the middle of the top ring, not above it: a builder who places the ring reaches it.
    t.set(cx, level - 1, cz, *slab(style.roof_slab))
    return level - 1


def tower_mill(style):
    """The tower mill: an octagonal stone tower that gets narrower to the top (7 blocks, then 5 blocks), a band of
    the style at each step, a pyramid cap with eaves, and the sails on the north side of the cap."""
    rng = random.Random(1201)
    mid = MILL_SPAN // 2
    t = open_ground(MILL_SPAN, 21, 10)
    lower = {(mid - 3 + dx, 1 + dz) for dx, dz in octagon(7)}
    upper = {(mid - 2 + dx, 2 + dz) for dx, dz in octagon(5)}
    for (x, z) in lower:
        t.set(x, 0, z, style.base(rng) if (x, z) in ring_of(lower) else style.room_floor)
    for y in range(1, 8):
        for (x, z) in ring_of(lower):
            t.set(x, y, z, style.base(rng) if y <= 2 else ("minecraft:stone_bricks" if y == 7 else "minecraft:calcite"))
    # The step of the tower: a floor at y 8 on the lower ring, the narrow tower from y 8 to y 13.
    for (x, z) in lower:
        if (x, z) not in upper or (x, z) in ring_of(upper):
            t.set(x, 8, z, style.roof_slab, {"type": "bottom", "waterlogged": "false"})
    for y in range(8, 15):
        for (x, z) in ring_of(upper):
            t.set(x, y, z, "minecraft:stone_bricks" if y == 14 else "minecraft:calcite")
    cone_cap(t, mid, 4, 15, 7, style)
    mill_sails(t, mid, 13, 0, style)
    t.set(mid, 13, 1, "minecraft:stripped_spruce_log", {"axis": "z"})
    # Door, windows, hoist.
    for y, half in ((1, "lower"), (2, "upper")):
        t.set(mid, y, 1, "minecraft:spruce_door",
              {"facing": "north", "half": half, "hinge": "left", "open": "false", "powered": "false"})
    for y in (4, 10):
        t.set(mid - 3, y, 4, style.window) if y == 4 else t.set(mid - 2, y, 4, style.window)
        t.set(mid + 3, y, 4, style.window) if y == 4 else t.set(mid + 2, y, 4, style.window)
    t.set(mid, 5, 1, style.window)
    mill_hoist(t, mid, 6, 1, style)
    # Inside: the millstone, the grain and the flour, a lantern.
    t.set(mid - 1, 1, 4, "minecraft:grindstone", {"face": "floor", "facing": "east"})
    t.set(mid + 1, 1, 5, *BARREL)
    t.set(mid + 1, 1, 6, *BARREL)
    t.set(mid - 1, 1, 6, "minecraft:hay_block", LOG_Y)
    # The middle of the tower stays free: the scaffolding of the builders goes up there to the slab of the cap.
    t.set(mid + 1, 2, 5, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Sacks at the door and the mill sign.
    t.set(mid - 2, 1, 0, "minecraft:hay_block", LOG_Y)
    t.set(mid - 3, 1, 0, *BARREL)
    building_sign(t, mid + 2, 1, 0, "mill")
    t.set(mid, 0, 0, style.path)
    return t


def post_mill(style):
    """The post mill: a wooden body on a trestle of logs and stone piers, with a gable roof. A stair goes up from the
    ground to the door at the back of the body. The sails turn in front of the body."""
    rng = random.Random(1202)
    mid = MILL_SPAN // 2
    t = open_ground(MILL_SPAN, 18, 13)
    # The trestle: 4 piers, 2 cross beams, the central post.
    for x in (mid - 2, mid + 2):
        for z in (3, 7):
            t.set(x, 1, z, style.base(rng))
            t.set(x, 0, z, style.base(rng))
    log_beam(t, mid - 2, 5, mid + 2, 5, 2, SPRUCE_LOG)
    log_beam(t, mid, 3, mid, 7, 2, SPRUCE_LOG)
    for x in (mid - 2, mid + 2):
        for z in (3, 7):
            t.set(x, 2, z, SPRUCE_LOG, LOG_Y)
            t.set(x, 3, z, "minecraft:spruce_fence")
    log_post(t, mid, 5, 1, 4, SPRUCE_LOG)
    t.set(mid, 2, 5, SPRUCE_LOG, LOG_Y)
    # The body: x mid-2..mid+2, z 2..7, floor at y 5, walls y 6..9 with a frame of stripped logs.
    x0, x1, z0, z1 = mid - 2, mid + 2, 2, 7
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 5, z, "minecraft:spruce_planks")
            if not (x in (x0, x1) or z in (z0, z1)):
                continue
            corner = x in (x0, x1) and z in (z0, z1)
            for y in range(6, 10):
                if corner:
                    t.set(x, y, z, STRIPPED, LOG_Y)
                elif y == 9:
                    t.set(x, y, z, STRIPPED, {"axis": "x" if z in (z0, z1) else "z"})
                else:
                    t.set(x, y, z, "minecraft:spruce_planks")
    for x in (x0, x1):
        for z in (z0, z1):
            t.set(x, 4, z, "minecraft:spruce_stairs", stairs("south" if z == z0 else "north", "top"))
    gable_roof(t, x0 - 1, x1 + 1, z0 - 1, z1 + 1, 9, ROOF_DARK)
    for z in (z0, z1):
        gable_wall(t, x0 - 1, x1 + 1, z, 9, 1, lambda p: ("minecraft:spruce_planks", None))
    t.set(mid, 10, z0, STRIPPED, {"axis": "z"})
    # Windows and the door at the back.
    t.set(x0, 7, 4, style.window)
    t.set(x1, 7, 5, style.window)
    for y, half in ((6, "lower"), (7, "upper")):
        t.set(mid, y, z1, "minecraft:spruce_door",
              {"facing": "south", "half": half, "hinge": "left", "open": "false", "powered": "false"})
    # The stair at the back, with a rail.
    t.set(mid, 5, z1 + 1, "minecraft:spruce_planks")
    for k in range(4):
        t.set(mid, 4 - k, z1 + 2 + k, "minecraft:spruce_stairs", stairs("north"))
        t.set(mid + 1, 5 - k, z1 + 2 + k, "minecraft:spruce_fence") if k < 3 else None
    for k in range(3):
        log_post(t, mid, z1 + 2 + k, 1, 3 - k, SPRUCE_LOG)
    # The sails and the windshaft.
    t.set(mid, 9, 1, "minecraft:stripped_spruce_log", {"axis": "z"})
    mill_sails(t, mid, 9, 0, style)
    # Inside the body: millstone, grain, flour, light.
    t.set(mid - 1, 6, 3, "minecraft:grindstone", {"face": "floor", "facing": "east"})
    t.set(mid + 1, 6, 3, *BARREL)
    t.set(mid + 1, 6, 4, "minecraft:hay_block", LOG_Y)
    log_beam(t, x0 + 1, 4, x1 - 1, 4, 9)
    t.set(mid, 8, 4, *HANGING_LANTERN)
    # Under the body: sacks and a lantern on the post.
    t.set(mid - 1, 1, 4, "minecraft:hay_block", LOG_Y)
    t.set(mid + 1, 1, 6, *BARREL)
    t.set(mid + 1, 1, 4, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    t.set(mid - 1, 1, 7, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    building_sign(t, mid + 2, 1, 1, "mill")
    t.set(mid, 0, 0, style.path)
    return t


def smock_mill(style):
    """The smock mill: an octagonal stone base with a stage (a gallery with a rail) around its top, an octagonal
    wooden body that gets narrower to the top, and a small gable cap. The sails turn in front of the cap."""
    rng = random.Random(1203)
    mid = MILL_SPAN // 2
    t = open_ground(MILL_SPAN, 23, 12)
    cz = 6
    base = {(mid - 4 + dx, cz - 4 + dz) for dx, dz in octagon(9)}
    stage = {(mid - 5 + dx, cz - 5 + dz) for dx, dz in octagon(11)}
    body = {(mid - 3 + dx, cz - 3 + dz) for dx, dz in octagon(7)}
    top = {(mid - 2 + dx, cz - 2 + dz) for dx, dz in octagon(5)}
    for (x, z) in base:
        t.set(x, 0, z, style.base(rng) if (x, z) in ring_of(base) else style.room_floor)
    for y in range(1, 4):
        for (x, z) in ring_of(base):
            t.set(x, y, z, style.base(rng) if y < 3 else "minecraft:stone_bricks")
    # The stage: a ring of slabs on the base, with a rail of fences on its edge.
    for (x, z) in stage:
        if (x, z) not in body:
            t.set(x, 4, z, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    for (x, z) in ring_of(stage):
        t.set(x, 5, z, "minecraft:spruce_fence")
    for (x, z) in ring_of(base):
        if (x, z) not in body:
            t.set(x, 3, z, "minecraft:stone_bricks")
    # A trodden path under the stage: no monster spawns on it.
    for (x, z) in stage:
        if (x, z) not in base:
            t.set(x, 0, z, "minecraft:dirt_path")
    # The wooden body: octagon 7 from y 4 to y 10, octagon 5 from y 11 to y 15. Dark planks, stripped log corners.
    corners7 = {p for p in ring_of(body) if sum(1 for _, dx, dz in STEP_SIDES if (p[0] + dx, p[1] + dz) in body) == 2}
    for y in range(4, 11):
        for (x, z) in ring_of(body):
            t.set(x, y, z, STRIPPED if (x, z) in corners7 else "minecraft:dark_oak_planks",
                  LOG_Y if (x, z) in corners7 else None)
    for (x, z) in body:
        if (x, z) not in top or (x, z) in ring_of(top):
            t.set(x, 11, z, "minecraft:dark_oak_slab", {"type": "bottom", "waterlogged": "false"})
    for y in range(11, 16):
        for (x, z) in ring_of(top):
            t.set(x, y, z, "minecraft:dark_oak_planks" if y < 15 else STRIPPED, None if y < 15 else {
                "axis": "x" if z in (cz - 2, cz + 2) else "z"})
    # The cap: a small gable roof along z over the top, with the windshaft out of its front.
    gable_roof(t, mid - 3, mid + 3, cz - 3, cz + 3, 15, ROOF_DARK)
    for z in (cz - 3, cz + 3):
        gable_wall(t, mid - 3, mid + 3, z, 15, 1, lambda p: ("minecraft:dark_oak_planks", None))
    for z in range(0, cz - 3):
        t.set(mid, 14, z, "minecraft:stripped_spruce_log", {"axis": "z"})
    mill_sails(t, mid, 14, 0, style)
    # Door and windows.
    for y, half in ((1, "lower"), (2, "upper")):
        t.set(mid, y, cz - 4, "minecraft:spruce_door",
              {"facing": "north", "half": half, "hinge": "left", "open": "false", "powered": "false"})
    t.set(mid - 4, 2, cz, style.window)
    t.set(mid + 4, 2, cz, style.window)
    t.set(mid, 8, cz - 3, style.window)
    t.set(mid - 3, 7, cz, style.window)
    t.set(mid + 3, 7, cz, style.window)
    t.set(mid, 3, cz - 4, "minecraft:stone_bricks")
    # Inside: the millstone, the grain, a lantern.
    t.set(mid - 2, 1, cz, "minecraft:grindstone", {"face": "floor", "facing": "east"})
    t.set(mid + 2, 1, cz + 1, *BARREL)
    t.set(mid + 2, 1, cz + 2, *BARREL)
    t.set(mid, 1, cz + 3, "minecraft:hay_block", LOG_Y)
    # The middle of the mill stays free: the scaffolding of the builders goes up there to the ridge of the cap.
    t.set(mid + 2, 2, cz + 1, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    for z in (cz - 2, cz + 2):
        t.set(mid, 16, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # The hoist over the door, the sacks and the sign.
    t.set(mid - 2, 1, 1, "minecraft:hay_block", LOG_Y)
    t.set(mid - 3, 1, 1, *BARREL)
    t.set(mid - 2, 2, 1, "minecraft:hay_block", LOG_Y)
    building_sign(t, mid + 2, 1, 0, "mill")
    t.set(mid, 0, 0, style.path)
    t.set(mid, 0, 1, style.path)
    return t


# The forms of the windmills of the catalogue, by name: the pieces mill_<form> of each style, in the pool mills with
# the weight MILL_FORM_WEIGHT. The windmill of 9 x 8 (the piece mill) stays in the pool with the weight 1.
MILL_FORMS = {"tower": tower_mill, "post": post_mill, "smock": smock_mill}
MILL_FORM_WEIGHT = 2


# The job buildings: the piece job_<id> of each job, in the pool village/jobs of each variant. The id is the name of
# the job file.
JOBS = {
    "farmer": farm,
    "gardener": garden,
    "gardener_jungle": jungle_garden,
    "forager": forager_hut,
    "beekeeper": apiary,
    "baker": bakery,
    "pastry_cook": pastry_shop,
    "rancher": ranch,
    "butcher": butchery,
    "fisher": fisher_hut,
    **{job: functools.partial(lumber_yard, job, wood) for job, wood in LUMBERJACKS.items()},
    **{job: functools.partial(sawmill, job, wood) for job, wood in SAWYERS.items()},
    "miner": mine,
    "digger": dig_yard,
    "mason": mason_workshop,
    **{job: functools.partial(smeltery, job) for job in SMELTERS},
    "blacksmith": functools.partial(forge, home=True),
    "tinker": tinker_workshop,
    "fletcher": fletcher_range,
    "carpenter": carpenter_workshop,
    "tanner": tannery,
    "shepherd": sheepfold,
    "weaver": weaving_house,
    "dyer": dye_works,
    "papermaker": paper_mill,
}
# The house-workshops of the styles of the cultures, by culture and job.
STYLE_JOBS = {"valeholm": NORSE_JOBS, "sunreach": SUNREACH_JOBS}
# The cultures whose style has a house-workshop for each job of JOBS. Add a culture here when its style is complete.
COMPLETE_STYLES = ("valeholm", "sunreach")


def check_style_jobs():
    """Stops the script when a style has a piece for a job that is not in JOBS, or when a complete style (see
    COMPLETE_STYLES) has no piece for a job of JOBS."""
    for culture, jobs in STYLE_JOBS.items():
        unknown = sorted(jobs.keys() - JOBS.keys())
        if unknown:
            raise SystemExit(f"The style {culture} has pieces for jobs that are not in JOBS: {unknown}")
        missing = sorted(JOBS.keys() - jobs.keys())
        if culture in COMPLETE_STYLES and missing:
            raise SystemExit(f"Each job needs a house-workshop of the style {culture}. No piece for: {missing}")


check_style_jobs()

# The storeys of the styles of the cultures: the Norse long house has walls of 3 blocks and a steep roof above the
# new floor, and the Sunreach house has a flat roof on the walls, which is the floor of the new storey.
NORSE_STOREY = StoreyStyle(LONG_WALL_TOP, LONG_WALL_TOP, False, "minecraft:spruce_planks", "minecraft:spruce_stairs",
                           "minecraft:spruce_planks", SLAB_ROW)
SUN_STOREY = StoreyStyle(FLAT_WALL_TOP, FLAT_WALL_TOP + 1, True, "minecraft:smooth_sandstone",
                         "minecraft:smooth_sandstone_stairs", "minecraft:smooth_sandstone", None)
# The homes that grow in place, by name of the piece, and the storeys of each style: the base style (None), the styles of
# the cultures, and the homes that only the maritime villages have.
STEP_STYLES = {
    None: ({**{f"job_{job}": build for job, build in JOBS.items()}, "house_cottage": cottage}, BASE_STOREY),
    "maritime": ({"house_fishing_hut": fishing_hut}, BASE_STOREY),
    "valeholm": ({**{f"job_{job}": build for job, build in NORSE_JOBS.items()}, "house_cottage": norse_cottage,
                  "house_cottage_side": norse_cottage_side}, NORSE_STOREY),
    "sunreach": ({**{f"job_{job}": build for job, build in SUNREACH_JOBS.items()}, "house_cottage": sun_cottage,
                  "house_cottage_courtyard": sun_cottage_courtyard}, SUN_STOREY),
}
# The steps of the homes that grow in place, after the step 1 piece.
HOME_STEPS = (2, 3)
# The pieces of the steps of the homes of each style: <home>_step<step> (see home_step). The steps of the
# house-workshops are in the pool jobs_step<step>, and the steps of the other homes in the pool homes_step<step>.
STEP_PIECES = {style: {f"{name}_step{step}": functools.partial(home_step, style, name, step)
                       for step in HOME_STEPS for name in homes}
               for style, (homes, _) in STEP_STYLES.items()}
# The names of the pieces of the steps of the homes: their beds come from home_step.
STEP_NAMES = {name for pieces in STEP_PIECES.values() for name in pieces}


def check_home_steps():
    """Each home of STEP_STYLES has a piece for each step, with the blocks of the step before (see check_home_step)."""
    for style, (homes, _) in STEP_STYLES.items():
        for step in HOME_STEPS:
            for home in homes:
                if home_step(style, home, step) is None:
                    raise SystemExit(f"{style or 'base'} {home}_step{step}: no stair and no beds fit in the home")
                check_home_step(style, home, step)


# ---------------------------------------------------------------- cliff houses

# A cliff house is a tall house that stands against a rock face (see the pool cliff_houses). It has the plot of a home
# of the base style (W x D) and a storey of CLIFF_STOREY blocks:
# - x = 0..CLIFF_BODY - 1: the body of the house. z = 0 is the porch row, z = 1 the front wall, z = D - 1 the back wall.
#   The back wall is a full wall of stone, with no window and no door: it stands against the rock.
# - x = CLIFF_STAIR: an outside stair of stone along the east wall, 1 block up for each block, from the porch row.
# - x = CLIFF_STAIR + 1: the parapet of the stair, with a rail.
# Each storey has its own door: the front door of the ground floor, and a door in the east wall of each upper storey,
# next to the step of the stair at the level of its floor. Each storey has 2 beds and a lantern. The cliff houses do
# not grow in place. Each culture has its style of cliff house (see CliffStyle).
CLIFF_STOREY = 4
CLIFF_BODY = 7
CLIFF_STAIR = CLIFF_BODY
CLIFF_STOREYS = (2, 3)
CLIFF_BEDS = 2


@dataclasses.dataclass(frozen=True)
class CliffStyle:
    """The materials and the shapes of the cliff houses of a style.

    - corner: the block of the posts at the front corners of the body.
    - wall: the block of a wall at a layer of a storey (1 to 3) and a side ("front" or "side"), from rng.
    - beam: the block of the top layer of the walls of a storey, by side. It holds the next floor.
    - back: the block of the back wall and of its gable.
    - gable: the block of the front gable under the roof.
    - window: the block of a window. floor, edge: the blocks of the floor of the ground floor and of its edge.
    - step, support, parapet, rail: the blocks of the outside stair.
    - bed: the color of the beds.
    - roof: the function that puts the roof on a house of a number of storeys, and the height of the roof above the
      top beam.
    - porch: the function that puts the roof of the porch, the lights and the posts of the porch.
    """
    corner: tuple
    wall: Callable
    beam: Callable
    back: str
    gable: str
    window: str
    floor: str
    edge: Callable
    step: str
    support: str
    parapet: str
    rail: str
    bed: str
    roof: Callable
    roof_height: int
    porch: Callable


def cliff_bed(t, x, y, z_foot, color):
    """A bed with the foot at (x, y, z_foot) and the head 1 block to the south, against the back wall."""
    t.set(x, y, z_foot, f"minecraft:{color}_bed", {"facing": "south", "part": "foot", "occupied": "false"})
    t.set(x, y, z_foot + 1, f"minecraft:{color}_bed", {"facing": "south", "part": "head", "occupied": "false"})


def cliff_door_row(storey):
    """The row (z) of the door of an upper storey in the east wall: the step of the stair at this row has its top at
    the floor of the storey."""
    return CLIFF_STOREY * storey - 1


def cliff_walls(t, rng, storey, style):
    """The walls of a storey: the posts at the front corners, the walls of the style, the back wall of stone and the
    beam at the top layer, which holds the next floor."""
    base = CLIFF_STOREY * storey
    last = CLIFF_BODY - 1
    for x in range(CLIFF_BODY):
        for z in range(1, D):
            if not (x in (0, last) or z in (1, D - 1)):
                continue
            side = "front" if z == 1 else "side"
            for y in range(base + 1, base + CLIFF_STOREY + 1):
                if z == D - 1:
                    t.set(x, y, z, style.back)
                elif x in (0, last) and z == 1:
                    t.set(x, y, z, *style.corner)
                elif y == base + CLIFF_STOREY:
                    t.set(x, y, z, *style.beam(side))
                else:
                    t.set(x, y, z, *style.wall(rng, storey, y - base, side))
    # The floor of the storey above, inside the beam.
    for x in range(1, last):
        for z in range(2, D - 1):
            t.set(x, base + CLIFF_STOREY, z, style.floor)
    # Windows: 2 in the front wall and 2 in the west wall. The east wall is behind the stair.
    y = base + 2
    for x in (1, last - 1):
        t.set(x, y, 1, style.window)
    for z in (3, 6):
        t.set(0, y, z, style.window)


def cliff_rooms(t, storey, style):
    """The beds, the work blocks and the light of a storey. The door of each storey has a free block inside it."""
    y = CLIFF_STOREY * storey + 1
    last = CLIFF_BODY - 2
    if storey == 0:
        cliff_bed(t, 1, y, 6, style.bed)
        cliff_bed(t, last, y, 6, style.bed)
        t.set(3, y, 7, "minecraft:crafting_table")
        t.set(last, y, 3, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
        lantern(t, 1, y, 3)
    elif cliff_door_row(storey) < D - 2:
        # The door is near the front: the beds stand against the back wall.
        cliff_bed(t, 1, y, 6, style.bed)
        cliff_bed(t, last, y, 6, style.bed)
        t.set(1, y, 3, "minecraft:barrel", {"facing": "up", "open": "false"})
        lantern(t, 3, y, 7)
    else:
        # The door is near the back: its row stays free on the east side.
        cliff_bed(t, 1, y, 6, style.bed)
        cliff_bed(t, 3, y, 6, style.bed)
        t.set(1, y, 3, "minecraft:chest", {"facing": "south", "type": "single", "waterlogged": "false"})
        lantern(t, last, y, 3)


def cliff_stair(t, storeys, style):
    """The outside stair along the east wall, from the porch row to the floor of the top storey: a step on a support,
    a parapet with a rail, and a pier at the end with a rail on it."""
    top = cliff_door_row(storeys - 1)
    rail = CLIFF_STAIR + 1
    for z in range(top + 1):
        for y in range(1, z + 1):
            t.set(CLIFF_STAIR, y, z, style.support)
        t.set(CLIFF_STAIR, z + 1, z, style.step, stairs("south"))
        for y in range(1, z + 2):
            t.set(rail, y, z, style.parapet)
        t.set(rail, z + 2, z, style.rail)
    end = top + 1
    for x in (CLIFF_STAIR, rail):
        for y in range(1, top + 2):
            t.set(x, y, end, style.parapet)
        t.set(x, top + 2, end, style.rail)


def gable_roof(t, storeys, style):
    """A gable roof of dark oak over the body, with the ridge along z, from the front to the back wall. It goes 1 block
    over the porch row. The gable of the back wall is the block of the back wall."""
    first = CLIFF_STOREY * storeys + 1
    last = CLIFF_BODY - 1
    for step in range(CLIFF_BODY // 2 + 1):
        y = first + step
        left, right = step, last - step
        for z in range(D):
            if left < right:
                t.set(left, y, z, "minecraft:dark_oak_stairs", stairs("east"))
                t.set(right, y, z, "minecraft:dark_oak_stairs", stairs("west"))
            elif left == right:
                t.set(left, y, z, *SLAB_ROW)
        for x in range(left + 1, right):
            t.set(x, y, 1, style.gable)
            t.set(x, y, D - 1, style.back)


def steep_roof(t, storeys, style):
    """A steep Norse roof of dark oak over the body (2 blocks up for each block to the ridge), with the ridge along z
    and carved horns at its 2 ends. The ridge is a row of planks with no slab on it, as on a long house (see
    long_house_shell)."""
    first = CLIFF_STOREY * storeys + 1
    mid = (CLIFF_BODY - 1) // 2
    for x in range(CLIFF_BODY):
        top = first + 1 + 2 * min(x, CLIFF_BODY - 1 - x)
        for z in range(D):
            t.set(x, top - 1, z, "minecraft:dark_oak_planks")
            if x != mid:
                t.set(x, top, z, "minecraft:dark_oak_stairs", stairs("east" if x < mid else "west"))
        if 0 < x < CLIFF_BODY - 1:
            for y in range(first, top - 1):
                t.set(x, y, 1, style.gable)
                t.set(x, y, D - 1, style.back)
    ridge = first + 1 + 2 * mid
    for z in (0, D - 1):
        for x in (mid - 1, mid + 1):
            t.set(x, ridge - 1, z, "minecraft:spruce_fence")
            t.set(x, ridge, z, "minecraft:spruce_fence")
        t.set(mid, ridge, z, "minecraft:spruce_fence")


def flat_roof(t, storeys, style):
    """A flat Sunreach roof: the top beam is the roof, with a parapet of walls and slabs on its edges."""
    y = CLIFF_STOREY * storeys + 1
    for x in range(CLIFF_BODY):
        for z in range(1, D):
            if x in (0, CLIFF_BODY - 1) or z in (1, D - 1):
                if (x + z) % 2 == 0:
                    t.set(x, y, z, "minecraft:sandstone_wall")
                else:
                    t.set(x, y, z, "minecraft:smooth_sandstone_slab", {"type": "bottom", "waterlogged": "false"})


def slab_porch(t):
    """A post at the west end of the porch, a roof of slabs at the level of the first beam and 2 torches."""
    for y in range(1, CLIFF_STOREY):
        t.set(0, y, 0, "minecraft:spruce_fence")
    for x in range(CLIFF_BODY):
        t.set(x, CLIFF_STOREY, 0, *SLAB_ROW)
    for x in (1, CLIFF_BODY - 2):
        t.set(x, 3, 0, *wall_torch("north"))


def awning_porch(t):
    """A striped awning of wool over the front door, on the front wall, and 2 torches on the band of terracotta. The
    awning has no posts: the porch row stays free for the walk to the stair."""
    mid = (CLIFF_BODY - 1) // 2
    for x in range(mid - 1, mid + 2):
        t.set(x, 3, 0, "minecraft:orange_wool" if (x - mid) % 2 == 0 else "minecraft:white_wool")
    for x in (mid - 2, mid + 2):
        t.set(x, 3, 0, *wall_torch("north"))


def log_along(side):
    """A spruce log along a wall: along x in the front wall, along z in a side wall."""
    return "minecraft:spruce_log", {"axis": "x" if side == "front" else "z"}


def stripped_along(side):
    return "minecraft:stripped_spruce_log", {"axis": "x" if side == "front" else "z"}


def timber_wall(rng, storey, layer, side):
    """The wall of the base style: a lower row of stones on the ground floor, plaster above it."""
    return (cobble(rng), None) if storey == 0 and layer == 1 else ("minecraft:calcite", None)


def norse_wall(rng, storey, layer, side):
    """The wall of a Norse long house: a base of stones on the ground floor, horizontal spruce logs above it."""
    return (cobble(rng), None) if storey == 0 and layer == 1 else log_along(side)


def sun_wall(rng, storey, layer, side):
    """The wall of a Sunreach house: smooth sandstone, with a band of terracotta at the top layer of each storey."""
    return ("minecraft:terracotta", None) if layer == CLIFF_STOREY - 1 else ("minecraft:smooth_sandstone", None)


CLIFF_STYLES = {
    None: CliffStyle(
        corner=("minecraft:stripped_spruce_log", LOG_Y), wall=timber_wall, beam=stripped_along,
        back="minecraft:stone_bricks", gable="minecraft:calcite", window="minecraft:glass_pane",
        floor="minecraft:spruce_planks", edge=cobble, step="minecraft:cobblestone_stairs",
        support="minecraft:cobblestone", parapet="minecraft:cobblestone", rail="minecraft:spruce_fence", bed="cyan",
        roof=gable_roof, roof_height=CLIFF_BODY // 2 + 1, porch=slab_porch),
    "valeholm": CliffStyle(
        corner=("minecraft:stripped_spruce_log", LOG_Y), wall=norse_wall, beam=stripped_along,
        back="minecraft:cobblestone", gable="minecraft:spruce_planks", window="minecraft:glass_pane",
        floor="minecraft:spruce_planks", edge=cobble, step="minecraft:mossy_cobblestone_stairs",
        support="minecraft:mossy_cobblestone", parapet="minecraft:cobblestone", rail="minecraft:spruce_fence",
        bed="brown", roof=steep_roof, roof_height=2 * ((CLIFF_BODY - 1) // 2) + 2, porch=slab_porch),
    "sunreach": CliffStyle(
        corner=("minecraft:cut_sandstone", None), wall=sun_wall, beam=lambda side: ("minecraft:smooth_sandstone", None),
        back="minecraft:sandstone", gable="minecraft:smooth_sandstone", window="minecraft:iron_bars",
        floor="minecraft:smooth_sandstone", edge=lambda _rng: "minecraft:sandstone",
        step="minecraft:smooth_sandstone_stairs", support="minecraft:smooth_sandstone",
        parapet="minecraft:smooth_sandstone", rail="minecraft:sandstone_wall", bed="orange", roof=flat_roof,
        roof_height=1, porch=awning_porch),
}


def cliff_house(storeys, culture=None):
    """A cliff house of 2 or 3 storeys (see CLIFF_STOREY) in the style of a culture (None for the style of all the
    cultures, see CLIFF_STYLES): CLIFF_BEDS beds on each storey, the house sign on the porch, and a door on each
    storey."""
    style = CLIFF_STYLES[culture]
    rng = random.Random(40 + storeys)
    height = CLIFF_STOREY * storeys + 1 + style.roof_height
    t = Template(W, height, D)
    t.fill(0, 1, 0, W - 1, height - 1, D - 1, "minecraft:air")
    last = CLIFF_BODY - 1
    # The porch, the floor, and the base of the stair.
    for x in range(W):
        for z in range(D):
            if x >= CLIFF_STAIR:
                t.set(x, 0, z, style.support)
            elif z == 0:
                t.set(x, 0, z, style.parapet if x in (0, last) else style.floor)
            else:
                edge = x in (0, last) or z in (1, D - 1)
                t.set(x, 0, z, style.edge(rng) if edge else style.floor)
    for storey in range(storeys):
        cliff_walls(t, rng, storey, style)
    # The doors: the front door of the ground floor, and a door in the east wall of each upper storey.
    mid = last // 2
    door(t, mid, 1, 1, "north")
    t.set(mid, 3, 1, *style.beam("front"))
    for storey in range(1, storeys):
        y = CLIFF_STOREY * storey + 1
        door(t, last, y, cliff_door_row(storey), "east")
        t.set(last, y + 2, cliff_door_row(storey), *style.beam("side"))
    for storey in range(storeys):
        cliff_rooms(t, storey, style)
    style.porch(t)
    building_sign(t, last - 1, 1, 0, "house")
    cliff_stair(t, storeys, style)
    style.roof(t, storeys, style)
    t.jigsaw(W // 2, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def check_cliff_house(name, t, storeys, style):
    """Stops the script when a cliff house has not the beds of its storeys, has an opening in its back wall, or has a
    door, a work block or a bed with no walk from the porch."""
    if bed_count(t) != CLIFF_BEDS * storeys:
        raise SystemExit(f"{name} has {bed_count(t)} beds, not {CLIFF_BEDS * storeys}")
    for x in range(CLIFF_BODY):
        for y in range(1, CLIFF_STOREY * storeys + 1):
            back = state_at(t, x, y, D - 1)[0]
            if back != style.back:
                raise SystemExit(f"{name} has {back} in the back wall at {x} {y}")
    problems = unreachable(t)
    reached = reach(t)
    doors = sorted(pos for pos, ((block, props), _) in t.blocks.items()
                   if block.endswith("_door") and dict(props).get("half") == "lower")
    if len(doors) != storeys:
        problems.append(f"{len(doors)} doors")
    problems += [f"door {pos}" for pos in doors if not near(reached, *pos)]
    if problems:
        raise SystemExit(f"{name}: no walk to {problems}")


# The pieces of the cliff houses of each style: cliff_house_<storeys>, in the pool cliff_houses.
CLIFF_PIECES = {culture: {f"cliff_house_{storeys}": functools.partial(cliff_house, storeys, culture)
                          for storeys in CLIFF_STOREYS}
                for culture in CLIFF_STYLES}


def check_cliff_houses():
    for culture, pieces in CLIFF_PIECES.items():
        for storeys in CLIFF_STOREYS:
            name = f"cliff_house_{storeys}"
            check_cliff_house(f"{culture or 'base'} {name}", pieces[name](), storeys, CLIFF_STYLES[culture])


PIECES = {
    "plaza": plaza,
    "street": street,
    "street_bank": lambda: street(bank=True),
    "street_end": street_end,
    "street_next": lambda: street(next_street=True),
    "street_cross": lambda: street_cross(W),
    "street_side": lambda: street_side(D),
    "tower": tower_piece,
    "gate": gate_piece,
    "stone/tower": stone_tower_piece,
    "stone/gate": stone_gate_piece,
    "house_cottage": cottage,
    "house_barracks": barracks,
    "house_forge": forge,
    "house_storehouse": storehouse,
    "bank": bank,
    "market": functools.partial(market, "wide"),
    **{f"job_{job}": build for job, build in JOBS.items()},
    **{f"field_{size}": functools.partial(field, LAND, size) for size in FIELDS},
    "mill": functools.partial(windmill, LAND),
    **{f"mill_{form}": functools.partial(build, LAND) for form, build in MILL_FORMS.items()},
    **CLIFF_PIECES[None],
}


# The styles of the cultures: the pieces that a culture changes. The other pieces are the pieces of PIECES. The
# villages of a culture with no style here use PIECES.
STYLES = {
    "valeholm": {
        "street": norse_street,
        "street_bank": lambda: norse_street(bank=True),
        "street_next": lambda: norse_street(next_street=True),
        "street_short": norse_short_street,
        "street_cross": lambda: street_cross(SL),
        "street_side": lambda: street_side(LD),
        "house_cottage": norse_cottage,
        "house_cottage_side": norse_cottage_side,
        "house_barracks": norse_barracks,
        "house_forge": norse_forge,
        "house_storehouse": norse_storehouse,
        "house_storehouse_side": norse_storehouse_side,
        "market": functools.partial(market, "deep", "valeholm"),
        **{f"job_{job}": build for job, build in NORSE_JOBS.items()},
        **CLIFF_PIECES["valeholm"],
        **stone_pieces("valeholm"),
        **{f"field_{size}": functools.partial(field, NORSE_LAND, size) for size in FIELDS},
        "mill": functools.partial(windmill, NORSE_LAND),
        **{f"mill_{form}": functools.partial(build, NORSE_LAND) for form, build in MILL_FORMS.items()},
    },
    "sunreach": {
        "street_cross": lambda: street_cross(CW),
        "street_side": lambda: street_side(CD),
        "house_cottage": sun_cottage,
        "house_cottage_courtyard": sun_cottage_courtyard,
        "house_barracks": sun_barracks,
        "house_forge": sun_forge,
        "house_storehouse": sun_storehouse,
        "market": functools.partial(market, "wide", "sunreach"),
        **{f"job_{job}": build for job, build in SUNREACH_JOBS.items()},
        **CLIFF_PIECES["sunreach"],
        **stone_pieces("sunreach"),
        **{f"field_{size}": functools.partial(field, SUN_LAND, size) for size in FIELDS},
        "mill": functools.partial(windmill, SUN_LAND),
        **{f"mill_{form}": functools.partial(build, SUN_LAND) for form, build in MILL_FORMS.items()},
    },
}
# The pieces of the maritime villages: the village of a site on the coast or on an island, in all the cultures. The
# other pieces are the pieces of PIECES.
MARITIME = {
    "house_fishing_hut": fishing_hut,
    "house_fish_market": fish_market,
    "house_smokehouse": smokehouse,
}
# The pieces of the pool "houses" of the maritime villages, with their weights: the buildings of the fishing port
# (MARITIME) and the houses of HOUSES. Each piece of MARITIME and of HOUSES is in this pool, thus each template that the
# script writes for a maritime variant is in a pool (VillageTemplateGameTests.eachVillageTemplateIsInAPool).
MARITIME_HOUSES = [(3, "house_fishing_hut"), (1, "house_fish_market"), (1, "house_smokehouse"),
                   (2, "house_cottage"), (1, "house_barracks"), (1, "house_forge"), (1, "house_storehouse")]
# The blocks of Immersive Weathering in the maritime pieces, when the mod is present (see OptionalReplaceProcessor).
WEATHERED = {
    "minecraft:stone": "immersive_weathering:mossy_stone",
    "minecraft:stone_slab": "immersive_weathering:mossy_stone_slab",
    "minecraft:iron_bars": "immersive_weathering:rusted_iron_bars",
}

# The houses of the pool of the houses of each style, with their weights. The jigsaw tries the houses in a random
# order with these weights: a house that touches another piece goes to the next house, and a plot with no house that
# fits stays free. The styles that are not here use HOUSES.
HOUSES = [(3, "house_cottage"), (2, "house_barracks"), (1, "house_forge"), (2, "house_storehouse")]
STYLE_HOUSES = {
    "valeholm": [(2, "house_cottage"), (2, "house_cottage_side"), (2, "house_barracks"), (1, "house_forge"),
                 (1, "house_storehouse"), (1, "house_storehouse_side")],
    "sunreach": [(3, "house_cottage"), (2, "house_cottage_courtyard"), (2, "house_barracks"), (1, "house_forge"),
                 (2, "house_storehouse")],
}

# The pieces of the GameTests.
def catalogue_test_hut():
    """The test building of a building file of another source than this script: a hut of 7 x 7 with no door connector
    and no sign. 2 structure blocks in the mode DATA mark the entrance and the sign anchor (folkhold:entrance,
    folkhold:sign). The game adds the connector and the sign (BuildingTemplates)."""
    t = Template(7, 6, 7)
    t.fill(0, 0, 0, 6, 0, 6, "minecraft:cobblestone")
    t.fill(0, 1, 0, 6, 3, 6, "minecraft:spruce_planks")
    t.fill(1, 1, 1, 5, 3, 5, "minecraft:air")
    t.fill(0, 4, 0, 6, 4, 6, "minecraft:spruce_planks")
    t.fill(0, 5, 0, 6, 5, 6, "minecraft:air")
    t.set(3, 1, 0, "minecraft:structure_block", {"mode": "data"},
          {"id": "minecraft:structure_block", "mode": "DATA", "metadata": "folkhold:entrance"})
    t.set(3, 2, 0, "minecraft:air")
    t.set(5, 2, 0, "minecraft:structure_block", {"mode": "data"},
          {"id": "minecraft:structure_block", "mode": "DATA", "metadata": "folkhold:sign"})
    t.set(1, 2, 0, "minecraft:glass_pane")
    bed(t, 1, 4, "red")
    return t


TEST_PIECES = {
    "center": center,
    "test/catalogue_test_hut": catalogue_test_hut,
}
# The building files of the GameTests, in the folder of the building files of the GameTests.
TEST_BUILDINGS = os.path.join(ROOT, "gametest", "resources", "data", "folkhold_world", "folkhold", "buildings", "test")
TEST_BUILDING_FILES = {
    "catalogue_test_hut": {
        "type": "home",
        "styles": ["test"],
        "structure": f"{NS}:village/test/catalogue_test_hut",
        "footprint": [7, 7],
        "height": 6,
        "markers": {"beds": 1},
        "palette": f"{NS}:village",
        "author": "nicolas-goyon",
        "source": "tools/structures/village.py, test piece catalogue_test_hut",
        "license": "CC-BY-4.0",
    },
}


# ---------------------------------------------------------------- cave village

# The pieces of the cave village (folder village/cave): a village in the rock of a mountain. The main hall is the plaza
# with the village heart, the tunnels are the streets and the carved rooms are the buildings on the plots. The cave
# pieces have one style for all the cultures and all the biomes.
#
# A carved piece has 3 kinds of positions:
# - air: the generation removes the rock there (the carved space).
# - the shell (ROCK_SHELL): each position next to the carved space where the piece has no block. The processor
#   folkhold_world:rock_shell (list village/cave/rock) gives each one the rock of the place: a dressed block for the
#   rock of the world (cobblestone for stone, polished granite for granite, see DRESSED_ROCK), the block of the world
#   for another solid block (an ore), and cobblestone (cobbled deepslate under Y 0) for a hole: air, water or lava. The
#   shell is not a block of the piece for the builders and the repairs (ConstructionTargets skips the structure voids).
#   The springs of the game do not open in a dressed block: no spring of water or lava opens in a wall of a hall.
# - no block: the world stays.
#
# Each block on a floor of the carved space has a block light of 1 or more: no monster spawns in the dark (see
# cave_lit). The lanterns hang from blocks of the piece, not from the shell: the builders need a block to hold them.
ROCK_SHELL = "minecraft:structure_void"
# The dressed blocks of the rocks of the world in the shell. The other solid blocks stay (see RockShellProcessor).
DRESSED_ROCK = {
    "minecraft:stone": "minecraft:cobblestone",
    "minecraft:deepslate": "minecraft:cobbled_deepslate",
    "minecraft:granite": "minecraft:polished_granite",
    "minecraft:diorite": "minecraft:polished_diorite",
    "minecraft:andesite": "minecraft:polished_andesite",
    "minecraft:tuff": "minecraft:polished_tuff",
    "minecraft:calcite": "minecraft:polished_diorite",
    "minecraft:dirt": "minecraft:coarse_dirt",
    "minecraft:snow_block": "minecraft:cobblestone",
    "minecraft:packed_ice": "minecraft:cobblestone",
}
CAVE_ROCK = "minecraft:cobblestone"
CAVE_DEEP_ROCK = "minecraft:cobbled_deepslate"
# The height of the main hall (CaveSite.HALL): the air is y = 1..CAVE_HALL, and the shell is at y = CAVE_HALL + 1.
CAVE_HALL = 6
# The height of a tunnel: the air is y = 1..TUNNEL_HEIGHT.
TUNNEL_HEIGHT = 4
# The carved height of the front row of a room (z = 0) and of an open part of a room, in blocks above the floor. The
# opening of a plot in the wall of a tunnel has this height.
CAVE_PORCH = 3
# The length of the tunnel of the entrance, of the gate piece and the width of the gate piece.
TUNNEL_LENGTH = 6
CAVE_GATE_WIDTH = 9
CAVE_GATE_DEPTH = 4
CAVE_GATE_HEIGHT = 7
# The block that holds a hanging lantern under the shell of a ceiling.
LANTERN_HOLDER = "minecraft:chiseled_stone_bricks"
TUNNELS_POOL = f"{NS}:village/tunnels"

# The light of the blocks that give light (Block.lightEmission): the blocks of the pieces.
LIGHTS = {"minecraft:lantern": 15, "minecraft:torch": 14, "minecraft:wall_torch": 14, "minecraft:soul_lantern": 10,
          "minecraft:glowstone": 15, "minecraft:sea_lantern": 15, "minecraft:jack_o_lantern": 15,
          "minecraft:lava_cauldron": 15, "minecraft:magma_block": 3}
# The blocks that stop the light in the check of the pieces, with the full blocks: the slabs and the stairs stop it on
# some faces, and the check takes no risk.
DARK_BLOCKS = ("minecraft:farmland", "minecraft:dirt_path")


def cave_state(t, x, y, z):
    """The block of a position for the light and the spawns: the shell and a position with no block are the rock of
    the world, a full block."""
    entry = t.blocks.get((x, y, z))
    if not entry or entry[0][0] == ROCK_SHELL:
        return "minecraft:stone", {}
    return state_at(t, x, y, z)


def lets_light(state):
    name, props = state
    return (collision(name, props) != FULL and name not in DARK_BLOCKS and not name.endswith("_slab")
            and not name.endswith("_stairs"))


def light_of(state):
    name, props = state
    if name.endswith("campfire") and props.get("lit") == "true":
        return 15
    return LIGHTS.get(name, 0)


def block_light(t):
    """The block light at each position of a template, from the lights of the template only (a flood fill of 1 level
    for each block)."""
    sx, sy, sz = t.size
    light = {}
    queue = []
    for (x, y, z) in t.blocks:
        level = light_of(cave_state(t, x, y, z))
        if level > 0:
            light[(x, y, z)] = level
            queue.append((x, y, z))
    while queue:
        nxt = []
        for (x, y, z) in queue:
            level = light[(x, y, z)] - 1
            if level <= 0:
                continue
            for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                n = (x + dx, y + dy, z + dz)
                if not t.inside(*n) or light.get(n, 0) >= level or not lets_light(cave_state(t, *n)):
                    continue
                light[n] = level
                nxt.append(n)
        queue = nxt
    return light


def top_is_full(state):
    """True if the top face of a block is full: a monster can stand on it."""
    cells = set()
    for x1, _, z1, x2, y2, z2 in collision(*state):
        if y2 >= 16:
            cells.update((x, z) for x in range(x1, x2) for z in range(z1, z2))
    return len(cells) == 16 * 16


def spawn_places(t):
    """The positions of the template where a monster can spawn: a free position (air or a block with no collision)
    in the piece, on a block with a full top face. The shell and the positions with no block are rock."""
    places = []
    for (x, y, z), ((name, _), _) in t.blocks.items():
        if y == 0 or name == ROCK_SHELL:
            continue
        state = cave_state(t, x, y, z)
        if collision(*state) == () and not light_of(state) and top_is_full(cave_state(t, x, y - 1, z)):
            places.append((x, y, z))
    return sorted(places)


def hanging_lantern(t, x, y, z):
    """A lantern that hangs from the block above it. A shell or a position with no block above gets LANTERN_HOLDER."""
    entry = t.blocks.get((x, y + 1, z))
    if not entry or entry[0][0] == ROCK_SHELL:
        t.set(x, y + 1, z, LANTERN_HOLDER)
    t.set(x, y, z, "minecraft:lantern", {"hanging": "true", "waterlogged": "false"})


def lantern_place(t, x, y, z):
    """The place of a hanging lantern for a dark position: the highest free position of the column at 2 blocks or more
    above the position, with no block between them, in the column or in a column next to it. None if there is
    none."""
    sx, sy, sz = t.size
    for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
        cx, cz = x + dx, z + dz
        if not t.inside(cx, y, cz) or (cx, y, cz) not in t.blocks or collision(*cave_state(t, cx, y, cz)) != ():
            continue
        best = None
        for cy in range(y + 1, sy - 1):
            if (cx, cy, cz) not in t.blocks or cave_state(t, cx, cy, cz)[0] != "minecraft:air":
                break
            above = t.blocks.get((cx, cy + 1, cz))
            if cy >= y + 2 and (not above or above[0][0] == ROCK_SHELL or is_sturdy(cave_state(t, cx, cy + 1, cz),
                                                                                  "down")):
                best = cy
        if best is not None:
            return cx, best, cz
    return None


def cave_lit(t, name):
    """Adds hanging lanterns until each spawn place of the template has a block light of 1 or more (see
    spawn_places). Stops the script when a dark place has no place for a lantern."""
    while True:
        light = block_light(t)
        dark = [p for p in spawn_places(t) if light.get(p, 0) < 1]
        if not dark:
            return t
        place = lantern_place(t, *dark[0])
        if place is None:
            raise SystemExit(f"The cave piece {name} has a dark place with no place for a lantern: {dark[0]}")
        hanging_lantern(t, *place)


def rock_shell(t, carved):
    """Adds the shell around the open positions: each position with no block next to an open position, in the
    template. An open position is a carved position, or a block with no collision (a torch, a sign, a crop): a mob or
    the water goes through it."""
    open_places = set(carved) | {pos for pos, ((name, props), _) in t.blocks.items()
                                 if name != ROCK_SHELL and collision(*state_at(t, *pos)) == ()}
    for (x, y, z) in open_places:
        for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
            n = (x + dx, y + dy, z + dz)
            if t.inside(*n) and n not in open_places and n not in t.blocks:
                t.set(*n, ROCK_SHELL)
    return t


def is_free(t, x, y, z):
    return state_at(t, x, y, z)[0] == "minecraft:air"


def carve(t):
    """The carved room of a building template (a house, a house-workshop, the bank, the market): the blocks of the
    building, the carved air around them and the shell.

    - The carved air: each air position of the template under the highest block of its column, or CAVE_PORCH blocks
      or less above the floor (a yard, the square of the market). The front row (z = 0) has CAVE_PORCH blocks of air:
      the height of the opening of the plot in the wall of the tunnel.
    - The sides (x = 0, the last x), the back (the last z) and the top layer have no carved air: the shell there
      closes the room. The front row opens on the tunnel.
    - The other air positions of the template have no block: the rock of the world stays above the roof.
    """
    sx, sy, sz = t.size
    out = Template(sx, sy, sz)
    out.fixed = set(t.fixed)
    carved = set()
    for x in range(sx):
        for z in range(sz):
            top = max((y for y in range(sy) if not is_free(t, x, y, z)), default=0)
            limit = CAVE_PORCH if z == 0 else max(top - 1, CAVE_PORCH)
            for y in range(1, min(limit, sy - 2) + 1):
                if is_free(t, x, y, z) and x not in (0, sx - 1) and z != sz - 1:
                    carved.add((x, y, z))
    for pos, entry in t.blocks.items():
        if entry[0][0] != "minecraft:air":
            out.blocks[pos] = entry
    for pos in carved:
        if pos not in out.blocks:
            out.set(*pos, "minecraft:air")
    return rock_shell(out, carved)


def carved(t):
    """The carved positions of a hand-made cave piece: its air and its jigsaw blocks with air as the final state."""
    return {pos for pos in t.blocks if is_free(t, *pos) and t.blocks[pos][0][0] != ROCK_SHELL}


def cave_floor(rng):
    roll = rng.random()
    if roll < 0.15:
        return "minecraft:cracked_stone_bricks"
    if roll < 0.35:
        return "minecraft:cobblestone"
    return "minecraft:stone_bricks"


def cave_hall():
    """The main hall: the plaza of the cave village, with the village heart, the braziers, the alarm bell, the hall sign,
    the quest board and the lanterns, as the plaza. The hall is PLAZA x PLAZA blocks and CAVE_HALL blocks high. An
    opening of a tunnel is in the middle of each side: the tunnel of the entrance to the west, the streets of the plan
    to the north, the south and the east."""
    rng = random.Random(91)
    t = Template(PLAZA, CAVE_HALL + 2, PLAZA)
    mid, last = PLAZA_MID, PLAZA - 1
    lo, hi = 2, PLAZA - 3
    for x in range(PLAZA):
        for z in range(PLAZA):
            if lo <= x <= hi and lo <= z <= hi:
                border = x in (lo, hi) or z in (lo, hi)
                t.set(x, 0, z, "minecraft:stone_bricks" if border else cobble(rng))
            elif abs(x - mid) <= 1 or abs(z - mid) <= 1:
                t.set(x, 0, z, cave_floor(rng))
            else:
                t.set(x, 0, z, "minecraft:polished_andesite")
    t.fill(1, 1, 1, last - 1, CAVE_HALL, last - 1, "minecraft:air")
    for a in range(mid - 1, mid + 2):
        for y in range(1, TUNNEL_HEIGHT + 1):
            for x, z in ((a, 0), (a, last), (0, a), (last, a)):
                t.set(x, y, z, "minecraft:air")
    t.set(mid, 0, mid, "minecraft:chiseled_stone_bricks")
    t.set(mid, 1, mid, HEART)
    t.set(mid - 4, 0, mid - 2, "minecraft:stone_bricks")
    t.set(mid - 4, 1, mid - 2, "minecraft:bell", {"attachment": "floor", "facing": "north", "powered": "false"})
    for dx in (-3, 3):
        for dz in (-3, 3):
            t.set(mid + dx, 0, mid + dz, "minecraft:stone_bricks")
            t.set(mid + dx, 1, mid + dz, f"{BLOCKS}:brazier", {"lit": "false"})
    building_sign(t, mid + 2, 1, mid - 4, "hall")
    for column in range(3):
        for row in range(3):
            t.set(hi, 1 + row, hi - column, f"{BLOCKS}:quest_board",
                  {"facing": "west", "column": str(column), "row": str(row), "papers": "0"})
    for (x, z) in ((1, 1), (last - 1, 1), (1, last - 1)):
        lamp_post(t, x, z)
    for (x, z) in ((mid, 3), (mid, last - 3), (3, mid), (last - 3, mid)):
        hanging_lantern(t, x, CAVE_HALL, z)
    t.jigsaw(mid, 0, 0, "north_up", PLAZA_EXIT, STREET, BANK_STREETS_POOL, "minecraft:stone_bricks")
    t.jigsaw(mid, 0, last, "south_up", PLAZA_EXIT, STREET, FIRST_STREETS_POOL, "minecraft:stone_bricks")
    t.jigsaw(0, 0, mid, "west_up", PLAZA_EXIT, STREET, TUNNELS_POOL, "minecraft:stone_bricks")
    t.jigsaw(last, 0, mid, "east_up", PLAZA_EXIT, STREET, FIRST_STREETS_POOL, "minecraft:stone_bricks")
    return rock_shell(t, carved(t))


def cave_tunnel(length, rng, plots=(), exits=(), closed=False):
    """A tunnel along z: STREET_WIDTH blocks wide, with a floor, the air of 3 blocks between 2 walls of shell, and the
    shell of the ceiling at y = TUNNEL_HEIGHT + 1.

    - plots: the z of each plot. The wall on each side has an opening of the porch of a room there: W - 2 blocks wide
      and CAVE_PORCH blocks high.
    - exits: the first z of each side exit. The walls have an opening of 3 blocks there, with the height of the tunnel.
    - closed: the last row (z = length - 1) is a wall of shell: the end of a street.
    """
    t = Template(STREET_WIDTH, TUNNEL_HEIGHT + 2, length)
    last = STREET_WIDTH - 1
    for z in range(length):
        for x in range(STREET_WIDTH):
            t.set(x, 0, z, cave_floor(rng) if 0 < x < last else "minecraft:stone_bricks")
    t.fill(1, 1, 0, last - 1, TUNNEL_HEIGHT, length - (2 if closed else 1), "minecraft:air")
    half = (W - 2) // 2
    for plot in plots:
        for z in range(plot - half, plot + half + 1):
            for x in (0, last):
                for y in range(1, CAVE_PORCH + 1):
                    t.set(x, y, z, "minecraft:air")
    for first in exits:
        for z in range(first, first + 3):
            for x in (0, last):
                for y in range(1, TUNNEL_HEIGHT + 1):
                    t.set(x, y, z, "minecraft:air")
    return t


def cave_lanterns(t, *rows):
    for z in rows:
        hanging_lantern(t, STREET_WIDTH // 2, TUNNEL_HEIGHT, z)


def cave_street(bank=False, next_street=False):
    """A tunnel segment with a plot on each side: the tunnel of street (see street). The plan places the rooms on the
    plots."""
    rng = random.Random(92 if bank else 93)
    plot_z = STREET_LENGTH - 1 - HOUSE_HALF_WIDTH
    t = cave_tunnel(STREET_LENGTH, rng, plots=(plot_z,))
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:stone_bricks")
    t.jigsaw(mid, 0, STREET_LENGTH - 1, "south_up", STREET_NEXT, STREET,
             NEXT_STREETS_POOL if next_street else STREET_ENDS_POOL, "minecraft:stone_bricks")
    t.jigsaw(0, 1, plot_z, "west_up", PLOT, HOUSE_FRONT, BANK_POOL if bank else HOUSE_POOL, "minecraft:air")
    t.jigsaw(STREET_WIDTH - 1, 1, plot_z, "east_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
    cave_lanterns(t, 3, STREET_LENGTH - 4)
    return rock_shell(t, carved(t))


def cave_street_cross():
    """A crossroad of tunnels: the tunnel of street_cross, with a side exit to the west and to the east and a plot in
    each corner."""
    frontage = W
    arm = frontage + PLOT_MARGIN
    length = 2 * arm + STREET_WIDTH
    rng = random.Random(94)
    plots = (arm - 1 - frontage // 2, arm + STREET_WIDTH + frontage // 2)
    t = cave_tunnel(length, rng, plots=plots, exits=(arm + 1,))
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:stone_bricks")
    t.jigsaw(mid, 0, length - 1, "south_up", STREET_NEXT, STREET, NEXT_STREETS_POOL, "minecraft:stone_bricks")
    t.jigsaw(0, 0, arm + mid, "west_up", STREET_NEXT, STREET, SIDE_STREETS_POOL, "minecraft:stone_bricks")
    t.jigsaw(STREET_WIDTH - 1, 0, arm + mid, "east_up", STREET_NEXT, STREET, SIDE_STREETS_POOL,
             "minecraft:stone_bricks")
    for z in plots:
        t.jigsaw(0, 1, z, "west_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
        t.jigsaw(STREET_WIDTH - 1, 1, z, "east_up", PLOT, HOUSE_FRONT, HOUSE_POOL, "minecraft:air")
    cave_lanterns(t, 4, arm + mid, length - 5)
    return rock_shell(t, carved(t))


def cave_street_side():
    """The start of a side tunnel, from a side of a crossroad: the tunnel of street_side, with no plot."""
    rng = random.Random(95)
    length = D + PLOT_MARGIN
    t = cave_tunnel(length, rng)
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:stone_bricks")
    t.jigsaw(mid, 0, length - 1, "south_up", STREET_NEXT, STREET, NEXT_STREETS_POOL, "minecraft:stone_bricks")
    cave_lanterns(t, length // 2)
    return rock_shell(t, carved(t))


def cave_street_end():
    """The end of a tunnel: STREET_END_LENGTH blocks, closed by a wall of shell."""
    rng = random.Random(96)
    t = cave_tunnel(STREET_END_LENGTH, rng, closed=True)
    t.jigsaw(STREET_WIDTH // 2, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty",
             "minecraft:stone_bricks")
    cave_lanterns(t, 1)
    return rock_shell(t, carved(t))


def cave_entrance_tunnel():
    """A segment of the tunnel of the entrance: TUNNEL_LENGTH blocks with no plot, from the gate to the main hall."""
    rng = random.Random(97)
    t = cave_tunnel(TUNNEL_LENGTH, rng)
    mid = STREET_WIDTH // 2
    t.jigsaw(mid, 0, 0, "north_up", STREET, "minecraft:empty", "minecraft:empty", "minecraft:stone_bricks")
    t.jigsaw(mid, 0, TUNNEL_LENGTH - 1, "south_up", STREET_NEXT, STREET, TUNNELS_POOL, "minecraft:stone_bricks")
    cave_lanterns(t, TUNNEL_LENGTH // 2)
    return rock_shell(t, carved(t))


def cave_gate():
    """The entrance gate of the cave village, in the rock face. The outside is to the north (z = 0).

    - z = 0: the porch, a niche of 7 x 4 blocks in the rock face with a lamp post on each side.
    - z = 1: the facade of stone bricks, with the gate of 3 fence gates in the middle and the banner above it. The
      fence gates are the gate of the village for the raids, as the gate of a palisade.
    - z = 2..3: the start of the tunnel to the main hall: the connector at the back targets the tunnels.
    """
    rng = random.Random(98)
    t = Template(CAVE_GATE_WIDTH, CAVE_GATE_HEIGHT, CAVE_GATE_DEPTH)
    mid = CAVE_GATE_WIDTH // 2
    last = CAVE_GATE_WIDTH - 1
    for x in range(CAVE_GATE_WIDTH):
        t.set(x, 0, 0, "minecraft:stone_bricks")
    t.fill(1, 1, 0, last - 1, TUNNEL_HEIGHT, 0, "minecraft:air")
    for x in (1, last - 1):
        lamp_post(t, x, 0)
    for x in range(1, last):
        for y in range(0, CAVE_GATE_HEIGHT - 1):
            corner = x in (1, last - 1) or y == CAVE_GATE_HEIGHT - 2
            t.set(x, y, 1, "minecraft:chiseled_stone_bricks" if corner and y % 2 == 1 else "minecraft:stone_bricks")
    for x in range(mid - 1, mid + 2):
        t.set(x, 0, 1, "minecraft:stone_bricks")
        t.set(x, 1, 1, "minecraft:spruce_fence_gate",
              {"facing": "north", "in_wall": "false", "open": "false", "powered": "false"})
        for y in (2, 3):
            t.set(x, y, 1, "minecraft:air")
    t.set(mid, 4, 0, WALL_BANNER, {"facing": "north"})
    for z in (2, 3):
        for x in range(mid - 2, mid + 3):
            t.set(x, 0, z, cave_floor(rng) if abs(x - mid) <= 1 else "minecraft:stone_bricks")
        t.fill(mid - 1, 1, z, mid + 1, TUNNEL_HEIGHT, z, "minecraft:air")
    hanging_lantern(t, mid, TUNNEL_HEIGHT, 2)
    t.jigsaw(mid, 0, CAVE_GATE_DEPTH - 1, "south_up", STREET_NEXT, STREET, TUNNELS_POOL, "minecraft:stone_bricks")
    return rock_shell(t, carved(t))


def cave_room(build):
    """The carved room of a building of PIECES (see carve)."""
    return carve(build())


# The pieces of the cave village: the hand-made pieces, and a carved room for each building of PIECES (the houses, the
# bank, the market and the house-workshops).
CAVE_PIECES = {
    "plaza": cave_hall,
    "street": cave_street,
    "street_bank": lambda: cave_street(bank=True),
    "street_end": cave_street_end,
    "street_next": lambda: cave_street(next_street=True),
    "street_cross": cave_street_cross,
    "street_side": cave_street_side,
    "tunnel": cave_entrance_tunnel,
    "gate": cave_gate,
    **{name: functools.partial(cave_room, PIECES[name])
       for name in ("house_cottage", "house_barracks", "house_forge", "house_storehouse", "bank", "market")},
    **{f"job_{job}": functools.partial(cave_room, PIECES[f"job_{job}"]) for job in JOBS},
}


# ---------------------------------------------------------------- biome variants

# The blocks of a wood that the pieces use.
WOOD_BLOCKS = ("planks", "log", "fence", "fence_gate", "door", "slab", "stairs")


def wood(old, new):
    """The replacements of the blocks of a wood by the blocks of another wood: planks, logs, stripped logs, fences,
    fence gates, doors, slabs and stairs."""
    blocks = {f"minecraft:{old}_{kind}": f"minecraft:{new}_{kind}" for kind in WOOD_BLOCKS}
    blocks[f"minecraft:stripped_{old}_log"] = f"minecraft:stripped_{new}_log"
    return blocks


def plain(name):
    """The replacement by a block with no properties, for example a log (axis) by a stone."""
    return name, ()


# The desert: sandstone for the wood and the stones of the base variant, and jungle wood for the doors and the fence
# gates. A sandstone wall replaces a fence.
DESERT = {
    "minecraft:spruce_planks": "minecraft:smooth_sandstone",
    "minecraft:spruce_log": plain("minecraft:cut_sandstone"),
    "minecraft:stripped_spruce_log": plain("minecraft:cut_sandstone"),
    "minecraft:spruce_slab": "minecraft:smooth_sandstone_slab",
    "minecraft:spruce_stairs": "minecraft:smooth_sandstone_stairs",
    "minecraft:spruce_fence": plain("minecraft:sandstone_wall"),
    "minecraft:spruce_fence_gate": "minecraft:jungle_fence_gate",
    "minecraft:spruce_door": "minecraft:jungle_door",
    "minecraft:cobblestone": "minecraft:sandstone",
    "minecraft:mossy_cobblestone": "minecraft:sandstone",
    "minecraft:stone_bricks": "minecraft:cut_sandstone",
    "minecraft:chiseled_stone_bricks": "minecraft:chiseled_sandstone",
    "minecraft:cobblestone_stairs": "minecraft:sandstone_stairs",
    "minecraft:mossy_cobblestone_stairs": "minecraft:sandstone_stairs",
    "minecraft:stone_brick_stairs": "minecraft:sandstone_stairs",
    "minecraft:stone_brick_slab": "minecraft:cut_sandstone_slab",
    "minecraft:stone_brick_wall": "minecraft:sandstone_wall",
    "minecraft:mossy_stone_bricks": "minecraft:cut_sandstone",
    "minecraft:mossy_cobblestone_slab": "minecraft:sandstone_slab",
    "minecraft:mossy_cobblestone_wall": "minecraft:sandstone_wall",
}
# The swamp: mangrove wood, and mud bricks for the stones of the base variant.
SWAMP = {
    **wood("spruce", "mangrove"),
    "minecraft:cobblestone": "minecraft:mud_bricks",
    "minecraft:mossy_cobblestone": "minecraft:packed_mud",
    "minecraft:stone_bricks": "minecraft:mud_bricks",
    "minecraft:cobblestone_stairs": "minecraft:mud_brick_stairs",
    "minecraft:mossy_cobblestone_stairs": "minecraft:mud_brick_stairs",
    "minecraft:stone_brick_stairs": "minecraft:mud_brick_stairs",
    "minecraft:stone_brick_slab": "minecraft:mud_brick_slab",
    "minecraft:stone_brick_wall": "minecraft:mud_brick_wall",
    "minecraft:mossy_stone_bricks": "minecraft:mud_bricks",
    "minecraft:mossy_cobblestone_slab": "minecraft:mud_brick_slab",
    "minecraft:mossy_cobblestone_wall": "minecraft:mud_brick_wall",
}


class Variant:
    """A biome variant of the village: the same pieces, with other materials.

    The base variant has no replacements: its pieces, pools and processor lists are in the folders of the village. The
    files of another variant are in a subfolder with the name of the variant. The jigsaw connectors of its pieces use
    its pools.

    A replacement is the name of a block with the same properties, or a pair (name, properties) with other properties
    (see plain).
    """

    def __init__(self, name, biomes, blocks, culture=None, maritime=False, cave=False):
        self.name = name
        self.biomes = biomes
        self.blocks = blocks
        self.culture = culture
        self.maritime = maritime
        self.cave = cave

    @property
    def base(self):
        return not self.blocks

    def of(self, culture):
        """The same variant for the style of a culture."""
        return Variant(self.name, self.biomes, self.blocks, culture)

    def at_sea(self):
        """The same variant for a maritime village."""
        return Variant(self.name, self.biomes, self.blocks, maritime=True)

    @property
    def pieces(self):
        """The pieces of the variant: the pieces of PIECES, with the pieces of its style. The cave variant has the cave
        pieces only (see CAVE_PIECES)."""
        if self.cave:
            return CAVE_PIECES
        style = {**MARITIME, **STEP_PIECES["maritime"]} if self.maritime else STYLES.get(self.culture, {})
        return {**PIECES, **STEP_PIECES[self.culture], **style}

    def path(self, name):
        """The path of a file of the village for this variant, with no namespace and no extension. The files of the
        style of a culture are in a folder with the name of the culture, and the files of a maritime village are in the
        folder "maritime". The files of the cave village are in the folder "cave"."""
        parts = ["village"]
        if self.culture:
            parts.append(self.culture)
        if self.maritime:
            parts.append("maritime")
        if self.cave:
            parts.append("cave")
        if not self.base:
            parts.append(self.name)
        return "/".join(parts + [name])

    def id(self, name):
        """The id of a file of the village for this variant: a piece, a pool or a processor list."""
        return f"{NS}:{self.path(name)}"

    def replace(self, name, props):
        """The name and the properties of a block in this variant."""
        new = self.blocks.get(name, name)
        return new if isinstance(new, tuple) else (new, props)

    def block(self, name):
        return self.replace(name, None)[0]

    def state(self, name, props=None):
        """A block state as in the JSON files of the game."""
        name, props = self.replace(name, props)
        state = {"Name": name}
        if props:
            state["Properties"] = props
        return state

    def apply(self, t):
        """The template with the materials of this variant. The jigsaw connectors use the pools of the variant. The
        fixed positions of the template (see job_material) keep their blocks. Each fence, wall and pane gets the state
        that the game gives it from its neighbors after the block replacement (see connect)."""
        out = Template(*t.size)
        prefix = f"{NS}:village/"
        for pos, ((name, props), nbt) in t.blocks.items():
            if nbt is not None and nbt.get("id") == "minecraft:jigsaw" and nbt["pool"].startswith(prefix):
                nbt = dict(nbt, pool=self.id(nbt["pool"][len(prefix):]))
            out.blocks[pos] = ((name, props) if pos in t.fixed else self.replace(name, props), nbt)
        return connect(out)


# The variants of the village, with their biomes. The tag of the biomes of the village has the biomes of all the
# variants. In a biome of the tag that no other variant has, the village uses the base variant.
BASE = Variant("taiga", ["minecraft:taiga", "minecraft:snowy_taiga", "minecraft:snowy_plains", "minecraft:windswept_hills",
                        "minecraft:windswept_forest", "minecraft:windswept_gravelly_hills", "minecraft:grove",
                        "minecraft:snowy_slopes"], {})
VARIANTS = (
    BASE,
    Variant("plains", ["minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow",
                       "minecraft:cherry_grove", "minecraft:forest"],
            wood("spruce", "oak")),
    Variant("birch", ["minecraft:birch_forest"], wood("spruce", "birch")),
    Variant("savanna", ["minecraft:savanna"], wood("spruce", "acacia")),
    Variant("desert", ["minecraft:desert"], DESERT),
    Variant("swamp", ["minecraft:swamp", "minecraft:mangrove_swamp"], SWAMP),
)

# The cave village: the cave pieces, in all the biomes and the cultures (see CAVE_PIECES).
CAVE = Variant("cave", [], {}, cave=True)

LOG_UP = {"axis": "y"}


def element(variant, piece, projection, processors):
    return {
        "element_type": "minecraft:single_pool_element",
        "location": variant.id(piece),
        "projection": projection,
        "processors": variant.id(processors),
    }


def pool(elements, fallback="minecraft:empty"):
    return {"fallback": fallback, "elements": [{"weight": weight, "element": e} for weight, e in elements]}


def pools(v):
    """The template pools of a variant, by name."""
    if v.cave:
        return cave_pools(v)

    def house(piece):
        return element(v, piece, "rigid", "foundation")

    def street(piece):
        return element(v, piece, "terrain_matching", "street")

    houses = MARITIME_HOUSES if v.maritime else STYLE_HOUSES.get(v.culture, HOUSES)

    return {
        "plaza": pool([(1, house("plaza"))]),
        "houses": pool([(weight, house(piece)) for weight, piece in houses]
                       + [(1, {"element_type": "minecraft:empty_pool_element"})]),
        "homes": pool([(1, house("house_cottage"))]),
        "bank": pool([(1, house("bank"))]),
        "jobs": pool([(1, house(f"job_{job}")) for job in JOBS]),
        **{f"{kind}_step{step}": pool([(1, house(name)) for name in v.pieces
                                       if name.endswith(f"_step{step}") and name.startswith("job_") == (kind == "jobs")])
           for kind in ("jobs", "homes") for step in HOME_STEPS},
        "market": pool([(1, house("market"))]),
        "cliff_houses": pool([(1, house(name)) for name in CLIFF_PIECES[None]]),
        "fields": pool([(1, house(f"field_{size}")) for size in FIELDS]),
        "mills": pool([(1, house("mill"))] + [(MILL_FORM_WEIGHT, house(f"mill_{form}")) for form in MILL_FORMS]),
        "streets_first": pool([(1, street("street"))], v.id("street_ends")),
        "streets_bank": pool([(1, street("street_bank"))], v.id("street_ends")),
        "street_ends": pool([(1, street("street_end"))]),
        "streets_next": pool([(2, street("street_next")), (1, street("street_cross"))]
                             + ([(1, street("street_short"))] if "street_short" in v.pieces else []),
                             v.id("street_ends")),
        "streets_side": pool([(1, street("street_side"))], v.id("street_ends")),
    }


def cave_pools(v):
    """The template pools of the cave village, by name: the pools of a variant, with the cave pieces. All the pieces
    are rigid, with the processor list rock (see ROCK_SHELL). The pools of the land (fields, mills) are empty: a cave
    village has no land outside a palisade. The pool cliff_houses is empty: the rooms of a cave village are carved
    rooms. The pool tunnels has the segments of the tunnel of the entrance, and the
    pool gates the entrance gate. The seal of a free plot is a piece of the structure (CaveSealPiece), with no
    template."""
    def piece(name):
        return element(v, name, "rigid", "rock")

    return {
        "plaza": pool([(1, piece("plaza"))]),
        "houses": pool([(weight, piece(name)) for weight, name in HOUSES]
                       + [(1, {"element_type": "minecraft:empty_pool_element"})]),
        "homes": pool([(1, piece("house_cottage"))]),
        "bank": pool([(1, piece("bank"))]),
        "jobs": pool([(1, piece(f"job_{job}")) for job in JOBS]),
        **{f"{kind}_step{step}": pool([]) for kind in ("jobs", "homes") for step in HOME_STEPS},
        "market": pool([(1, piece("market"))]),
        "cliff_houses": pool([]),
        "fields": pool([]),
        "mills": pool([]),
        "streets_first": pool([(1, piece("street"))], v.id("street_ends")),
        "streets_bank": pool([(1, piece("street_bank"))], v.id("street_ends")),
        "street_ends": pool([(1, piece("street_end"))]),
        "streets_next": pool([(2, piece("street_next")), (1, piece("street_cross"))], v.id("street_ends")),
        "streets_side": pool([(1, piece("street_side"))], v.id("street_ends")),
        "tunnels": pool([(1, piece("tunnel"))], v.id("street_ends")),
        "gates": pool([(1, piece("gate"))]),
    }


def processor_lists(v):
    """The processor lists of a variant, by name: the foundation of the buildings, and the streets. The cave village
    has the list rock: the shell of the cave pieces (see ROCK_SHELL)."""
    if v.cave:
        return {"rock": {"processors": [{
            "processor_type": f"{NS}:rock_shell",
            "rock": {"Name": CAVE_ROCK},
            "deep_rock": {"Name": CAVE_DEEP_ROCK},
            "deep_below": 0,
            "replacements": [{"input": rock, "output": {"Name": dressed}} for rock, dressed in DRESSED_ROCK.items()],
        }]}}
    planks = v.state("minecraft:spruce_planks")
    street_rules = [{
        "input_predicate": {"predicate_type": "minecraft:block_match", "block": path},
        "location_predicate": {"predicate_type": "minecraft:block_match", "block": "minecraft:water"},
        "output_state": planks,
    } for path in ("minecraft:dirt_path", "minecraft:gravel", "minecraft:coarse_dirt")]
    weathered = [{
        "processor_type": f"{NS}:optional_replace",
        "replacements": [{"input": block, "output": out} for block, out in WEATHERED.items()],
    }] if v.maritime else []
    return {
        "foundation": {"processors": weathered + [{
            "processor_type": f"{NS}:foundation",
            "block": v.state("minecraft:cobblestone"),
            "max_depth": 32,
            "stilt": v.state("minecraft:spruce_log", LOG_UP),
        }]},
        "street": {"processors": [
            {"processor_type": "minecraft:gravity", "heightmap": "WORLD_SURFACE_WG", "offset": -1},
            {"processor_type": "minecraft:rule", "rules": street_rules},
        ]},
    }


# The stairs of the streets and of the paths on a slope, for each style: the stone of the culture. The maritime
# villages have the stone bricks of their quays. The desert and the swamp change the stone (see DESERT and SWAMP).
STREET_STAIRS = {"valeholm": "minecraft:mossy_cobblestone_stairs", "sunreach": "minecraft:sandstone_stairs"}


def street_stairs(v):
    """The stair block of the streets of a variant."""
    if v.maritime:
        return v.state("minecraft:stone_brick_stairs")
    return v.state(STREET_STAIRS.get(v.culture, "minecraft:cobblestone_stairs"))


def village_settings(v):
    """The settings of the village that change with the variant: the start pool, the wall and the homes. The stone
    column of the palisade has the stone of the culture (see STONE_COLUMNS)."""
    column, point, base = STONE_COLUMNS.get(v.culture, STONE_COLUMNS[None])
    return {
        "start_pool": v.id("plaza"),
        "wall": {
            "margin": 4,
            "tower_spacing": 40,
            "tower": v.id("tower"),
            "gate": v.id("gate"),
            "processors": v.id("foundation"),
            "palisade": {
                "log": v.state("minecraft:spruce_log", LOG_UP),
                "base": v.state("minecraft:cobblestone"),
                "point": v.state("minecraft:spruce_fence"),
                "foundation": v.state("minecraft:cobblestone"),
            },
            "pier": {
                "deck": v.state("minecraft:spruce_planks"),
                "post": v.state("minecraft:spruce_log", LOG_UP),
                "rail": v.state("minecraft:spruce_fence"),
                "stairs": v.state("minecraft:spruce_stairs",
                                  {"facing": "north", "half": "bottom", "shape": "straight", "waterlogged": "false"}),
            },
            "street_stairs": street_stairs(v),
            "stone": {
                "tower": v.id("stone/tower"),
                "gate": v.id("stone/gate"),
                "palisade": {
                    "log": v.state(column),
                    "base": v.state(base),
                    "point": v.state(point),
                    "foundation": v.state("minecraft:cobblestone"),
                },
            },
        },
        "homes": v.id("homes"),
    }


def all_variants():
    """The variants of all the cultures, then the variants of the styles of the cultures, then the maritime
    variants."""
    return (list(VARIANTS) + [v.of(culture) for culture in STYLES for v in VARIANTS]
            + [v.at_sea() for v in VARIANTS])


def cave_variant(base):
    """The variant of the cave village: the cave pieces in all the biomes. A cave site selects it (see CaveVillage).
    The wall of the variant has the cave gate and no stone wall. The cave village has no palisade and no tower: the
    other settings of the wall are the settings of the base variant."""
    wall = {key: value for key, value in base["wall"].items() if key != "stone"}
    return {"biomes": [], "start_pool": CAVE.id("plaza"), "wall": {**wall, "gate": CAVE.id("gate")},
            "homes": CAVE.id("homes"), "cave": True}


def structure():
    """The village structure: the base variant, then the list of the other variants with their biomes. A variant of
    the style of a culture has the culture. The base variant of a style has no biome: it is the variant of the culture
    in the biomes of no other variant of the culture. The maritime variants are for a site on the coast. The last
    variant is the cave village (see cave_variant)."""
    base = village_settings(BASE)
    variants = []
    for v in all_variants():
        if v.base and not v.culture and not v.maritime:
            continue
        settings = village_settings(v)
        entry = {"biomes": [] if v.base else v.biomes, "start_pool": settings["start_pool"],
                 "wall": settings["wall"], "homes": settings["homes"]}
        if v.culture:
            entry["culture"] = v.culture
        if v.maritime:
            entry["maritime"] = True
        variants.append(entry)
    variants.append(cave_variant(base))
    return {
        "type": f"{NS}:fortified_village",
        "biomes": f"#{NS}:has_village",
        "step": "surface_structures",
        "spawn_overrides": {},
        "terrain_adaptation": "beard_thin",
        "start_pool": base["start_pool"],
        "max_distance_from_center": 110,
        "wall": base["wall"],
        "homes": base["homes"],
        "variants": variants,
    }


@functools.cache
def imported_files():
    """The files on the disk that this script does not write: the building files with another source than this script
    (the buildings that scripts/buildings.py imports), and their templates."""
    paths = set()
    for folder, _dirs, names in os.walk(BUILDINGS):
        for name in names:
            path = os.path.join(folder, name)
            with open(path, encoding="utf-8") as file:
                meta = json.load(file)
            if meta["source"] != SOURCE:
                paths.add(path)
                for template in [meta["structure"], *meta.get("variants", {}).values()]:
                    paths.add(os.path.join(DATA, "structure", *template.split(":", 1)[1].split("/")) + ".nbt")
    return paths


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as out:
        out.write(json.dumps(data, indent=2) + "\n")
    print("wrote", os.path.normpath(path))


# ---------------------------------------------------------------- building files

# The metadata files of the buildings (docs/design.md, "Building files"): one JSON file for each building piece of each
# style, in data/folkhold_world/folkhold/buildings/. The file points to the template of the base variant and to the
# templates of the other biome variants. The village plan of the version CATALOGUE reads these files.
BUILDINGS = os.path.join(DATA, "folkhold", "buildings")
# The pools of the buildings on the plots. The other pools have the streets, the plaza and the wall.
BUILDING_POOLS = ("houses", "homes", "bank", "jobs", "jobs_step2", "jobs_step3", "homes_step2", "homes_step3", "market",
                  "cliff_houses", "fields", "mills")
BUILDING_SIGN = f"{BLOCKS}:building_sign_"
# The kind of the building sign of a home.
HOME_SIGN = "house"
AUTHOR = "nicolas-goyon"
SOURCE = "tools/structures/village.py"
LICENSE = "CC-BY-4.0"
# The style of a variant in the building files: the culture of the style, "maritime", or "base".
BASE_STYLE = "base"


def style_of(v):
    if v.maritime:
        return "maritime"
    return v.culture or BASE_STYLE


def building_type(name, t):
    """The type of a building piece: "job_post" for a piece with a job sign, else the kind of its building sign, else
    "home". The sign kind "house" gives "home". A field, a mill, the bank and the market have their own type."""
    if name.startswith("field_"):
        return "field"
    if name == "mill":
        return "mill"
    if name in ("bank", "market"):
        return name
    names = {block_name for (block_name, _props), _nbt in t.blocks.values()}
    if JOB_SIGN in names:
        return "job_post"
    kinds = sorted(block_name[len(BUILDING_SIGN):] for block_name in names if block_name.startswith(BUILDING_SIGN))
    if kinds and kinds[0] != HOME_SIGN:
        return kinds[0]
    return "home"


def sign_anchor(x, y, z, props, form):
    """The sign anchor of a building file: the position, the facing, the form (job or building), for a sign that is
    not on a post the mount (the form of the frame), and the size of a sign with a size property."""
    props = dict(props)
    anchor = {"pos": [x, y, z], "facing": props["facing"], "form": form}
    if props.get("form", "post") != "post":
        anchor["mount"] = props["form"]
    if "size" in props:
        anchor["size"] = props["size"]
    return anchor


def markers(t):
    """The entrance, the job sign (the lowest one) and the building sign of a template, and its counts of beds and work
    blocks."""
    entrance, sign, job = None, None, None
    work = 0
    for (x, y, z), ((name, props), nbt) in sorted(t.blocks.items()):
        if nbt is not None and nbt.get("id") == "minecraft:jigsaw" and nbt.get("name") == HOUSE_FRONT:
            entrance = {"pos": [x, y, z], "side": dict(props)["orientation"].split("_")[0]}
        elif name == JOB_SIGN and (job is None or y < sign["pos"][1]):
            sign = sign_anchor(x, y, z, props, "job")
            job = nbt["job"] if ":" in nbt["job"] else f"{NS}:{nbt['job']}"
        elif name.startswith(BUILDING_SIGN) and sign is None:
            sign = sign_anchor(x, y, z, props, "building")
        if name in REACH_WORK_BLOCKS:
            work += 1
    return entrance, sign, job, work


PALETTES = os.path.join(DATA, "folkhold", "palettes")
# The palette rule set of the village pieces: the block swaps of the biome variants (see Variant), as data. The
# processor folkhold_world:palette applies it to a building file with no template for the biome variant.
VILLAGE_PALETTE = f"{NS}:village"


def palette_file():
    """The palette rule set of the biome variants: for each variant, the new block of each block. A pair (name, ())
    of the variant gives {"block": name, "properties": "drop"}: the new block gets its default state."""
    variants = {}
    for v in VARIANTS:
        if v.base:
            continue
        swaps = {}
        for old, new in sorted(v.blocks.items()):
            swaps[old] = {"block": new[0], "properties": "drop"} if isinstance(new, tuple) else new
        variants[v.name] = swaps
    return {"variants": variants}


def building_files():
    """The metadata of the building pieces of each style, by path of the file. The base biome variant of each style
    gives the pieces, the pools and the weights. Each other biome variant of the style gives a template id."""
    files = {}
    styles = [v for v in all_variants() if v.base]
    for v in styles:
        memberships = {}
        for pool_name, data in pools(v).items():
            if pool_name not in BUILDING_POOLS:
                continue
            for entry in data["elements"]:
                location = entry["element"].get("location")
                if location:
                    piece = location.rsplit("/", 1)[1]
                    memberships.setdefault(piece, {})[pool_name] = entry["weight"]
        others = [o for o in all_variants() if not o.base and o.culture == v.culture and o.maritime == v.maritime]
        for name, pool_weights in sorted(memberships.items()):
            raw = v.pieces[name]()
            source = raw if name in STEP_NAMES else wall_beds(raw)
            t = v.apply(source)
            street_blades(t, street_layer(t), v.culture, step_family(v, name))
            sized(t, street_layer(t))
            entrance, sign, job, work = markers(t)
            step = 1
            if "_step" in name:
                step = int(name.rsplit("_step", 1)[1])
            kind = building_type(name, t)
            meta = {
                "type": kind,
            }
            if job:
                meta["job"] = job
            meta["tier"] = step
            steps = {str(s): v.id(f"{name}_step{s}") for s in HOME_STEPS if f"{name}_step{s}" in memberships}
            if steps:
                meta["steps"] = steps
            meta.update({
                "styles": [style_of(v)],
                "structure": v.id(name),
                "variants": {o.name: o.id(name) for o in others},
                "footprint": [t.size[0], t.size[2]],
                "height": t.size[1],
            })
            if entrance:
                meta["entrance"] = entrance
                meta["ground_y"] = entrance["pos"][1]
            meta["palette"] = VILLAGE_PALETTE
            keep = sorted(source.fixed)
            if keep:
                meta["palette_keep"] = [list(pos) for pos in keep]
            meta["foundation"] = "fill"
            # The beds of a garrison building (the type GARRISON_TYPE) are the beds of the garrison, not home beds
            # (VillageBeds.isGarrison).
            beds = 0 if kind == GARRISON_TYPE else bed_count(t)
            meta["markers"] = {**({"sign": sign} if sign else {}), "beds": beds, "work_blocks": work}
            replaced = style_of(v) == BASE_STYLE and name in CATALOGUE_REPLACES
            meta["pools"] = {pool_name: 0 for pool_name in pool_weights} if replaced else {
                **pool_weights, **CATALOGUE_WEIGHTS.get((style_of(v), name), {})}
            meta.update({"author": AUTHOR, "source": SOURCE, "license": LICENSE})
            files[os.path.join(BUILDINGS, *v.path(name).split("/")) + ".json"] = meta
    return files


# ---------------------------------------------------------------- catalogue buildings

# The buildings of the catalogue (docs/research/buildings-catalogue.md): one building type for each job or village
# building, in its own form, with variants. The script writes the template of each biome variant (see VARIANTS) to
# structure/catalogue/<culture>/<type>/[<variant>/]<name>.nbt and its metadata file to
# folkhold/buildings/catalogue/<culture>/<type>/<name>.json (see catalogue_files). The village plan of the version
# CATALOGUE takes them from the pools of their metadata. The template pools do not have them: a world of an earlier
# plan version does not get them.
CATALOGUE_FOLDER = "catalogue"
# The culture folder of the buildings of the base style (the timber frame houses of all the cultures). A building of the
# style of a culture is in the folder of this culture.
BASE_CULTURE = "ashmark"
ROOF_TILES = ("minecraft:deepslate_tile_stairs", "minecraft:deepslate_tile_slab", "minecraft:deepslate_tiles")
ROOF_DARK = ("minecraft:dark_oak_stairs", "minecraft:dark_oak_slab", "minecraft:dark_oak_planks")
LIT_CAMPFIRE = ("minecraft:campfire", {"facing": "north", "lit": "true", "signal_fire": "false",
                                       "waterlogged": "false"})
HANGING_LANTERN = ("minecraft:lantern", {"hanging": "true", "waterlogged": "false"})
STRIPPED = "minecraft:stripped_spruce_log"
SPRUCE_LOG = "minecraft:spruce_log"


@dataclasses.dataclass(frozen=True)
class CataloguePiece:
    """A building of the catalogue.

    - kind: the folder of the type (forge, mill, herbalist, stables).
    - build: the function that returns the template.
    - pools: the pools of the village plan and the weights (see BuildingPools). A weight of 0 keeps the building out
      of the plan: the debug grid shows it. The larger plot classes of the catalogue use it until the plan has plots
      for them.
    - styles: the styles of the villages of the building.
    - culture: the culture folder of the files.
    - type: the building type, or None for the type that the signs of the template give (see building_type).
    - only: the culture of the villages of the building, or None for all the cultures with its styles. A building with a
      culture is in the plan from the plan version FISHING_PORTS.
    - replaces: the path of the building that this building takes the place of in the villages of its culture, or None.
    - tier: the tier of the piece. first: the name of the piece of tier 1, for a piece of tier 2 or 3 (see
      storeys.add_tiers).
    - cellar_of: the name of the home with no cellar, for a home with a cellar (see cellars.add_cellars).
    """
    kind: str
    build: Callable
    pools: dict
    styles: tuple = (BASE_STYLE,)
    culture: str = BASE_CULTURE
    type: str | None = None
    only: str | None = None
    replaces: str | None = None
    tier: int = 1
    first: str | None = None
    cellar_of: str | None = None


# The catalogue buildings by name (see CataloguePiece).
CATALOGUE = {}
# The pieces of the base style that a catalogue building replaces: their metadata files keep the pools with a weight
# of 0. The template pools keep them for the worlds of an earlier plan version.
CATALOGUE_REPLACES = set()
# The weights of the plain homes of a style in the building files: the homes of the catalogue have the larger share. The
# template pools keep the weights of STYLE_HOUSES for the worlds of an earlier plan version.
CATALOGUE_WEIGHTS = {
    **{(style, name): {"houses": 1} for style, name in (
        ("sunreach", "house_cottage"), ("sunreach", "house_cottage_courtyard"), ("valeholm", "house_cottage"),
        ("valeholm", "house_cottage_side"), (BASE_STYLE, "house_cottage"), (BASE_STYLE, "house_storehouse"))}}


def catalogue_path(piece, name, variant=None):
    """The path of the template of a catalogue building for a biome variant, with no namespace."""
    parts = [CATALOGUE_FOLDER, piece.culture, piece.kind]
    if variant is not None and not variant.base:
        parts.append(variant.name)
    return "/".join(parts + [name])


def open_ground(w, h, d, ground=GRASS):
    """A template of a catalogue building: air from the layer 1 up, and the ground block at the layer 0."""
    t = Template(w, h, d)
    t.fill(0, 1, 0, w - 1, h - 1, d - 1, "minecraft:air")
    for x in range(w):
        for z in range(d):
            t.set(x, 0, z, *ground)
    return t


def stone_mix(rng, moss=0.15):
    """A block of a stone wall: stone bricks with some mossy stone bricks."""
    return "minecraft:mossy_stone_bricks" if rng.random() < moss else "minecraft:stone_bricks"


def rubble(rng, moss=0.25):
    """A block of a rubble base: cobblestone with some mossy cobblestone."""
    return "minecraft:mossy_cobblestone" if rng.random() < moss else "minecraft:cobblestone"


def log_post(t, x, z, y0, y1, name=STRIPPED):
    for y in range(y0, y1 + 1):
        t.set(x, y, z, name, LOG_Y)


def log_beam(t, x0, z0, x1, z1, y, name=STRIPPED):
    """A horizontal log from (x0, z0) to (x1, z1): along x or along z."""
    axis = "x" if z0 == z1 else "z"
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for z in range(min(z0, z1), max(z0, z1) + 1):
            t.set(x, y, z, name, {"axis": axis})


def slab(name, half="bottom"):
    return name, {"type": half, "waterlogged": "false"}


def gable_roof(t, x0, x1, z0, z1, y, roof=ROOF_DARK, rise=1, along="z", hollow_ridge=False):
    """A gable roof over the box x0..x1 (across) and z0..z1 (along the ridge), with its eaves at the layer y.

    The roof goes up by rise blocks for each block to the ridge: a full block of the roof fills each layer under a
    stair. An odd width has a ridge of slabs (rise 1) or of full blocks with a slab on them (rise 2). With along "x",
    x and z change roles: the ridge goes along x. With hollow_ridge, the top ring has no full blocks under it: a
    builder on a scaffolding under the ridge reaches it. Returns the layer of the top of the ridge."""
    stair, half_slab, full = roof

    def put(a, yy, b, name, props=None):
        if along == "z":
            t.set(a, yy, b, name, props)
        else:
            t.set(b, yy, a, name, props)

    low_side, high_side = ("east", "west") if along == "z" else ("south", "north")
    left, right, ring = x0, x1, 0
    top = y
    while left <= right:
        level = y + ring * rise
        under = range(1, rise) if ring and not (hollow_ridge and right - left <= 1) else range(0)
        for b in range(z0, z1 + 1):
            for k in under:
                put(left, level - k, b, full)
                put(right, level - k, b, full)
            if left == right:
                put(left, level, b, *slab(half_slab))
            else:
                put(left, level, b, stair, stairs(low_side))
                put(right, level, b, stair, stairs(high_side))
        top = level
        left, right, ring = left + 1, right - 1, ring + 1
    return top


def gable_wall(t, x0, x1, z, y, rise, block, along="z", hollow_ridge=False):
    """The wall under a gable roof (see gable_roof, with the same x0, x1, y, rise and hollow_ridge) at the row z: each
    free position of the columns x0 + 1 to x1 - 1 from the layer y + 1 up to the roof. block is a name or a function of
    the position that returns (name, properties)."""
    top_ring = (x1 - x0) // 2
    for a in range(x0 + 1, x1):
        ring = min(a - x0, x1 - a)
        under = 0 if hollow_ridge and ring == top_ring else rise - 1
        for level in range(y + 1, y + ring * rise - under):
            pos = (a, level, z) if along == "z" else (z, level, a)
            if t.get(*pos) in (None, "minecraft:air"):
                t.set(*pos, *(block(pos) if callable(block) else (block, None)))


def chimney(t, rng, x0, z0, x1, z1, y0, top, cap=True):
    """A stone chimney of the box x0..x1, z0..z1 from the layer y0 to the layer top, with a lit campfire on it: the
    smoke of the forge. The lower part is rubble and the upper part is stone bricks. A cap of slabs goes around the
    campfire."""
    for y in range(y0, top + 1):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                t.set(x, y, z, rubble(rng) if y < y0 + 3 else stone_mix(rng, 0.1))
    fx, fz = x0 + (x1 - x0) // 2, z0 + (z1 - z0) // 2
    t.set(fx, top + 1, fz, *LIT_CAMPFIRE)
    if cap:
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if (x, z) != (fx, fz):
                    t.set(x, top + 1, z, "minecraft:stone_brick_wall")


def bed_at(t, x, y, z_foot, color, facing):
    """A bed on any layer: the foot at (x, y, z_foot) and the head 1 block in the direction of facing."""
    dx, dz = SIDES[facing]
    t.set(x, y, z_foot, f"minecraft:{color}_bed", {"facing": facing, "part": "foot", "occupied": "false"})
    t.set(x + dx, y, z_foot + dz, f"minecraft:{color}_bed", {"facing": facing, "part": "head", "occupied": "false"})


# A spawn place is in a building when a block of the template is at most this number of layers above its head.
CEILING = 4


def covered(t, x, y, z):
    """True if a block of the template is above the position, at most CEILING layers above the head: a room, a porch
    or a lean-to. The positions under the sails of a mill are not covered."""
    return any(state_at(t, x, top, z)[0] != "minecraft:air" for top in range(y + 2, min(y + 2 + CEILING, t.size[1])))


def catalogue_dark_places(t):
    """The spawn places in a building (see covered) with a block light of 0 and a free block above them: the place of
    a monster of 2 blocks (see spawn_places)."""
    light = block_light(t)
    return [p for p in spawn_places(t) if light.get(p, 0) < 1 and covered(t, *p)
            and collision(*state_at(t, p[0], p[1] + 1, p[2])) == ()]


def catalogue_template(piece, variant):
    """The template of a catalogue building for a biome variant, with the beds against the walls."""
    if piece.cellar_of:
        return cellars.under(catalogue_template(CATALOGUE[piece.cellar_of], variant), variant.apply(piece.build()))
    name = next(name for name, other in CATALOGUE.items() if other is piece)
    family = [other for key, other in CATALOGUE.items()
              if other is not piece and (piece.first or name) in (key, other.first)]
    return framed(variant.apply(catalogue_raw(piece)), piece.culture,
                  others=[variant.apply(catalogue_raw(other)) for other in family])


def catalogue_raw(piece):
    """The blocks of a catalogue building before the changes of the biome variant. The pieces of the tiers 2 and 3 have
    the beds of tier 1 at their places."""
    return wall_beds(piece.build()) if piece.tier == 1 else piece.build()


# The plants that need the block below them, as the bushes of the game (BlockKinds of the world mod).
BUSHES = ("_tulip", "_sapling", "_mushroom", "fern", "short_grass", "dandelion", "poppy", "cornflower", "allium",
          "azure_bluet", "oxeye_daisy", "lily_of_the_valley", "blue_orchid", "torchflower", "sweet_berry_bush")
# The blocks that need the block above them (tag folkhold_world:construction/support_above).
HANGING_PLANTS = ("minecraft:hanging_roots", "minecraft:spore_blossom", "minecraft:cave_vines",
                  "minecraft:weeping_vines")


def support_of(name, props):
    """The (dx, dy, dz) of the block that holds an attached block, as BlockKinds of the world mod, or None."""
    if name in ("minecraft:lantern", "minecraft:soul_lantern"):
        return (0, 1, 0) if props.get("hanging") == "true" else (0, -1, 0)
    if name.endswith("wall_torch"):
        dx, dz = SIDES[TOWARD[props["facing"]]]
        return dx, 0, dz
    if name in HANGING_PLANTS:
        return 0, 1, 0
    if (name in ("minecraft:torch", "minecraft:grindstone") or name.endswith("_carpet")
            or any(name.endswith(bush) for bush in BUSHES)):
        return 0, -1, 0
    if (name.endswith("_door") and props.get("half") == "lower") or (name.endswith("_bed")
                                                                       and props.get("part") == "foot"):
        return 0, -1, 0
    return None


def unsupported(t):
    """The attached blocks of a template with air or no block on the side of their support: the builders get the
    warning NO_SUPPORT for them."""
    missing = []
    for (x, y, z), ((name, props), _) in sorted(t.blocks.items()):
        side = support_of(name, dict(props))
        if side is None:
            continue
        holder = state_at(t, x + side[0], y + side[1], z + side[2])[0]
        if holder in ("minecraft:air", "minecraft:cave_air"):
            missing.append(f"{name} {x} {y} {z}")
    return missing


def open_water(t):
    """The water blocks of a template that flow out: a source or a waterlogged block with air next to it or below it."""
    flows = []
    for (x, y, z), ((name, props), _) in sorted(t.blocks.items()):
        props = dict(props)
        if props.get("waterlogged") != "true" and not (name == "minecraft:water" and props.get("level", "0") == "0"):
            continue
        if any((x + dx, y + dy, z + dz) in t.blocks and t.get(x + dx, y + dy, z + dz) in ("minecraft:air", None)
               for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, -1, 0))):
            flows.append(f"{name} {x} {y} {z}")
    return flows


def growing_vines(t):
    """The hanging vines of a template that grow: a vine of the last age does not grow."""
    return [f"{name} {x} {y} {z}" for (x, y, z), ((name, props), _) in sorted(t.blocks.items())
            if name in ("minecraft:weeping_vines", "minecraft:twisting_vines", "minecraft:cave_vines")
            and dict(props).get("age") != "25"]


def check_catalogue_piece(name, t):
    """The checks of a catalogue building: the bed heads and the beds against the walls, the reach of the work blocks
    and the beds, no dark place in the building, a support for each attached block, no water that flows out and no
    vine that grows. The entrance and the 2
    positions next to it on the street row stay free on 2 layers: the plot can put the front of the building 1 block
    to a side of the connector. Each problem stops the script."""
    check_bed_heads(t, name)
    check_bed_walls(t, name)
    missing = unreachable(t)
    if missing:
        raise SystemExit(f"{name}: a walk from the street does not reach {missing}")
    dark = catalogue_dark_places(t)
    if dark:
        raise SystemExit(f"{name}: dark places under the roof {dark}")
    loose = unsupported(t)
    if loose:
        raise SystemExit(f"{name}: blocks with no support {loose}")
    flows = open_water(t)
    if flows:
        raise SystemExit(f"{name}: water that flows out {flows}")
    vines = growing_vines(t)
    if vines:
        raise SystemExit(f"{name}: vines that grow {vines}")
    entrance, _, _, _ = markers(t)
    if entrance:
        x, y, z = entrance["pos"]
        blocked = [(x + dx, y + dy, z) for dx in (-1, 0, 1) for dy in (0, 1) if not reach_free(t, (x + dx, y + dy, z))]
        if blocked:
            raise SystemExit(f"{name}: blocks next to the entrance on the street row {blocked}")


def write_catalogue_piece(name):
    """Writes the template of a catalogue building for each biome variant. Returns the paths of the files."""
    piece = CATALOGUE[name]
    imported = imported_files()
    paths = []
    for v in VARIANTS:
        t = catalogue_template(piece, v)
        check_catalogue_piece(catalogue_path(piece, name, v), t)
        check_sign_space(t, catalogue_path(piece, name, v))
        path = os.path.join(DATA, "structure", *catalogue_path(piece, name, v).split("/")) + ".nbt"
        os.makedirs(os.path.dirname(path), exist_ok=True)
        if path not in imported:
            t.write(path)
            paths.append(path)
    return paths


def write_catalogue():
    """Writes the template of each catalogue building for each biome variant of the base style. The files of an
    imported building stay as they are (see imported_files)."""
    for paths in in_parallel(write_catalogue_piece, list(CATALOGUE)):
        for path in paths:
            print("wrote", os.path.normpath(path))


def catalogue_files():
    """The metadata of the catalogue buildings, by path of the file (see building_files)."""
    files = {}
    for name, piece in CATALOGUE.items():
        t = catalogue_template(piece, BASE)
        entrance, sign, job, work = markers(t)
        meta = {"type": piece.type or building_type(name, t)}
        steps = {str(other.tier): f"{NS}:{catalogue_path(other, key)}" for key, other in CATALOGUE.items()
                 if other.first == name}
        cellar = next((f"{NS}:{catalogue_path(other, key)}" for key, other in CATALOGUE.items()
                       if other.cellar_of == name), None)
        if job:
            meta["job"] = job
        meta.update({
            "tier": piece.tier,
            **({"steps": steps} if steps else {}),
            **({"cellar": cellar} if cellar else {}),
            "styles": list(piece.styles),
            **({"culture": piece.only} if piece.only else {}),
            **({"replaces": f"{NS}:{piece.replaces}"} if piece.replaces else {}),
            "structure": f"{NS}:{catalogue_path(piece, name)}",
            "variants": {v.name: f"{NS}:{catalogue_path(piece, name, v)}" for v in VARIANTS if not v.base},
            "footprint": [t.size[0], t.size[2]],
            "height": t.size[1],
        })
        if entrance:
            meta["entrance"] = entrance
            meta["ground_y"] = entrance["pos"][1]
        meta["foundation"] = "fill"
        # The beds of a garrison building are the beds of the garrison, not home beds (VillageBeds.isGarrison).
        beds = 0 if meta["type"] == GARRISON_TYPE else bed_count(t)
        meta["markers"] = {**({"sign": sign} if sign else {}), "beds": beds, "work_blocks": work}
        meta["pools"] = dict(piece.pools)
        meta.update({"author": AUTHOR, "source": SOURCE, "license": LICENSE})
        files[os.path.join(BUILDINGS, *catalogue_path(piece, name).split("/")) + ".json"] = meta
    return files


# The forges (blacksmith, and the village building "forge"): the tall stone chimney with a lit campfire on it (the
# smoke), a slate roof (deepslate tiles: the roof of a building with a fire), a glowing crucible (a lava cauldron)
# and the anvil on the street side. With home, the forge is the house-workshop of the blacksmith: 2 beds and the job
# sign. Else it is the village building, with the building sign and no bed.
FORGE_SIGN = "forge"


def forge_signs(t, x, home, z=0):
    """The job sign (home) or the forge sign at (x, 1, z), facing the street."""
    if home:
        job_sign(t, x, 1, z, *BLACKSMITH)
    else:
        building_sign(t, x, 1, z, FORGE_SIGN)


def lean_to_forge(home=True):
    """Forge A, the lean-to smithy (9 x 9): a timber frame cottage on the east, and the smithy on the west under a
    catslide roof (the west slope of the roof goes down over the smithy). The smithy is open to the street. The
    chimney stands at the back of the smithy, with the hearth fire in its base. The anvil and the quench trough stand
    on the street row."""
    rng = random.Random(1101)
    t = open_ground(9, 13, 9)
    # Floors: stone in the smithy, planks in the cottage.
    for x in range(0, 9):
        for z in range(1, 9):
            if x <= 2:
                t.set(x, 0, z, rubble(rng, 0.2) if x == 0 or z == 8 else "minecraft:stone_bricks")
            else:
                t.set(x, 0, z, rubble(rng) if x in (3, 7) or z in (2, 8) else "minecraft:spruce_planks")
    for x in range(0, 9):
        t.set(x, 0, 0, "minecraft:cobblestone" if x <= 2 else GRASS[0], None if x <= 2 else GRASS[1])
    t.set(4, 0, 0, "minecraft:dirt_path")
    t.set(5, 0, 0, "minecraft:dirt_path")
    t.set(5, 0, 1, "minecraft:dirt_path")
    t.set(4, 0, 1, "minecraft:dirt_path")
    # Cottage walls: x 3..7, z 2..8. Rubble base, white daub, stripped spruce frame.
    for x in range(3, 8):
        for z in range(2, 9):
            if not (x in (3, 7) or z in (2, 8)):
                continue
            corner = x in (3, 7) and z in (2, 8)
            for y in range(1, 5):
                if corner:
                    t.set(x, y, z, STRIPPED, LOG_Y)
                elif y == 4:
                    t.set(x, y, z, STRIPPED, {"axis": "x" if z in (2, 8) else "z"})
                elif y == 1:
                    t.set(x, y, z, rubble(rng))
                else:
                    t.set(x, y, z, "minecraft:calcite")
    log_post(t, 7, 5, 1, 3)
    # Roof: the cottage slopes, and the catslide over the smithy. Profile across x: eave of the smithy at x = 0.
    profile = {0: 2, 1: 3, 2: 4, 3: 5, 4: 6, 6: 6, 7: 5, 8: 4}
    stair, half_slab, full = ROOF_TILES
    for z in range(1, 9):
        for x, y in profile.items():
            t.set(x, y, z, stair, stairs("east" if x < 5 else "west"))
        t.set(5, 7, z, *slab(half_slab))
        t.set(5, 6, z, full) if z in (1, 8) else None
    # Gables of the cottage, front and back: daub with a center post.
    for z in (2, 8):
        for x in (4, 5, 6):
            t.set(x, 5, z, "minecraft:calcite")
        t.set(5, 5, z, STRIPPED, LOG_Y)
        t.set(5, 6, z, STRIPPED, LOG_Y)
    # The wall of the cottage on the smithy side carries the catslide: no gap under the roof.
    for z in range(2, 9):
        t.set(3, 5, z, STRIPPED, {"axis": "z"}) if z in (2, 8) else None
    # Door, windows and shutters of the cottage.
    door(t, 5, 1, 2, "north")
    t.set(5, 3, 2, STRIPPED, {"axis": "x"})
    for x in (4, 6):
        t.set(x, 2, 2, "minecraft:glass_pane")
    for z in (4, 6):
        t.set(7, 2, z, "minecraft:glass_pane")
    t.set(5, 2, 8, "minecraft:glass_pane")
    t.set(4, 3, 1, *wall_torch("north"))
    # Smithy: the low wall of the west side, the posts of the front and the chimney at the back.
    for z in range(2, 7):
        t.set(0, 1, z, rubble(rng))
    log_post(t, 0, 1, 1, 1, SPRUCE_LOG)
    t.set(0, 2, 1, "minecraft:spruce_fence")
    chimney(t, rng, 0, 7, 1, 8, 1, 10)
    # The hearth: a fire in the base of the chimney, under a stone hood.
    t.set(1, 1, 7, *LIT_CAMPFIRE)
    t.set(0, 2, 6, "minecraft:stone_brick_stairs", stairs("north", "top"))
    # Work blocks along the low wall: blast furnace, crucible, smithing table, grindstone, coal chest.
    t.set(0, 1, 6, "minecraft:blast_furnace", {"facing": "east", "lit": "false"})
    t.set(0, 2, 5, "minecraft:air")
    t.set(0, 1, 5, "minecraft:lava_cauldron")
    t.set(0, 1, 4, "minecraft:smithing_table")
    t.set(0, 1, 3, "minecraft:grindstone", {"face": "floor", "facing": "east"})
    t.set(0, 1, 2, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    # Coal and ore store at the back of the smithy.
    t.set(2, 1, 8, "minecraft:coal_block")
    t.set(2, 2, 8, "minecraft:iron_ore")
    t.set(2, 1, 7, *BARREL)
    t.set(2, 1, 5, "minecraft:anvil", {"facing": "north"})
    # Street row: the anvil on a stump, the quench trough, the sign.
    t.set(1, 1, 0, "minecraft:anvil", {"facing": "east"})
    t.set(2, 1, 0, "minecraft:water_cauldron", {"level": "3"})
    t.set(0, 1, 0, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    forge_signs(t, 7, home)
    # Inside the cottage: 2 beds against the back wall, a chest, a lantern under the ridge.
    if home:
        home_beds(t, (4, 6), (6, 6))
    t.set(4, 1, 3, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(6, 1, 3, "minecraft:crafting_table")
    t.set(5, 6, 5, *HANGING_LANTERN)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def yard_forge(home=True):
    """Forge B, the forge hall with an anvil yard (9 x 9): a stone hall at the back with its eaves to the street, and
    an open yard in front of it. The chimney stands in the yard against the hall, with the hearth fire in its base
    and a stone hood. The anvil, the quench trough and the grindstone stand in the yard under a pent roof on posts."""
    rng = random.Random(1102)
    t = open_ground(9, 13, 9)
    stair, half_slab, full = ROOF_TILES
    # The yard: cobblestone with mossy cobblestone, a low stone wall on the east side.
    for x in range(9):
        for z in range(0, 4):
            t.set(x, 0, z, "minecraft:mossy_cobblestone" if (x * 7 + z * 3) % 5 == 0 else "minecraft:cobblestone")
    for z in range(0, 3):
        t.set(8, 1, z, "minecraft:cobblestone_wall")
    t.set(8, 2, 0, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # The hall: x 0..8, z 3..8. Stone ground course, stone brick walls, a beam of stripped spruce at the top.
    for x in range(9):
        for z in range(3, 9):
            edge = x in (0, 8) or z in (3, 8)
            t.set(x, 0, z, rubble(rng) if edge else "minecraft:spruce_planks")
            if not edge:
                continue
            corner = x in (0, 8) and z in (3, 8)
            for y in range(1, 5):
                if corner:
                    t.set(x, y, z, "minecraft:stone_bricks" if y < 4 else STRIPPED, None if y < 4 else LOG_Y)
                elif y == 4:
                    t.set(x, y, z, STRIPPED, {"axis": "x" if z in (3, 8) else "z"})
                elif y == 1:
                    t.set(x, y, z, rubble(rng))
                else:
                    t.set(x, y, z, stone_mix(rng))
    # Roof: ridge along x, eaves over the yard (z = 2) and at the back wall (z = 8).
    gable_roof(t, 2, 8, 0, 8, 4, ROOF_TILES, along="x")
    for x in (0, 8):
        gable_wall(t, 2, 8, x, 4, 1, lambda p: ("minecraft:spruce_planks", None), along="x")
    for x in (0, 8):
        t.set(x, 5, 5, STRIPPED, {"axis": "x"})
        t.set(x, 6, 5, "minecraft:glass_pane")
    # Door and windows of the hall.
    door(t, 6, 1, 3, "north")
    t.set(2, 2, 8, "minecraft:glass_pane")
    t.set(6, 2, 8, "minecraft:glass_pane")
    t.set(0, 2, 6, "minecraft:glass_pane")
    t.set(8, 2, 5, "minecraft:glass_pane")
    t.set(8, 2, 6, "minecraft:glass_pane")
    t.set(4, 2, 3, "minecraft:glass_pane")
    # The chimney in the yard, against the hall: x 1..2, z 2..3. The hearth fire in its base faces the yard.
    chimney(t, rng, 1, 2, 2, 3, 1, 10)
    t.set(1, 1, 2, *LIT_CAMPFIRE)
    t.set(1, 2, 1, "minecraft:stone_brick_stairs", stairs("south", "top"))
    t.set(2, 1, 2, "minecraft:lava_cauldron")
    # The pent roof of the yard on 2 posts: from the chimney to the east wall, over the anvil.
    for x in range(3, 8):
        t.set(x, 4, 1, stair, stairs("south"))
        t.set(x, 4, 2, full)
    for x in (3, 7):
        log_post(t, x, 1, 1, 3, SPRUCE_LOG)
    t.set(5, 3, 1, *HANGING_LANTERN)
    # The yard: anvil, quench trough, grindstone, ore and coal.
    t.set(4, 1, 2, "minecraft:anvil", {"facing": "east"})
    t.set(7, 1, 2, "minecraft:water_cauldron", {"level": "3"})
    # A shelf over the quench trough: a villager does not stand on the trough in the corner of the yard.
    t.set(7, 2, 2, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    t.set(5, 1, 2, "minecraft:grindstone", {"face": "floor", "facing": "east"})
    t.set(0, 1, 1, "minecraft:coal_block")
    t.set(0, 1, 2, "minecraft:coal_block")
    t.set(0, 2, 2, "minecraft:coal_block")
    t.set(0, 1, 0, *BARREL)
    # Inside the hall: blast furnace, smithing table, chest, beds, light.
    t.set(1, 1, 4, "minecraft:blast_furnace", {"facing": "east", "lit": "false"})
    t.set(1, 1, 5, "minecraft:smithing_table")
    t.set(1, 1, 7, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    if home:
        home_beds(t, (5, 6, "south"), (7, 5, "south"))
    t.set(4, 6, 5, *HANGING_LANTERN)
    forge_signs(t, 6, home)
    t.set(5, 3, 2, *wall_torch("north"))
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def tower_forge(home=True):
    """Forge C, the forge house (9 x 9): a stone ground floor with a wide arch to the street (the smithy) and a timber
    upper storey that juts out over the street side, with the beds. The chimney stands outside the east wall. A
    stair along the west wall goes up to the upper storey."""
    rng = random.Random(1103)
    t = open_ground(9, 17, 9)
    stair, half_slab, full = ROOF_TILES
    for x in range(9):
        t.set(x, 0, 0, "minecraft:cobblestone" if x in (2, 3, 4, 5, 6) else GRASS[0],
              None if x in (2, 3, 4, 5, 6) else GRASS[1])
    # Ground floor: x 1..7, z 2..8, stone.
    for x in range(1, 8):
        for z in range(2, 9):
            edge = x in (1, 7) or z in (2, 8)
            t.set(x, 0, z, rubble(rng) if edge else "minecraft:stone_bricks")
            if not edge:
                continue
            for y in range(1, 4):
                t.set(x, y, z, rubble(rng) if y == 1 else stone_mix(rng))
    # The arch of the smithy: x 3..5, y 1..2, with stair corners at y 3.
    for x in (3, 4, 5):
        for y in (1, 2):
            t.set(x, y, 2, "minecraft:air")
    t.set(3, 3, 2, "minecraft:stone_brick_stairs", stairs("east", "top"))
    t.set(5, 3, 2, "minecraft:stone_brick_stairs", stairs("west", "top"))
    t.set(4, 3, 2, "minecraft:air")
    t.set(4, 3, 2, "minecraft:chiseled_stone_bricks")
    # The floor of the upper storey (y = 4) on beams, jutting out 1 block over the front (z = 1).
    for x in range(1, 8):
        for z in range(1, 9):
            t.set(x, 4, z, "minecraft:spruce_planks")
    for x in (1, 3, 5, 7):
        t.set(x, 4, 1, STRIPPED, {"axis": "z"})
    for x in (1, 7):
        t.set(x, 3, 1, "minecraft:spruce_stairs", stairs("south", "top"))
    # The hole of the stair in the upper floor.
    for z in (3, 4, 5):
        t.set(2, 4, z, "minecraft:air")
    # Upper storey: x 1..7, z 1..8, timber frame and daub, y 5..7, beam at y 8.
    for x in range(1, 8):
        for z in range(1, 9):
            if not (x in (1, 7) or z in (1, 8)):
                continue
            corner = x in (1, 7) and z in (1, 8)
            for y in range(5, 9):
                if corner or (y < 8 and x in (1, 7) and z == 4) or (y < 8 and z in (1, 8) and x == 4):
                    t.set(x, y, z, STRIPPED, LOG_Y)
                elif y == 8:
                    t.set(x, y, z, STRIPPED, {"axis": "x" if z in (1, 8) else "z"})
                else:
                    t.set(x, y, z, "minecraft:calcite")
    # Roof: ridge along z, eaves at x = 0 and x = 8, over the front (z = 0) and the back.
    gable_roof(t, 0, 8, 0, 8, 8, ROOF_TILES)
    for z in (1, 8):
        gable_wall(t, 0, 8, z, 8, 1, lambda p: ("minecraft:calcite", None))
        t.set(4, 9, z, STRIPPED, LOG_Y)
        t.set(4, 10, z, STRIPPED, LOG_Y)
    t.set(4, 11, 1, "minecraft:spruce_planks")
    # Windows of the upper storey.
    for x in (2, 6):
        t.set(x, 6, 1, "minecraft:glass_pane")
        t.set(x, 6, 8, "minecraft:glass_pane")
    for z in (3, 6):
        t.set(1, 6, z, "minecraft:glass_pane")
        t.set(7, 6, z, "minecraft:glass_pane")
    t.set(4, 9, 1, "minecraft:glass_pane")
    # The chimney outside the east wall: x 8, z 4..6, with the hearth inside the east wall.
    chimney(t, rng, 8, 4, 8, 6, 1, 13)
    t.set(7, 1, 5, *LIT_CAMPFIRE)
    t.set(7, 2, 5, "minecraft:stone_brick_slab", {"type": "top", "waterlogged": "false"})
    t.set(6, 3, 5, "minecraft:stone_brick_stairs", stairs("east", "top"))
    t.set(6, 3, 4, "minecraft:stone_brick_stairs", stairs("east", "top"))
    t.set(6, 3, 6, "minecraft:stone_brick_stairs", stairs("east", "top"))
    # The stair to the upper storey, along the west wall: from z 3 (y 1) to z 6 (y 4).
    for k, z in enumerate((3, 4, 5, 6)):
        t.set(2, 1 + k, z, "minecraft:spruce_stairs", stairs("south"))
        for y in range(1, 1 + k):
            t.set(2, y, z, "minecraft:spruce_planks")
    # Firewood behind the chimney.
    log_beam(t, 8, 7, 8, 8, 1, SPRUCE_LOG)
    t.set(8, 2, 8, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Ground floor: the smithy.
    t.set(6, 1, 4, "minecraft:blast_furnace", {"facing": "west", "lit": "false"})
    t.set(6, 1, 6, "minecraft:lava_cauldron")
    t.set(5, 1, 7, "minecraft:smithing_table")
    t.set(4, 1, 7, "minecraft:grindstone", {"face": "floor", "facing": "north"})
    t.set(3, 1, 7, *BARREL)
    t.set(4, 1, 5, "minecraft:anvil", {"facing": "north"})
    t.set(4, 3, 4, *HANGING_LANTERN)
    # The street row: the anvil, the quench trough and the sign.
    t.set(2, 1, 1, "minecraft:anvil", {"facing": "east"})
    t.set(6, 1, 1, "minecraft:water_cauldron", {"level": "3"})
    forge_signs(t, 7, home, 0)
    # Upper storey: beds, chest, light.
    if home:
        bed_at(t, 6, 5, 6, HOME_BED_COLOR, "south")
        bed_at(t, 4, 5, 6, HOME_BED_COLOR, "south")
    t.set(6, 5, 2, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    # A tie beam across the upper storey holds the lantern.
    log_beam(t, 2, 5, 6, 5, 8)
    t.set(4, 7, 5, *HANGING_LANTERN)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


# ---------------------------------------------------------------- village buildings of the catalogue: helpers

# The materials and the helpers of the church, the tavern and the market hall (see CATALOGUE). The base culture uses
# stone bricks for the walls of a church, a rubble plinth, a slate roof (deepslate tiles) and spruce timber.
STONE_ROOF = ("minecraft:stone_brick_stairs", "minecraft:stone_brick_slab", "minecraft:stone_bricks")
DARK_LOG = "minecraft:stripped_dark_oak_log"
STAINED = ("minecraft:light_blue_stained_glass_pane", "minecraft:yellow_stained_glass_pane")


def put(t, x, y, z, state):
    """Sets a block from a name or a pair (name, properties)."""
    if isinstance(state, tuple):
        t.set(x, y, z, *state)
    else:
        t.set(x, y, z, state)


def fill_box(t, x0, y0, z0, x1, y1, z1, block):
    """Fills a box. block is a state (see put) or a function of the position that returns a state."""
    for x in range(min(x0, x1), max(x0, x1) + 1):
        for y in range(min(y0, y1), max(y0, y1) + 1):
            for z in range(min(z0, z1), max(z0, z1) + 1):
                put(t, x, y, z, block(x, y, z) if callable(block) else block)


def church_stone(rng):
    """A block of the wall of a church: stone bricks with some mossy and cracked stone bricks."""
    roll = rng.random()
    if roll < 0.08:
        return "minecraft:mossy_stone_bricks"
    if roll < 0.14:
        return "minecraft:cracked_stone_bricks"
    return "minecraft:stone_bricks"


def stair(name, facing, half="bottom"):
    return name, stairs(facing, half)


def roof_material(t, x0, x1, z0, z1, y0, y1, old, new):
    """Replaces the blocks of the roof materials old with the materials new (stairs, slab, full block) in a box."""
    swap = dict(zip(old, new))
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(y0, y1 + 1):
                entry = t.blocks.get((x, y, z))
                if entry and entry[0][0] in swap:
                    t.set(x, y, z, swap[entry[0][0]], dict(entry[0][1]) or None)


def buttress(t, x, z, top, facing, block="minecraft:stone_bricks"):
    """A buttress of 1 block in front of a wall, from the layer 1 to the layer top. facing: the direction from the wall
    to the buttress. The top is a stair that slopes away from the wall, with a step of a slab one layer lower."""
    back = {"north": "south", "south": "north", "west": "east", "east": "west"}[facing]
    for y in range(1, top):
        put(t, x, y, z, block)
    put(t, x, top, z, stair("minecraft:stone_brick_stairs", back))


def candle(color, count=1, lit=True):
    return f"minecraft:{color}_candle" if color else "minecraft:candle", {
        "candles": str(count), "lit": "true" if lit else "false", "waterlogged": "false"}


def bell(t, x, y, z, attachment="ceiling", facing="north"):
    t.set(x, y, z, "minecraft:bell", {"attachment": attachment, "facing": facing, "powered": "false"})


def pane(name):
    return name, {"north": "false", "south": "false", "east": "false", "west": "false", "waterlogged": "false"}


def flower(rng):
    return rng.choice(("minecraft:poppy", "minecraft:cornflower", "minecraft:oxeye_daisy", "minecraft:azure_bluet",
                       "minecraft:lily_of_the_valley", "minecraft:allium"))


# ---------------------------------------------------------------- churches

# The churches (village building "church"): the only buildings with a bell and the steepest and highest roof of the
# village. The walls are stone bricks on a rubble plinth, with buttresses and tall windows of stained glass. The roof
# is slate (deepslate tiles) with coped stone gables. The altar stands at the east end, in an apse.


def chapel_bellcote():
    """Church A, the chapel with a bell gable (15 x 9, a wide plot): the nave goes along the street, with the door in
    the middle of the long side. A bell hangs in an arch on the top of the west gable. A round apse closes the east
    end. The roof rises 2 blocks for each block (the ridge at the layer 13). Buttresses stand between the windows. A
    small graveyard is on the west side."""
    rng = random.Random(2201)
    t = open_ground(15, 21, 9)
    x0, x1, z0, z1, top = 2, 12, 1, 7, 6  # nave walls
    # Floor: polished andesite, with an aisle of stone bricks.
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, "minecraft:polished_andesite" if z != 4 else "minecraft:stone_bricks")
    # Walls of the nave.
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if x in (x0, x1) or z in (z0, z1):
                for y in range(1, top + 1):
                    put(t, x, y, z, rubble(rng, 0.2) if y == 1 else church_stone(rng))
    # Quoins of polished andesite at the corners.
    for x in (x0, x1):
        for z in (z0, z1):
            for y in range(2, top + 1, 2):
                put(t, x, y, z, "minecraft:polished_andesite")
    # Plinth: a sloped course of stone brick stairs along the long walls, except at the door.
    for x in range(x0, x1 + 1):
        if x not in (6, 7, 8):
            put(t, x, 1, 0, stair("minecraft:cobblestone_stairs", "south"))
        put(t, x, 1, 8, stair("minecraft:cobblestone_stairs", "north"))
    # Roof: steep slate roof along x, eaves on the rows 0 and 8, ridge at the row 4.
    ridge = gable_roof(t, 0, 8, x0, x1, top, roof=ROOF_TILES, rise=2, along="x")
    # The gables of the 2 ends are stone walls with a coping of stone brick stairs.
    gable_wall(t, 0, 8, x0, top, 2, lambda p: (church_stone(rng), None), along="x")
    gable_wall(t, 0, 8, x1, top, 2, lambda p: (church_stone(rng), None), along="x")
    roof_material(t, x0, x0, 0, 8, top, ridge, ROOF_TILES, STONE_ROOF)
    roof_material(t, x1, x1, 0, 8, top, ridge, ROOF_TILES, STONE_ROOF)
    # The bell gable: 2 piers on the ridge of the west gable, an arch with the bell under it, a pointed top.
    for z in (3, 5):
        for y in range(ridge, ridge + 3):
            put(t, x0, y, z, church_stone(rng))
    put(t, x0, ridge, 4, "minecraft:stone_bricks")
    put(t, x0, ridge + 3, 4, "minecraft:chiseled_stone_bricks")
    put(t, x0, ridge + 3, 3, stair("minecraft:stone_brick_stairs", "south"))
    put(t, x0, ridge + 3, 5, stair("minecraft:stone_brick_stairs", "north"))
    put(t, x0, ridge + 4, 4, "minecraft:stone_brick_wall")
    bell(t, x0, ridge + 2, 4, "ceiling", "west")
    # Buttresses on the long sides, between the bays.
    for x in (4, 10):
        buttress(t, x, 0, 4, "north")
        buttress(t, x, 8, 4, "south")
    for z in (2, 6):
        buttress(t, 1, z, 4, "west")
    # Windows: tall lancets of stained glass, 3 blocks high, with a sill of stone brick slab inside.
    for x in (3, 5, 9, 11):
        for y in (2, 3, 4, 5):
            put(t, x, y, z0, pane(STAINED[0] if y < 5 else STAINED[1]))
    for x in (3, 5, 7, 9, 11):
        for y in (2, 3, 4, 5):
            put(t, x, y, z1, pane(STAINED[0] if y < 5 else STAINED[1]))
    # A small round window high in the west gable, and one in the east gable over the apse.
    put(t, x0, 8, 4, pane(STAINED[1]))
    put(t, x0, 9, 4, pane(STAINED[1]))
    put(t, x1, 9, 4, pane(STAINED[1]))
    # The door in the middle of the street side: a double door under a pointed arch of stairs.
    door(t, 7, 1, z0, "north", "left")
    for y in (1, 2, 3):
        put(t, 6, y, z0, "minecraft:polished_andesite")
        put(t, 8, y, z0, "minecraft:polished_andesite")
    put(t, 6, 4, z0, stair("minecraft:stone_brick_stairs", "east", "top"))
    put(t, 8, 4, z0, stair("minecraft:stone_brick_stairs", "west", "top"))
    put(t, 7, 3, z0, "minecraft:chiseled_stone_bricks")
    put(t, 7, 4, z0, pane(STAINED[1]))
    put(t, 7, 5, z0, "minecraft:chiseled_stone_bricks")
    put(t, 6, 2, 0, wall_torch("north"))
    put(t, 8, 2, 0, wall_torch("north"))
    t.set(7, 0, 0, "minecraft:stone_bricks")
    # The apse: a half octagon of stone, lower, with its own slate roof, and the altar in it.
    for x, z in ((x1, 3), (x1, 4), (x1, 5)):
        for y in range(1, 5):
            t.set(x, y, z, "minecraft:air")
        put(t, x, 5, z, "minecraft:chiseled_stone_bricks" if z == 4 else church_stone(rng))
    put(t, x1, 4, 3, stair("minecraft:stone_brick_stairs", "south", "top"))
    put(t, x1, 4, 5, stair("minecraft:stone_brick_stairs", "north", "top"))
    apse_wall = [(13, 2), (14, 3), (14, 4), (14, 5), (13, 6)]
    for x, z in apse_wall:
        for y in range(1, 6):
            put(t, x, y, z, rubble(rng, 0.2) if y == 1 else church_stone(rng))
    for z in (3, 4, 5):
        t.set(13, 0, z, "minecraft:polished_andesite")
    for y in (2, 3, 4):
        put(t, 14, y, 4, pane(STAINED[1] if y == 4 else STAINED[0]))
    # Apse roof: a half hip of slate stairs.
    put(t, 13, 6, 2, stair(ROOF_TILES[0], "south"))
    put(t, 13, 6, 6, stair(ROOF_TILES[0], "north"))
    for z in (3, 4, 5):
        put(t, 14, 6, z, stair(ROOF_TILES[0], "west"))
        put(t, 13, 6, z, ROOF_TILES[2])
    put(t, 13, 7, 3, stair(ROOF_TILES[0], "south"))
    put(t, 13, 7, 5, stair(ROOF_TILES[0], "north"))
    put(t, 13, 7, 4, stair(ROOF_TILES[0], "west"))
    put(t, 14, 6, 2, slab(ROOF_TILES[1]))
    put(t, 14, 6, 6, slab(ROOF_TILES[1]))
    # Sanctuary: a step of polished andesite slabs, the altar, candles, the lectern.
    put(t, 13, 1, 4, "minecraft:chiseled_stone_bricks")
    put(t, 13, 2, 4, candle("white", 3))
    put(t, 13, 1, 3, stair("minecraft:polished_andesite_stairs", "east"))
    put(t, 13, 1, 5, stair("minecraft:polished_andesite_stairs", "east"))
    put(t, 13, 2, 3, candle(None, 2))
    put(t, 13, 2, 5, candle(None, 2))
    put(t, 11, 1, 2, ("minecraft:lectern", {"facing": "west", "has_book": "false", "powered": "false"}))
    put(t, 11, 1, 6, ("minecraft:white_banner", {"rotation": "12"}))
    # Pews: rows of spruce stairs that face the altar, on the 2 sides of the aisle.
    for x in (4, 5, 9, 10):
        for z in (2, 3, 5, 6):
            put(t, x, 1, z, stair("minecraft:spruce_stairs", "west"))
    # The font at the west end, near the door.
    put(t, 3, 1, 4, ("minecraft:water_cauldron", {"level": "3"}))
    # Carpet of the aisle to the altar.
    for x in range(6, 12):
        put(t, x, 1, 4, "minecraft:red_carpet")
    # The open timber roof: tie beams with hanging lanterns.
    for x in (4, 10):
        for z in range(z0 + 1, z1):
            put(t, x, top, z, (DARK_LOG, {"axis": "z"}))
        hanging_lantern(t, x, top - 1, 4)
    put(t, 7, ridge - 2, 4, "minecraft:chain")
    put(t, 7, ridge - 3, 4, "minecraft:chain")
    hanging_lantern(t, 7, ridge - 4, 4)
    # The graveyard on the west side: mounds, head stones and flowers, a lantern post at the street.
    for z in (3, 5, 7):
        put(t, 0, 1, z, "minecraft:stone_brick_wall" if z != 5 else "minecraft:mossy_stone_brick_wall")
        put(t, 1, 0, z, "minecraft:coarse_dirt")
        put(t, 1, 1, z, flower(rng))
    put(t, 0, 0, 8, "minecraft:podzol")
    put(t, 0, 1, 8, "minecraft:fern")
    for y in (1, 2):
        put(t, 0, y, 0, "minecraft:spruce_fence")
    lantern(t, 0, 3, 0)
    # The church sign (a bell) on a board over the door.
    building_sign(t, 7, 3, 0, "church", form="board", size="large")
    t.jigsaw(7, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def chapel_wayside():
    """Church B, the wayside chapel (9 x 9, the plot of a home): the gable and the door face the street. A bell gable
    stands on the top of the front gable, and a tall window of stained glass is over the door. Buttresses stand at the
    4 corners. The roof rises 2 blocks for each block."""
    rng = random.Random(2202)
    t = open_ground(9, 20, 9)
    x0, x1, z0, z1, top = 1, 7, 1, 7, 5
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, "minecraft:polished_andesite" if x != 4 else "minecraft:stone_bricks")
            if x in (x0, x1) or z in (z0, z1):
                for y in range(1, top + 1):
                    put(t, x, y, z, rubble(rng, 0.2) if y == 1 else church_stone(rng))
    ridge = gable_roof(t, 0, 8, z0, z1, top, roof=ROOF_TILES, rise=2)
    gable_wall(t, 0, 8, z0, top, 2, lambda p: (church_stone(rng), None))
    gable_wall(t, 0, 8, z1, top, 2, lambda p: (church_stone(rng), None))
    roof_material(t, 0, 8, z0, z0, top, ridge, ROOF_TILES, STONE_ROOF)
    roof_material(t, 0, 8, z1, z1, top, ridge, ROOF_TILES, STONE_ROOF)
    # The bell gable on the front gable.
    for x in (3, 5):
        for y in range(ridge, ridge + 3):
            put(t, x, y, z0, church_stone(rng))
    put(t, 4, ridge, z0, "minecraft:stone_bricks")
    put(t, 4, ridge + 3, z0, "minecraft:chiseled_stone_bricks")
    put(t, 3, ridge + 3, z0, stair("minecraft:stone_brick_stairs", "east"))
    put(t, 5, ridge + 3, z0, stair("minecraft:stone_brick_stairs", "west"))
    put(t, 4, ridge + 4, z0, "minecraft:stone_brick_wall")
    bell(t, 4, ridge + 2, z0, "ceiling", "north")
    # Corner buttresses, on the 2 faces of each corner.
    for x, z, facing in ((0, 1, "west"), (1, 0, "north"), (8, 1, "east"), (7, 0, "north"),
                         (0, 7, "west"), (1, 8, "south"), (8, 7, "east"), (7, 8, "south")):
        buttress(t, x, z, 3, facing)
    # The door with a pointed arch, and the tall window over it.
    door(t, 4, 1, z0, "north")
    for y in (1, 2):
        put(t, 3, y, z0, "minecraft:polished_andesite")
        put(t, 5, y, z0, "minecraft:polished_andesite")
    put(t, 3, 3, z0, stair("minecraft:stone_brick_stairs", "east", "top"))
    put(t, 5, 3, z0, stair("minecraft:stone_brick_stairs", "west", "top"))
    put(t, 4, 3, z0, "minecraft:chiseled_stone_bricks")
    for y in (5, 6, 7):
        put(t, 4, y, z0, pane(STAINED[1] if y == 7 else STAINED[0]))
    t.set(4, 0, 0, "minecraft:stone_bricks")
    put(t, 2, 2, 0, wall_torch("north"))
    put(t, 6, 2, 0, wall_torch("north"))
    # Side windows and the east window over the altar.
    for z in (3, 5):
        for y in (2, 3, 4):
            put(t, x0, y, z, pane(STAINED[1] if y == 4 else STAINED[0]))
            put(t, x1, y, z, pane(STAINED[1] if y == 4 else STAINED[0]))
    for y in (3, 4, 5, 6):
        put(t, 4, y, z1, pane(STAINED[1] if y == 6 else STAINED[0]))
    # Inside: 2 rows of pews, the aisle, the altar against the east wall, a lantern on a chain.
    for x in (2, 3, 5, 6):
        for z in (3, 4):
            put(t, x, 1, z, stair("minecraft:spruce_stairs", "north"))
    for z in (2, 3, 4, 5):
        put(t, 4, 1, z, "minecraft:red_carpet")
    put(t, 4, 1, 6, "minecraft:chiseled_stone_bricks")
    put(t, 4, 2, 6, candle("white", 3))
    put(t, 3, 1, 6, stair("minecraft:polished_andesite_stairs", "south"))
    put(t, 5, 1, 6, stair("minecraft:polished_andesite_stairs", "south"))
    put(t, 3, 2, 6, candle(None, 1))
    put(t, 5, 2, 6, candle(None, 1))
    put(t, 2, 1, 6, ("minecraft:lectern", {"facing": "east", "has_book": "false", "powered": "false"}))
    for y in range(top + 1, ridge - 1):
        put(t, 4, y, 4, "minecraft:chain")
    hanging_lantern(t, 4, top, 4)
    for x in range(x0 + 1, x1):
        put(t, x, top, 2, (DARK_LOG, {"axis": "x"}))
        put(t, x, top, 6, (DARK_LOG, {"axis": "x"}))
    hanging_lantern(t, 2, top - 1, 2)
    hanging_lantern(t, 6, top - 1, 6)
    # Flowers at the side of the path.
    for x in (2, 6):
        put(t, x, 1, 0, flower(rng))
    # The church sign (a bell) on a board over the door.
    building_sign(t, 4, 3, 0, "church", form="board", size="large")
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    **{f"blacksmith_{name}": CataloguePiece("forge", functools.partial(build, home=True), {"jobs": 1})
       for name, build in (("lean_to", lean_to_forge), ("yard", yard_forge), ("house", tower_forge))},
    **{f"forge_{name}": CataloguePiece("forge", functools.partial(build, home=False), {"houses": 1})
       for name, build in (("lean_to", lean_to_forge), ("yard", yard_forge), ("house", tower_forge))},
})
# The pieces of the base style that the catalogue buildings replace in the village plan of the version CATALOGUE.
CATALOGUE_REPLACES.update({"house_forge", "job_blacksmith"})

def church_tower():
    """Church C, the town church with a west tower (13 x 21, a large plot): the tower stands at the street with the
    door in its base. A belfry with the bell is above the ridge of the nave, and a slate spire tops the tower. The
    nave has buttresses and pairs of tall windows. A round apse closes the east end. A churchyard with head stones
    and a yew is on the 2 sides of the tower, behind a low wall."""
    rng = random.Random(2203)
    w, d = 13, 21
    t = open_ground(w, 40, d)
    nx0, nx1, nz0, nz1, top = 2, 10, 5, 17, 6
    tx0, tx1, tz0, tz1, tower_top = 4, 8, 1, 5, 21
    mid = 6

    def wall_block(y):
        return rubble(rng, 0.2) if y == 1 else church_stone(rng)

    # Nave: floor, walls.
    for x in range(nx0, nx1 + 1):
        for z in range(nz0, nz1 + 1):
            t.set(x, 0, z, "minecraft:polished_andesite" if x != mid else "minecraft:stone_bricks")
            if x in (nx0, nx1) or z in (nz0, nz1):
                for y in range(1, top + 1):
                    put(t, x, y, z, wall_block(y))
    ridge = gable_roof(t, nx0 - 1, nx1 + 1, nz0, nz1, top, roof=ROOF_TILES, rise=2)
    gable_wall(t, nx0 - 1, nx1 + 1, nz0, top, 2, lambda p: (church_stone(rng), None))
    gable_wall(t, nx0 - 1, nx1 + 1, nz1, top, 2, lambda p: (church_stone(rng), None))
    roof_material(t, nx0 - 1, nx1 + 1, nz1, nz1, top, ridge, ROOF_TILES, STONE_ROOF)
    # Buttresses and windows of the long sides: pairs of lancets between the buttresses.
    for z in (8, 11, 14, 17):
        buttress(t, nx0 - 1, z, 4, "west")
        buttress(t, nx1 + 1, z, 4, "east")
    for z in (6, 7, 9, 10, 12, 13, 15, 16):
        for y in (2, 3, 4, 5):
            glass = pane(STAINED[1] if y == 5 else STAINED[0])
            put(t, nx0, y, z, glass)
            put(t, nx1, y, z, glass)
    for x in (nx0, nx1):
        for z in (8, 11, 14):
            put(t, x, 5, z, "minecraft:chiseled_stone_bricks")
    # Plinth along the long sides.
    for z in range(nz0, nz1 + 1):
        if z not in (8, 11, 14, 17):
            put(t, nx0 - 1, 1, z, stair("minecraft:cobblestone_stairs", "east"))
            put(t, nx1 + 1, 1, z, stair("minecraft:cobblestone_stairs", "west"))
    # The apse: a half octagon at the east end, with its own slate roof.
    apse = [(3, 18), (4, 19), (5, 20), (6, 20), (7, 20), (8, 19), (9, 18)]
    for x, z in apse:
        for y in range(1, top + 1):
            put(t, x, y, z, wall_block(y))
    for x in range(4, 9):
        for y in range(1, top):
            t.set(x, y, nz1, "minecraft:air")
        put(t, x, top, nz1, church_stone(rng))
    put(t, 4, top - 1, nz1, stair("minecraft:stone_brick_stairs", "east", "top"))
    put(t, 8, top - 1, nz1, stair("minecraft:stone_brick_stairs", "west", "top"))
    for x, z in ((4, 18), (5, 18), (6, 18), (7, 18), (8, 18), (5, 19), (6, 19), (7, 19)):
        t.set(x, 0, z, "minecraft:polished_andesite")
    for x in (5, 6, 7):
        for y in (2, 3, 4, 5):
            if x == 6 or y > 2:
                put(t, x, y, 20, pane(STAINED[1] if y == 5 else STAINED[0]))
    # Apse roof: a half cone of stairs.
    roof_ring = [((2, 18), "east"), ((3, 19), "east"), ((4, 20), "east"), ((5, 21), None), ((6, 21), None),
                 ((7, 21), None), ((8, 20), "west"), ((9, 19), "west"), ((10, 18), "west")]
    for (x, z), facing in roof_ring:
        if z >= d:
            continue
        put(t, x, top, z, stair(ROOF_TILES[0], facing or "north"))
    for x in range(3, 10):
        put(t, x, top + 1, 18, ROOF_TILES[2] if 4 <= x <= 8 else stair(ROOF_TILES[0], "east" if x < 6 else "west"))
    for x in range(4, 9):
        put(t, x, top + 1, 19, stair(ROOF_TILES[0], "north") if 5 <= x <= 7 else
            stair(ROOF_TILES[0], "east" if x < 6 else "west"))
    for x in range(5, 8):
        put(t, x, top + 1, 20, stair(ROOF_TILES[0], "north"))
        put(t, x, top + 2, 18, stair(ROOF_TILES[0], "north"))
    put(t, 4, top + 2, 18, stair(ROOF_TILES[0], "east"))
    put(t, 8, top + 2, 18, stair(ROOF_TILES[0], "west"))
    # East gable: a rose of stained glass over the apse roof.
    for x, y in ((6, 10), (5, 11), (6, 11), (7, 11), (6, 12)):
        put(t, x, y, nz1, pane(STAINED[1] if (x, y) == (6, 11) else STAINED[0]))
    # The tower: 4 stages, string courses, corner buttresses, the belfry and the spire.
    for x in range(tx0, tx1 + 1):
        for z in range(tz0, tz1 + 1):
            edge = x in (tx0, tx1) or z in (tz0, tz1)
            t.set(x, 0, z, "minecraft:stone_bricks")
            if edge:
                for y in range(1, tower_top + 1):
                    put(t, x, y, z, wall_block(y))
    for y in (7, 14):
        for x in range(tx0, tx1 + 1):
            put(t, x, y, tz0 - 1, stair("minecraft:stone_brick_stairs", "south", "top"))
        for z in range(tz0, tz1):
            put(t, tx0 - 1, y, z, stair("minecraft:stone_brick_stairs", "east", "top"))
            put(t, tx1 + 1, y, z, stair("minecraft:stone_brick_stairs", "west", "top"))
    for x, z, facing in ((tx0 - 1, tz0, "west"), (tx1 + 1, tz0, "east"), (tx0, tz0 - 1, "north"),
                         (tx1, tz0 - 1, "north")):
        buttress(t, x, z, 6 if facing == "north" else 6, facing)
    # The door of the tower, under a pointed arch, with a window over it.
    door(t, mid, 1, tz0, "north")
    for y in (1, 2):
        put(t, mid - 1, y, tz0, "minecraft:polished_andesite")
        put(t, mid + 1, y, tz0, "minecraft:polished_andesite")
    put(t, mid - 1, 3, tz0, stair("minecraft:stone_brick_stairs", "east", "top"))
    put(t, mid + 1, 3, tz0, stair("minecraft:stone_brick_stairs", "west", "top"))
    put(t, mid, 3, tz0, "minecraft:chiseled_stone_bricks")
    for y in (5, 6):
        put(t, mid, y, tz0, pane(STAINED[0]))
    for y in (9, 10, 11):
        put(t, mid, y, tz0, "minecraft:air")
        put(t, tx0, y, 3, "minecraft:air")
        put(t, tx1, y, 3, "minecraft:air")
    put(t, mid, 1, 0, "minecraft:air")
    t.set(mid, 0, 0, "minecraft:stone_bricks")
    # The passage from the tower to the nave.
    for y in (1, 2, 3):
        t.set(mid, y, tz1, "minecraft:air")
    # Floors in the tower: the ringing floor and the belfry floor.
    for x in range(tx0 + 1, tx1):
        for z in range(tz0 + 1, tz1):
            for floor_y in (8, 15):
                put(t, x, floor_y, z, "minecraft:spruce_planks")
    # Belfry: an opening on each face, the bell under a beam.
    for y in (16, 17, 18):
        for x, z in ((mid, tz0), (mid, tz1), (tx0, 3), (tx1, 3)):
            put(t, x, y, z, "minecraft:air")
    for x, z in ((mid, tz0), (mid, tz1)):
        put(t, x, 19, z, "minecraft:chiseled_stone_bricks")
        put(t, x, 15, z, slab("minecraft:stone_brick_slab", "top"))
    for x, z in ((tx0, 3), (tx1, 3)):
        put(t, x, 19, z, "minecraft:chiseled_stone_bricks")
        put(t, x, 15, z, slab("minecraft:stone_brick_slab", "top"))
    for x in range(tx0 + 1, tx1):
        put(t, x, 19, 3, (DARK_LOG, {"axis": "x"}))
    bell(t, mid, 18, 3, "ceiling", "north")
    hanging_lantern(t, 5, 18, 3)
    hanging_lantern(t, 7, 7, 4)
    hanging_lantern(t, 5, 14, 4)
    # The top of the tower: a parapet of slabs, a pinnacle at each corner, and a slender slate spire with a finial.
    for x in range(tx0, tx1 + 1):
        for z in range(tz0, tz1 + 1):
            if x in (tx0, tx1) or z in (tz0, tz1):
                if x in (tx0, tx1) and z in (tz0, tz1):
                    put(t, x, tower_top + 1, z, "minecraft:stone_bricks")
                    put(t, x, tower_top + 2, z, "minecraft:stone_brick_wall")
                    put(t, x, tower_top + 3, z, "minecraft:stone_brick_wall")
                else:
                    put(t, x, tower_top + 1, z, slab("minecraft:stone_brick_slab"))
            else:
                put(t, x, tower_top, z, "minecraft:stone_bricks")
    spire(t, tx0 + 1, tx1 - 1, tz0 + 1, tz1 - 1, tower_top + 1, SPIRE_RISES)
    # Inside the nave: pews, aisle carpet, chancel step, altar, lectern, font, tie beams with lanterns.
    for z in range(8, 16):
        if z % 2 == 0:
            for x in (3, 4, 5, 7, 8, 9):
                put(t, x, 1, z, stair("minecraft:spruce_stairs", "north"))
    for z in range(6, 18):
        put(t, mid, 1, z, "minecraft:red_carpet")
    for x in range(3, 10):
        if x != mid:
            put(t, x, 1, 17, slab("minecraft:polished_andesite_slab")) if 4 <= x <= 8 else None
    put(t, mid, 1, 19, "minecraft:chiseled_stone_bricks")
    put(t, mid, 2, 19, candle("white", 3))
    put(t, mid - 1, 1, 19, stair("minecraft:polished_andesite_stairs", "south"))
    put(t, mid + 1, 1, 19, stair("minecraft:polished_andesite_stairs", "south"))
    put(t, mid - 1, 2, 19, candle(None, 2))
    put(t, mid + 1, 2, 19, candle(None, 2))
    put(t, 4, 1, 16, ("minecraft:lectern", {"facing": "east", "has_book": "false", "powered": "false"}))
    put(t, 3, 1, 6, ("minecraft:water_cauldron", {"level": "3"}))
    put(t, 9, 1, 6, ("minecraft:white_banner", {"rotation": "8"}))
    for z in (8, 11, 14):
        for x in range(nx0 + 1, nx1):
            put(t, x, top, z, (DARK_LOG, {"axis": "x"}))
        hanging_lantern(t, mid, top - 1, z)
    put(t, mid, ridge - 2, 16, "minecraft:chain")
    hanging_lantern(t, mid, ridge - 3, 16)
    # The churchyard on the 2 sides of the tower: a low wall at the street, head stones, flowers, a yew.
    for x in list(range(0, tx0 - 1)) + list(range(tx1 + 2, w)):
        put(t, x, 1, 0, "minecraft:cobblestone_wall")
    for x in (0, w - 1):
        for z in range(1, 5):
            put(t, x, 1, z, "minecraft:cobblestone_wall")
    for x, z in ((1, 2), (1, 4), (11, 2), (11, 4), (2, 3)):
        put(t, x, 1, z, "minecraft:mossy_stone_brick_wall" if (x + z) % 3 == 0 else "minecraft:stone_brick_wall")
        t.set(x, 0, z + 1 if z < 4 else z, "minecraft:coarse_dirt")
    for x, z in ((2, 1), (10, 1), (10, 3), (1, 3)):
        put(t, x, 1, z, flower(rng))
    # The yew: a dark spruce tree in the east part of the yard.
    for y in (1, 2, 3):
        put(t, 11, y, 3, ("minecraft:spruce_log", LOG_Y))
    for x in range(10, 13):
        for z in range(2, 5):
            for y in (3, 4):
                if (x, z) != (11, 3) and t.get(x, y, z) in (None, "minecraft:air"):
                    put(t, x, y, z, ("minecraft:spruce_leaves", {"persistent": "true", "distance": "1",
                                                                "waterlogged": "false"}))
    put(t, 11, 5, 3, ("minecraft:spruce_leaves", {"persistent": "true", "distance": "1", "waterlogged": "false"}))
    put(t, 11, 4, 3, ("minecraft:spruce_log", LOG_Y))
    put(t, 3, 1, 0, ("minecraft:spruce_fence", None))
    lantern(t, 3, 2, 0)
    put(t, 9, 1, 0, ("minecraft:spruce_fence", None))
    lantern(t, 9, 2, 0)
    # The church sign (a bell) on a board over the door of the tower.
    building_sign(t, mid, 3, 0, "church", form="board", size="large")
    t.jigsaw(mid, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


# The layers of each ring of the spire of the town church, from the foot.
SPIRE_RISES = (3, 6)


def spire(t, x0, x1, z0, z1, y, rises, roof=ROOF_TILES):
    """A pyramid roof over the box x0..x1, z0..z1 from the layer y: the ring n is rises[n] layers high (the last value
    for the next rings), with stairs on its top layer and full blocks under them. The last column has a finial of 2
    deepslate tile walls and a lightning rod."""
    ring = 0
    while x0 <= x1 and z0 <= z1:
        rise = rises[min(ring, len(rises) - 1)]
        ring += 1
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                edge = x in (x0, x1) or z in (z0, z1)
                if not edge:
                    for k in range(rise):
                        put(t, x, y + k, z, roof[2])
                    continue
                for k in range(rise - 1):
                    put(t, x, y + k, z, roof[2])
                if x0 == x1 and z0 == z1:
                    put(t, x, y + rise - 1, z, roof[2])
                    continue
                facing = ("south" if z == z0 else "north" if z == z1 else "east" if x == x0 else "west")
                put(t, x, y + rise - 1, z, stair(roof[0], facing))
        x0, x1, z0, z1, y = x0 + 1, x1 - 1, z0 + 1, z1 - 1, y + rise
    cx, cz = x0 - 1, z0 - 1
    top = y
    while t.get(cx, top, cz) not in (None, "minecraft:air"):
        top += 1
    put(t, cx, top, cz, "minecraft:deepslate_tile_wall")
    put(t, cx, top + 1, cz, "minecraft:deepslate_tile_wall")
    put(t, cx, top + 2, cz, "minecraft:lightning_rod")


# The churches of the base culture. The village plan does not place them yet: they have no pool (see BuildingPools).
CATALOGUE.update({
    "chapel_wayside": CataloguePiece("church", chapel_wayside, {}, type="church"),
    "chapel_bellcote": CataloguePiece("church", chapel_bellcote, {}, type="church"),
    "church_tower": CataloguePiece("church", church_tower, {}, type="church"),
})


# ---------------------------------------------------------------- taverns

# The taverns (village building "tavern"): the tallest house of its street, with a ground floor of bricks on a rubble
# plinth, upper storeys of a dark oak frame and white daub that jut out over the street, a spruce roof, a large stone
# chimney, a hanging sign on a bracket and barrels at the door. The common room has a bar, tables and a fireplace.
# The guest rooms have straw pallets and no bed: the tavern gives no home places.
SPRUCE_ROOF = ("minecraft:spruce_stairs", "minecraft:spruce_slab", "minecraft:spruce_planks")
SLATE_ROOF = ("minecraft:deepslate_tile_stairs", "minecraft:deepslate_tile_slab", "minecraft:deepslate_tiles")
DAUB = "minecraft:calcite"
ALE_TIMBER = "minecraft:spruce_log"
ALE_PLASTER = "minecraft:yellow_terracotta"
INN_TIMBER = "minecraft:oak_log"
INN_FILL = "minecraft:bricks"
INN_ROOF = ("minecraft:polished_granite_stairs", "minecraft:polished_granite_slab", "minecraft:polished_granite")


def brick(rng):
    """A block of the ground floor of a tavern: bricks with some cobblestone."""
    return "minecraft:cobblestone" if rng.random() < 0.06 else "minecraft:bricks"


def frame_wall(t, x0, x1, z0, z1, y0, y1, posts, beam_y=None, log=DARK_LOG, fill=DAUB):
    """The walls of a timber frame storey around the box x0..x1, z0..z1 from the layer y0 to y1. Posts of the log (dark
    oak) stand at the corners and at each x or z of posts. A beam goes along the walls at the layer beam_y. The fill
    (white daub) fills the panels."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not (x in (x0, x1) or z in (z0, z1)):
                continue
            along_x = z in (z0, z1) and x not in (x0, x1)
            for y in range(y0, y1 + 1):
                corner = x in (x0, x1) and z in (z0, z1)
                post = corner or (along_x and x in posts) or (not along_x and z in posts)
                if post:
                    put(t, x, y, z, (log, LOG_Y))
                elif y == beam_y:
                    put(t, x, y, z, (log, {"axis": "x" if along_x else "z"}))
                else:
                    put(t, x, y, z, fill)


def table(t, x, z, top=("minecraft:spruce_pressure_plate", {"powered": "false"})):
    """A table of a fence with a pressure plate on it."""
    put(t, x, 1, z, "minecraft:spruce_fence")
    put(t, x, 2, z, top)


def pallet(t, x, y, z, color="white"):
    """A straw pallet: a hay bale with a carpet on it. It is not a bed."""
    put(t, x, y, z, ("minecraft:hay_block", LOG_Y))
    put(t, x, y + 1, z, f"minecraft:{color}_carpet")


def tavern_sign(t, x, y, z):
    """The large tavern sign at (x, y, z) on an arm out of the front wall at the row z + 1. The tankard hangs across
    the wall: a walk along the street sees it. The lantern of the large sign lights it at night."""
    building_sign(t, x, y, z, "tavern", form="wall", size="large")


def tavern_alehouse():
    """Tavern A, the alehouse (15 x 9, a wide plot): 3 storeys along the street. The ground floor is fieldstone, with a
    porch under the jetty of the 2 upper storeys. The upper storeys are a frame of spruce logs with ochre plaster, under
    a roof of slate. A cross gable over the door faces the street. The stone chimney stands against the west gable. A
    yard of barrels is at the east end."""
    rng = random.Random(2301)
    t = open_ground(15, 19, 9)
    x0, x1 = 2, 12
    gz0, uz0, z1 = 2, 1, 8  # ground front, upper front, back
    g_top, u_floor, u_top = 4, 5, 9
    # Ground floor: plinth, brick walls, floor of spruce planks.
    for x in range(x0, x1 + 1):
        for z in range(gz0, z1 + 1):
            edge = x in (x0, x1) or z in (gz0, z1)
            t.set(x, 0, z, rubble(rng) if edge else "minecraft:spruce_planks")
            if edge:
                for y in range(1, g_top + 1):
                    put(t, x, y, z, rubble(rng) if y == 1 else fieldstone(rng))
    # The porch under the jetty: paving and the posts of the jetty.
    for x in range(x0, x1 + 1):
        for z in (0, 1):
            t.set(x, 0, z, "minecraft:cobblestone" if (x + z) % 3 else "minecraft:stone_bricks")
    for x in (x0, 5, 9, x1):
        for y in range(1, g_top + 1):
            put(t, x, y, uz0, (ALE_TIMBER, LOG_Y))
    for x in (3, 4, 6, 8, 10, 11):
        put(t, x, g_top, uz0, stair("minecraft:spruce_stairs", "south", "top"))
    # First floor, jettied 1 block over the porch, with a frame of dark oak at its edges.
    for x in range(x0, x1 + 1):
        for z in range(uz0, z1 + 1):
            edge_x, edge_z = x in (x0, x1), z in (uz0, z1)
            put(t, x, u_floor, z, (ALE_TIMBER, {"axis": "x"}) if edge_z else (ALE_TIMBER, {"axis": "z"}) if edge_x
                else "minecraft:spruce_planks")
    # Upper storeys: a timber frame with white daub, up to the eaves, and a ceiling under the roof.
    frame_wall(t, x0, x1, uz0, z1, u_floor + 1, u_top, posts=(5, 9, 4), beam_y=7, log=ALE_TIMBER, fill=ALE_PLASTER)
    for x in range(x0 + 1, x1):
        for z in range(uz0 + 1, z1):
            put(t, x, u_top + 1, z, "minecraft:spruce_planks")
    # Roof: spruce, along x, eaves on the rows 0 and 8, gables of daub with a king post.
    ridge = gable_roof(t, 0, z1, x0 - 1, x1 + 1, u_top + 1, roof=SLATE_ROOF, rise=1, along="x")
    gable_wall(t, 0, z1, x0, u_top + 1, 1, lambda p: (ALE_PLASTER, None), along="x")
    gable_wall(t, 0, z1, x1, u_top + 1, 1, lambda p: (ALE_PLASTER, None), along="x")
    for x in (x0, x1):
        for y in range(u_top + 2, ridge):
            put(t, x, y, 4, (ALE_TIMBER, LOG_Y))
        put(t, x, u_top + 3, 4, pane("minecraft:glass_pane"))
    # The cross gable over the door: a gable wall to the street and its own roof.
    cg0, cg1 = 4, 10
    for x in range(cg0 + 1, cg1):
        ring = min(x - cg0, cg1 - x)
        for z in range(0, 4):
            for y in range(u_top + 1, u_top + 1 + ring * 2):
                if t.get(x, y, z) in SLATE_ROOF and not (y == u_top + 1 and z > uz0):
                    t.set(x, y, z, "minecraft:air")
    cross = gable_roof(t, cg0, cg1, 0, 4, u_top + 1, roof=SLATE_ROOF, rise=2)
    gable_wall(t, cg0, cg1, uz0, u_top + 1, 2, lambda p: (ALE_PLASTER, None))
    gable_wall(t, cg0, cg1, 4, u_top + 1, 2, lambda p: (ALE_PLASTER, None))
    for y in range(u_top + 1, cross):
        put(t, 7, y, uz0, (ALE_TIMBER, LOG_Y))
    for x in range(cg0 + 1, cg1):
        put(t, x, u_top + 1, uz0, (ALE_TIMBER, {"axis": "x"}))
    for x in (6, 8):
        put(t, x, u_top + 2, uz0, pane("minecraft:glass_pane"))
        put(t, x, u_top + 3, uz0, pane("minecraft:glass_pane"))
    hanging_lantern(t, 7, cross - 1, 2)
    # The chimney against the west gable: a breast of stone, then a stack above the ridge with smoke.
    for y in range(1, ridge + 3):
        for z in (4, 5) if y < u_top else (4,):
            put(t, 1, y, z, rubble(rng) if y < 4 else stone_mix(rng, 0.1))
            if y < 3:
                put(t, 0, y, z, rubble(rng))
    put(t, 0, 3, 4, stair("minecraft:cobblestone_stairs", "east"))
    put(t, 0, 3, 5, stair("minecraft:cobblestone_stairs", "east"))
    put(t, 1, u_top, 5, stair("minecraft:stone_brick_stairs", "north"))
    put(t, 1, ridge + 3, 4, LIT_CAMPFIRE)
    # The door, the windows, the sign, the barrels at the door.
    door(t, 7, 1, gz0, "north")
    put(t, 7, 3, gz0, (ALE_TIMBER, {"axis": "x"}))
    for x in (4, 10):
        for y in (2, 3):
            put(t, x, y, gz0, pane("minecraft:glass_pane"))
    for x in (3, 7, 11):
        for z in (uz0, z1):
            put(t, x, 6, z, pane("minecraft:glass_pane"))
            put(t, x, 8, z, pane("minecraft:glass_pane"))
    for z in (3, 6):
        put(t, x1, 2, z, pane("minecraft:glass_pane"))
        put(t, x1, 8, z, pane("minecraft:glass_pane"))
    for x in (5, 9):
        put(t, x, 2, z1, pane("minecraft:glass_pane"))
    # Flower boxes under the windows of the first floor.
    for x in (3, 11):
        put(t, x, u_floor, 0, ("minecraft:spruce_trapdoor", {"facing": "north", "half": "top", "open": "false",
                                                              "powered": "false", "waterlogged": "false"}))
        put(t, x, u_floor + 1, 0, ("minecraft:potted_red_tulip", None))
    tavern_sign(t, 9, 7, 0)
    for x, y in ((3, 1), (4, 1), (3, 2)):
        put(t, x, y, 0, BARREL)
    put(t, 11, 1, 0, BARREL)
    put(t, 10, 1, 0, stair("minecraft:spruce_stairs", "south"))
    for x in (6, 8):
        put(t, x, 3, uz0, wall_torch("north"))
    t.set(7, 0, 0, "minecraft:dirt_path")
    t.set(7, 0, 1, "minecraft:dirt_path")
    # The yard of barrels at the east end, behind a fence.
    for z in range(0, 9):
        t.set(13, 0, z, "minecraft:coarse_dirt" if z % 2 else "minecraft:gravel")
        t.set(14, 0, z, "minecraft:coarse_dirt")
    for z in range(2, 9):
        put(t, 14, 1, z, BARREL if z in (4, 5) else "minecraft:spruce_fence")
    put(t, 14, 2, 4, BARREL)
    put(t, 13, 1, 7, ("minecraft:hay_block", LOG_Y))
    put(t, 13, 1, 6, BARREL)
    for y in (1, 2):
        put(t, 14, y, 1, "minecraft:spruce_fence")
    lantern(t, 14, 3, 1)
    # Common room: the bar at the back, the barrels of ale behind it, tables with stools, the hearth in the west wall.
    for x in range(7, 11):
        put(t, x, 1, 5, ("minecraft:spruce_slab", {"type": "top", "waterlogged": "false"}))
    for x in range(7, 11):
        put(t, x, 1, 7, BARREL)
    put(t, 8, 2, 7, BARREL)
    put(t, 8, 2, 5, "minecraft:lantern")
    for x, z in ((4, 4), (9, 3)):
        table(t, x, z)
        put(t, x - 1, 1, z, stair("minecraft:spruce_stairs", "west"))
        put(t, x + 1, 1, z, stair("minecraft:spruce_stairs", "east"))
    for z in (4, 5):
        put(t, x0, 1, z, ("minecraft:campfire", {"facing": "east", "lit": "true", "signal_fire": "false",
                                                 "waterlogged": "false"}))
        t.set(x0, 2, z, "minecraft:air")
        put(t, x0, 3, z, stair("minecraft:stone_brick_stairs", "east", "top"))
    # The kitchen corner: smoker, work table, water.
    put(t, 3, 1, 7, ("minecraft:smoker", {"facing": "south", "lit": "false"}))
    put(t, 4, 1, 7, "minecraft:crafting_table")
    put(t, 5, 1, 7, ("minecraft:water_cauldron", {"level": "3"}))
    # The stair to the upper storeys along the east wall: it rises to the north, the floor is open over it.
    for i, z in enumerate((7, 6, 5, 4)):
        put(t, 11, 1 + i, z, stair("minecraft:spruce_stairs", "north"))
        t.set(11, u_floor, z, "minecraft:air")
    # Lights of the common room.
    for x in (4, 9):
        hanging_lantern(t, x, g_top, 3)
    hanging_lantern(t, 6, g_top, 6)
    # Upper floor: 3 guest rooms at the front, with pallets and chests, and a passage at the back.
    for x in (5, 9):
        for z in range(uz0 + 1, 5):
            for y in range(u_floor + 1, u_top + 1):
                put(t, x, y, z, "minecraft:spruce_planks")
    for x, chest_x in ((3, 4), (7, 6), (11, 10)):
        pallet(t, x, u_floor + 1, 2, "red" if x == 7 else "white")
        put(t, chest_x, u_floor + 1, 2, ("minecraft:chest", {"facing": "south", "type": "single",
                                                            "waterlogged": "false"}))
        hanging_lantern(t, x if x != 11 else 10, u_top, 3)
    for x in (4, 8):
        hanging_lantern(t, x, u_top, 6)
    # The attic under the roof: store of the tavern, lit from the ridge.
    for x in (4, 7, 10):
        hanging_lantern(t, x, ridge - 1, 4)
    t.jigsaw(7, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def tavern_tall():
    """Tavern B, the tall tavern (9 x 9, the plot of a home): 3 storeys and an attic with the gable to the street. Each
    upper storey juts out 1 block more over the street. The stone chimney stands against the east wall. The porch has
    the barrels and the hanging sign."""
    rng = random.Random(2302)
    t = open_ground(9, 22, 9)
    x0, x1, z1 = 1, 7, 8
    fronts = (2, 1, 0)  # the front wall of each storey
    floors = (0, 5, 9)  # the floor layer of each storey
    tops = (4, 8, 12)   # the top layer of the walls of each storey
    # Ground floor of bricks on a rubble plinth.
    for x in range(x0, x1 + 1):
        for z in range(fronts[0], z1 + 1):
            edge = x in (x0, x1) or z in (fronts[0], z1)
            t.set(x, 0, z, rubble(rng) if edge else "minecraft:spruce_planks")
            if edge:
                for y in range(1, tops[0] + 1):
                    put(t, x, y, z, rubble(rng) if y == 1 else brick(rng))
    for x in range(0, 9):
        for z in (0, 1):
            t.set(x, 0, z, "minecraft:cobblestone" if (x + z) % 3 else "minecraft:stone_bricks")
    # Upper storeys: floors with a frame of dark oak at the edge, walls of timber frame and daub.
    for n in (1, 2):
        fz, fy, ty = fronts[n], floors[n], tops[n]
        for x in range(x0, x1 + 1):
            for z in range(fz, z1 + 1):
                edge_x, edge_z = x in (x0, x1), z in (fz, z1)
                put(t, x, fy, z, (DARK_LOG, {"axis": "x"}) if edge_z else (DARK_LOG, {"axis": "z"}) if edge_x
                    else "minecraft:spruce_planks")
        frame_wall(t, x0, x1, fz, z1, fy + 1, ty, posts=(4, 5), beam_y=fy + 2)
        # Corbels under the jetty.
        for x in (x0, x1):
            put(t, x, fy - 1, fz, stair("minecraft:spruce_stairs", "south", "top"))
    for x in (x0, x1):
        for y in range(1, tops[0] + 1):
            put(t, x, y, 1, (DARK_LOG, LOG_Y))
    # Roof: spruce, the ridge along z, the gable to the street.
    ridge = gable_roof(t, 0, 8, 0, z1, tops[2] + 1, roof=SPRUCE_ROOF, rise=1)
    gable_wall(t, 0, 8, 0, tops[2] + 1, 1, lambda p: (DAUB, None))
    gable_wall(t, 0, 8, z1, tops[2] + 1, 1, lambda p: (DAUB, None))
    for z in (0, z1):
        for y in range(tops[2] + 1, ridge):
            put(t, 4, y, z, (DARK_LOG, LOG_Y))
        put(t, 3, tops[2] + 2, z, pane("minecraft:glass_pane"))
        put(t, 5, tops[2] + 2, z, pane("minecraft:glass_pane"))
    # The chimney against the east wall, through the eave, with smoke.
    for y in range(1, ridge + 3):
        put(t, 8, y, 5, rubble(rng) if y < 4 else stone_mix(rng, 0.1))
        if y < tops[0]:
            put(t, 8, y, 6, rubble(rng))
    put(t, 8, tops[0], 6, stair("minecraft:cobblestone_stairs", "north"))
    put(t, 8, ridge + 3, 5, LIT_CAMPFIRE)
    # Door, windows, sign, barrels.
    door(t, 4, 1, fronts[0], "north")
    put(t, 4, 3, fronts[0], (DARK_LOG, {"axis": "x"}))
    for x in (2, 6):
        for y in (2, 3):
            put(t, x, y, fronts[0], pane("minecraft:glass_pane"))
    for n in (1, 2):
        fz, fy = fronts[n], floors[n]
        for x in (2, 6) if n == 1 else (3, 5):
            put(t, x, fy + 1, fz, pane("minecraft:glass_pane"))
            put(t, x, fy + 3, fz, pane("minecraft:glass_pane"))
        for z in (3, 6):
            put(t, x0, fy + 1, z, pane("minecraft:glass_pane"))
            put(t, x1, fy + 1, z, pane("minecraft:glass_pane")) if z != 6 else None
    for z in (4, 6):
        put(t, x0, 2, z, pane("minecraft:glass_pane"))
    tavern_sign(t, 7, 7, 0)
    for x, y in ((1, 1), (2, 1), (1, 2)):
        put(t, x, y, 0, BARREL)
    put(t, 6, 1, 0, BARREL)
    put(t, 7, 1, 0, BARREL)
    put(t, 3, 3, 1, wall_torch("north"))
    put(t, 5, 3, 1, wall_torch("north"))
    t.set(4, 0, 0, "minecraft:dirt_path")
    t.set(4, 0, 1, "minecraft:dirt_path")
    # Common room: the bar along the east wall with the barrels of ale behind it, a table, the stair at the back.
    for z in (4, 5):
        put(t, 4, 1, z, ("minecraft:spruce_slab", {"type": "top", "waterlogged": "false"}))
    for z in (3, 4, 5):
        put(t, 6, 1, z, BARREL)
    put(t, 6, 2, 4, BARREL)
    put(t, 4, 2, 5, "minecraft:lantern")
    table(t, 2, 4)
    put(t, 2, 1, 3, stair("minecraft:spruce_stairs", "north"))
    put(t, 2, 1, 5, stair("minecraft:spruce_stairs", "south"))
    put(t, 6, 1, 6, ("minecraft:smoker", {"facing": "west", "lit": "false"}))
    put(t, 6, 1, 7, ("minecraft:hay_block", LOG_Y))
    # The stairs: a flight along the back wall up to the west, a landing, a flight along the back wall up to the
    # east. The floors are open over the flights.
    for i, x in enumerate((5, 4, 3, 2)):
        put(t, x, 1 + i, 7, stair("minecraft:spruce_stairs", "west"))
        t.set(x, floors[1], 7, "minecraft:air")
    for i, x in enumerate((4, 5, 6)):
        put(t, x, floors[1] + 1 + i, 7, stair("minecraft:spruce_stairs", "east"))
        t.set(x, floors[2], 7, "minecraft:air")
    hanging_lantern(t, 3, tops[0], 3)
    hanging_lantern(t, 4, tops[0], 6)
    # First floor: a guest room at the front with 2 pallets and a chest, the passage at the back.
    for x in (3, 5):
        pallet(t, x, floors[1] + 1, 2)
    put(t, 6, floors[1] + 1, 3, ("minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"}))
    hanging_lantern(t, 4, tops[1], 3)
    hanging_lantern(t, 5, tops[1], 6)
    # Second floor: the best room, with a red pallet, a chest and a window to the street.
    pallet(t, 5, floors[2] + 1, 1, "red")
    put(t, 6, floors[2] + 1, 3, ("minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"}))
    for x in range(x0 + 1, x1):
        for z in range(1, z1):
            put(t, x, tops[2] + 1, z, "minecraft:spruce_planks")
    hanging_lantern(t, 4, tops[2], 2)
    hanging_lantern(t, 4, tops[2], 6)
    hanging_lantern(t, 4, ridge - 1, 4)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def inn_courtyard():
    """Tavern C, the coaching inn (13 x 17, a large plot): a front range of 3 storeys on the street with a carriage arch
    in the middle, and a yard behind it. The common room and the bar are on the west of the arch, the kitchen on the
    east. The guest rooms are on the upper storeys, also over the arch. The yard has a stable shed, a well and the
    barrels. The front range has a ground floor of stone bricks, a frame of oak logs with brick panels, and a hip roof
    of granite tiles with a lantern turret over the arch."""
    rng = random.Random(2303)
    w, d = 13, 17
    t = open_ground(w, 20, d)
    x0, x1, gz0, uz0, z1 = 0, 12, 2, 1, 7
    g_top, u_floor, u_top = 4, 5, 9
    ax0, ax1 = 5, 7  # the carriage arch
    # Front range: ground floor of bricks, with the passage of the arch.
    for x in range(x0, x1 + 1):
        for z in range(gz0, z1 + 1):
            edge = x in (x0, x1, ax0 - 1, ax1 + 1) or z in (gz0, z1)
            in_arch = ax0 <= x <= ax1
            t.set(x, 0, z, "minecraft:cobblestone" if in_arch else rubble(rng) if edge else "minecraft:spruce_planks")
            if edge and not in_arch:
                for y in range(1, g_top + 1):
                    put(t, x, y, z, rubble(rng) if y == 1 else stone_mix(rng, 0.08))
    for x in range(x0, x1 + 1):
        for z in (0, 1):
            t.set(x, 0, z, "minecraft:cobblestone" if (x + z) % 3 else "minecraft:stone_bricks")
    # The arch: a round head of stairs, with chiseled stone at the springs.
    for z in (gz0, z1):
        put(t, ax0, 3, z, stair("minecraft:stone_brick_stairs", "east", "top"))
        put(t, ax1, 3, z, stair("minecraft:stone_brick_stairs", "west", "top"))
        put(t, 6, 4, z, "minecraft:chiseled_stone_bricks")
        put(t, ax0, 4, z, "minecraft:stone_bricks")
        put(t, ax1, 4, z, "minecraft:stone_bricks")
    for z in range(gz0 + 1, z1):
        put(t, 6, 4, z, (INN_TIMBER, {"axis": "z"}))
    hanging_lantern(t, 6, 3, 4)
    # Upper storeys over the whole range, jettied over the porch.
    for x in range(x0, x1 + 1):
        for z in range(uz0, z1 + 1):
            edge_x, edge_z = x in (x0, x1), z in (uz0, z1)
            put(t, x, u_floor, z, (INN_TIMBER, {"axis": "x"}) if edge_z else (INN_TIMBER, {"axis": "z"}) if edge_x
                else "minecraft:spruce_planks")
    for x in (1, 3, 9, 11):
        put(t, x, g_top, uz0, stair("minecraft:spruce_stairs", "south", "top"))
    for x in (x0, ax0 - 1, ax1 + 1, x1):
        for y in range(1, g_top + 1):
            put(t, x, y, uz0, (INN_TIMBER, LOG_Y))
    frame_wall(t, x0, x1, uz0, z1, u_floor + 1, u_top, posts=(4, 8, 4), beam_y=7, log=INN_TIMBER,
               fill=INN_FILL)
    for x in range(x0 + 1, x1):
        for z in range(uz0 + 1, z1):
            put(t, x, u_top + 1, z, "minecraft:spruce_planks")
    # The roof of the front range: a hip roof with the ridge along the street.
    ridge = hip_roof(t, x0, x1, 0, 8, u_top + 1, INN_ROOF)
    # The lantern turret over the arch: a base on the ridge, 4 posts round a lantern, and a cap.
    for x in range(5, 8):
        for z in range(3, 6):
            put(t, x, ridge, z, INN_ROOF[2])
    for x, z in ((5, 3), (7, 3), (5, 5), (7, 5)):
        for y in (ridge + 1, ridge + 2):
            put(t, x, y, z, ("minecraft:oak_fence", None))
    hip_roof(t, 5, 7, 3, 5, ridge + 3, INN_ROOF)
    t.set(6, ridge + 4, 4, "minecraft:air")
    put(t, 6, ridge + 3, 4, "minecraft:chiseled_stone_bricks")
    hanging_lantern(t, 6, ridge + 2, 4)
    # Two chimneys at the ends of the range, with smoke.
    for x in (1, 11):
        for y in range(u_top + 1, ridge + 3):
            put(t, x, y, 6, stone_mix(rng, 0.1))
        put(t, x, ridge + 3, 6, LIT_CAMPFIRE)
    # Windows, sign, barrels and lanterns of the street front.
    for x in (2, 10):
        for y in (2, 3):
            put(t, x, y, gz0, pane("minecraft:glass_pane"))
    for x in (2, 6, 10):
        for z in (uz0, z1):
            put(t, x, 6, z, pane("minecraft:glass_pane"))
            put(t, x, 8, z, pane("minecraft:glass_pane"))
    tavern_sign(t, 4, 7, 0)
    tavern_sign(t, 8, 7, 0)
    for x, y in ((1, 1), (2, 1), (1, 2), (11, 1)):
        put(t, x, y, 0, BARREL)
    put(t, 3, 3, 1, wall_torch("north"))
    put(t, 9, 3, 1, wall_torch("north"))
    for z in range(0, d):
        t.set(6, 0, z, "minecraft:dirt_path") if z < 2 or z > z1 else None
    # Doors from the passage: the common room (west) and the kitchen (east).
    door(t, ax0 - 1, 1, 5, "east")
    door(t, ax1 + 1, 1, 5, "west")
    # The common room: the barrels of ale along the west wall, the counter, a table.
    for z in (5, 6):
        put(t, 1, 1, z, BARREL)
    put(t, 1, 2, 6, BARREL)
    put(t, 3, 1, 6, ("minecraft:spruce_slab", {"type": "top", "waterlogged": "false"}))
    put(t, 3, 2, 6, "minecraft:lantern")
    table(t, 2, 3)
    put(t, 3, 1, 3, stair("minecraft:spruce_stairs", "east"))
    put(t, 1, 1, 3, stair("minecraft:spruce_stairs", "west"))
    hanging_lantern(t, 2, g_top, 4)
    # The kitchen: smoker, furnace, work table, water, and the stair to the guest rooms along the east wall. The stair
    # rises to the south, and the floor is open over it.
    put(t, 9, 1, 3, ("minecraft:smoker", {"facing": "south", "lit": "false"}))
    put(t, 10, 1, 3, ("minecraft:furnace", {"facing": "south", "lit": "false"}))
    put(t, 9, 1, 6, "minecraft:crafting_table")
    put(t, 10, 1, 6, ("minecraft:water_cauldron", {"level": "3"}))
    for i, z in enumerate((3, 4, 5, 6)):
        put(t, 11, 1 + i, z, stair("minecraft:spruce_stairs", "south"))
        t.set(11, u_floor, z, "minecraft:air")
    hanging_lantern(t, 9, g_top, 4)
    # Upper floor: guest rooms with pallets and chests, a passage along the back wall.
    for x in (3, 9):
        for z in range(uz0 + 1, 5):
            for y in range(u_floor + 1, u_top + 1):
                put(t, x, y, z, "minecraft:spruce_planks")
    for x, chest_x in ((1, 2), (5, 4), (7, 8), (10, 10)):
        pallet(t, x, u_floor + 1, 2, "red" if x in (5, 7) else "white")
        if chest_x != x:
            put(t, chest_x, u_floor + 1, 2, ("minecraft:chest", {"facing": "south", "type": "single",
                                                                  "waterlogged": "false"}))
    for x in (2, 6, 10):
        hanging_lantern(t, x, u_top, 3)
        hanging_lantern(t, x, u_top, 6)
    for x in (4, 8):
        hanging_lantern(t, x, ridge - 1, 4)
    # The yard behind the range: gravel and cobblestone, a low wall, the stable shed, the well, the barrels.
    for x in range(w):
        for z in range(z1 + 1, d):
            t.set(x, 0, z, "minecraft:gravel" if (x * 3 + z) % 4 == 0 else "minecraft:cobblestone")
    for x in range(w):
        put(t, x, 1, d - 1, "minecraft:cobblestone_wall")
    for z in range(z1 + 1, d - 1):
        put(t, 0, 1, z, "minecraft:cobblestone_wall")
    # The stable shed on the east side: a lean-to on posts with 2 stalls.
    for z in range(z1 + 1, d - 1):
        for y in range(1, 4):
            put(t, 12, y, z, "minecraft:spruce_planks" if y < 3 else (INN_TIMBER, {"axis": "z"}))
    for z in (z1 + 1, 11, 14):
        for y in (1, 2):
            put(t, 9, y, z, ("minecraft:spruce_fence", None))
        put(t, 9, 3, z, (INN_TIMBER, LOG_Y))
    for z in range(z1 + 1, d - 1):
        put(t, 9, 4, z, stair("minecraft:spruce_stairs", "west"))
        put(t, 10, 4, z, stair("minecraft:spruce_stairs", "west"))
        put(t, 11, 4, z, "minecraft:spruce_planks")
        put(t, 12, 4, z, "minecraft:spruce_planks")
        put(t, 11, 5, z, stair("minecraft:spruce_stairs", "west"))
        put(t, 12, 5, z, slab("minecraft:spruce_slab"))
    for z in (9, 12):
        put(t, 11, 1, z, ("minecraft:hay_block", LOG_Y))
    put(t, 11, 1, 15, ("minecraft:water_cauldron", {"level": "3"}))
    for z in (10, 13):
        hanging_lantern(t, 10, 3, z)
    # The well in the yard.
    put(t, 4, 0, 12, ("minecraft:water", {"level": "0"}))
    for x, z in ((3, 11), (5, 11), (3, 13), (5, 13)):
        for y in (1, 2):
            put(t, x, y, z, "minecraft:cobblestone_wall" if y == 1 else ("minecraft:spruce_fence", None))
    for x, z in ((4, 11), (3, 12), (5, 12), (4, 13)):
        put(t, x, 1, z, "minecraft:cobblestone_wall")
    for x in range(3, 6):
        for z in range(11, 14):
            put(t, x, 3, z, slab("minecraft:spruce_slab"))
    put(t, 4, 3, 12, "minecraft:spruce_planks")
    hanging_lantern(t, 4, 2, 12)
    put(t, 4, 0, 12, "minecraft:water")
    t.set(4, 1, 12, "minecraft:air")
    # Barrels and a cart of crates in the yard.
    for x, y, z in ((1, 1, 9), (1, 1, 10), (1, 2, 9), (2, 1, 9), (1, 1, 14), (2, 1, 15)):
        put(t, x, y, z, BARREL)
    put(t, 7, 1, 15, ("minecraft:hay_block", LOG_Y))
    put(t, 6, 1, 14, "minecraft:composter")
    for x, z in ((0, 12), (8, 16)):
        put(t, x, 2, z, "minecraft:lantern")
    t.jigsaw(6, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "tavern_alehouse": CataloguePiece("tavern", tavern_alehouse, {}, type="tavern"),
    "tavern_tall": CataloguePiece("tavern", tavern_tall, {}, type="tavern"),
    "inn_courtyard": CataloguePiece("tavern", inn_courtyard, {}, type="tavern"),
})


# ---------------------------------------------------------------- market halls

# The market halls (village building "market"): the stalls, the market post, the market sign and the caravan yard of
# the market square (see market), under a roof on posts. The ground floor is open on all the sides: the arcade is the
# sign of the type. The workers trade under the roof.
TILE_ROOF = ("minecraft:brick_stairs", "minecraft:brick_slab", "minecraft:bricks")


def market_ground(height, layout="wide", culture=None):
    """The market square of a layout and a culture in a template of a height, with no lamp posts at the corners."""
    square = market(layout, culture)
    t = Template(square.size[0], height, square.size[2])
    t.fill(0, 1, 0, square.size[0] - 1, height - 1, square.size[2] - 1, "minecraft:air")
    for pos, entry in square.blocks.items():
        t.blocks[pos] = entry
    for x in (0, square.size[0] - 1):
        for z in (0, square.size[2] - 1):
            for y in (1, 2, 3):
                t.set(x, y, z, "minecraft:air")
    return t


def hip_roof(t, x0, x1, z0, z1, y, roof):
    """A hip roof over the box x0..x1, z0..z1 with its eaves at the layer y: each ring is 1 block in and 1 layer up,
    with outer corner stairs. A ring of 1 row is the ridge: slabs. Returns the layer of the ridge."""
    stair_name, half_slab, full = roof
    while x0 <= x1 and z0 <= z1:
        if x0 == x1 or z0 == z1:
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    put(t, x, y, z, slab(half_slab))
            return y
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if not (x in (x0, x1) or z in (z0, z1)):
                    continue
                if (x, z) == (x0, z0):
                    state = {**stairs("south"), "shape": "outer_left"}
                elif (x, z) == (x1, z0):
                    state = {**stairs("south"), "shape": "outer_right"}
                elif (x, z) == (x0, z1):
                    state = {**stairs("north"), "shape": "outer_right"}
                elif (x, z) == (x1, z1):
                    state = {**stairs("north"), "shape": "outer_left"}
                elif z == z0:
                    state = stairs("south")
                elif z == z1:
                    state = stairs("north")
                elif x == x0:
                    state = stairs("east")
                else:
                    state = stairs("west")
                put(t, x, y, z, (stair_name, state))
        x0, x1, z0, z1, y = x0 + 1, x1 - 1, z0 + 1, z1 - 1, y + 1
    return y - 1


def hall_post(t, x, z, top, plinth="minecraft:stone_bricks"):
    """A post of a market hall: a stone plinth and a dark oak log up to the layer top."""
    put(t, x, 1, z, plinth)
    for y in range(2, top + 1):
        put(t, x, y, z, (DARK_LOG, LOG_Y))


def market_hall_jettied():
    """Market hall A, the hall on posts (15 x 9, the market plot): the market square under an upper storey of timber
    frame and white daub on dark oak posts. The upper storey holds the room of the guild. A stair on the south side of
    the arcade goes up to it. A hip roof of red tiles (bricks) tops it. The ground floor is open on the 4 sides."""
    t = market_ground(17)
    floor, top = 5, 9
    posts = [(x, 0) for x in (0, 4, 10, 14)] + [(x, 8) for x in (0, 4, 7, 10, 14)] + [(0, 4), (14, 4)]
    for x, z in posts:
        hall_post(t, x, z, floor - 1)
    # Brackets under the beams of the floor, on the 2 sides of the posts of the long sides.
    for x, z in posts:
        if z in (0, 8):
            for dx in (-1, 1):
                if 0 <= x + dx <= 14 and (x + dx, z) not in posts:
                    put(t, x + dx, floor - 1, z, stair("minecraft:dark_oak_stairs", "west" if dx == 1 else "east",
                                                       "top"))
    # The floor of the upper storey, with a frame of dark oak at its edges.
    for x in range(15):
        for z in range(9):
            edge_x, edge_z = x in (0, 14), z in (0, 8)
            put(t, x, floor, z, (DARK_LOG, {"axis": "x"}) if edge_z else (DARK_LOG, {"axis": "z"}) if edge_x
                else "minecraft:spruce_planks")
    # The upper storey: timber frame with white daub, posts over the posts of the arcade, a middle rail.
    frame_wall(t, 0, 14, 0, 8, floor + 1, top, posts=(4, 7, 10, 4), beam_y=7)
    for x in (2, 6, 8, 12):
        for z in (0, 8):
            put(t, x, 8, z, pane("minecraft:glass_pane"))
            put(t, x, 7, z, pane("minecraft:glass_pane"))
    for z in (2, 6):
        put(t, 0, 8, z, pane("minecraft:glass_pane"))
        put(t, 14, 8, z, pane("minecraft:glass_pane"))
    # The roof: a hip roof of red tiles, the ridge along the street.
    hip_roof(t, 0, 14, 0, 8, top + 1, TILE_ROOF)
    # The room of the guild: a long table, benches, a carpet, lanterns. A stair in the arcade goes up to it.
    for x in range(4, 11):
        put(t, x, floor + 1, 4, ("minecraft:spruce_slab", {"type": "top", "waterlogged": "false"}))
        for z in (3, 5):
            put(t, x, floor + 1, z, stair("minecraft:spruce_stairs", "south" if z == 3 else "north"))
    for x in range(1, 14):
        for z in range(1, 8):
            if t.get(x, floor + 1, z) in (None, "minecraft:air") and z in (2, 6):
                put(t, x, floor + 1, z, "minecraft:red_carpet")
    for x in (2, 7, 12):
        for z in range(1, 8):
            put(t, x, top + 1, z, (DARK_LOG, {"axis": "z"}))
    hanging_lantern(t, 7, top, 4)
    for x in (2, 12):
        for z in (2, 6):
            hanging_lantern(t, x, top, z)
    # The stair to the room of the guild: along the south side of the arcade, on a base of planks. The top step is
    # in the upper floor. The upper floor has a hole over the stair for the heads.
    for step, x in enumerate(range(5, 10), start=1):
        for y in range(1, step):
            put(t, x, y, 7, "minecraft:spruce_planks")
        put(t, x, step, 7, stair("minecraft:spruce_stairs", "east"))
        if 1 < step < floor:
            t.set(x, floor, 7, "minecraft:air")
    # Bales of hay fill the bay of the arcade behind the high steps: no light gets into it.
    for x in (8, 9):
        for y in (1, 2):
            put(t, x, y, 8, ("minecraft:hay_block", LOG_Y))
    # Lights of the arcade: lanterns under the floor beams at the corners.
    for x, z in ((1, 1), (13, 1), (1, 7), (13, 7), (7, 1)):
        hanging_lantern(t, x, floor - 1, z)
    return t


def market_halle():
    """Market hall B, the open halle (15 x 9, the market plot): a large hip roof of spruce shingles on a frame of dark
    oak posts on stone plinths, over the market square. The eaves are low and the sides are open. A louvre with a
    small roof stands on the middle of the ridge."""
    t = market_ground(13)
    eave = 4
    posts = [(x, 0) for x in (0, 4, 10, 14)] + [(x, 8) for x in (0, 4, 7, 10, 14)] + [(0, 4), (14, 4)]
    for x, z in posts:
        hall_post(t, x, z, eave - 1)
    # The wall plate: a beam of dark oak on the posts, under the first ring of the roof.
    ridge = hip_roof(t, 0, 14, 0, 8, eave, SPRUCE_ROOF)
    for x in range(1, 14):
        for z in (1, 7):
            put(t, x, eave, z, (DARK_LOG, {"axis": "x"}))
    for z in range(2, 7):
        for x in (1, 13):
            put(t, x, eave, z, (DARK_LOG, {"axis": "z"}))
    # Braces from the posts to the wall plate: stairs upside down on the 2 sides of each post of the long sides.
    for x, z in posts:
        for dx in (-1, 1):
            if 0 < x + dx < 14 and (x + dx, z) not in posts and z in (0, 8):
                put(t, x + dx, eave - 1, z, stair("minecraft:dark_oak_stairs", "west" if dx == 1 else "east",
                                                  "top"))
    # Tie beams across the hall, with lanterns.
    for x in (4, 10):
        for z in range(2, 7):
            put(t, x, eave + 1, z, (DARK_LOG, {"axis": "z"}))
        hanging_lantern(t, x, eave, 4)
    # The louvre on the ridge: a small open box of posts with its own hip roof of slabs.
    for x in (6, 8):
        for z in (3, 5):
            put(t, x, ridge + 1, z, ("minecraft:dark_oak_fence", None))
    for x in range(6, 9):
        for z in range(3, 6):
            put(t, x, ridge, z, "minecraft:spruce_planks")
    hip_roof(t, 6, 8, 3, 5, ridge + 2, SPRUCE_ROOF)
    lantern(t, 7, ridge + 1, 4)
    hanging_lantern(t, 7, ridge - 1, 4)
    for x, z in ((1, 1), (13, 1), (1, 7), (13, 7), (7, 1)):
        hanging_lantern(t, x, eave - 1, z)
    return t


def market_hall_stone():
    """Market hall C, the stone hall (13 x 17, a large plot): an arcade of stone arches on the 4 sides of the ground
    floor, with 6 stalls, the market post and the market sign under it. The upper storey of bricks holds the room of
    the guild, under a slate roof. A stone stair along the back wall goes up to it. The gable faces the street, with
    crow steps and a round window. A forecourt with the caravan rail is in front of the hall."""
    rng = random.Random(2403)
    w, d = 13, 17
    t = open_ground(w, 22, d)
    z0, z1, floor, top = 3, 16, 5, 10
    # Forecourt and hall floor: cobblestone with a border of stone bricks.
    for x in range(w):
        for z in range(d):
            border = x in (0, w - 1) or z in (z0, z1)
            t.set(x, 0, z, "minecraft:stone_bricks" if border else cobble(rng))
    # The caravan rail and the trough in the forecourt.
    for x in (0, 1, 2):
        put(t, x, 1, 1, "minecraft:spruce_fence")
    lantern(t, 0, 2, 1)
    put(t, 4, 1, 1, WATER_CAULDRON)
    put(t, 10, 1, 1, ("minecraft:hay_block", LOG_Y))
    put(t, 12, 1, 1, "minecraft:spruce_fence")
    lantern(t, 12, 2, 1)
    # The piers of the arcade and the arches between them.
    piers_x = (0, 4, 8, 12)
    piers_z = (z0, 6, 9, 12, z1)
    for x in range(w):
        for z in range(z0, z1 + 1):
            side = x in (0, w - 1)
            end = z in (z0, z1)
            if not (side or end):
                continue
            pier = (side and z in piers_z) or (end and x in piers_x)
            if pier:
                for y in range(1, floor):
                    put(t, x, y, z, rubble(rng, 0.15) if y == 1 else stone_mix(rng, 0.1))
            else:
                put(t, x, floor - 1, z, stone_mix(rng, 0.1))
    for x in range(w):
        for z in range(z0, z1 + 1):
            if t.get(x, floor - 1, z) in (None, "minecraft:air") or t.get(x, 3, z) not in (None, "minecraft:air"):
                continue
            side = x in (0, w - 1)
            end = z in (z0, z1)
            if side and (z - 1 in piers_z or z + 1 in piers_z):
                facing = "south" if z - 1 in piers_z else "north"
                put(t, x, 3, z, stair("minecraft:stone_brick_stairs", facing, "top"))
            elif end and (x - 1 in piers_x or x + 1 in piers_x):
                facing = "east" if x - 1 in piers_x else "west"
                put(t, x, 3, z, stair("minecraft:stone_brick_stairs", facing, "top"))
    # The floor of the upper storey, with a stone band at the edge.
    for x in range(w):
        for z in range(z0, z1 + 1):
            edge = x in (0, w - 1) or z in (z0, z1)
            put(t, x, floor, z, "minecraft:polished_andesite" if edge else "minecraft:spruce_planks")
    # Upper storey: brick walls with stone quoins and windows with stone sills.
    for x in range(w):
        for z in range(z0, z1 + 1):
            if not (x in (0, w - 1) or z in (z0, z1)):
                continue
            corner = x in (0, w - 1) and z in (z0, z1)
            for y in range(floor + 1, top + 1):
                put(t, x, y, z, "minecraft:stone_bricks" if corner and y % 2 == 0 else "minecraft:bricks")
    for z in (5, 7, 10, 11, 14):
        for x in (0, w - 1):
            for y in (7, 8):
                put(t, x, y, z, pane("minecraft:glass_pane"))
    for x in (2, 4, 8, 10):
        for y in (7, 8):
            put(t, x, y, z0, pane("minecraft:glass_pane"))
            put(t, x, y, z1, pane("minecraft:glass_pane"))
    # A slate roof along z, the gable to the street.
    ridge = gable_roof(t, 0, w - 1, z0, z1, top + 1, roof=ROOF_TILES, rise=1)
    # The crow-stepped gables: the gable walls rise above the roof in steps, with a round window.
    for z in (z0, z1):
        for x in range(0, w):
            ring = min(x, w - 1 - x)
            step_top = top + 1 + ring + (1 if ring % 2 == 0 else 0)
            for y in range(top + 1, step_top + 1):
                put(t, x, y, z, "minecraft:bricks")
            if ring % 2 == 0:
                put(t, x, step_top + 1, z, slab("minecraft:stone_brick_slab"))
        for x, y in ((6, 13), (5, 14), (6, 14), (7, 14), (6, 15)):
            put(t, x, y, z, pane("minecraft:yellow_stained_glass_pane" if (x, y) == (6, 14) else "minecraft:glass_pane"))
    put(t, 6, ridge + 2, z0, "minecraft:stone_brick_wall")
    # The market under the arcade: the post in the middle, the sign in front of it, 6 stalls.
    px, pz = 6, 9
    t.set(px, 0, pz, "minecraft:chiseled_stone_bricks")
    for y in (1, 2, 3):
        put(t, px, y, pz, ("minecraft:stripped_spruce_log", LOG_Y))
    lantern(t, px, 4, pz)
    building_sign(t, px, 1, pz - 1, "market")
    for (x0, sz0, facing), color in zip(((1, 4, "east"), (1, 8, "east"), (1, 12, "east"), (9, 4, "west"),
                                         (9, 8, "west"), (9, 12, "west")), AWNINGS + AWNINGS):
        stall(t, x0, sz0, facing, color)
    # The room of the guild: a long table with benches and lanterns. A stair in the back of the hall goes up to it.
    for z in range(7, 14):
        put(t, 6, floor + 1, z, ("minecraft:spruce_slab", {"type": "top", "waterlogged": "false"}))
        for x in (5, 7):
            put(t, x, floor + 1, z, stair("minecraft:spruce_stairs", "east" if x == 5 else "west"))
    for x in (3, 9):
        for z in (5, 9, 13):
            hanging_lantern(t, x, top, z)
    for z in (5, 9, 13):
        for x in range(1, w - 1):
            put(t, x, top + 1, z, (DARK_LOG, {"axis": "x"}))
    hanging_lantern(t, 6, ridge - 1, 9)
    # The stair to the room of the guild: along the back wall, from the middle aisle up to the east corner, on a base
    # of stone. The top step is in the upper floor. The upper floor has a hole over the stair for the heads.
    for step, x in enumerate(range(7, w - 1), start=1):
        for y in range(1, step):
            put(t, x, y, 15, stone_mix(rng, 0.1))
        put(t, x, step, 15, stair("minecraft:stone_brick_stairs", "east"))
        if 1 < step < floor:
            t.set(x, floor, 15, "minecraft:air")
    # The base of the stair closes the arch behind it: a lantern hangs in this arch.
    hanging_lantern(t, 10, 3, z1)
    # Lights of the arcade.
    for x, z in ((2, 4), (10, 4), (2, 15), (6, 6), (6, 13), (2, 9), (10, 9)):
        hanging_lantern(t, x, floor - 1, z)
    t.jigsaw(6, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "market_hall_jettied": CataloguePiece("market", market_hall_jettied, {"market": 0}, type="market"),
    "market_halle": CataloguePiece("market", market_halle, {"market": 0}, type="market"),
    "market_hall_stone": CataloguePiece("market", market_hall_stone, {"market": 0}, type="market"),
})


# The herbalist cottages (the forager): a deep eave with herbs that dry under it (hanging roots and spore blossoms),
# raised beds of many herbs and flowers in a walled garden, the brewing stand and the cauldron. Each cottage is the
# house-workshop of the forager: 2 beds and the job sign.
FORAGER = ("forager", "minecraft:red_mushroom")
# The emblem of the job sign of the herbalist cottages: a mortar and a leaf, in place of the mushroom of the forager.
HERBALIST = "folkhold_blocks:herbalist"
# The herbs of the raised beds, in the order of the beds.
HERBS = ("minecraft:allium", "minecraft:azure_bluet", "minecraft:cornflower", "minecraft:oxeye_daisy",
         "minecraft:lily_of_the_valley", "minecraft:fern", "minecraft:poppy", "minecraft:dandelion",
         "minecraft:blue_orchid", "minecraft:red_tulip", "minecraft:white_tulip", "minecraft:torchflower")
HERB_SOIL = ("minecraft:podzol", {"snowy": "false"})
# The herbs that dry under an eave: they hang from the block above them.
DRYING = ("minecraft:hanging_roots", "minecraft:spore_blossom")


def raised_bed(t, x0, z0, x1, z1, start=0):
    """A raised bed: a frame of spruce slabs around soil at the layer 1, with a herb on each soil block. Returns the
    index of the next herb."""
    k = start
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 1, z, *HERB_SOIL)
            t.set(x, 2, z, HERBS[k % len(HERBS)])
            k += 1
    return k


def drying_herbs(t, positions):
    """Herbs that hang under an eave: hanging roots and spore blossoms in turn, with a chain now and then."""
    for k, (x, y, z) in enumerate(positions):
        t.set(x, y, z, DRYING[k % 2], {"waterlogged": "false"} if DRYING[k % 2].endswith("roots") else None)


def garden_wall(t, rng, cells):
    """A low wall of mossy cobblestone walls on the positions, at the layer 1."""
    for (x, z) in cells:
        t.set(x, 1, z, "minecraft:mossy_cobblestone_wall" if rng.random() < 0.5 else "minecraft:cobblestone_wall")


def timber_box(t, rng, x0, z0, x1, z1, top, daub="minecraft:calcite", posts=()):
    """The walls of a timber frame box: a rubble course at the layer 1, daub, logs at the corners and at the x or z of
    posts, a beam at the layer top."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not (x in (x0, x1) or z in (z0, z1)):
                continue
            corner = x in (x0, x1) and z in (z0, z1)
            for y in range(1, top + 1):
                if corner or (x, z) in posts:
                    t.set(x, y, z, STRIPPED, LOG_Y)
                elif y == top:
                    t.set(x, y, z, STRIPPED, {"axis": "x" if z in (z0, z1) else "z"})
                elif y == 1:
                    t.set(x, y, z, rubble(rng))
                else:
                    t.set(x, y, z, daub)


def garden_cottage(home=True):
    """Herbalist A, the garden cottage (9 x 9): a long low cottage at the back of a walled herb garden. The roof is
    steep, with its eaves to the street, and the front eave is 2 blocks deep: a porch where the herbs dry. A path goes
    from the gap in the garden wall to the door, between 2 raised beds."""
    rng = random.Random(1301)
    t = open_ground(9, 12, 9)
    for x in range(9):
        for z in range(9):
            t.set(x, 0, z, *GRASS)
    # The cottage: x 1..7, z 5..8.
    for x in range(1, 8):
        for z in range(5, 9):
            t.set(x, 0, z, rubble(rng) if x in (1, 7) or z in (5, 8) else "minecraft:spruce_planks")
    timber_box(t, rng, 1, 5, 7, 8, 4, posts={(4, 8)})
    # Roof: ridge along x, rise 2. Rows z 3..8: the front eave (z 3, 4) is a porch.
    gable_roof(t, 3, 8, 0, 8, 4, ROOF_DARK, rise=2, along="x")
    for x in (1, 7):
        gable_wall(t, 3, 8, x, 4, 2, lambda p: ("minecraft:calcite", None), along="x")
    # The front wall goes up under the roof (z 5), and the gables get a center post.
    for x in range(1, 8):
        for y in (5, 6):
            if t.get(x, y, 5) in ("minecraft:air", None):
                t.set(x, y, 5, "minecraft:calcite")
    for x in (1, 7):
        t.set(x, 5, 6, STRIPPED, LOG_Y)
        t.set(x, 6, 6, STRIPPED, LOG_Y)
    # A dormer in the middle of the front slope, open to the room.
    for z in (3, 4):
        for x in (3, 4, 5):
            for y in range(4, 9):
                if y > 4 or z == 4:
                    t.set(x, y, z, "minecraft:air")
    log_post(t, 3, 4, 5, 6)
    log_post(t, 5, 4, 5, 6)
    t.set(4, 5, 4, "minecraft:glass_pane")
    t.set(4, 6, 4, STRIPPED, {"axis": "x"})
    t.set(4, 5, 5, "minecraft:air")
    t.set(4, 6, 5, "minecraft:air")
    for z in (3, 4):
        t.set(3, 7, z, ROOF_DARK[0], stairs("east"))
        t.set(5, 7, z, ROOF_DARK[0], stairs("west"))
        t.set(4, 8, z, *slab(ROOF_DARK[1]))
        t.set(4, 7, z, "minecraft:calcite") if z == 4 else None
    t.set(3, 4, 3, ROOF_DARK[0], stairs("south"))
    t.set(5, 4, 3, ROOF_DARK[0], stairs("south"))
    t.set(4, 4, 3, ROOF_DARK[0], stairs("south"))
    t.set(3, 4, 4, "minecraft:calcite")
    t.set(5, 4, 4, "minecraft:calcite")
    t.set(4, 4, 4, "minecraft:calcite")
    # The eave of the porch: herbs dry under the stairs (z 3) and under the blocks (z 4).
    for x in (0, 8):
        log_post(t, x, 3, 1, 3, SPRUCE_LOG)
    drying_herbs(t, [(x, 3, 3) for x in (1, 2, 3, 5, 6, 7)] + [(x, 4, 4) for x in (2, 6)])
    # The porch floor and the door.
    for x in range(0, 9):
        t.set(x, 0, 4, "minecraft:spruce_planks")
        t.set(x, 0, 3, "minecraft:coarse_dirt")
    door(t, 4, 1, 5, "north")
    t.set(4, 3, 5, STRIPPED, {"axis": "x"})
    for x in (2, 6):
        t.set(x, 2, 5, "minecraft:glass_pane")
    t.set(2, 3, 5, "minecraft:spruce_trapdoor", {"facing": "north", "half": "top", "open": "false",
                                                  "powered": "false", "waterlogged": "false"})
    t.set(6, 3, 5, "minecraft:spruce_trapdoor", {"facing": "north", "half": "top", "open": "false",
                                                  "powered": "false", "waterlogged": "false"})
    for z in (6, 7):
        t.set(7, 2, z, "minecraft:glass_pane")
    t.set(1, 2, 7, "minecraft:glass_pane")
    # The porch: a barrel of finds and a composter.
    t.set(1, 1, 4, *BARREL)
    t.set(7, 1, 4, "minecraft:composter", {"level": "0"})
    # The garden: z 0..2, a low wall with a gap at x = 3..5, 2 raised beds, lanterns on the gate posts.
    garden_wall(t, rng, [(x, 0) for x in range(9) if x not in (2, 3, 4, 5, 6)] + [(0, z) for z in (1, 2)]
                + [(8, z) for z in (1, 2)])
    for x in (2, 6):
        t.set(x, 1, 0, "minecraft:mossy_cobblestone")
        t.set(x, 2, 0, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    k = raised_bed(t, 1, 1, 3, 2)
    raised_bed(t, 5, 1, 7, 2, k)
    for z in range(0, 5):
        t.set(4, 0, z, "minecraft:dirt_path")
    # Inside: 2 beds along the back wall, the cauldron and the brewing stand, a lantern.
    if home:
        bed_at(t, 2, 1, 7, HOME_BED_COLOR, "east")
        bed_at(t, 6, 1, 7, HOME_BED_COLOR, "west")
    t.set(2, 1, 6, "minecraft:water_cauldron", {"level": "3"})
    t.set(6, 1, 6, "minecraft:brewing_stand", {"has_bottle_0": "false", "has_bottle_1": "false",
                                               "has_bottle_2": "false"})
    t.set(4, 6, 6, *HANGING_LANTERN)
    # A short stone chimney on the west gable.
    for y in range(1, 10):
        for z in (7, 8):
            t.set(0, y, z, rubble(rng) if y < 4 else stone_mix(rng))
    # The job sign stands on the garden wall east of the gate: the street sees it over the flowers.
    job_sign(t, 7, 2, 0, *FORAGER, facing="north", emblem=HERBALIST) if home else None
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def glasshouse_cottage(home=True):
    """Herbalist B, the apothecary with a glasshouse (9 x 9): a narrow cottage with a very steep gable to the street
    and a roof that goes 2 blocks out over the front, where the herbs dry. A small glasshouse of herbs stands on the
    east side, and raised beds fill the back of the plot."""
    rng = random.Random(1302)
    t = open_ground(9, 13, 9)
    # The cottage: x 1..5, z 2..7.
    for x in range(1, 6):
        for z in range(2, 8):
            t.set(x, 0, z, rubble(rng) if x in (1, 5) or z in (2, 7) else "minecraft:spruce_planks")
    timber_box(t, rng, 1, 2, 5, 7, 4, posts={(1, 4), (5, 4), (1, 5), (5, 5)})
    gable_roof(t, 0, 6, 0, 8, 4, ROOF_DARK, rise=2, hollow_ridge=True)
    for z in (2, 7):
        gable_wall(t, 0, 6, z, 4, 2, lambda p: ("minecraft:calcite", None), hollow_ridge=True)
        log_post(t, 3, z, 5, 8)
        t.set(2, 6, z, STRIPPED, {"axis": "x"})
        t.set(4, 6, z, STRIPPED, {"axis": "x"})
    t.set(3, 6, 2, "minecraft:glass_pane")
    t.set(3, 7, 2, "minecraft:glass_pane")
    t.set(3, 6, 7, "minecraft:glass_pane")
    # Herbs dry under the deep front roof: under the eaves and under the first blocks of each slope.
    drying_herbs(t, [(0, 3, 0), (0, 3, 1), (6, 3, 0), (6, 3, 1), (1, 4, 0), (5, 4, 1), (1, 4, 1), (5, 4, 0),
                     (2, 6, 0), (4, 6, 0)])
    for z in (0, 1):
        t.set(3, 0, z, "minecraft:dirt_path")
    # Door and windows.
    door(t, 3, 1, 2, "north")
    t.set(3, 3, 2, STRIPPED, {"axis": "x"})
    for x in (2, 4):
        t.set(x, 2, 2, "minecraft:glass_pane")
    t.set(1, 2, 3, "minecraft:glass_pane")
    t.set(1, 2, 6, "minecraft:glass_pane")
    t.set(5, 2, 6, "minecraft:glass_pane")
    # The glasshouse: x 6..8, z 1..5, a stone course, glass walls and a glass roof on a spruce frame.
    for x in range(6, 9):
        for z in range(1, 6):
            edge = x in (6, 8) or z in (1, 5)
            if edge:
                t.set(x, 0, z, "minecraft:cobblestone")
                t.set(x, 1, z, "minecraft:cobblestone")
                corner = x in (6, 8) and z in (1, 5)
                t.set(x, 2, z, SPRUCE_LOG if corner else "minecraft:glass_pane", LOG_Y if corner else None)
                t.set(x, 3, z, SPRUCE_LOG if corner else "minecraft:glass_pane", LOG_Y if corner else None)
            else:
                t.set(x, 0, z, *HERB_SOIL)
            t.set(x, 4, z, "minecraft:glass" if not (x in (6, 8) or z in (1, 5)) else "minecraft:spruce_slab",
                  None if not (x in (6, 8) or z in (1, 5)) else {"type": "bottom", "waterlogged": "false"})
    for z in (2, 3, 4):
        t.set(7, 1, z, HERBS[z + 4])
    t.set(7, 3, 3, *HANGING_LANTERN)
    t.set(7, 1, 1, "minecraft:spruce_door", {"facing": "north", "half": "lower", "hinge": "left", "open": "false",
                                              "powered": "false"})
    t.set(7, 2, 1, "minecraft:spruce_door", {"facing": "north", "half": "upper", "hinge": "left", "open": "false",
                                              "powered": "false"})
    # The back garden: raised beds and a low wall.
    garden_wall(t, rng, [(x, 8) for x in range(9)] + [(8, 6), (8, 7), (0, 8)])
    raised_bed(t, 6, 6, 7, 7, 2)
    t.set(0, 1, 2, "minecraft:composter", {"level": "0"})
    t.set(2, 1, 4, *BARREL)
    # Inside: 2 beds against the back wall, the brewing stand, the cauldron, a barrel, a lantern.
    if home:
        bed_at(t, 2, 1, 5, HOME_BED_COLOR, "south")
        bed_at(t, 4, 1, 5, HOME_BED_COLOR, "south")
    t.set(2, 1, 3, "minecraft:brewing_stand", {"has_bottle_0": "false", "has_bottle_1": "false",
                                               "has_bottle_2": "false"})
    t.set(4, 1, 3, "minecraft:water_cauldron", {"level": "3"})
    t.set(3, 9, 4, *HANGING_LANTERN)
    if home:
        job_sign(t, 1, 1, 0, *FORAGER, emblem=HERBALIST)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def witch_cone(t, cx, cz, y, roof=ROOF_DARK):
    """A pointed cap on an octagon of 5: a ring of 5 stairs at the layer y, a ring of 3 stairs above it and a slab in
    the middle of this ring. A builder on a scaffolding in the middle of the room reaches each block."""
    stair, half_slab, _ = roof
    for size, level in ((5, y), (3, y + 1)):
        x0, z0 = cx - size // 2, cz - size // 2
        for dx in range(size):
            for dz in range(size):
                if dx in (0, size - 1) or dz in (0, size - 1):
                    t.set(x0 + dx, level, z0 + dz, stair, roof_stairs(dx, dz, 0, size - 1)[1])
    t.set(cx, y + 1, cz, *slab(half_slab))


def tower_cottage(home=True):
    """Herbalist C, the cottage with a tower room (9 x 9): an octagonal tower near the street corner with a tall
    pointed cap (the brewing room), a low cottage behind it with the beds, and a walled herb garden in front of the
    cottage. The tower has a stone base and white daub walls. Herbs dry under the brim of the cap and under the eave of
    the cottage. The street row stays free in front of the entrance."""
    rng = random.Random(1303)
    t = open_ground(9, 16, 9)
    # The cottage: x 0..6, z 5..8, a low gable roof along x.
    for x in range(0, 7):
        for z in range(5, 9):
            t.set(x, 0, z, rubble(rng) if x in (0, 6) or z in (5, 8) else "minecraft:spruce_planks")
    timber_box(t, rng, 0, 5, 6, 8, 3, posts={(3, 8)})
    for x in range(0, 7):
        for z, y, facing in ((4, 3, "south"), (5, 4, "south"), (6, 5, "south"), (7, 5, "north"), (8, 4, "north")):
            t.set(x, y, z, ROOF_DARK[0], stairs(facing))
    for x in (0, 6):
        t.set(x, 4, 6, STRIPPED, LOG_Y)
        t.set(x, 4, 7, "minecraft:calcite")
    # The tower: an octagon of 5 at x 4..8, z 1..5, a stone base, white daub, a band of logs, the pointed cap.
    cells = {(4 + dx, 1 + dz) for dx, dz in octagon(5)}
    ring = ring_of(cells)
    for (x, z) in cells:
        t.set(x, 0, z, rubble(rng) if (x, z) in ring else "minecraft:spruce_planks")
    for (x, z) in ring:
        for y in range(1, 7):
            if y < 3:
                t.set(x, y, z, rubble(rng, 0.35))
            elif y < 6:
                t.set(x, y, z, "minecraft:calcite")
            else:
                t.set(x, y, z, STRIPPED, LOG_Y)
    # The room is open up to the cap: the scaffolding of the builders goes up in its middle.
    witch_cone(t, 6, 3, 7)
    # Herbs dry under the brim of the cap, at the 4 corners of the tower.
    drying_herbs(t, [(4, 6, 1), (8, 6, 1), (8, 6, 5), (4, 6, 5)])
    for z in (1, 5):
        t.set(8, 1, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Doors: the tower to the street, the tower to the cottage, the cottage to the garden.
    door(t, 6, 1, 1, "north")
    t.set(6, 3, 1, "minecraft:stone_bricks")
    t.set(5, 1, 5, "minecraft:air")
    t.set(5, 2, 5, "minecraft:air")
    door(t, 2, 1, 5, "north")
    # Windows.
    t.set(8, 3, 3, "minecraft:glass_pane")
    t.set(4, 3, 3, "minecraft:glass_pane")
    t.set(6, 4, 1, "minecraft:glass_pane")
    t.set(0, 2, 6, "minecraft:glass_pane")
    t.set(4, 2, 8, "minecraft:glass_pane")
    # Herbs dry under the eave of the cottage (z 4).
    drying_herbs(t, [(x, 2, 4) for x in (0, 1, 3)])
    # The garden: x 0..3, z 0..3, a low wall, 2 raised beds, a path to the door.
    garden_wall(t, rng, [(0, 0), (1, 0), (0, 1), (0, 2), (0, 3)])
    raised_bed(t, 1, 1, 1, 3)
    raised_bed(t, 3, 2, 3, 3, 3)
    for z in range(0, 5):
        t.set(2, 0, z, "minecraft:dirt_path")
    # The tower room: the brewing stand, the cauldron, the composter; the cottage: beds, a barrel.
    t.set(7, 1, 3, "minecraft:brewing_stand", {"has_bottle_0": "false", "has_bottle_1": "false",
                                               "has_bottle_2": "false"})
    t.set(7, 1, 4, "minecraft:water_cauldron", {"level": "3"})
    t.set(5, 1, 3, "minecraft:composter", {"level": "0"})
    t.set(5, 3, 3, *wall_torch("east"))
    if home:
        bed_at(t, 1, 1, 6, HOME_BED_COLOR, "south")
        bed_at(t, 3, 1, 6, HOME_BED_COLOR, "south")
    t.set(4, 1, 7, *BARREL)
    t.set(3, 4, 7, *HANGING_LANTERN)
    if home:
        job_sign(t, 7, 1, 0, *FORAGER, emblem=HERBALIST)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    f"herbalist_{name}": CataloguePiece("herbalist", build, {"jobs": 1})
    for name, build in (("garden", garden_cottage), ("glasshouse", glasshouse_cottage), ("tower", tower_cottage))
})
CATALOGUE_REPLACES.add("job_forager")


# The stables (the rancher): a long low building with a row of stall doors (a closed fence gate under an open
# trapdoor), a hay loft with a hoist beam in the gable, water troughs and a fenced paddock with a gate. The paddock is
# the pen of the rancher: the hay block in it is under the open sky, and the heart of the village puts the cows in it
# (see VillagePens). Each stable is the house-workshop of the rancher: 2 beds and the job sign.
RANCHER = ("rancher", "minecraft:lead")
SMOKER = ("minecraft:smoker", {"facing": "east", "lit": "false"})


def stall_door(t, x, z, facing):
    """A stall door at (x, 1, z): a closed fence gate, and an open trapdoor above it (the top half of the door)."""
    t.set(x, 1, z, "minecraft:spruce_fence_gate",
          {"facing": facing, "in_wall": "false", "open": "false", "powered": "false"})
    t.set(x, 2, z, "minecraft:spruce_trapdoor",
          {"facing": facing, "half": "top", "open": "true", "powered": "false", "waterlogged": "false"})


def gambrel_roof(t, x0, x1, z0, z1, y, roof=ROOF_DARK, along="z"):
    """A barn roof over x0..x1 across (odd width): the 2 lower rings rise 2 blocks each, the upper rings rise 1 block.
    Returns the layer of the top."""
    stair, half_slab, full = roof

    def put(a, yy, b, name, props=None):
        t.set(*((a, yy, b) if along == "z" else (b, yy, a)), name, props)

    low_side, high_side = ("east", "west") if along == "z" else ("south", "north")
    left, right, ring, level = x0, x1, 0, y
    while left <= right:
        rise = 2 if 1 <= ring <= 2 else 1
        if ring:
            level += rise
        for b in range(z0, z1 + 1):
            for k in range(1, rise):
                put(left, level - k, b, full)
                put(right, level - k, b, full)
            if left == right:
                put(left, level, b, *slab(half_slab))
            else:
                put(left, level, b, stair, stairs(low_side))
                put(right, level, b, stair, stairs(high_side))
        left, right, ring = left + 1, right - 1, ring + 1
    return level


def gambrel_wall(t, x0, x1, z, y, block, along="z"):
    """The wall under a gambrel roof (see gambrel_roof) at the row z, from the layer y + 1."""
    heights = {}
    left, right, ring, level = x0, x1, 0, y
    while left <= right:
        rise = 2 if 1 <= ring <= 2 else 1
        if ring:
            level += rise
        heights[left] = heights[right] = level - (rise - 1)
        left, right, ring = left + 1, right - 1, ring + 1
    for a in range(x0 + 1, x1):
        for yy in range(y + 1, heights[a]):
            pos = (a, yy, z) if along == "z" else (z, yy, a)
            if t.get(*pos) in (None, "minecraft:air"):
                t.set(*pos, *(block(pos) if callable(block) else (block, None)))


def closed_trough(t, x, z):
    """A water trough at (x, 1, z), with a panel (an open trapdoor) on each free side: no water flows out."""
    t.set(x, 1, z, *WATER_SLAB)
    for facing, (dx, dz) in SIDES.items():
        if t.get(x + dx, 1, z + dz) in ("minecraft:air", None):
            t.set(x + dx, 1, z + dz, *trapdoor("spruce", facing, is_open=True))


def paddock(t, x0, z0, x1, z1, gate, hay, trough):
    """A paddock: a fence around x0..x1, z0..z1 at the layer 1 (the sides that are not walls), a fence gate at gate
    (x, z, facing), the hay block at hay and a water trough at trough (see closed_trough). The ground is grass with a path of coarse
    dirt."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            edge = x in (x0, x1) or z in (z0, z1)
            if edge and t.get(x, 1, z) in ("minecraft:air", None):
                t.set(x, 1, z, "minecraft:spruce_fence")
            if not edge:
                t.set(x, 0, z, *GRASS)
    gx, gz, facing = gate
    t.set(gx, 1, gz, "minecraft:spruce_fence_gate",
          {"facing": facing, "in_wall": "false", "open": "false", "powered": "false"})
    t.set(hay[0], 1, hay[1], "minecraft:hay_block", LOG_Y)
    closed_trough(t, *trough)


def stable_barn(home=True):
    """Stables A, the stable barn (9 x 9): a paddock at the street and the barn behind it, with its gable to the street.
    The barn has low eaves under a gambrel roof, a wide double door of dark oak, a stall door to the paddock, and a hay
    door in the gable with a hoist beam and a hanging hay bale. Inside: 3 stalls with half doors on the west side of
    the aisle, the beds of the stablemaster on the east side. The street row has a hitching rail and a water
    trough."""
    rng = random.Random(1401)
    t = open_ground(9, 13, 9)
    # The barn: x 0..8, z 4..8, low walls y 1..3, planks with a frame, a rubble course.
    z0, z1 = 4, 8
    for x in range(9):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, rubble(rng) if x in (0, 8) or z in (z0, z1) else "minecraft:spruce_planks")
    for x in range(9):
        for z in range(z0, z1 + 1):
            if not (x in (0, 8) or z in (z0, z1)):
                continue
            corner = x in (0, 8) and z in (z0, z1)
            jamb = z == z0 and x in (2, 7) or z == z1 and x in (2, 6)
            for y in range(1, 4):
                if corner or jamb or (x in (0, 8) and z == 6):
                    t.set(x, y, z, STRIPPED, LOG_Y)
                elif y == 3:
                    t.set(x, y, z, STRIPPED, {"axis": "x" if z in (z0, z1) else "z"})
                elif y == 1:
                    t.set(x, y, z, rubble(rng))
                else:
                    t.set(x, y, z, "minecraft:spruce_planks")
    # The gambrel roof comes down to the layer 3. It goes 1 block out over the paddock.
    top = gambrel_roof(t, 0, 8, z0 - 1, z1, 3)
    for z in (z0, z1):
        gambrel_wall(t, 0, 8, z, 3, lambda p: ("minecraft:spruce_planks", None))
    # The wide double door: 2 dark oak doors between 2 leaves of dark oak trapdoors, 4 blocks wide and 3 high, under
    # a lintel.
    for x in (3, 4, 5, 6):
        for y in (1, 2, 3):
            if x in (4, 5) and y < 3:
                continue
            t.set(x, y, z0, *trapdoor("dark_oak", "south", is_open=True))
        t.set(x, 4, z0, STRIPPED, {"axis": "x"})
    wood_door(t, 4, 1, z0, "north", "dark_oak", "left")
    wood_door(t, 5, 1, z0, "north", "dark_oak", "right")
    # The hay door in the gable, with its 2 leaves open against the wall, the hay of the loft behind it and the hoist
    # beam over it. A hay bale hangs from the beam on a chain.
    for y in (5, 6):
        t.set(4, y, z0, "minecraft:air")
        for x in (3, 5):
            t.set(x, y, z0, STRIPPED, LOG_Y)
            t.set(x, y, z0 - 1, *trapdoor("dark_oak", "north", is_open=True))
    t.set(4, 7, z0, STRIPPED, {"axis": "x"})
    t.set(4, 4, z0 + 1, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    t.set(4, 5, z0 + 1, "minecraft:hay_block", LOG_Y)
    t.set(4, 8, z0, STRIPPED, {"axis": "z"})
    t.set(4, 8, z0 - 1, STRIPPED, {"axis": "z"})
    t.set(4, 7, z0 - 1, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(4, 6, z0 - 1, "minecraft:hay_block", LOG_Y)
    # The loft floor (y 4) over the stalls, with hay bales.
    for x in (2, 3):
        for z in range(z0 + 1, z1):
            t.set(x, 4, z, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    for (x, z) in ((2, 5), (2, 6), (3, 5), (2, 7)):
        t.set(x, 5, z, "minecraft:hay_block", LOG_Y)
    # A stall door to the paddock, in front of the first stall, and a window on each side.
    stall_door(t, 1, z0, "north")
    t.set(8, 2, 7, "minecraft:glass_pane")
    t.set(0, 2, 7, "minecraft:glass_pane")
    # Stalls on the west side: half doors on the aisle (x = 3), dividers of fences.
    for z in (5, 7):
        stall_door(t, 3, z, "east")
    t.set(3, 1, 6, "minecraft:spruce_fence")
    t.set(3, 2, 6, "minecraft:spruce_fence")
    for x in (1, 2):
        t.set(x, 1, 6, "minecraft:spruce_fence")
    t.set(1, 1, 5, "minecraft:hay_block", LOG_Y)
    closed_trough(t, 1, 7)
    # The stablemaster on the east side: 2 beds and the smoker (the work block).
    if home:
        bed_at(t, 7, 1, 6, HOME_BED_COLOR, "south")
        bed_at(t, 5, 1, 6, HOME_BED_COLOR, "south")
    t.set(7, 1, 5, *SMOKER)
    t.set(4, top - 1, 6, *HANGING_LANTERN)
    # The paddock at the street (x 0..8, z 1..3): a fence with an opening in front of the door, a hay bale and a water
    # trough. Hay and a fence close the trough on its free sides: no water flows out. The ground is grass with a path
    # of coarse dirt to the door.
    for x in range(9):
        for z in range(1, z0):
            t.set(x, 0, z, *GRASS)
            if x in (0, 8) or z == 1:
                t.set(x, 1, z, "minecraft:spruce_fence")
        if x in (4, 5):
            t.set(x, 1, 1, "minecraft:air")
            for z in range(1, z0):
                t.set(x, 0, z, "minecraft:coarse_dirt")
    t.set(1, 1, 3, "minecraft:hay_block", LOG_Y)
    t.set(7, 1, 3, *WATER_SLAB)
    t.set(6, 1, 3, "minecraft:hay_block", LOG_Y)
    t.set(7, 1, 2, "minecraft:spruce_fence")
    for x in (3, 6):
        t.set(x, 2, 1, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # The street row: the sign, a trough and a lantern post.
    if home:
        job_sign(t, 6, 1, 0, *RANCHER)
    for x in (0, 8):
        t.set(x, 0, 0, "minecraft:cobblestone")
        t.set(x, 1, 0, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # A hitching rail and a water trough on the street row.
    t.set(1, 1, 0, "minecraft:spruce_fence")
    t.set(2, 1, 0, "minecraft:water_cauldron", {"level": "3"})
    t.set(4, 0, 0, "minecraft:dirt_path")
    t.set(5, 0, 0, "minecraft:dirt_path")
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def log_wall(t, rng, x0, z0, x1, z1, top, posts=()):
    """The walls of a Valeholm stable: a rubble course, horizontal spruce logs along each wall, stripped logs at the
    corners and at posts, a beam of stripped logs at the layer top."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if not (x in (x0, x1) or z in (z0, z1)):
                continue
            corner = x in (x0, x1) and z in (z0, z1)
            along = {"axis": "x" if z in (z0, z1) else "z"}
            for y in range(1, top + 1):
                if corner or (x, z) in posts:
                    t.set(x, y, z, STRIPPED, LOG_Y)
                elif y == top:
                    t.set(x, y, z, STRIPPED, along)
                elif y == 1:
                    t.set(x, y, z, rubble(rng, 0.4))
                else:
                    t.set(x, y, z, SPRUCE_LOG, along)


def side_stable(home=True):
    """Stables B, the side stable (17 x 10, the wide plots of Valeholm): a long low stable with its long side to the
    street and a row of 4 stall doors on it. The hay loft is in the west gable, with a hay door and a hoist beam. The
    paddock is on the east side (x 12..16), with its gate on the street side."""
    rng = random.Random(1402)
    t = open_ground(17, 11, 10)
    x0, x1, z0, z1 = 1, 11, 1, 6
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, rubble(rng) if x in (x0, x1) or z in (z0, z1) else "minecraft:spruce_planks")
    log_wall(t, rng, x0, z0, x1, z1, 4, posts={(3, 1), (5, 1), (7, 1), (9, 1), (6, 6)})
    gable_roof(t, 0, 7, 0, 12, 4, ROOF_DARK, along="x")
    for x in (x0, x1):
        gable_wall(t, 0, 7, x, 4, 1, lambda p: ("minecraft:spruce_planks", None), along="x")
    # The stall doors on the street side, and the stalls behind them: a divider of fences between 2 stalls, hay
    # and a trough of water in each stall, a fence on the side of the aisle.
    for k, x in enumerate((2, 4, 6, 8)):
        stall_door(t, x, z0, "north")
        t.set(x, 1, 2, "minecraft:hay_block", LOG_Y) if k % 2 == 0 else t.set(x, 1, 2, *WATER_SLAB)
        t.set(x, 1, 3, "minecraft:spruce_fence")
    for x in (3, 5, 7, 9):
        for z in (2, 3):
            t.set(x, 1, z, "minecraft:spruce_fence")
    # Lanterns under the eave light the row of stall doors.
    for x in (3, 7):
        t.set(x, 3, 0, *HANGING_LANTERN)
    # The door of the stablemaster, the aisle, the beds and the work blocks.
    door(t, 10, 1, z0, "north")
    t.set(10, 3, z0, STRIPPED, {"axis": "x"})
    t.set(10, 1, 2, "minecraft:air")
    if home:
        bed_at(t, 9, 1, 5, HOME_BED_COLOR, "west")
        bed_at(t, 5, 1, 5, HOME_BED_COLOR, "west")
    t.set(2, 1, 5, *SMOKER)
    t.set(6, 1, 5, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(2, 1, 4, *BARREL)
    # The lanterns stand on the fences of the stalls: the aisle stays free up to the roof for the scaffolding of the
    # builders.
    for x in (4, 8):
        t.set(x, 2, 3, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # The hay loft in the west gable: a floor of slabs, hay bales, the hay door and the hoist beam.
    for x in (2, 3):
        for z in range(2, 6):
            t.set(x, 4, z, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    for z in (3, 4):
        t.set(2, 5, z, "minecraft:hay_block", LOG_Y)
    t.set(3, 5, 3, "minecraft:hay_block", LOG_Y)
    t.set(x0, 5, 3, "minecraft:spruce_trapdoor", {"facing": "west", "half": "bottom", "open": "true",
                                                   "powered": "false", "waterlogged": "false"})
    t.set(x0, 5, 4, "minecraft:air")
    t.set(0, 6, 3, STRIPPED, {"axis": "x"})
    t.set(x0, 6, 3, STRIPPED, {"axis": "x"})
    t.set(0, 5, 3, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(0, 4, 3, "minecraft:hay_block", LOG_Y)
    # A path under the overhang of the west gable.
    for z in range(1, 7):
        t.set(0, 0, z, "minecraft:dirt_path")
    # Windows of the back wall and of the east gable.
    for x in (3, 8):
        t.set(x, 2, z1, "minecraft:glass_pane")
    t.set(x1, 2, 3, "minecraft:glass_pane")
    # The paddock on the east side: x 12..16, z 1..9, with the gate on the street side.
    paddock(t, 12, 1, 16, 9, (14, 1, "north"), (14, 6), (15, 3))
    t.set(12, 1, 7, "minecraft:spruce_fence")
    for x in (12, 16):
        t.set(x, 2, 1, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # A yard of coarse dirt behind the stable, with a trough.
    for x in range(1, 12):
        for z in (7, 8, 9):
            t.set(x, 0, z, "minecraft:coarse_dirt" if (x + z) % 3 else GRASS[0], None if (x + z) % 3 else GRASS[1])
    if home:
        job_sign(t, 11, 1, 0, *RANCHER)
    for x in range(0, 12):
        t.set(x, 0, 0, "minecraft:cobblestone" if x % 2 else "minecraft:mossy_cobblestone")
    t.jigsaw(8, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def long_stable(home=True):
    """Stables C, the long stable (9 x 17, the plots of Valeholm): a long stable with a steep roof and its gable to the
    street, a wide door and a hay door with a hoist beam in the gable. A row of stall doors goes along the west side,
    on a lane. Inside: the stalls on the west side of the aisle, the stablemaster on the east side. The paddock fills
    the back of the plot (z 11..16), with a gate at the back."""
    rng = random.Random(1403)
    t = open_ground(9, 15, 17)
    x0, x1, z0, z1 = 1, 7, 1, 10
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, 0, z, rubble(rng) if x in (x0, x1) or z in (z0, z1) else "minecraft:spruce_planks")
    log_wall(t, rng, x0, z0, x1, z1, 4, posts={(1, 4), (1, 7), (7, 4), (7, 7), (3, 1), (5, 1)})
    gable_roof(t, 0, 8, 0, 11, 4, ROOF_DARK)
    for z in (z0, z1):
        gable_wall(t, 0, 8, z, 4, 1, lambda p: ("minecraft:spruce_planks", None))
    # The front gable: the wide door, the hay door, the hoist beam with a hay bale.
    door(t, 4, 1, z0, "north")
    t.set(4, 3, z0, STRIPPED, {"axis": "x"})
    t.set(4, 6, z0, STRIPPED, {"axis": "x"})
    t.set(4, 5, z0, "minecraft:spruce_trapdoor", {"facing": "north", "half": "bottom", "open": "true",
                                                   "powered": "false", "waterlogged": "false"})
    t.set(4, 7, 0, STRIPPED, {"axis": "z"})
    t.set(4, 6, 0, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(4, 5, 0, "minecraft:hay_block", LOG_Y)
    t.set(2, 2, z0, "minecraft:glass_pane")
    t.set(6, 2, z0, "minecraft:glass_pane")
    # The loft: a floor of slabs over the front of the aisle, with hay bales.
    for x in range(2, 7):
        for z in (2, 3):
            t.set(x, 4, z, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    for x in (3, 4, 5):
        t.set(x, 5, 2, "minecraft:hay_block", LOG_Y)
    t.set(3, 5, 3, "minecraft:hay_block", LOG_Y)
    # Stalls on the west side: stall doors on the lane (x = 0), dividers, hay and water in each stall.
    for z in (4, 6, 8):
        stall_door(t, x0, z, "west")
    for z in (5, 7, 9):
        t.set(2, 1, z, "minecraft:spruce_fence")
        t.set(3, 1, z, "minecraft:spruce_fence")
    for z in (4, 6, 8):
        t.set(3, 1, z, "minecraft:spruce_fence")
        t.set(2, 1, z, "minecraft:hay_block", LOG_Y) if z == 6 else closed_trough(t, 2, z)
    for z in range(1, 11):
        t.set(0, 0, z, "minecraft:dirt_path")
    for z in (5, 7):
        t.set(0, 3, z, *HANGING_LANTERN)
    # The stablemaster on the east side: 2 beds, the smoker, a chest, lanterns.
    if home:
        bed_at(t, 6, 1, 5, HOME_BED_COLOR, "south")
        bed_at(t, 6, 1, 8, HOME_BED_COLOR, "south")
    t.set(6, 1, 2, *SMOKER)
    t.set(6, 1, 3, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(2, 1, 2, *BARREL)
    for z in (5, 8):
        t.set(4, 7, z, *HANGING_LANTERN)
    t.set(4, 3, 3, *HANGING_LANTERN)
    for z in (4, 7):
        t.set(x1, 2, z + 1, "minecraft:glass_pane")
    # The back door and the paddock.
    door(t, 4, 1, z1, "south")
    t.set(4, 3, z1, STRIPPED, {"axis": "x"})
    paddock(t, 0, 10, 8, 16, (4, 16, "south"), (2, 14), (6, 14))
    for x in (0, 8):
        t.set(x, 2, 16, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    if home:
        job_sign(t, 6, 1, 0, *RANCHER)
    # A hitching rail and a water trough on the street row.
    t.set(1, 1, 0, "minecraft:spruce_fence")
    t.set(2, 1, 0, "minecraft:water_cauldron", {"level": "3"})
    t.set(4, 0, 0, "minecraft:dirt_path")
    t.set(5, 0, 0, "minecraft:dirt_path")
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "stables_barn": CataloguePiece("stables", stable_barn, {"jobs": 1}),
    "stables_long": CataloguePiece("stables", long_stable, {"jobs": 1}, ("valeholm",), "valeholm"),
    "stables_side": CataloguePiece("stables", side_stable, {"houses": 1}, ("valeholm",), "valeholm"),
})
CATALOGUE_REPLACES.add("job_rancher")


# The large stables (the rancher, plot class plot_l_deep_edge of 13 x 21): a stable yard. A walled yard at the street
# with a wide gateway under a beam and the hanging stables sign, a long stable range across the plot behind the yard,
# and a paddock behind the range. The range has a row of stall doors (the top half open) on the yard and on the
# paddock, a wide double door under a hay dormer with a hoist, a cupola with a weather vane on the ridge, a tack room
# and the room of the grooms. The yard has a water trough, a cart and a dung heap. The paddock is the pen of the
# rancher: the heart of the village puts the cows in it (see VillagePens).
STABLES_EMBLEM = "folkhold_blocks:stables"
STABLE_DAUB = "minecraft:calcite"
STABLE_YARD_ROOF = ("minecraft:deepslate_tile_stairs", "minecraft:deepslate_tile_slab", "minecraft:deepslate_tiles")


def stable_half_door(t, x, z, facing, wood="dark_oak"):
    """A stall door at (x, 1, z) in a stable wall: a fence (the closed bottom half of the door), and an open trapdoor
    above it (the top half of the door, open against the wall). A villager does not open a fence: no path goes
    through a stall."""
    t.set(x, 1, z, f"minecraft:{wood}_fence")
    t.set(x, 2, z, *trapdoor(wood, facing, "top", is_open=True))


def stable_yard(home=True):
    """Stables D, the stable yard (13 x 21). See the comment of STABLE_YARD_ROOF."""
    rng = random.Random(1336)
    t = open_ground(13, 15, 21)
    w0, w1 = 0, 12
    r0, r1 = 9, 15          # the range: walls z = 9 (yard) and z = 15 (paddock)
    aisle = 12
    # ---- the yard (z 1..8): a low wall of rubble with a coping of cobblestone walls, piers at the gateway.
    for x in range(13):
        for z in range(1, r0):
            t.set(x, 0, z, "minecraft:cobblestone" if rng.random() < 0.55 else "minecraft:mossy_cobblestone")
    for x in range(5, 8):
        for z in range(0, r0):
            t.set(x, 0, z, "minecraft:dirt_path" if z == 0 else
                  ("minecraft:coarse_dirt" if (x + z) % 3 else "minecraft:packed_mud"))
    for x in range(13):
        for z in range(1, r0):
            edge = z == 1 or x in (w0, w1)
            if not edge or 4 <= x <= 8 and z == 1:
                continue
            t.set(x, 1, z, rubble(rng))
            t.set(x, 2, z, "minecraft:spruce_fence" if z == 1 else "minecraft:cobblestone_wall")
    # The piers of the gateway and the beam. Over the beam, a gable of planks with a cap of slabs carries the board
    # of the sign.
    for x in (4, 8):
        for y in (1, 2, 3):
            t.set(x, y, 1, stone_mix(rng, 0.2))
        lantern(t, x, 5, 1)
    log_beam(t, 4, 1, 8, 1, 4)
    if home:
        for x in (5, 6, 7):
            for y in (5, 6):
                t.set(x, y, 1, "minecraft:spruce_planks")
            t.set(x, 7, 1, *slab("minecraft:spruce_slab"))
    # ---- the range (x 0..12, z 9..15).
    for x in range(13):
        for z in range(r0, r1 + 1):
            t.set(x, 0, z, "minecraft:stone_bricks" if x in (w0, w1) or z in (r0, r1) else "minecraft:spruce_planks")
    posts = {(x, z) for x in (0, 2, 4, 8, 10, 12) for z in (r0, r1)} | {(x, z) for x in (w0, w1) for z in (12,)}
    for x in range(13):
        for z in range(r0, r1 + 1):
            if not (x in (w0, w1) or z in (r0, r1)):
                continue
            for y in range(1, 5):
                if (x, z) in posts:
                    t.set(x, y, z, STRIPPED, LOG_Y)
                elif y == 4:
                    t.set(x, y, z, STRIPPED, {"axis": "x" if z in (r0, r1) else "z"})
                elif y == 1:
                    t.set(x, y, z, stone_mix(rng, 0.2))
                else:
                    t.set(x, y, z, STABLE_DAUB)
    # The roof: a low gable of slate along x, 1 block out over the yard and the paddock.
    gable_roof(t, r0 - 1, r1 + 1, 0, 12, 4, STABLE_YARD_ROOF, along="x")
    for x in (w0, w1):
        gable_wall(t, r0 - 1, r1 + 1, x, 4, 1, lambda p: ("minecraft:spruce_planks", None), along="x")
    for x in (w0, w1):
        t.set(x, 6, aisle, "minecraft:glass_pane")
    # ---- the stall doors: 4 on the yard, 2 on the paddock. Each stall is 1 block wide and 1 block deep, with a
    # floor of straw (hay), a divider of planks on each side and a stall front on the aisle: a fence under an open
    # trapdoor, as the stall door.
    for x in (1, 3, 9, 11):
        stable_half_door(t, x, r0, "north")
        stable_half_door(t, x, r0 + 2, "north")
        t.set(x, 0, r0 + 1, "minecraft:hay_block", LOG_Y)
    for x in (1, 3):
        stable_half_door(t, x, r1, "south")
        stable_half_door(t, x, r1 - 2, "south")
        t.set(x, 0, r1 - 1, "minecraft:hay_block", LOG_Y)
    for x in (2, 10):
        for z in (r0 + 1, r0 + 2):
            for y in (1, 2):
                t.set(x, y, z, "minecraft:spruce_planks")
    for z in (r1 - 1, r1 - 2):
        for y in (1, 2):
            t.set(2, y, z, "minecraft:spruce_planks")
    # The partitions between the stalls and the middle rooms: x = 4 and x = 8, the full height of the ground floor.
    for x in (4, 8):
        for z in (r0 + 1, r0 + 2, r1 - 2, r1 - 1):
            for y in (1, 2, 3):
                t.set(x, y, z, "minecraft:spruce_planks")
    # Lanterns on the dividers of the stalls light the stalls and the aisle.
    for x in (2, 10):
        lantern(t, x, 3, r0 + 2)
    lantern(t, 2, 3, r1 - 2)
    # ---- the wide double door: 2 dark oak doors open against the jambs of a 3 block opening, under a lintel.
    for x in (5, 6, 7):
        for y in (1, 2, 3):
            t.set(x, y, r0, "minecraft:air")
        t.set(x, 4, r0, STRIPPED, {"axis": "x"})
    for x, hinge in ((5, "left"), (7, "right")):
        for half, dy in (("lower", 0), ("upper", 1)):
            t.set(x, 1 + dy, r0, "minecraft:dark_oak_door",
                  {"facing": "south", "half": half, "hinge": hinge, "open": "true", "powered": "false"})
    # ---- the lofts over the stalls (y 3, top slabs) with hay; the aisle stays open up to the ridge.
    for x in range(1, 12):
        for z in (r0 + 1, r0 + 2, r1 - 2, r1 - 1):
            if t.get(x, 3, z) in (None, "minecraft:air"):
                t.set(x, 3, z, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    for (x, z) in ((1, 10), (1, 11), (2, 10), (10, 10), (11, 10), (11, 11), (1, 14), (2, 14), (10, 14)):
        t.set(x, 4, z, "minecraft:hay_block", LOG_Y)
    # ---- the hay dormer over the wide door: a small gable to the yard, the hay door and the hoist beam.
    for y in (5, 6, 7):
        for x in (5, 6, 7):
            for z in (r0 - 1, r0, r0 + 1, r0 + 2):
                t.set(x, y, z, "minecraft:air")
    for x in (4, 8):
        for z in (r0 - 1, r0, r0 + 1, r0 + 2):
            t.set(x, 5, z, STABLE_YARD_ROOF[0], stairs("east" if x == 4 else "west"))
    for x in (5, 7):
        for z in (r0 - 1, r0, r0 + 1, r0 + 2):
            t.set(x, 6, z, STABLE_YARD_ROOF[0], stairs("east" if x == 5 else "west"))
            t.set(x, 5, z, "minecraft:spruce_planks" if z == r0 else STABLE_YARD_ROOF[2])
    for z in (r0 - 1, r0, r0 + 1, r0 + 2):
        t.set(6, 7, z, *slab(STABLE_YARD_ROOF[1]))
    for x in (5, 7):
        t.set(x, 5, r0, STRIPPED, LOG_Y)
    t.set(6, 6, r0, STRIPPED, {"axis": "x"})
    t.set(6, 5, r0, "minecraft:air")
    for x in (5, 7):
        t.set(x, 5, r0 - 1, *trapdoor("dark_oak", "north", is_open=True))
    t.set(6, 6, r0 - 1, STRIPPED, {"axis": "z"})
    t.set(6, 6, r0 - 2, STRIPPED, {"axis": "z"})
    t.set(6, 5, r0 - 2, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(6, 4, r0 - 2, "minecraft:hay_block", LOG_Y)
    t.set(6, 4, r0 + 1, "minecraft:hay_block", LOG_Y)
    # ---- the cupola with a weather vane on the ridge, over the aisle: 4 fence posts, a chain, a pointed cap of
    # slate and a lightning rod as the vane.
    ridge = 8
    for x in (5, 6, 7):
        for z in (aisle - 1, aisle, aisle + 1):
            t.set(x, ridge, z, "minecraft:spruce_planks")
    for x in (5, 7):
        for z in (aisle - 1, aisle + 1):
            t.set(x, ridge + 1, z, "minecraft:spruce_fence")
    t.set(6, ridge + 1, aisle, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    corners = {(5, aisle - 1): ("south", "outer_right"), (7, aisle - 1): ("south", "outer_left"),
               (5, aisle + 1): ("north", "outer_left"), (7, aisle + 1): ("north", "outer_right")}
    sides = {(6, aisle - 1): "south", (6, aisle + 1): "north", (5, aisle): "east", (7, aisle): "west"}
    for (x, z), (facing, shape) in corners.items():
        t.set(x, ridge + 2, z, STABLE_YARD_ROOF[0], {**stairs(facing), "shape": shape})
    for (x, z), facing in sides.items():
        t.set(x, ridge + 2, z, STABLE_YARD_ROOF[0], stairs(facing))
    t.set(6, ridge + 2, aisle, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
    # The aisle: lanterns hang from the ridge.
    for x in (2, 10):
        t.set(x, 7, aisle, *HANGING_LANTERN)
    # ---- the tack room (x 5..7, z 13..14): the tack chests with saddle cloths on them, a saddle peg.
    t.set(5, 1, r1 - 1, *BARREL)
    t.set(7, 1, r1 - 1, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(5, 2, r1 - 1, "minecraft:brown_carpet")
    t.set(7, 2, r1 - 1, "minecraft:brown_carpet")
    t.set(6, 2, r1 - 1, "minecraft:tripwire_hook", {"facing": "north", "attached": "false", "powered": "false"})
    t.set(6, 1, r1 - 1, *SMOKER)

    # ---- the room of the grooms (x 9..11, z 13..14): 2 beds against the paddock wall and the smoker.
    if home:
        bed_at(t, 9, 1, r1 - 2, HOME_BED_COLOR, "south")
        bed_at(t, 11, 1, r1 - 2, HOME_BED_COLOR, "south")
    t.set(10, 3, r1 - 1, *HANGING_LANTERN)
    t.set(w1, 2, r1 - 1, "minecraft:glass_pane")
    # ---- the yard: a trough closed on all its sides, a cart, a dung heap, a hay bale.
    for z in (4, 5):
        t.set(11, 1, z, *WATER_SLAB)
        t.set(10, 1, z, *trapdoor("spruce", "west", is_open=True))
    for z in (3, 6):
        t.set(11, 1, z, "minecraft:stone_bricks")
    # The cart: a bed of top slabs on 2 wheels, a load of hay, the shafts on the ground.
    for z in (4, 5):
        t.set(2, 1, z, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    t.set(1, 1, 5, *trapdoor("dark_oak", "west", is_open=True))
    t.set(3, 1, 5, *trapdoor("dark_oak", "east", is_open=True))
    t.set(2, 2, 4, "minecraft:hay_block", LOG_Y)
    t.set(2, 2, 5, "minecraft:hay_block", {"axis": "z"})
    for z in (2, 3):
        t.set(2, 1, z, *trapdoor("spruce", "south", "bottom"))
    # The dung heap against the paddock side of the yard wall, by the stall doors: podzol, mud and a mushroom.
    t.set(11, 1, 8, "minecraft:mud")
    t.set(11, 1, 7, "minecraft:podzol", {"snowy": "false"})
    t.set(10, 1, 8, "minecraft:podzol", {"snowy": "false"})
    t.set(11, 2, 8, "minecraft:brown_mushroom")
    # Lanterns hang under the eave over the stall doors.
    for x in (2, 10):
        t.set(x, 3, r0 - 1, *HANGING_LANTERN)
    # ---- the paddock (z 16..20): a fence with a gate on the east side, the hay block, grass.
    for x in range(13):
        for z in range(r1 + 1, 21):
            t.set(x, 0, z, *GRASS)
            if x in (w0, w1) or z == 20:
                t.set(x, 1, z, "minecraft:spruce_fence")
    for (x, z) in ((4, 18), (8, 19), (5, 17)):
        t.set(x, 0, z, "minecraft:coarse_dirt")
    t.set(w1, 1, 18, "minecraft:spruce_fence_gate",
          {"facing": "east", "in_wall": "false", "open": "false", "powered": "false"})
    # The hay block is 16 blocks or less from the job sign: the village finds the pen from the sign.
    t.set(6, 1, r1 + 1, "minecraft:hay_block", LOG_Y)
    for x in (w0, w1):
        t.set(x, 2, 20, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # ---- the street row: the hitching rail, the mounting block, the lanterns.
    for x in (1, 2, 3):
        t.set(x, 1, 0, "minecraft:spruce_fence")
    lantern(t, 1, 2, 0)
    t.set(10, 1, 0, "minecraft:stone_brick_stairs", stairs("west"))
    t.set(11, 1, 0, "minecraft:stone_bricks")
    lantern(t, 11, 2, 0)
    for x in (0, 4, 8, 9, 12):
        t.set(x, 0, 0, "minecraft:cobblestone")
    # The sign: the job sign of the rancher with the stables emblem, a board on the front of the gable over the gateway.
    if home:
        job_sign_on(t, 6, 4, 0, *RANCHER, form="board", emblem=STABLES_EMBLEM)
    t.jigsaw(6, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t

# The large stables of Valeholm (13 x 21): a stable hall. A long hall of horizontal spruce logs with its gable to the
# street and a steep roof of dark oak, with crossed horns on the 2 gables. The street gable has the wide double door,
# the hay door and the hoist beam. Inside: a wide aisle on the west side, 6 stalls on the east side with their stall
# doors on the yard and on the paddock, and the room of the grooms at the back. The yard and the paddock are on the
# east side of the hall.
def stable_hall():
    """Stables E, the stable hall (Valeholm, 13 x 21). See the comment above."""
    rng = random.Random(1337)
    t = open_ground(13, 16, 21)
    h0, h1, z0, z1 = 1, 7, 1, 17            # the hall: walls x = 1 and 7, z = 1 and 17
    floor_fill(t, h0, z0, h1, z1, 0, lambda p: rubble(rng) if p[0] in (h0, h1) or p[1] in (z0, z1)
               else "minecraft:spruce_planks")

    def logs(x, y, z, corner):
        if corner or (x == h1 and z in (2, 4, 6, 8, 10, 12, 14)):
            return STRIPPED, LOG_Y
        if y == 1:
            return rubble(rng, 0.4)
        return SPRUCE_LOG, {"axis": "x" if z in (z0, z1) else "z"}
    walls(t, h0, z0, h1, z1, 1, 4, logs)
    # The steep roof: ridge along z at x = 4, eaves at the layer 4, 1 block out on the 2 long sides and the gables.
    gable_roof(t, h0 - 1, h1 + 1, z0 - 1, z1 + 1, 4, ROOF_DARK, rise=2)
    # The ridge is a row of full blocks with no slab on it: a builder on a scaffolding in the aisle reaches it.
    for z in range(z0 - 1, z1 + 2):
        t.set(4, 12, z, "minecraft:air")
    top = 11
    for z in (z0, z1):
        gable_wall(t, h0 - 1, h1 + 1, z, 4, 2, lambda p: (SPRUCE_LOG, {"axis": "x"}))
    # Crossed horns on the 2 gables.
    for z in (z0 - 1, z1 + 1):
        for x in (3, 5):
            t.set(x, top + 1, z, "minecraft:spruce_fence")
        t.set(4, top + 1, z, "minecraft:spruce_fence")
        for x in (3, 5):
            t.set(x, top + 2, z, "minecraft:spruce_fence")
    # The street gable: the wide double door (2 open doors in an opening of 3 blocks), the hay door, the hoist beam
    # with a chain and a hay bale, and 2 banners of the village.
    for x in (3, 4, 5):
        for y in (1, 2, 3):
            t.set(x, y, z0, "minecraft:air")
        t.set(x, 4, z0, STRIPPED, {"axis": "x"})
    for x, hinge in ((3, "left"), (5, "right")):
        for half, dy in (("lower", 0), ("upper", 1)):
            t.set(x, 1 + dy, z0, "minecraft:dark_oak_door",
                  {"facing": "south", "half": half, "hinge": hinge, "open": "true", "powered": "false"})
    t.set(4, 7, z0, "minecraft:air")
    t.set(4, 8, z0, "minecraft:air")
    for x in (3, 5):
        t.set(x, 7, z0 - 1, *trapdoor("dark_oak", "north", is_open=True))
        t.set(x, 8, z0 - 1, *trapdoor("dark_oak", "north", is_open=True))
    t.set(4, 9, z0, STRIPPED, {"axis": "z"})
    t.set(4, 9, z0 - 1, STRIPPED, {"axis": "z"})
    t.set(4, 8, z0 - 1, "minecraft:air")
    t.set(4, 7, z0 - 1, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(4, 6, z0 - 1, "minecraft:hay_block", LOG_Y)
    for x in (2, 6):
        stable_half_door(t, x, z0, "north", "spruce")
        t.set(x, 3, z0 - 1, WALL_BANNER, {"facing": "north"})
    # ---- the stalls on the east side: a cell of 2 blocks (x 5..6) for each stall, the stall door in the east wall,
    # the stall front on the aisle (x = 4), dividers of planks and a floor of straw.
    stalls = (3, 5, 7, 9, 11, 13)
    for z in stalls:
        stable_half_door(t, h1, z, "east", "spruce")
        stable_half_door(t, 4, z, "west", "spruce")
        for x in (5, 6):
            t.set(x, 0, z, "minecraft:hay_block", LOG_Y)
    for z in (2, 4, 6, 8, 10, 12, 14):
        for x in (4, 5, 6):
            for y in (1, 2):
                if x == 4:
                    t.set(x, y, z, STRIPPED, LOG_Y)
                else:
                    t.set(x, y, z, "minecraft:spruce_planks")
    # The hay lofts over the stalls (top slabs at the layer 3) with hay, and lanterns on the posts of the stalls.
    for z in range(2, 15):
        for x in (4, 5, 6):
            t.set(x, 3, z, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    for (x, z) in ((5, 3), (6, 3), (6, 4), (5, 9), (6, 9), (6, 10), (6, 13)):
        t.set(x, 4, z, "minecraft:hay_block", LOG_Y)
    for z in (4, 8, 12):
        lantern(t, 4, 4, z)
    # The aisle (x 2..3) is open up to the ridge: lanterns hang from the ridge.
    for z in (5, 11, 15):
        t.set(4, top - 1, z, *HANGING_LANTERN)
    for z in (6, 10):
        t.set(h0, 2, z, "minecraft:glass_pane")
    # ---- the room of the grooms at the back (z 15..16): 2 beds against the back wall, the smoker, the tack.
    bed_at(t, 2, 1, 15, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 15, HOME_BED_COLOR, "south")
    t.set(4, 1, 16, *SMOKER)
    t.set(2, 1, 14, *BARREL)
    t.set(2, 2, 14, "minecraft:brown_carpet")
    t.set(4, 2, z1 - 1, "minecraft:tripwire_hook", {"facing": "north", "attached": "false", "powered": "false"})
    # ---- the west lane under the eave, and the hay stack and the dung heap behind the hall.
    for z in range(1, 18):
        t.set(0, 0, z, "minecraft:dirt_path" if z % 4 else "minecraft:coarse_dirt")
    for z in (4, 10, 16):
        t.set(0, 3, z, *HANGING_LANTERN)
    for (x, z, y) in ((1, 19, 1), (2, 19, 1), (3, 19, 1), (2, 19, 2), (1, 20, 1), (2, 20, 1)):
        t.set(x, y, z, "minecraft:hay_block", LOG_Y)
    t.set(5, 1, 19, "minecraft:mud")
    t.set(6, 1, 19, "minecraft:podzol", {"snowy": "false"})
    t.set(5, 1, 20, "minecraft:podzol", {"snowy": "false"})
    # ---- the yard on the east side (x 8..12, z 1..8): a fence with an opening at the street, a trough closed on its
    # sides against the east fence, a cart.
    for x in range(8, 13):
        for z in range(1, 9):
            t.set(x, 0, z, "minecraft:coarse_dirt" if (x * 3 + z) % 4 else "minecraft:mossy_cobblestone")
    for x in (8, 11, 12):
        t.set(x, 1, 1, "minecraft:spruce_fence")
    for z in range(1, 9):
        t.set(12, 1, z, "minecraft:spruce_fence")
    for z in (4, 5):
        t.set(11, 1, z, *WATER_SLAB)
        t.set(10, 1, z, *trapdoor("spruce", "west", is_open=True))
    for z in (3, 6):
        t.set(11, 1, z, SPRUCE_LOG, {"axis": "x"})
    for x in (9, 10):
        t.set(x, 1, 7, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
    t.set(9, 1, 6, *trapdoor("dark_oak", "north", is_open=True))
    t.set(9, 1, 8, *trapdoor("dark_oak", "south", is_open=True))
    t.set(10, 2, 7, "minecraft:hay_block", {"axis": "x"})
    lantern(t, 12, 2, 1)
    lantern(t, 8, 2, 1)
    # ---- the paddock (x 8..12, z 9..20): a fence, the gate from the yard, the hay block, grass.
    for x in range(8, 13):
        for z in range(9, 21):
            t.set(x, 0, z, *GRASS)
            if x == 12 or z in (9, 20) or (x == 8 and z > z1):
                t.set(x, 1, z, "minecraft:spruce_fence")
    t.set(8, 1, 18, "minecraft:spruce_fence")
    t.set(10, 1, 9, "minecraft:spruce_fence_gate",
          {"facing": "south", "in_wall": "false", "open": "false", "powered": "false"})
    t.set(10, 1, 13, "minecraft:hay_block", LOG_Y)
    for (x, z) in ((9, 16), (11, 11)):
        t.set(x, 0, z, "minecraft:coarse_dirt")
    lantern(t, 12, 2, 20)
    # ---- the street row: the job sign with the stables emblem on a post, a hitching rail.
    job_sign_on(t, 9, 1, 0, *RANCHER, emblem=STABLES_EMBLEM)
    for x in (1, 2):
        t.set(x, 1, 0, "minecraft:spruce_fence")
    for x in range(0, 13):
        if t.get(x, 0, 0) in (None, "minecraft:grass_block"):
            t.set(x, 0, 0, "minecraft:cobblestone" if x % 2 else "minecraft:mossy_cobblestone")
    t.jigsaw(6, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


# The large stables of Sunreach (13 x 21): a stable court. A walled court of sandstone with an arched gate and the
# hanging sign, a flat stable range across the back of the court behind an arcade, a gate tower over the wide double
# door with a small dome and the hoist beam, and the paddock behind the range. The wing of the grooms is on the west
# side of the court, with an awning. The court has a stone trough, a palm, a cart and a dung heap. 8 stalls open on the court and on the
# paddock.
STABLE_SAND_WALL = "minecraft:smooth_sandstone"


def stable_court():
    """Stables F, the stable court (Sunreach, 13 x 21). See the comment of STABLE_SAND_WALL."""
    rng = random.Random(1338)
    t = open_ground(13, 14, 21)
    s0, s1 = 11, 15          # the range: walls z = 11 (court) and z = 15 (paddock)
    # ---- the court (z 1..10): paving of sandstone and sand, the front wall with merlons and the arched gate.
    floor_fill(t, 0, 1, 12, s0 - 1, 0, lambda p: "minecraft:sand" if rng.random() < 0.35
               else "minecraft:smooth_sandstone")
    for x in range(5, 8):
        for z in range(0, s0):
            t.set(x, 0, z, "minecraft:cut_sandstone")
    for x in range(13):
        if 5 <= x <= 7:
            continue
        for y in (1, 2, 3) if x in (4, 8) else (1,):
            t.set(x, y, 1, "minecraft:cut_sandstone" if x in (0, 4, 8, 12) else STABLE_SAND_WALL)
        if x not in (4, 8):
            t.set(x, 2, 1, SUN_WALL if x % 2 == 0 else "minecraft:air")
    for z in range(2, s0):
        t.set(12, 1, z, STABLE_SAND_WALL)
        t.set(12, 2, z, SUN_WALL if z % 2 == 0 else "minecraft:air")
    # The arch of the gate: 2 corbels and a lintel, and a panel of cut sandstone over the lintel with a cap of slabs.
    # The sign is a board on the front of the lintel and of the panel.
    for x, facing in ((5, "east"), (7, "west")):
        t.set(x, 3, 1, "minecraft:sandstone_stairs", stairs(facing, "top"))
    for x in (4, 5, 6, 7, 8):
        t.set(x, 4, 1, "minecraft:cut_sandstone")
    for x in (5, 6, 7):
        for y in (5, 6):
            t.set(x, y, 1, "minecraft:cut_sandstone")
        t.set(x, 7, 1, *slab("minecraft:smooth_sandstone_slab"))
    for x in (4, 8):
        t.set(x, 5, 1, SUN_WALL)
        lantern(t, x, 6, 1)
    job_sign_on(t, 6, 4, 0, *RANCHER, form="board", emblem=STABLES_EMBLEM)
    # ---- the wing of the grooms (x 0..3, z 1..10): flat roof, a door with an awning on the court.
    floor_fill(t, 0, 2, 3, s0 - 1, 0, "minecraft:smooth_sandstone")
    walls(t, 0, 1, 3, s0 - 1, 1, 4, lambda x, y, z, corner: "minecraft:cut_sandstone" if corner
          else "minecraft:orange_terracotta" if y == 1 else STABLE_SAND_WALL)
    floor_fill(t, 0, 1, 3, s0 - 1, 5, slab("minecraft:smooth_sandstone_slab"))
    for x, z in ring(0, 1, 3, s0 - 1):
        t.set(x, 6, z, SUN_WALL if (x + z) % 2 == 0 else "minecraft:air")
    wood_door(t, 3, 1, 6, "east", "acacia")
    t.set(3, 3, 6, "minecraft:cut_sandstone")
    trapdoor_awning(t, (4,), 3, 5, "acacia", "east")
    trapdoor_awning(t, (4,), 3, 6, "acacia", "east")
    trapdoor_awning(t, (4,), 3, 7, "acacia", "east")
    window(t, 3, 2, 3, "east")
    window(t, 3, 2, 9, "east")
    bed_at(t, 1, 1, 7, HOME_BED_COLOR, "south")
    bed_at(t, 1, 1, 4, HOME_BED_COLOR, "south")
    t.set(1, 1, 2, *SMOKER)
    t.set(2, 1, 2, *BARREL)
    t.set(2, 2, 2, "minecraft:brown_carpet")
    t.set(2, 1, 9, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(2, 2, 9, "minecraft:red_carpet")
    for z in (3, 7):
        t.set(2, 4, z, *HANGING_LANTERN)
    # ---- the court: a stone trough against the east wall, a palm, a cart, a dung heap.
    for z in (4, 5):
        t.set(11, 1, z, *WATER_SLAB)
        t.set(10, 1, z, SUN_WALL)
    for z in (3, 6):
        t.set(11, 1, z, "minecraft:cut_sandstone")
    for y in range(1, 6):
        t.set(10, y, 8, "minecraft:jungle_log", LOG_Y)
    for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1), (2, 0), (-2, 0), (0, 2), (0, -2)):
        if 0 <= 10 + dx <= 11:
            t.set(10 + dx, 6, 8 + dz, "minecraft:jungle_leaves",
                  {"distance": "7", "persistent": "true", "waterlogged": "false"})
    t.set(10, 7, 8, "minecraft:jungle_leaves", {"distance": "7", "persistent": "true", "waterlogged": "false"})
    for x in (8, 9):
        t.set(x, 1, 3, "minecraft:acacia_slab", {"type": "top", "waterlogged": "false"})
    t.set(8, 1, 2, *trapdoor("acacia", "south", is_open=True))
    t.set(8, 1, 4, *trapdoor("acacia", "north", is_open=True))
    t.set(9, 2, 3, "minecraft:hay_block", {"axis": "x"})
    t.set(11, 1, 10, "minecraft:mud")
    t.set(11, 1, 9, "minecraft:podzol", {"snowy": "false"})
    t.set(10, 1, 10, "minecraft:podzol", {"snowy": "false"})
    # ---- the arcade (z = 10) in front of the range: pillars of cut sandstone, arches, a flat roof with a parapet.
    for x in range(4, 13):
        if x in (4, 6, 8, 10, 12):
            for y in (1, 2, 3):
                t.set(x, y, s0 - 1, "minecraft:cut_sandstone")
        else:
            t.set(x, 3, s0 - 1, "minecraft:sandstone_stairs", stairs("east" if x in (5, 9) else "west", "top"))
        t.set(x, 4, s0 - 1, "minecraft:cut_sandstone")
    t.set(6, 3, s0 - 1, "minecraft:air")
    for x in (5, 7):
        t.set(x, 3, s0 - 1, "minecraft:sandstone_stairs", stairs("east" if x == 5 else "west", "top"))
    # ---- the range (x 0..12, z 11..15): walls of sandstone, stall doors on the court and on the paddock.
    floor_fill(t, 0, s0, 12, s1, 0, "minecraft:smooth_sandstone")
    walls(t, 0, s0, 12, s1, 1, 4, lambda x, y, z, corner: "minecraft:cut_sandstone" if corner or x in (2, 4, 8, 10)
          else "minecraft:orange_terracotta" if y == 1 else STABLE_SAND_WALL)
    for x in (1, 3, 9, 11):
        stable_half_door(t, x, s0, "north", "acacia")
        t.set(x, 1, s0 + 2, "minecraft:hay_block", LOG_Y)
        t.set(x, 0, s0 + 1, "minecraft:hay_block", LOG_Y)
    for x in (1, 3, 9, 11):
        stable_half_door(t, x, s1, "south", "acacia")
        t.set(x, 0, s1 - 1, "minecraft:hay_block", LOG_Y)
    for x in (2, 4, 8, 10):
        for z in (s0 + 1, s0 + 2, s0 + 3):
            for y in (1, 2):
                t.set(x, y, z, STABLE_SAND_WALL)
    # The tack at the back of the passage: barrels with saddle cloths on them.
    for x in (5, 7):
        t.set(x, 1, s0 + 3, *BARREL)
        t.set(x, 2, s0 + 3, "minecraft:brown_carpet")
    # ---- the wide double door (x 5..7) to the passage, and the gate tower over it with a dome and the hoist.
    for x in (5, 6, 7):
        for y in (1, 2, 3):
            t.set(x, y, s0, "minecraft:air")
    for x, hinge in ((5, "left"), (7, "right")):
        for half, dy in (("lower", 0), ("upper", 1)):
            t.set(x, 1 + dy, s0, "minecraft:acacia_door",
                  {"facing": "south", "half": half, "hinge": hinge, "open": "true", "powered": "false"})
    floor_fill(t, 0, s0, 12, s1, 5, slab("minecraft:smooth_sandstone_slab"))
    for x, z in ring(0, s0, 12, s1):
        if not 4 <= x <= 8:
            t.set(x, 6, z, SUN_WALL if (x + z) % 2 == 0 else "minecraft:air")
    walls(t, 4, s0, 8, s0 + 4, 5, 8, lambda x, y, z, corner: "minecraft:cut_sandstone" if corner
          else STABLE_SAND_WALL)
    floor_fill(t, 5, s0 + 1, 7, s0 + 3, 5, "minecraft:smooth_sandstone")
    for (x, z) in ((5, s0 + 2), (6, s0 + 3), (7, s0 + 1)):
        t.set(x, 6, z, "minecraft:hay_block", LOG_Y)
    t.set(6, 6, s0, "minecraft:air")
    t.set(6, 7, s0, "minecraft:air")
    for x in (5, 7):
        t.set(x, 6, s0 - 1, *trapdoor("acacia", "north", is_open=True))
        t.set(x, 7, s0 - 1, *trapdoor("acacia", "north", is_open=True))
    t.set(6, 8, s0, "minecraft:cut_sandstone")
    t.set(6, 8, s0 - 1, "minecraft:stripped_acacia_log", {"axis": "z"})
    t.set(6, 8, s0 - 2, "minecraft:stripped_acacia_log", {"axis": "z"})
    t.set(6, 7, s0 - 2, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(6, 6, s0 - 2, "minecraft:hay_block", LOG_Y)
    # A ceiling at the top of the tower, and the dome on it, with a cap of glowstone: the lantern of the dome.
    floor_fill(t, 5, s0 + 1, 7, s0 + 3, 8, "minecraft:smooth_sandstone")
    dome(t, {(x, z) for x in range(4, 9) for z in range(s0, s0 + 5)}, 9, "minecraft:smooth_sandstone",
         rises=(1, 1), cap="minecraft:glowstone")
    lantern(t, 6, 6, s0 + 2)
    # Light in the stalls and the passage.
    for x in (2, 10):
        lantern(t, x, 3, s0 + 2)
    t.set(6, 4, s0 + 2, *HANGING_LANTERN)
    # ---- the paddock (z 16..20): an acacia fence with a gate on the east side, the hay block, grass.
    for x in range(13):
        for z in range(s1 + 1, 21):
            t.set(x, 0, z, *GRASS)
            if x in (0, 12) or z == 20:
                t.set(x, 1, z, "minecraft:acacia_fence")
    t.set(12, 1, 18, "minecraft:acacia_fence_gate",
          {"facing": "east", "in_wall": "false", "open": "false", "powered": "false"})
    t.set(6, 1, s1 + 1, "minecraft:hay_block", LOG_Y)
    for (x, z) in ((3, 18), (9, 19)):
        t.set(x, 0, z, "minecraft:coarse_dirt")
    for x in (0, 12):
        lantern(t, x, 2, 20)
    # ---- the street row: a hitching rail and a mounting block.
    for x in (1, 2, 3):
        t.set(x, 1, 0, "minecraft:acacia_fence")
    t.set(10, 1, 0, "minecraft:sandstone_stairs", stairs("west"))
    t.set(11, 1, 0, "minecraft:cut_sandstone")
    t.jigsaw(6, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "stables_yard": CataloguePiece("stables", stable_yard, {"jobs": 0}),
    "stables_hall": CataloguePiece("stables", stable_hall, {"jobs": 0}, ("valeholm",), "valeholm"),
    "stables_court": CataloguePiece("stables", stable_court, {"jobs": 0}, ("sunreach",), "sunreach"),
})


# ---------------------------------------------------------------- homes of the catalogue

# The homes of the catalogue (type "home", the house sign): 5 families (hut, cottage, townhouse, long house, manor) of
# 3 variants. The variants of a family have different forms (roof, storeys, footprint) and different materials (walls,
# roof, timber). Each home has the beds of its family, a hearth with a chimney or a smoke hole, light in each room and
# a door on the street side. The roofs go out past the walls, and the walls have a plinth, frames and sills.
THATCH = ("minecraft:bamboo_mosaic_stairs", "minecraft:bamboo_mosaic_slab", "minecraft:bamboo_mosaic")
COPPER_ROOF = ("minecraft:waxed_oxidized_cut_copper_stairs", "minecraft:waxed_oxidized_cut_copper_slab",
               "minecraft:waxed_oxidized_cut_copper")
RED_TILES = ("minecraft:red_sandstone_stairs", "minecraft:red_sandstone_slab", "minecraft:red_sandstone")
DARK_STRIPPED = "minecraft:stripped_dark_oak_log"
OAK_STRIPPED = "minecraft:stripped_oak_log"


def trapdoor(wood, facing, half="bottom", is_open=False):
    """The state of a trapdoor. An open trapdoor stands on the side of its block opposite to facing."""
    return f"minecraft:{wood}_trapdoor", {"facing": facing, "half": half, "open": str(is_open).lower(),
                                          "powered": "false", "waterlogged": "false"}


def wood_door(t, x, y, z, facing, wood="spruce", hinge="left"):
    """A door of 2 blocks of a wood, with its lower half at (x, y, z)."""
    for half, dy in (("lower", 0), ("upper", 1)):
        t.set(x, y + dy, z, f"minecraft:{wood}_door",
              {"facing": facing, "half": half, "hinge": hinge, "open": "false", "powered": "false"})


def window(t, x, y, z, out, height=1, sill=None, shutters=None, pot=None, pane="minecraft:glass_pane"):
    """A window in the wall block (x, y, z), with the outside in the direction out: glass panes on height layers. sill:
    the name of a stair under the window on the outside, upside down. shutters: the wood of 2 open trapdoors on the
    outside, on the 2 sides of the window. pot: a potted plant on the sill."""
    dx, dz = SIDES[out]
    for k in range(height):
        t.set(x, y + k, z, pane)
    if sill:
        t.set(x + dx, y - 1, z + dz, sill, stairs(TOWARD[out], "top"))
        if pot:
            t.set(x + dx, y, z + dz, pot)
    if shutters:
        lx, lz = SIDES[LEFT[out]]
        for side in (1, -1):
            for k in range(height):
                t.set(x + dx + side * lx, y + k, z + dz + side * lz, *trapdoor(shutters, out, is_open=True))


def ring(x0, z0, x1, z1):
    """The positions on the edge of the box x0..x1, z0..z1."""
    return [(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1) if x in (x0, x1) or z in (z0, z1)]


def floor_fill(t, x0, z0, x1, z1, y, block):
    """A floor of a block (a state, see put, or a function of the position) on the box x0..x1, z0..z1 at the layer y."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            put(t, x, y, z, block((x, z)) if callable(block) else block)


def walls(t, x0, z0, x1, z1, y0, y1, block):
    """The walls of the box x0..x1, z0..z1 from the layer y0 to the layer y1. block is a state or a function of
    (x, y, z, corner) that returns a state, or None for no block. The template keeps the box: it can be the house body of
    a home that gets storeys (see storeys.body_of)."""
    t.bodies.append((x0, z0, x1, z1, y0, y1))
    for x, z in ring(x0, z0, x1, z1):
        corner = x in (x0, x1) and z in (z0, z1)
        for y in range(y0, y1 + 1):
            state = block(x, y, z, corner) if callable(block) else block
            if state is not None:
                put(t, x, y, z, state)


def stack(t, x0, z0, x1, z1, y0, top, block, smoke=True):
    """A chimney stack of the box x0..x1, z0..z1 from the layer y0 to the layer top: block is a state or a function of
    the position. With smoke, a lit campfire goes on the middle of the top, with walls around it."""
    for y in range(y0, top + 1):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                put(t, x, y, z, block((x, y, z)) if callable(block) else block)
    if smoke:
        fx, fz = x0 + (x1 - x0) // 2, z0 + (z1 - z0) // 2
        t.set(fx, top + 1, fz, *LIT_CAMPFIRE)


def cloth_table(t, x, y, z, wood="spruce", cloth="minecraft:white_carpet"):
    """A table: a fence with a cloth (a carpet) on it."""
    t.set(x, y, z, f"minecraft:{wood}_fence")
    if cloth:
        t.set(x, y + 1, z, cloth)


def chair(t, x, y, z, facing, wood="spruce"):
    """A chair: a stair with its back on the side of facing (the person on it looks to the opposite side)."""
    t.set(x, y, z, f"minecraft:{wood}_stairs", stairs(facing))


def stair_run(t, x, y, z, toward, steps, name="minecraft:spruce_stairs", clear=3):
    """A straight stair that goes up steps layers in the direction toward, from the first step at (x, y, z). Each step
    gets clear layers of air above it: a villager walks up with free space above the head."""
    dx, dz = SIDES[toward]
    for k in range(steps):
        sx, sy, sz = x + k * dx, y + k, z + k * dz
        t.set(sx, sy, sz, name, stairs(toward))
        for c in range(1, clear + 1):
            if t.inside(sx, sy + c, sz):
                t.set(sx, sy + c, sz, "minecraft:air")


def house_sign(t, x, z, facing="north", y=1, size=None):
    """The house sign of a home (the building sign of the kind "house"). The size: see building_sign."""
    building_sign(t, x, y, z, HOME_SIGN, facing, size=size)


def front_door(t, x, z=1, wood="spruce", hinge="left"):
    """The door of a home at (x, 1, z), facing the street, and the door connector at (x, 1, 0)."""
    wood_door(t, x, 1, z, "north", wood, hinge)
    t.jigsaw(x, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")


def path_to_door(t, x, z1, block="minecraft:dirt_path"):
    """A path from the street row to the door row z1 at the column x."""
    for z in range(0, z1):
        t.set(x, 0, z, block)


def potted(plant):
    return f"minecraft:potted_{plant}"


def disc(cx, cz, r):
    """The positions (x, z) at a distance of r or less from the point (cx, cz)."""
    span = int(r) + 1
    return {(x, z) for x in range(int(cx) - span - 1, int(cx) + span + 2)
            for z in range(int(cz) - span - 1, int(cz) + span + 2) if (x - cx) ** 2 + (z - cz) ** 2 <= r * r}


def edge(cells):
    """The positions of a set that touch a position out of the set on one of the 4 sides."""
    return {(x, z) for x, z in cells if any((x + dx, z + dz) not in cells for _, dx, dz in STEP_SIDES)}


def steep_hip_roof(t, x0, x1, z0, z1, y, roof, rise=2):
    """A hip roof over the box x0..x1, z0..z1 with its eaves at the layer y: each ring is 1 block in and rise layers up,
    with full blocks under the stairs of each ring after the first, and outer corner stairs. A ring of 1 row is the
    ridge: full blocks with slabs on them. The top ring has no full blocks under it: a builder on a scaffolding under
    it reaches it. Returns the layer of the top of the ridge."""
    stair_name, half_slab, full = roof
    k = 0
    while x0 <= x1 and z0 <= z1:
        level = y + k * rise
        if x0 == x1 or z0 == z1:
            for x in range(x0, x1 + 1):
                for z in range(z0, z1 + 1):
                    for under in range(1, rise):
                        put(t, x, level - under, z, full)
                    put(t, x, level - 1 if rise > 1 else level, z, full)
                    put(t, x, level if rise > 1 else level + 1, z, slab(half_slab))
            return level
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if not (x in (x0, x1) or z in (z0, z1)):
                    continue
                if (x, z) == (x0, z0):
                    state = {**stairs("south"), "shape": "outer_left"}
                elif (x, z) == (x1, z0):
                    state = {**stairs("south"), "shape": "outer_right"}
                elif (x, z) == (x0, z1):
                    state = {**stairs("north"), "shape": "outer_right"}
                elif (x, z) == (x1, z1):
                    state = {**stairs("north"), "shape": "outer_left"}
                elif z == z0:
                    state = stairs("south")
                elif z == z1:
                    state = stairs("north")
                elif x == x0:
                    state = stairs("east")
                else:
                    state = stairs("west")
                put(t, x, level, z, (stair_name, state))
                top_ring = x1 - x0 <= 2 or z1 - z0 <= 2
                if k and not top_ring:
                    for under in range(1, rise):
                        put(t, x, level - under, z, full)
        x0, x1, z0, z1, k = x0 + 1, x1 - 1, z0 + 1, z1 - 1, k + 1
    return y + (k - 1) * rise


def solid_ridge(t, x, top, z0, z1, full, along="z"):
    """The ridge of a steep gable roof with a hollow ridge (see gable_roof): a row of full blocks 1 layer under the top
    in place of the slabs at the top. The row closes the roof, and a builder on a scaffolding under it reaches it."""
    for z in range(z0, z1 + 1):
        pos_top, pos_under = ((x, top, z), (x, top - 1, z)) if along == "z" else ((z, top, x), (z, top - 1, x))
        t.set(*pos_top, "minecraft:air")
        t.set(*pos_under, full)


def slope_stair(cells, x, z):
    """The stair state of the position (x, z) on the edge of the set cells of a roof layer: the stair rises to the
    inside of the set. An edge position with 2 free sides gets an outer corner, and a position with only a free
    diagonal gets an inner corner. Returns None for a position that is not on the edge."""
    out = {name for name, dx, dz in STEP_SIDES if (x + dx, z + dz) not in cells}
    back = {"north": "south", "south": "north", "west": "east", "east": "west"}
    if len(out) == 1:
        return stairs(back[out.pop()])
    vertical, horizontal = out & {"north", "south"}, out & {"west", "east"}
    if len(out) == 2 and vertical and horizontal:
        v, h = vertical.pop(), horizontal.pop()
        facing = back[v]
        left = "east" if facing == "south" else "west"
        return {**stairs(facing), "shape": "outer_left" if back[h] == left else "outer_right"}
    if out:
        return None
    for v, dz in (("north", -1), ("south", 1)):
        for h, dx in (("west", -1), ("east", 1)):
            if (x + dx, z + dz) not in cells:
                facing = back[v]
                right = "west" if facing == "south" else "east"
                return {**stairs(facing), "shape": "inner_left" if h == right else "inner_right"}
    return None


def cone_roof(t, cx, cz, radii, y, roof, under):
    """A cone roof of stairs: the layer y + k is the ring of the disc radii[k] round (cx, cz) that the next disc does not
    cover. Each stair rises to the inside, with corner stairs on the curve. A block under (a name or a state) fills the
    layer under each ring after the first, but not under the top ring: a builder on a scaffolding inside reaches the
    top ring. The position (cx, cz) stays free on all the layers: the smoke hole. Returns the layer of the top ring."""
    stair_name, half_slab, _full = roof
    discs = [disc(cx, cz, r) for r in radii] + [set()]
    for k, cells in enumerate(discs[:-1]):
        ring = cells - discs[k + 1]
        for x, z in sorted(ring):
            if (x, z) == (cx, cz) or not t.inside(x, y + k, z):
                continue
            state = slope_stair(cells, x, z)
            put(t, x, y + k, z, (stair_name, state) if state else slab(half_slab))
            if 0 < k < len(radii) - 1:
                put(t, x, y + k - 1, z, under)
    return y + len(radii) - 1


# ---------------------------------------------------------------- huts

# The huts (family "hut", class XS): the smallest homes, with 2 beds. The roof goes down to the ground or to a low
# wall. Each hut has its own form and materials: an A-frame with a turf roof (Valeholm), a round wattle hut with a
# cone of thatch (all the cultures), and a domed sandstone hut (Sunreach).
TURF = "minecraft:moss_block"


def hut_turf():
    """Hut A, the turf A-frame (Valeholm, 7 x 9): a roof of turf that goes down to the ground on the 2 long sides.
    The ridge goes along z, with crossed horns at the 2 gables. The front gable has the door and a window. The hearth
    is in the back gable, with a stone chimney behind it. The roof goes 1 block out past the 2 gables."""
    rng = random.Random(3101)
    t = open_ground(7, 13, 9)
    # Floor: planks inside (x 1..5, z 2..6), a cobblestone sill under the gables and the eaves.
    for x in range(7):
        for z in range(9):
            if 1 <= x <= 5 and 2 <= z <= 6:
                t.set(x, 0, z, "minecraft:spruce_planks")
            elif 1 <= z <= 7:
                t.set(x, 0, z, rubble(rng))
    # The turf roof: ring r at the columns r and 6 - r, top at the layer 1 + 2 r. Turf on the top block of each step,
    # earth under it. The ridge (x 3) is turf.
    for z in range(0, 9):
        for r in range(3):
            for x in (r, 6 - r):
                top = 1 + 2 * r
                t.set(x, top, z, TURF)
                if r:
                    t.set(x, top - 1, z, TURF)
        # The ridge is 3 blocks of turf: with the top steps (x 2 and x 4) it makes a floor where a builder stands.
        for y in (5, 6, 7):
            t.set(3, y, z, TURF)
    # Plants on the turf: ferns and grass on some low steps. The steps next to the ridge stay free: the builders stand
    # there.
    for z in range(0, 9):
        for x, y in ((0, 2), (6, 2), (1, 4), (5, 4)):
            k = rng.random()
            if k < 0.25:
                t.set(x, y, z, "minecraft:fern")
            elif k < 0.5:
                t.set(x, y, z, "minecraft:short_grass")
    # Verge boards: spruce stairs on the 2 gable edges of the roof, over the turf of the end rows.
    for z, facing in ((0, "north"), (8, "south")):
        for r in range(3):
            t.set(r, 2 + 2 * r, z, "minecraft:spruce_stairs", stairs("east"))
            t.set(6 - r, 2 + 2 * r, z, "minecraft:spruce_stairs", stairs("west"))
        t.set(3, 8, z, "minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"})
        # The horns: the 2 verge boards cross over the ridge.
        t.set(2, 8, z, "minecraft:spruce_stairs", stairs("west"))
        t.set(4, 8, z, "minecraft:spruce_stairs", stairs("east"))
    # The gables (z 1 front, z 7 back): logs at the edges, planks between them.
    for z in (1, 7):
        for x, top in ((1, 1), (2, 3), (3, 4), (4, 3), (5, 1)):
            for y in range(1, top + 1):
                if x in (2, 4):
                    t.set(x, y, z, SPRUCE_LOG, LOG_Y)
                else:
                    t.set(x, y, z, "minecraft:spruce_planks")
    front_door(t, 3, 1)
    t.set(3, 3, 1, SPRUCE_LOG, {"axis": "x"})
    window(t, 3, 4, 1, "north", shutters="spruce")
    window(t, 3, 4, 7, "south")
    # The hearth in the back gable: a fire under a stone hood, and the chimney behind the gable.
    t.set(3, 1, 7, "minecraft:cobblestone")
    t.set(3, 1, 6, *LIT_CAMPFIRE)
    t.set(2, 1, 6, "minecraft:cobblestone_wall")
    t.set(4, 1, 6, "minecraft:cobblestone_wall")
    t.set(3, 3, 6, "minecraft:cobblestone_stairs", stairs("south", "top"))
    t.set(3, 2, 7, "minecraft:cobblestone")
    t.set(3, 3, 7, "minecraft:cobblestone")
    stack(t, 3, 8, 3, 8, 1, 9, lambda p: rubble(rng))
    t.set(3, 4, 7, "minecraft:glass_pane")
    # Inside: a bed under each eave, a chest, a table with a stool, a lantern under the ridge.
    bed_at(t, 1, 1, 3, HOME_BED_COLOR, "south")
    bed_at(t, 5, 1, 3, HOME_BED_COLOR, "south")
    t.set(1, 1, 5, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(5, 1, 5, "minecraft:crafting_table")
    # The lanterns hang from the second step of the roof: the middle column under the ridge stays free for the
    # scaffolding of the builders.
    for z in (0, 4, 8):
        t.set(2, 3, z, *HANGING_LANTERN)
        t.set(4, 3, z, *HANGING_LANTERN)
    # Outside: a woodpile on the west, the sign and a path to the door.
    house_sign(t, 1, 0)
    path_to_door(t, 3, 1)
    return t


def hut_wattle():
    """Hut B, the round wattle hut (all the cultures, 9 x 9): a low round wall of daub (packed mud) between oak
    posts, on a rubble course, under a cone of thatch (bamboo mosaic stairs on hay). The cone goes 1 block out past the
    wall. The hearth is a fire in the middle of the floor, under the smoke hole at the top of the cone."""
    rng = random.Random(3102)
    t = open_ground(9, 12, 9)
    inside = disc(4, 4, 3.5)
    wall = edge(inside)
    for x, z in inside:
        t.set(x, 0, z, rubble(rng) if (x, z) in wall else "minecraft:coarse_dirt" if rng.random() < 0.3
              else "minecraft:packed_mud")
    posts = {(4, 1), (1, 4), (7, 4), (4, 7), (2, 2), (6, 2), (2, 6), (6, 6), (3, 1), (5, 1)}
    for x, z in wall:
        for y in range(1, 4):
            if (x, z) in posts:
                t.set(x, y, z, OAK_STRIPPED, LOG_Y)
            elif y == 1:
                t.set(x, y, z, rubble(rng))
            else:
                t.set(x, y, z, "minecraft:packed_mud")
    # The cone of thatch: a ring of stairs on each layer, 1 block in from the ring under it, on a wall plate of oak.
    # The first ring goes 1 block out past the wall. Hay fills the inside of the cone. The top ring closes round the
    # smoke hole.
    for x, z in wall:
        t.set(x, 4, z, "minecraft:stripped_oak_wood", LOG_Y)
    cone_roof(t, 4, 4, (4.5, 3.5, 2.5, 1.5), 4, THATCH, ("minecraft:hay_block", LOG_Y))
    # The door, with the lintel, and 2 windows with shutters.
    t.set(4, 1, 1, "minecraft:air")
    t.set(4, 2, 1, "minecraft:air")
    front_door(t, 4, 1, "oak")
    t.set(4, 3, 1, OAK_STRIPPED, {"axis": "x"})
    window(t, 1, 2, 4, "west", shutters="oak")
    window(t, 7, 2, 4, "east", shutters="oak")
    window(t, 4, 2, 7, "south", shutters="oak")
    # The hearth: a fire in a ring of stones in the middle.
    t.set(4, 0, 4, "minecraft:cobblestone")
    t.set(4, 1, 4, *LIT_CAMPFIRE)
    # Inside: 2 beds against the wall, a chest, a crafting table, a lantern.
    bed_at(t, 2, 1, 4, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 4, HOME_BED_COLOR, "south")
    t.set(4, 1, 6, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(3, 1, 6, "minecraft:crafting_table")
    t.set(5, 1, 6, "minecraft:flower_pot")
    # Outside: lanterns under the eave of the cone, the sign and the path. The ground around the hut stays free.
    for x, z in ((2, 1), (6, 1), (0, 4), (8, 4), (4, 8), (1, 7), (7, 7)):
        t.set(x, 3, z, *HANGING_LANTERN)
    house_sign(t, 1, 1)
    path_to_door(t, 4, 1)
    return t


def hut_dome():
    """Hut C, the domed hut (Sunreach, 7 x 8): a round wall of smooth sandstone under a dome of sandstone with a band
    of terracotta. The door has an awning of wool on posts. The oven stands against the back wall, and its flue goes
    up through the dome to a short chimney."""
    rng = random.Random(3103)
    t = open_ground(7, 11, 8)
    inside = disc(3, 4, 3.2)
    wall = edge(inside)
    for x, z in inside:
        t.set(x, 0, z, "minecraft:smooth_sandstone" if (x, z) in wall else "minecraft:sandstone")
    for x, z in wall:
        for y in (1, 2):
            t.set(x, y, z, "minecraft:cut_sandstone" if y == 1 else "minecraft:smooth_sandstone")
    # The dome: each layer is a ring, smaller as it goes up, and it covers the ring under it. The first ring is a band
    # of terracotta.
    radii = (3.2, 2.8, 2.3, 1.6, 0.9)
    for k, outer in enumerate(radii):
        cells = disc(3, 4, outer)
        upper = disc(3, 4, radii[k + 1]) if k + 1 < len(radii) else set()
        for x, z in (cells - upper) | edge(cells):
            t.set(x, 3 + k, z, "minecraft:terracotta" if k == 0 else "minecraft:smooth_sandstone")
    # The door with an arch, the awning on posts, the windows.
    front_door(t, 3, 1, "jungle")
    for x in (1, 5):
        t.set(x, 1, 0, "minecraft:spruce_fence")
        t.set(x, 2, 0, "minecraft:spruce_fence")
    for x in range(1, 6):
        t.set(x, 3, 0, "minecraft:orange_wool" if x % 2 else "minecraft:white_wool")
    t.set(2, 3, 1, "minecraft:sandstone_stairs", stairs("east", "top"))
    t.set(4, 3, 1, "minecraft:sandstone_stairs", stairs("west", "top"))
    t.set(3, 3, 1, "minecraft:chiseled_sandstone")
    window(t, 0, 2, 4, "west")
    window(t, 6, 2, 4, "east")
    # The oven at the back wall: a furnace under a hood, and the flue through the dome.
    t.set(3, 1, 6, "minecraft:furnace", {"facing": "north", "lit": "false"})
    for y in range(2, 6):
        t.set(3, y, 6, "minecraft:sandstone")
    stack(t, 3, 7, 3, 7, 3, 7, "minecraft:cut_sandstone")
    t.set(3, 2, 5, "minecraft:sandstone_stairs", stairs("south", "top"))
    # Inside: 2 beds along the side walls, a chest, pots, a lantern under the dome.
    bed_at(t, 1, 1, 3, HOME_BED_COLOR, "south")
    bed_at(t, 5, 1, 3, HOME_BED_COLOR, "south")
    t.set(1, 1, 5, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(5, 1, 5, "minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"})
    # The lantern hangs beside the middle column: the column under the top of the dome stays free for the
    # scaffolding of the builders.
    t.set(2, 5, 4, *HANGING_LANTERN)
    house_sign(t, 6, 1)
    path_to_door(t, 3, 1, "minecraft:sandstone")
    return t


CATALOGUE.update({
    "hut_turf": CataloguePiece("home", hut_turf, {"houses": 1}, ("valeholm",), "valeholm"),
    "hut_wattle": CataloguePiece("home", hut_wattle, {"houses": 1}),
    "hut_dome": CataloguePiece("home", hut_dome, {"houses": 1}, ("sunreach",), "sunreach"),
})


# ---------------------------------------------------------------- cottages

# The cottages (family "cottage", class S and M): homes of 1 storey and a half, with 3 beds, a hearth with a chimney
# and a small garden. Each cottage has its own form and materials: a fieldstone cottage with its gable to the street
# and a spruce roof, a timber frame cottage with white daub under a steep hip roof of thatch, and a Sunreach house
# with a flat roof, a roof terrace and an outside stair.


def fieldstone(rng):
    """A block of a fieldstone wall: cobblestone with some stone bricks and mossy cobblestone."""
    k = rng.random()
    return "minecraft:stone_bricks" if k < 0.3 else "minecraft:mossy_cobblestone" if k < 0.42 else "minecraft:cobblestone"


def loft_stair(t, x, z, toward="south", name="minecraft:spruce_stairs"):
    """A stair of 3 steps from the ground floor to a loft floor at the layer 4, with the first step at (x, 1, z)."""
    stair_run(t, x, 1, z, toward, 3, name)


def cottage_stone():
    """Cottage A, the fieldstone cottage (base, 9 x 9): walls of fieldstone on a mossy plinth, with stone brick
    corners. The gable faces the street, with spruce boards and a loft window. The spruce roof goes 1 block out on all
    the sides. The chimney stands outside the east wall, with the hearth in the wall. A low fence closes 2 flower beds
    in front. Ground floor: 2 beds, the table and the hearth. Loft: 1 bed."""
    rng = random.Random(3201)
    t = open_ground(9, 14, 9)
    # Body: x 1..7, z 2..7. Floor of spruce planks, plinth ring of cobblestone.
    floor_fill(t, 1, 2, 7, 7, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (2, 7)
               else "minecraft:spruce_planks")

    def wall(x, y, z, corner):
        if corner:
            return "minecraft:stone_bricks" if y % 2 else "minecraft:mossy_stone_bricks"
        if y == 1:
            return "minecraft:mossy_cobblestone" if rng.random() < 0.5 else "minecraft:cobblestone"
        return fieldstone(rng)
    walls(t, 1, 2, 7, 7, 1, 5, wall)
    # Roof: ridge along z, eaves at the layer 5 over x 0..8, rows z 1..8.
    gable_roof(t, 0, 8, 1, 8, 5, SPRUCE_ROOF)
    for z in (2, 7):
        gable_wall(t, 0, 8, z, 5, 1, lambda p: ("minecraft:spruce_planks", None))
        for y in (6, 7):
            t.set(4, y, z, SPRUCE_LOG, LOG_Y)
        window(t, 3, 6, z, "north" if z == 2 else "south")
        window(t, 5, 6, z, "north" if z == 2 else "south")
    # The loft floor at the layer 4, with the stair well at x 2, z 3..5.
    floor_fill(t, 2, 3, 6, 6, 4, "minecraft:spruce_planks")
    for z in range(3, 7):
        t.set(1, 4, z, SPRUCE_LOG, {"axis": "z"})
        t.set(7, 4, z, SPRUCE_LOG, {"axis": "z"})
    loft_stair(t, 2, 3)
    # Bookshelves fill the space under the top of the loft stair: a villager that falls in there cannot climb out.
    for z in (5, 6):
        t.set(2, 1, z, "minecraft:bookshelf")
    # Door and windows with sills and shutters.
    front_door(t, 4, 2)
    t.set(4, 3, 2, SPRUCE_LOG, {"axis": "x"})
    t.set(4, 4, 1, "minecraft:spruce_stairs", stairs("south", "top"))
    t.set(4, 3, 1, *HANGING_LANTERN)
    for x in (2, 6):
        window(t, x, 2, 2, "north", sill="minecraft:spruce_stairs", shutters="spruce")
    for z in (3, 5):
        window(t, 1, 2, z, "west", sill="minecraft:stone_brick_stairs", shutters="spruce")
    window(t, 7, 2, 6, "east", sill="minecraft:stone_brick_stairs")
    for x in (3, 5):
        window(t, x, 2, 7, "south", sill="minecraft:stone_brick_stairs")
    # The chimney outside the east wall (x 8, z 4..5), with the hearth in the wall.
    stack(t, 8, 4, 8, 5, 1, 11, lambda p: rubble(rng) if p[1] < 4 else stone_mix(rng, 0.1))
    t.set(7, 1, 4, *LIT_CAMPFIRE)
    t.set(7, 1, 5, "minecraft:stone_bricks")
    t.set(6, 2, 4, "minecraft:stone_brick_stairs", stairs("east", "top"))
    t.set(7, 2, 4, "minecraft:stone_bricks")
    # Ground floor: 2 beds at the back, the table with 2 chairs, a chest, the crafting table, a lantern.
    bed_at(t, 4, 1, 5, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 5, HOME_BED_COLOR, "south")
    t.set(3, 1, 5, "minecraft:crafting_table")
    cloth_table(t, 3, 1, 6, cloth=None)
    t.set(3, 2, 6, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    t.set(6, 1, 3, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(5, 3, 4, *HANGING_LANTERN)
    # Loft: 1 bed against the back gable, a chest, a lantern.
    bed_at(t, 5, 5, 5, HOME_BED_COLOR, "south")
    t.set(6, 5, 3, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(4, 5, 3, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Front garden: a low fence with 2 flower beds, a path to the door.
    for x in (0, 1, 2, 6, 7, 8):
        t.set(x, 1, 0, "minecraft:spruce_fence")
    for x, flower in ((1, "minecraft:poppy"), (2, "minecraft:oxeye_daisy"), (6, "minecraft:cornflower"),
                      (7, "minecraft:allium")):
        t.set(x, 1, 1, flower)
    for z in (0, 1):
        t.set(0, 1, z, "minecraft:spruce_fence")
        t.set(8, 1, z, "minecraft:spruce_fence")
    path_to_door(t, 4, 2, "minecraft:cobblestone")
    building_sign(t, 2, 5, 1, HOME_SIGN, form="wall")
    return t


def cottage_daub():
    """Cottage B, the thatched daub cottage (base, 9 x 9): a timber frame of dark oak with white daub on a rubble
    plinth, under a hip roof of thatch with a ridge roll. The eaves face the street, and the roof goes 1 block out on
    all the sides. A brick chimney goes up through the back slope, with the hearth in the back wall. Ground floor: 1 bed and
    the kitchen. The room under the roof has 2 beds."""
    rng = random.Random(3202)
    t = open_ground(9, 15, 9)
    floor_fill(t, 1, 2, 7, 7, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 7) or p[1] in (2, 7)
               else "minecraft:dark_oak_planks")
    posts = {(4, 2), (1, 4), (1, 5), (7, 4), (7, 5), (3, 7), (5, 7), (2, 2), (6, 2)}

    def wall(x, y, z, corner):
        if corner or (x, z) in posts:
            return DARK_STRIPPED, LOG_Y
        if y == 1:
            return rubble(rng)
        if y == 4:
            return DARK_STRIPPED, {"axis": "x" if z in (2, 7) else "z"}
        return "minecraft:calcite"
    walls(t, 1, 2, 7, 7, 1, 6, wall)
    # The eaves are at the layer 6: the room under the roof has 2 free layers over the top of the stair.
    top = hip_roof(t, 0, 8, 1, 8, 6, THATCH)
    # The ridge: a roll of thatch blocks in place of the top ring, with a cap of slabs in the middle.
    for z in (4, 5):
        for x in range(3, 6):
            t.set(x, top, z, THATCH[2])
        t.set(4, top + 1, z, *slab(THATCH[1]))
    top += 1
    # The room under the roof: floor at the layer 4.
    floor_fill(t, 2, 3, 6, 6, 4, "minecraft:dark_oak_planks")
    loft_stair(t, 6, 3, "south", "minecraft:dark_oak_stairs")
    # Door, windows with flower boxes (a trapdoor sill and a pot), windows of the upper room.
    front_door(t, 4, 2, "dark_oak")
    t.set(4, 3, 2, DARK_STRIPPED, {"axis": "x"})
    for x, plant in ((2, potted("red_tulip")), (6, potted("blue_orchid"))):
        window(t, x, 2, 2, "north", sill="minecraft:dark_oak_stairs", pot=None)
        t.set(x, 2, 1, plant)
    t.set(x, 2, 1, potted("blue_orchid"))
    for z in (4, 5):
        window(t, 1, 2, z, "west", height=2)
        window(t, 7, 2, z, "east", height=2)
    for x in (2, 6):
        window(t, x, 5, 7, "south")
    window(t, 1, 5, 3, "west")
    window(t, 7, 5, 6, "east")
    # The brick chimney: the hearth in the back wall (x 4), the stack up through the back slope.
    t.set(4, 1, 7, *LIT_CAMPFIRE)
    stack(t, 4, 8, 4, 8, 1, top + 2, "minecraft:bricks")
    for y in range(2, 4):
        t.set(4, y, 7, "minecraft:bricks")
    t.set(3, 1, 7, "minecraft:bricks")
    t.set(5, 1, 7, "minecraft:bricks")
    t.set(4, 3, 6, "minecraft:brick_stairs", stairs("south", "top"))
    for y in range(4, top + 3):
        t.set(4, y, 7, "minecraft:bricks")
    # Ground floor: a bed, the kitchen (a furnace, a chest, the crafting table), the table with a bench.
    bed_at(t, 2, 1, 5, HOME_BED_COLOR, "south")
    t.set(5, 1, 6, "minecraft:furnace", {"facing": "north", "lit": "false"})
    t.set(6, 1, 6, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(3, 1, 3, "minecraft:crafting_table")
    cloth_table(t, 3, 1, 5, "dark_oak", None)
    t.set(4, 3, 4, *HANGING_LANTERN)
    # The upper room: a bed along the west wall, a bed against the front wall, a lantern. The top of the stair opens
    # on the free floor of the room.
    bed_at(t, 2, 5, 4, HOME_BED_COLOR, "south")
    bed_at(t, 5, 5, 4, HOME_BED_COLOR, "north")
    t.set(3, 5, 3, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Front: lanterns at the door, a bench, the sign, a path.
    for x in (2, 6):
        t.set(x, 5, 1, *HANGING_LANTERN)
    t.set(1, 1, 1, "minecraft:dark_oak_stairs", stairs("south"))
    t.set(7, 1, 1, "minecraft:dark_oak_stairs", stairs("south"))
    house_sign(t, 7, 0, size="standard")
    path_to_door(t, 4, 2, "minecraft:dirt_path")
    return t


def cottage_terrace():
    """Cottage C, the house with a roof terrace (Sunreach, 9 x 11): walls of smooth sandstone with cut sandstone
    corners, a flat roof with a parapet, and an outside stair along the east wall up to the roof terrace. A pergola of
    acacia with a vine shades a corner of the terrace. The oven in the back corner has a flue over the parapet.
    Ground floor: 3 beds, the oven and the table."""
    rng = random.Random(3203)
    t = open_ground(9, 12, 11)
    # Body: x 0..6, z 2..9. The stair goes up along x 8.
    floor_fill(t, 0, 2, 6, 9, 0, lambda p: "minecraft:cut_sandstone" if p[0] in (0, 6) or p[1] in (2, 9)
               else "minecraft:smooth_sandstone")

    def wall(x, y, z, corner):
        if corner:
            return "minecraft:cut_sandstone"
        if y == 1:
            return "minecraft:sandstone"
        return "minecraft:smooth_sandstone"
    walls(t, 0, 2, 6, 9, 1, 4, wall)
    # A band of terracotta at the roof edge, the roof slab and a low parapet with a coping of slabs.
    floor_fill(t, 0, 2, 6, 9, 5, "minecraft:smooth_sandstone")
    for x, z in ring(0, 2, 6, 9):
        t.set(x, 5, z, "minecraft:terracotta")
        t.set(x, 6, z, "minecraft:smooth_sandstone")
        corner = x in (0, 6) and z in (2, 9)
        t.set(x, 7, z, *(("minecraft:cut_sandstone", None) if corner else slab("minecraft:cut_sandstone_slab")))
    # The door under an arch, an awning on 2 posts over the front row.
    front_door(t, 4, 2, "jungle")
    t.set(4, 3, 2, "minecraft:chiseled_sandstone")
    for x in (2, 6):
        t.set(x, 1, 0, "minecraft:acacia_fence")
        t.set(x, 2, 0, "minecraft:acacia_fence")
    for x in range(2, 7):
        t.set(x, 3, 0, "minecraft:orange_wool" if x % 2 else "minecraft:white_wool")
        t.set(x, 3, 1, "minecraft:orange_wool" if x % 2 else "minecraft:white_wool")
    for x in (1, 2):
        window(t, x, 2, 2, "north", height=2)
    for z in (4, 7):
        window(t, 0, 2, z, "west")
        window(t, 6, 2, z, "east")
    window(t, 3, 2, 9, "south", shutters="acacia")
    # The outside stair along x 8: 5 steps from z 3 up to the layer 5, a landing at z 8, a gap in the parapet.
    stair_run(t, 8, 1, 3, "south", 5, "minecraft:sandstone_stairs", clear=2)
    for k in range(5):
        for y in range(1, 1 + k):
            t.set(8, y, 3 + k, "minecraft:smooth_sandstone")
    for y in range(1, 6):
        t.set(8, y, 8, "minecraft:smooth_sandstone")
        t.set(7, y, 8, "minecraft:smooth_sandstone")
    for z in range(3, 9):
        t.set(8, 0, z, "minecraft:sandstone")
    t.set(6, 6, 8, "minecraft:air")
    t.set(6, 7, 8, "minecraft:air")
    t.set(8, 6, 8, "minecraft:sandstone_wall")
    # The roof terrace: a pergola of acacia with a vine over the north-west corner, a table, pots, a lantern.
    for x, z in ((1, 3), (3, 3), (1, 5), (3, 5)):
        t.set(x, 6, z, "minecraft:acacia_fence")
        t.set(x, 7, z, "minecraft:acacia_fence")
    for x in range(1, 4):
        for z in range(3, 6):
            t.set(x, 8, z, "minecraft:acacia_slab", {"type": "bottom", "waterlogged": "false"})
    t.set(2, 7, 4, "minecraft:vine", {"east": "false", "north": "false", "south": "false", "up": "true",
                                       "west": "false"})
    cloth_table(t, 2, 6, 4, "acacia", "minecraft:orange_carpet")
    t.set(5, 6, 3, potted("cactus"))
    t.set(5, 6, 6, "minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"})
    t.set(4, 6, 8, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # The oven in the back-west corner: a furnace, the flue up over the parapet.
    t.set(1, 1, 8, "minecraft:furnace", {"facing": "north", "lit": "false"})
    stack(t, 0, 10, 1, 10, 1, 8, "minecraft:cut_sandstone")
    for y in range(2, 5):
        t.set(1, y, 8, "minecraft:sandstone")
    t.set(2, 2, 8, "minecraft:sandstone_stairs", stairs("west", "top"))
    # Ground floor: 3 beds, the table with stools, a chest, pots, lanterns.
    bed_at(t, 5, 1, 3, HOME_BED_COLOR, "south")
    bed_at(t, 5, 1, 7, HOME_BED_COLOR, "south")
    bed_at(t, 3, 1, 7, HOME_BED_COLOR, "south")
    cloth_table(t, 2, 1, 5, "acacia", "minecraft:orange_carpet")
    t.set(1, 1, 5, "minecraft:acacia_stairs", stairs("west"))
    t.set(1, 1, 3, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(3, 4, 5, *HANGING_LANTERN)
    # Back court: a well of a water cauldron and a palm in a pot.
    house_sign(t, 7, 0)
    path_to_door(t, 4, 2, "minecraft:smooth_sandstone")
    return t


CATALOGUE.update({
    "cottage_stone": CataloguePiece("home", cottage_stone, {"houses": 2}),
    "cottage_daub": CataloguePiece("home", cottage_daub, {"houses": 2}),
    "cottage_terrace": CataloguePiece("home", cottage_terrace, {"houses": 2}, ("sunreach",), "sunreach"),
})


# ---------------------------------------------------------------- townhouses

# The townhouses (family "townhouse", class M): narrow and tall homes of 3 storeys, with the gable or the front to the
# street and a shop on the ground floor. They have 4 or 5 beds on the upper storeys. Each townhouse has its own form
# and materials: a jettied house of ochre daub under a steep slate roof, a brick house with a crow-stepped gable, and
# a Sunreach house with a loggia of arches and a roof terrace.
OCHRE = "minecraft:smooth_sandstone"


def timber_storey(t, x0, z0, x1, z1, y0, y1, frame, infill, posts=(), beam=True):
    """The walls of a timber frame storey from the layer y0 to the layer y1: posts of the log frame at the corners
    and at the positions posts, a beam at the layer y1 (with beam), infill between them."""
    for x, z in ring(x0, z0, x1, z1):
        corner = x in (x0, x1) and z in (z0, z1)
        for y in range(y0, y1 + 1):
            if corner or (x, z) in posts:
                t.set(x, y, z, frame, LOG_Y)
            elif beam and y == y1:
                t.set(x, y, z, frame, {"axis": "x" if z in (z0, z1) else "z"})
            else:
                put(t, x, y, z, infill)


def townhouse_jettied():
    """Townhouse A, the jettied house (base, 7 x 13): 3 storeys and an attic with the gable to the street. The ground
    floor is a stone shop with a wide window. Each upper storey of spruce frame and ochre daub juts 1 block out over
    the street, on a row of upside down stairs. The slate roof is steep (2 layers for each block). The chimney goes up
    in the back of the house. Beds: 2 on the first storey, 2 on the second storey."""
    rng = random.Random(3301)
    t = open_ground(7, 23, 13)
    # The fronts: ground floor z 3, first storey z 2, second storey and attic z 1. The back wall is z 12.
    floor_fill(t, 0, 3, 6, 12, 0, lambda p: "minecraft:stone_bricks" if p[0] in (0, 6) or p[1] in (3, 12)
               else "minecraft:spruce_planks")

    def stone(x, y, z, corner):
        if corner:
            return "minecraft:stone_bricks"
        return rubble(rng) if y == 1 else stone_mix(rng, 0.12)
    walls(t, 0, 3, 6, 12, 1, 4, stone)
    posts = {(3, 2), (3, 1), (0, 7), (6, 7), (0, 10), (6, 10), (3, 12)}
    timber_storey(t, 0, 2, 6, 12, 5, 8, STRIPPED, OCHRE, posts)
    timber_storey(t, 0, 1, 6, 12, 9, 12, STRIPPED, OCHRE, posts)
    # The floors at the layers 4 and 8, and the jetties: upside down stairs under each front that juts out.
    floor_fill(t, 1, 3, 5, 11, 4, "minecraft:spruce_planks")
    floor_fill(t, 1, 2, 5, 11, 8, "minecraft:spruce_planks")
    for x in range(0, 7):
        t.set(x, 4, 2, "minecraft:spruce_stairs", stairs("north", "top"))
        t.set(x, 8, 1, "minecraft:spruce_stairs", stairs("north", "top"))
    # The steep roof: ridge along z, eaves at the layer 13 over z 0..12. The front gable is daub with a frame.
    top = gable_roof(t, 0, 6, 0, 12, 13, ROOF_TILES, rise=2, hollow_ridge=True)
    solid_ridge(t, 3, top, 0, 12, ROOF_TILES[2])
    top -= 1
    for z in (1, 12):
        gable_wall(t, 0, 6, z, 13, 2, lambda p: (OCHRE, None), hollow_ridge=True)
        for y in range(13, 17):
            t.set(3, y, z, STRIPPED, LOG_Y)
    floor_fill(t, 1, 1, 5, 11, 12, "minecraft:spruce_planks")
    for z in (4, 9):
        t.set(3, 13, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # The shop: a wide window on 2 sides of the door, a counter of trapdoors, a lantern over the door.
    front_door(t, 3, 3)
    for x in (1, 2, 4, 5):
        t.set(x, 2, 3, "minecraft:glass_pane")
        t.set(x, 1, 2, *trapdoor("spruce", "north", "top"))
    t.set(3, 3, 3, "minecraft:chiseled_stone_bricks")
    t.set(3, 3, 2, *HANGING_LANTERN)
    t.set(1, 3, 2, *HANGING_LANTERN)
    t.set(5, 3, 2, *HANGING_LANTERN)
    # The windows of the upper storeys: pairs of panes with shutters, windows in the side walls.
    for x in (1, 5):
        window(t, x, 6, 2, "north", sill="minecraft:spruce_stairs", pot=potted("red_tulip"))
        window(t, x, 10, 1, "north", shutters="spruce")
    t.set(3, 15, 1, "minecraft:glass_pane")
    for z in (5, 9):
        window(t, 0, 6, z, "west")
        window(t, 6, 6, z, "east")
        window(t, 0, 10, z, "west")
        window(t, 6, 10, z, "east")
    for z in (5, 9):
        t.set(0, 2, z, "minecraft:glass_pane")
        t.set(6, 2, z, "minecraft:glass_pane")
    # The chimney in the back west corner, from the ground floor up through the roof.
    stack(t, 1, 11, 1, 11, 1, top + 1, "minecraft:bricks")
    t.set(1, 1, 10, *LIT_CAMPFIRE)
    t.set(1, 2, 10, "minecraft:brick_stairs", stairs("north", "top"))
    for y in (3, 4):
        t.set(1, y, 10, "minecraft:bricks")
    # The stairs: up along the east wall (x 5) to the first storey, along the west wall (x 1) to the second.
    stair_run(t, 5, 1, 7, "south", 4)
    stair_run(t, 1, 5, 9, "north", 4)
    t.set(1, 4, 10, "minecraft:spruce_planks")
    # The shop: chests, the crafting table, a table, pots of goods, lanterns.
    t.set(1, 1, 4, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(5, 1, 4, "minecraft:crafting_table")
    cloth_table(t, 2, 1, 7, cloth="minecraft:green_carpet")
    t.set(1, 1, 7, "minecraft:decorated_pot", {"facing": "east", "cracked": "false", "waterlogged": "false"})
    t.set(3, 1, 11, "minecraft:furnace", {"facing": "north", "lit": "false"})
    t.set(3, 3, 6, *HANGING_LANTERN)
    t.set(3, 3, 10, *HANGING_LANTERN)
    # First storey: 2 beds and a chest.
    bed_at(t, 2, 5, 4, HOME_BED_COLOR, "north")
    bed_at(t, 4, 5, 4, HOME_BED_COLOR, "north")
    t.set(5, 5, 11, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(3, 7, 7, *HANGING_LANTERN)
    t.set(3, 7, 11, *HANGING_LANTERN)
    # Second storey: 2 beds and a chest.
    bed_at(t, 4, 9, 10, HOME_BED_COLOR, "south")
    bed_at(t, 5, 9, 4, HOME_BED_COLOR, "north")
    t.set(3, 9, 2, "minecraft:chest", {"facing": "south", "type": "single", "waterlogged": "false"})
    t.set(3, 11, 6, *HANGING_LANTERN)
    t.set(3, 11, 10, *HANGING_LANTERN)
    house_sign(t, 5, 0)
    path_to_door(t, 3, 3, "minecraft:cobblestone")
    return t


def townhouse_brick():
    """Townhouse B, the brick house with a crow-stepped gable (base, 9 x 13): a flat brick front of 3 storeys with
    stone bands at the floors and tall windows. The front gable goes up in steps above the roof. The roof is dark oak.
    The shop has a wool awning. The chimney stands on the east wall. Beds: 3 on the first storey, 2 on the second."""
    rng = random.Random(3302)
    t = open_ground(9, 25, 13)
    floor_fill(t, 0, 2, 8, 12, 0, lambda p: "minecraft:stone_bricks" if p[0] in (0, 8) or p[1] in (2, 12)
               else "minecraft:dark_oak_planks")

    def brick(x, y, z, corner):
        if y in (1, 5, 9):
            return "minecraft:stone_bricks" if y == 1 or z == 2 else "minecraft:bricks"
        if corner and z == 2:
            return "minecraft:stone_bricks" if y % 2 else "minecraft:bricks"
        return "minecraft:bricks"
    walls(t, 0, 2, 8, 12, 1, 12, brick)
    for y in (4, 8):
        floor_fill(t, 1, 3, 7, 11, y, "minecraft:dark_oak_planks")
    # The roof: ridge along z, eaves at the layer 13, rise 2. The crow steps of the front gable stand 1 block above
    # the roof on each ring, with a slab cap.
    top = gable_roof(t, 0, 8, 2, 12, 13, ROOF_DARK, rise=2, hollow_ridge=True)
    solid_ridge(t, 4, top, 2, 12, ROOF_DARK[2])
    top -= 1
    gable_wall(t, 0, 8, 12, 13, 2, lambda p: ("minecraft:bricks", None), hollow_ridge=True)
    for x in range(9):
        r = min(x, 8 - x)
        high = 13 + 2 * r + 1
        for y in range(13, high + 1):
            t.set(x, y, 2, "minecraft:bricks")
        t.set(x, high + 1, 2, *slab("minecraft:stone_brick_slab"))
    floor_fill(t, 1, 3, 7, 11, 12, "minecraft:dark_oak_planks")
    for z in (5, 9):
        t.set(4, 13, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    t.set(4, 17, 2, "minecraft:glass_pane")
    t.set(4, 15, 2, "minecraft:glass_pane")
    # The shop front: a wide window, the door, an awning of wool on the front row.
    front_door(t, 4, 2, "dark_oak")
    for x in (1, 2, 3, 5, 6, 7):
        t.set(x, 2, 2, "minecraft:glass_pane")
        t.set(x, 3, 2, "minecraft:glass_pane")
    for x in range(0, 9):
        t.set(x, 4, 1, "minecraft:red_wool" if x % 2 else "minecraft:white_wool")
    t.set(4, 3, 2, "minecraft:chiseled_stone_bricks")
    # Tall windows of the upper storeys with stone sills, and windows in the side walls.
    for y in (6, 10):
        for x in (2, 4, 6):
            window(t, x, y, 2, "north", height=2, sill="minecraft:stone_brick_stairs")
    for z in (5, 9):
        for y in (6, 10):
            window(t, 0, y, z, "west", height=2)
    for z in (4, 11):
        for y in (6, 10):
            window(t, 8, y, z, "east", height=2)
    # The chimney on the east wall, from the ground up past the ridge.
    stack(t, 8, 7, 8, 8, 1, top + 2, "minecraft:bricks")
    t.set(7, 1, 7, *LIT_CAMPFIRE)
    t.set(7, 2, 7, "minecraft:brick_stairs", stairs("west", "top"))
    for y in (3,):
        t.set(7, y, 7, "minecraft:bricks")
    # The stairs: along the west wall to the first storey, along the east wall to the second.
    stair_run(t, 1, 1, 6, "south", 4, "minecraft:dark_oak_stairs")
    stair_run(t, 7, 5, 10, "north", 4, "minecraft:dark_oak_stairs")
    t.set(7, 4, 11, "minecraft:dark_oak_planks")
    # Shop: chests and a crafting table, a table, lanterns.
    t.set(7, 1, 3, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(1, 1, 3, "minecraft:crafting_table")
    cloth_table(t, 4, 1, 6, "dark_oak", "minecraft:red_carpet")
    cloth_table(t, 4, 1, 7, "dark_oak", "minecraft:red_carpet")
    t.set(5, 1, 11, "minecraft:furnace", {"facing": "north", "lit": "false"})
    t.set(4, 3, 4, *HANGING_LANTERN)
    t.set(4, 3, 9, *HANGING_LANTERN)
    # First storey: 3 beds and a chest.
    bed_at(t, 3, 5, 10, HOME_BED_COLOR, "south")
    bed_at(t, 5, 5, 10, HOME_BED_COLOR, "south")
    bed_at(t, 7, 5, 3, HOME_BED_COLOR, "south")
    t.set(1, 5, 3, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(4, 7, 5, *HANGING_LANTERN)
    t.set(4, 7, 9, *HANGING_LANTERN)
    # Second storey: 2 beds, a chest, bookshelves.
    bed_at(t, 2, 9, 3, HOME_BED_COLOR, "south")
    bed_at(t, 6, 9, 3, HOME_BED_COLOR, "south")
    t.set(1, 9, 11, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(4, 9, 11, "minecraft:bookshelf")
    t.set(3, 9, 11, "minecraft:bookshelf")
    t.set(4, 11, 5, *HANGING_LANTERN)
    t.set(4, 11, 9, *HANGING_LANTERN)
    house_sign(t, 7, 0)
    path_to_door(t, 4, 2, "minecraft:stone_bricks")
    return t


def townhouse_loggia():
    """Townhouse C, the house with a loggia (Sunreach, 9 x 13): 2 storeys of smooth sandstone, and a third storey at
    the back under a gable roof of red tiles. The front of the third storey is a loggia of 3 arches that opens on a
    roof terrace over the street. The hearth is at the back of the ground floor, with its flue in the back wall. Beds:
    2 on the first storey, 2 in the room of the loggia."""
    rng = random.Random(3303)
    t = open_ground(9, 19, 13)
    floor_fill(t, 0, 2, 8, 12, 0, lambda p: "minecraft:cut_sandstone" if p[0] in (0, 8) or p[1] in (2, 12)
               else "minecraft:smooth_sandstone")

    def wall(x, y, z, corner):
        if corner:
            return "minecraft:cut_sandstone"
        if y in (1, 5):
            return "minecraft:sandstone"
        if y == 8:
            return "minecraft:terracotta"
        return "minecraft:smooth_sandstone"
    walls(t, 0, 2, 8, 12, 1, 8, wall)
    floor_fill(t, 1, 3, 7, 11, 4, "minecraft:smooth_sandstone")
    floor_fill(t, 1, 3, 7, 11, 8, "minecraft:smooth_sandstone")
    # The roof terrace (z 2..6) with a parapet and a coping of slabs.
    for x, z in ring(0, 2, 8, 7):
        if z < 7:
            t.set(x, 9, z, "minecraft:smooth_sandstone")
            t.set(x, 10, z, *slab("minecraft:cut_sandstone_slab"))
    # The third storey (z 7..12): side and back walls, the loggia of 3 arches on z 7.
    walls(t, 0, 7, 8, 12, 9, 12, lambda x, y, z, c: None if z == 7 and 0 < x < 8 else
          ("minecraft:cut_sandstone" if c else "minecraft:smooth_sandstone"))
    for x in (2, 4, 6):
        for y in range(9, 12):
            t.set(x, y, 7, "minecraft:cut_sandstone")
    for x, facing in ((1, "east"), (3, "west"), (5, "east"), (7, "west")):
        t.set(x, 11, 7, "minecraft:sandstone_stairs", stairs(facing, "top"))
    for x in range(1, 8):
        t.set(x, 12, 7, "minecraft:smooth_sandstone")
    # The red tile roof: ridge along x, eaves at the layer 13 over z 6..12, 1 block out over the terrace.
    gable_roof(t, 6, 12, 0, 8, 13, RED_TILES, along="x")
    for x in (0, 8):
        gable_wall(t, 6, 12, x, 13, 1, lambda p: ("minecraft:smooth_sandstone", None), along="x")
        window(t, x, 14, 9, "west" if x == 0 else "east")
    # The ground floor: a shop with 2 wide windows and the door, an awning of wool.
    front_door(t, 4, 2, "jungle")
    t.set(4, 3, 2, "minecraft:chiseled_sandstone")
    for x in (1, 2, 6, 7):
        t.set(x, 2, 2, "minecraft:glass_pane")
        t.set(x, 3, 2, "minecraft:glass_pane")
    for x in range(0, 9):
        t.set(x, 4, 1, "minecraft:blue_wool" if x % 2 else "minecraft:white_wool")
    # The first storey: windows with sills and shutters of acacia on the front, windows in the sides.
    for x in (2, 6):
        window(t, x, 6, 2, "north", shutters="acacia", sill="minecraft:sandstone_stairs")
    t.set(4, 6, 2, "minecraft:glass_pane")
    for z in (5, 9):
        window(t, 0, 6, z, "west")
        window(t, 8, 6, z, "east")
        window(t, 0, 2, z, "west")
        window(t, 8, 2, z, "east")
    # The hearth at the back of the ground floor, and its flue in the back wall up past the roof.
    t.set(4, 1, 11, *LIT_CAMPFIRE)
    t.set(3, 1, 11, "minecraft:cut_sandstone")
    t.set(5, 1, 11, "minecraft:cut_sandstone")
    t.set(4, 2, 11, "minecraft:sandstone_stairs", stairs("south", "top"))
    t.set(4, 3, 11, "minecraft:sandstone")
    stack(t, 4, 12, 4, 12, 1, 16, "minecraft:cut_sandstone")
    # The stairs: along the west wall to the first storey, along the east wall to the terrace.
    stair_run(t, 1, 1, 6, "south", 4, "minecraft:sandstone_stairs")
    stair_run(t, 7, 5, 9, "north", 4, "minecraft:sandstone_stairs")
    t.set(7, 4, 10, "minecraft:smooth_sandstone")
    # Shop: a chest, the crafting table, a table, pots, lanterns.
    t.set(7, 1, 3, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(1, 1, 3, "minecraft:crafting_table")
    cloth_table(t, 4, 1, 6, "acacia", "minecraft:blue_carpet")
    t.set(6, 1, 11, "minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"})
    t.set(4, 3, 4, *HANGING_LANTERN)
    t.set(4, 3, 8, *HANGING_LANTERN)
    # First storey: 2 beds and a chest.
    bed_at(t, 3, 5, 10, HOME_BED_COLOR, "south")
    bed_at(t, 5, 5, 3, HOME_BED_COLOR, "south")
    t.set(1, 5, 3, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(4, 7, 6, *HANGING_LANTERN)
    t.set(4, 7, 10, *HANGING_LANTERN)
    # The room of the loggia: 2 beds along the back wall, a chest, lanterns under the roof.
    bed_at(t, 2, 9, 10, HOME_BED_COLOR, "south")
    bed_at(t, 6, 9, 10, HOME_BED_COLOR, "south")
    t.set(4, 9, 11, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(2, 14, 8, *HANGING_LANTERN)
    t.set(6, 14, 8, *HANGING_LANTERN)
    # The roof terrace: a table, pots and a lantern.
    cloth_table(t, 4, 9, 4, "acacia", "minecraft:orange_carpet")
    # The pots do not stand next to the parapet: from a pot there, a villager can step onto the parapet.
    t.set(2, 9, 4, potted("cactus"))
    t.set(6, 9, 4, "minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"})
    t.set(2, 9, 5, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    house_sign(t, 7, 0)
    path_to_door(t, 4, 2, "minecraft:smooth_sandstone")
    return t


CATALOGUE.update({
    "townhouse_jettied": CataloguePiece("home", townhouse_jettied, {"houses": 0}),
    "townhouse_brick": CataloguePiece("home", townhouse_brick, {"houses": 0}),
    "townhouse_loggia": CataloguePiece("home", townhouse_loggia, {"houses": 1}, ("sunreach",), "sunreach"),
})


# ---------------------------------------------------------------- long houses and farmhouses

# The long houses (family "long house", class M and W): long and low homes with the eaves near the ground, 3 or 4
# beds, and the animals or the stores under the same roof. Each one has its own form and materials: a Valeholm hall
# of horizontal logs with a saddle roof and a smoke louvre, a farmhouse with a byre end (all the cultures), and a
# Sunreach farm around a yard.


def longhouse_hall():
    """Long house A, the hall (Valeholm, 9 x 17): walls of horizontal spruce logs on a mossy plinth, and a thick
    roof of straw that comes down to 3 blocks above the ground. The 2 end bays are 1 layer higher than the middle bay:
    the ridge has a saddle. Crossed horns stand on the 2 gables, and a louvre on the ridge lets out the smoke of the long
    hearth. A porch roof shelters the door in the front gable. Beds: 4, on the 2 sides of the hearth."""
    rng = random.Random(3401)
    t = open_ground(9, 11, 17)
    floor_fill(t, 1, 2, 7, 15, 0, lambda p: rubble(rng) if p[0] in (1, 7) or p[1] in (2, 15)
               else "minecraft:spruce_planks")

    def logs(x, y, z, corner):
        if corner:
            return SPRUCE_LOG, LOG_Y
        if y == 1:
            return rubble(rng, 0.4)
        return SPRUCE_LOG, {"axis": "x" if z in (2, 15) else "z"}
    walls(t, 1, 2, 7, 15, 1, 3, logs)
    # The roof: ridge along z, eaves at the layer 3, 1 block out on all the sides.
    gable_roof(t, 0, 8, 1, 16, 3, THATCH)
    for z in (1, 16):
        gable_roof(t, 0, 8, z, z, 3, SPRUCE_ROOF)
    for z in (2, 15):
        gable_wall(t, 0, 8, z, 3, 1, lambda p: (SPRUCE_LOG, {"axis": "x"}))
    # The horns: 2 carved boards cross over the ridge at the 2 gables.
    for z in (1, 16):
        t.set(3, 7, z, "minecraft:spruce_stairs", stairs("west"))
        t.set(5, 7, z, "minecraft:spruce_stairs", stairs("east"))
    # The smoke louvre: an opening of the ridge (z 6..11) and a small roof on posts over its middle (z 7..10). A
    # builder on a scaffolding in the ends of the opening reaches the small roof.
    for z in range(6, 12):
        t.set(4, 7, z, "minecraft:air")
    for z in range(7, 11):
        if z in (7, 10):
            t.set(3, 7, z, "minecraft:spruce_fence")
            t.set(5, 7, z, "minecraft:spruce_fence")
        t.set(3, 8, z, "minecraft:spruce_stairs", stairs("east"))
        t.set(5, 8, z, "minecraft:spruce_stairs", stairs("west"))
        t.set(4, 8, z, *slab("minecraft:spruce_slab", "top"))
    # The porch: a small gable roof on 2 posts over the door.
    for x in (2, 6):
        for y in (1, 2, 3):
            t.set(x, y, 1, "minecraft:spruce_fence")
    gable_roof(t, 2, 6, 0, 1, 4, THATCH)
    front_door(t, 4, 2)
    t.set(4, 3, 2, SPRUCE_LOG, {"axis": "x"})
    t.set(4, 5, 1, *HANGING_LANTERN)
    # Small windows with shutters in the long walls and in the back gable.
    for z in (4, 13):
        window(t, 1, 2, z, "west", shutters="spruce")
        window(t, 7, 2, z, "east", shutters="spruce")
    window(t, 4, 5, 2, "north")
    window(t, 4, 5, 15, "south")
    # The long hearth in the middle: 2 fires in a frame of stone slabs under the louvre.
    for z in (7, 8, 9, 10):
        t.set(4, 0, z, "minecraft:stone_bricks")
    t.set(4, 1, 8, *LIT_CAMPFIRE)
    t.set(4, 1, 9, *LIT_CAMPFIRE)
    t.set(4, 1, 7, *slab("minecraft:stone_brick_slab"))
    t.set(4, 1, 10, *slab("minecraft:stone_brick_slab"))
    # Beds on the 2 sides, chests and a crafting table, benches, lanterns on the posts.
    bed_at(t, 2, 1, 6, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 6, HOME_BED_COLOR, "south")
    bed_at(t, 2, 1, 11, HOME_BED_COLOR, "north")
    bed_at(t, 6, 1, 11, HOME_BED_COLOR, "north")
    t.set(2, 1, 14, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(6, 1, 14, "minecraft:crafting_table")
    t.set(2, 1, 3, "minecraft:spruce_stairs", stairs("west"))
    t.set(6, 1, 3, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(4, 1, 14, "minecraft:spruce_stairs", stairs("south"))
    for z in (4, 13):
        t.set(4, 6, z, *HANGING_LANTERN)
    house_sign(t, 7, 0)
    path_to_door(t, 4, 2)
    return t


def farmhouse_byre():
    """Long house B, the farmhouse with a byre (all the cultures, 9 x 17): the house in front, the byre at the back,
    under 2 roofs of different heights. The house is a frame of oak with white daub under a roof of brown tiles (mud
    bricks), with a brick chimney on the west wall. The byre has fieldstone walls under a lower roof of thatch, stalls with hay, a wide
    door on the east side and a hay door with a hoist in the back gable. Beds: 3 in the house."""
    rng = random.Random(3402)
    t = open_ground(9, 16, 17)
    clay = ("minecraft:mud_brick_stairs", "minecraft:mud_brick_slab", "minecraft:mud_bricks")
    # The house: x 1..7, z 2..8.
    floor_fill(t, 1, 2, 7, 8, 0, lambda p: rubble(rng) if p[0] in (1, 7) or p[1] in (2, 8)
               else "minecraft:oak_planks")
    posts = {(4, 2), (1, 5), (7, 5)}

    def frame(x, y, z, corner):
        if corner or (x, z) in posts:
            return OAK_STRIPPED, LOG_Y
        if y == 1:
            return rubble(rng)
        if y == 4:
            return OAK_STRIPPED, {"axis": "x" if z in (2, 8) else "z"}
        return "minecraft:white_terracotta"
    walls(t, 1, 2, 7, 8, 1, 5, frame)
    top = gable_roof(t, 0, 8, 1, 8, 5, clay)
    gable_wall(t, 0, 8, 2, 5, 1, lambda p: ("minecraft:white_terracotta", None))
    for y in (6, 7):
        t.set(4, y, 2, OAK_STRIPPED, LOG_Y)
    # The byre: x 1..7, z 9..15, fieldstone, a lower thatch roof (eaves at the layer 4).
    floor_fill(t, 1, 9, 7, 15, 0, lambda p: rubble(rng) if p[0] in (1, 7) or p[1] == 15 else "minecraft:coarse_dirt")

    def stone(x, y, z, corner):
        if corner:
            return "minecraft:stone_bricks"
        return "minecraft:mossy_cobblestone" if y == 1 and rng.random() < 0.5 else fieldstone(rng)
    walls(t, 1, 8, 7, 15, 1, 4, lambda x, y, z, c: None if z == 8 else stone(x, y, z, c))
    gable_roof(t, 0, 8, 9, 16, 4, THATCH)
    gable_wall(t, 0, 8, 15, 4, 1, lambda p: ("minecraft:oak_planks", None))
    gable_wall(t, 0, 8, 8, 4, 1, lambda p: ("minecraft:oak_planks", None))
    # The house door, windows with sills and shutters, a gable window.
    front_door(t, 4, 2, "oak")
    t.set(4, 3, 2, OAK_STRIPPED, {"axis": "x"})
    for x in (2, 6):
        window(t, x, 2, 2, "north", sill="minecraft:oak_stairs", shutters="oak")
    for z in (4, 6):
        window(t, 1, 2, z, "west", shutters="oak")
    window(t, 7, 2, 4, "east", shutters="oak")
    window(t, 4, 7, 2, "north")
    t.set(3, 3, 1, *wall_torch("north"))
    t.set(5, 3, 1, *wall_torch("north"))
    # The brick chimney outside the west wall of the house, with the hearth in the wall.
    stack(t, 0, 6, 0, 7, 1, top + 1, "minecraft:bricks")
    t.set(1, 1, 7, *LIT_CAMPFIRE)
    t.set(1, 1, 6, "minecraft:bricks")
    t.set(2, 2, 7, "minecraft:brick_stairs", stairs("west", "top"))
    for y in (2, 3):
        t.set(1, y, 7, "minecraft:bricks")
    # House: 3 beds, a table, a chest, the crafting table, lanterns.
    bed_at(t, 2, 1, 3, HOME_BED_COLOR, "south")
    bed_at(t, 2, 1, 5, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 5, HOME_BED_COLOR, "south")
    t.set(5, 1, 3, "minecraft:chest", {"facing": "south", "type": "single", "waterlogged": "false"})
    t.set(6, 1, 3, "minecraft:crafting_table")
    cloth_table(t, 4, 1, 5, "oak", None)
    t.set(4, 2, 5, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # A door from the house to the byre.
    t.set(2, 1, 8, "minecraft:air")
    t.set(2, 2, 8, "minecraft:air")
    wood_door(t, 2, 1, 8, "south", "oak")
    # The byre: stalls of oak fences with hay, a feed trough, the wide door on the east side, the hay door.
    for z in (10, 13):
        for x in (2, 3):
            t.set(x, 1, z, "minecraft:oak_fence")
    for z in (11, 12, 14):
        t.set(2, 1, z, "minecraft:hay_block", LOG_Y)
    t.set(2, 2, 11, "minecraft:hay_block", LOG_Y)
    t.set(6, 1, 14, "minecraft:hay_block", LOG_Y)
    t.set(6, 1, 13, "minecraft:hay_block", LOG_Y)
    t.set(6, 2, 14, "minecraft:hay_block", LOG_Y)
    for z in (11, 12):
        for y in (1, 2, 3):
            t.set(7, y, z, "minecraft:air")
    for y in (1, 2, 3):
        t.set(7, y, 10, OAK_STRIPPED, LOG_Y)
        t.set(7, y, 13, OAK_STRIPPED, LOG_Y)
    floor_fill(t, 2, 12, 6, 14, 4, "minecraft:oak_planks")
    t.set(4, 3, 12, *HANGING_LANTERN)
    t.set(4, 3, 14, *HANGING_LANTERN)
    # The hay door with a hoist beam in the back gable.
    t.set(4, 5, 15, "minecraft:air")
    t.set(4, 5, 14, "minecraft:hay_block", LOG_Y)
    t.set(4, 7, 16, "minecraft:oak_fence")
    t.set(4, 6, 16, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    # Outside: a lantern at the byre door, a cart wheel of a grindstone, the sign, a path.
    t.set(8, 1, 9, "minecraft:oak_fence")
    t.set(8, 2, 9, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    t.set(8, 1, 14, "minecraft:oak_fence")
    t.set(8, 2, 14, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    t.set(0, 1, 12, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    house_sign(t, 7, 0)
    path_to_door(t, 4, 2)
    return t


def courtyard_farm():
    """Long house C, the courtyard farm (Sunreach, 13 x 13): 3 low ranges of smooth sandstone around a yard, and a
    front wall with a gate arch. The roofs are pent roofs of red tiles that slope down to the yard. The west range is
    the house with 4 beds. The back range has the kitchen and the oven. The east range is the store with hay and
    pots. The yard has a well and a trough."""
    rng = random.Random(3403)
    t = open_ground(13, 10, 13)
    floor_fill(t, 0, 1, 12, 12, 0, lambda p: "minecraft:smooth_sandstone" if 4 <= p[0] <= 8 and p[1] <= 8
               else "minecraft:sandstone")
    # The ranges: west x 0..4, east x 8..12, back z 8..12. Walls 3 high, a band of terracotta.

    def wall(x, y, z, corner):
        if corner:
            return "minecraft:cut_sandstone"
        return "minecraft:terracotta" if y == 4 else "minecraft:smooth_sandstone"
    walls(t, 0, 1, 4, 12, 1, 4, wall)
    walls(t, 8, 1, 12, 12, 1, 4, wall)
    walls(t, 4, 8, 8, 12, 1, 4, wall)
    # The front wall with the gate arch (x 5..7, z 1).
    for x in range(4, 9):
        for y in range(1, 4):
            t.set(x, y, 1, "minecraft:smooth_sandstone")
        t.set(x, 4, 1, *slab("minecraft:cut_sandstone_slab"))
    for y in (1, 2):
        t.set(6, y, 1, "minecraft:air")
    t.set(5, 3, 1, "minecraft:sandstone_stairs", stairs("east", "top"))
    t.set(7, 3, 1, "minecraft:sandstone_stairs", stairs("west", "top"))
    t.set(6, 3, 1, "minecraft:air")
    t.set(6, 4, 1, "minecraft:chiseled_sandstone")
    t.set(6, 5, 1, *slab("minecraft:cut_sandstone_slab"))
    t.jigsaw(6, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    # Pent roofs of red tiles: each range slopes down to the yard, 1 block out over the yard.
    for z in range(1, 13):
        for x, y in ((0, 7), (1, 7), (2, 6), (3, 6), (4, 5), (5, 5)):
            if z < 8 or x < 4:
                t.set(x, y, z, RED_TILES[0], stairs("east"))
        for x, y in ((12, 7), (11, 7), (10, 6), (9, 6), (8, 5), (7, 5)):
            if z < 8 or x > 8:
                t.set(x, y, z, RED_TILES[0], stairs("west"))
    for x in range(4, 9):
        for z, y in ((12, 7), (11, 7), (10, 6), (9, 6), (8, 5), (7, 5)):
            t.set(x, y, z, RED_TILES[0], stairs("north"))
    for z in range(1, 13):
        for x in (0, 1):
            t.set(x, 6, z, "minecraft:smooth_sandstone")
        for x in (11, 12):
            t.set(x, 6, z, "minecraft:smooth_sandstone")
        t.set(2, 5, z, "minecraft:smooth_sandstone")
        t.set(3, 5, z, "minecraft:smooth_sandstone")
        t.set(10, 5, z, "minecraft:smooth_sandstone")
        t.set(9, 5, z, "minecraft:smooth_sandstone")
    for x in range(4, 9):
        for z in (11, 12):
            t.set(x, 6, z, "minecraft:smooth_sandstone")
        t.set(x, 5, 10, "minecraft:smooth_sandstone")
        t.set(x, 5, 9, "minecraft:smooth_sandstone")
    for z in (1, 12):
        for x in (0, 1, 11, 12):
            t.set(x, 5, z, "minecraft:smooth_sandstone")
    for x in range(1, 12):
        t.set(x, 5, 12, "minecraft:smooth_sandstone")
    # Fix the corners where the roofs meet: inner corner stairs over the yard corners.
    # Doors to the yard, windows to the street and the sides.
    wood_door(t, 4, 1, 4, "east", "jungle")
    wood_door(t, 8, 1, 4, "west", "jungle")
    wood_door(t, 6, 1, 8, "north", "jungle")
    for z in (3, 6, 10):
        window(t, 0, 2, z, "west")
        window(t, 12, 2, z, "east")
    for x in (2, 10):
        window(t, x, 2, 1, "north", shutters="acacia")
    window(t, 6, 2, 12, "south")
    # The yard: a well (water cauldron under a frame), a trough, hay, pots, palms in pots, lanterns.
    t.set(6, 1, 5, "minecraft:water_cauldron", {"level": "3"})
    t.set(5, 1, 6, "minecraft:hay_block", LOG_Y)
    t.set(7, 1, 3, "minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"})
    t.set(5, 1, 3, potted("cactus"))
    for x, z in ((5, 7), (7, 7)):
        t.set(x, 1, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    t.set(6, 1, 2, "minecraft:air")
    # The house (west range): 4 beds, a chest, lanterns.
    bed_at(t, 1, 1, 2, HOME_BED_COLOR, "south")
    bed_at(t, 3, 1, 2, HOME_BED_COLOR, "south")
    bed_at(t, 1, 1, 9, HOME_BED_COLOR, "north")
    bed_at(t, 3, 1, 10, HOME_BED_COLOR, "south")
    t.set(1, 1, 5, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    for z in (3, 7, 10):
        t.set(2, 4, z, *HANGING_LANTERN)
    # The kitchen (back range): the oven, a table, the flue.
    t.set(6, 1, 11, "minecraft:furnace", {"facing": "north", "lit": "false"})
    t.set(5, 1, 11, "minecraft:crafting_table")
    stack(t, 6, 12, 6, 12, 1, 8, "minecraft:cut_sandstone")
    t.set(6, 4, 10, *HANGING_LANTERN)
    # The store (east range): hay, pots, a chest, lanterns.
    for z in (2, 3, 9, 10, 11):
        t.set(11, 1, z, "minecraft:hay_block", LOG_Y)
    t.set(11, 2, 10, "minecraft:hay_block", LOG_Y)
    t.set(9, 1, 2, "minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"})
    t.set(9, 1, 11, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    for z in (3, 7, 10):
        t.set(10, 4, z, *HANGING_LANTERN)
    house_sign(t, 8, 0)
    path_to_door(t, 6, 1, "minecraft:smooth_sandstone")
    return t


CATALOGUE.update({
    "longhouse_hall": CataloguePiece("home", longhouse_hall, {"houses": 1}, ("valeholm",), "valeholm"),
    "farmhouse_byre": CataloguePiece("home", farmhouse_byre, {"houses": 0}),
    "courtyard_farm": CataloguePiece("home", courtyard_farm, {"houses": 1}, ("sunreach",), "sunreach"),
})


# ---------------------------------------------------------------- manors

# The manors (family "manor", class L and XL): the largest homes, wide and tall, with 7 or 8 beds, a garden and 2
# hearths. Each manor has its own form and materials: a hall of stone and timber under a slate hip roof behind a walled
# garden, a brick manor with a tower and a copper roof, and a Sunreach villa around a courtyard with a pool.
COPPER = COPPER_ROOF


def hedge():
    """A block of a hedge: persistent oak leaves."""
    return "minecraft:oak_leaves", {"distance": "7", "persistent": "true", "waterlogged": "false"}


def manor_hall():
    """Manor A, the hall (base, 13 x 17): a ground floor of stone bricks and an upper storey of dark oak frame and
    white daub under a slate hip roof. The roof goes 1 block out on all the sides. 2 stone chimneys stand on the
    side walls. A porch on 2 stone posts carries a balcony. A walled garden with a gate, hedges and flower beds is in
    front. Beds: 7 on the upper storey."""
    rng = random.Random(3501)
    t = open_ground(13, 20, 17)
    # The garden: z 0..5, a low wall with a gate at x 5..7, hedges and flowers, a path to the porch.
    for x in range(13):
        if x not in (5, 6, 7):
            t.set(x, 1, 0, "minecraft:stone_brick_wall")
    for z in range(0, 6):
        t.set(0, 1, z, "minecraft:stone_brick_wall")
        t.set(12, 1, z, "minecraft:stone_brick_wall")
    for x in (4, 8):
        t.set(x, 1, 0, "minecraft:stone_bricks")
        t.set(x, 2, 0, "minecraft:stone_bricks")
        t.set(x, 3, 0, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    for x in list(range(1, 4)) + list(range(9, 12)):
        t.set(x, 1, 1, hedge()[0], hedge()[1])
        t.set(x, 0, 3, "minecraft:coarse_dirt")
    for k, x in enumerate((1, 2, 3, 9, 10, 11)):
        t.set(x, 1, 3, ("minecraft:red_tulip", "minecraft:white_tulip", "minecraft:allium")[k % 3])
    for z in range(0, 6):
        t.set(6, 0, z, "minecraft:stone_bricks")
        if z:
            t.set(5, 0, z, "minecraft:gravel")
            t.set(7, 0, z, "minecraft:gravel")
    # The house: x 1..11, z 6..15. Ground floor of stone (layers 1..4), upper storey of frame (5..8).
    floor_fill(t, 1, 6, 11, 15, 0, lambda p: "minecraft:stone_bricks" if p[0] in (1, 11) or p[1] in (6, 15)
               else "minecraft:dark_oak_planks")

    def stone(x, y, z, corner):
        if corner:
            return "minecraft:chiseled_stone_bricks" if y == 4 else "minecraft:stone_bricks"
        return rubble(rng, 0.2) if y == 1 else stone_mix(rng, 0.08)
    walls(t, 1, 6, 11, 15, 1, 4, stone)
    posts = {(3, 6), (6, 6), (9, 6), (3, 15), (6, 15), (9, 15), (1, 9), (1, 12), (11, 9), (11, 12)}

    def frame(x, y, z, corner):
        if corner or (x, z) in posts:
            return DARK_STRIPPED, LOG_Y
        if y == 8:
            return DARK_STRIPPED, {"axis": "x" if z in (6, 15) else "z"}
        return "minecraft:calcite"
    walls(t, 1, 6, 11, 15, 5, 8, frame)
    for x in range(1, 12):
        t.set(x, 5, 5, "minecraft:dark_oak_stairs", stairs("north", "top"))
        t.set(x, 5, 16, "minecraft:dark_oak_stairs", stairs("south", "top"))
    floor_fill(t, 2, 7, 10, 14, 4, "minecraft:dark_oak_planks")
    # The hip roof: 13 x 14, thus its ridge is a row of 2 slabs that a builder reaches from under it.
    hip_roof(t, 0, 12, 3, 16, 9, ROOF_TILES)
    floor_fill(t, 2, 7, 10, 14, 9, "minecraft:dark_oak_planks")
    # The chimneys: on the west and east walls, with the hearths in the walls of the ground floor.
    for x, inside, out in ((0, 1, "east"), (12, 11, "west")):
        stack(t, x, 10, x, 11, 1, 17, lambda p: rubble(rng) if p[1] < 5 else stone_mix(rng, 0.1))
        t.set(inside, 1, 10, *LIT_CAMPFIRE)
        t.set(inside, 1, 11, "minecraft:stone_bricks")
        t.set(inside + SIDES[out][0], 2, 10, "minecraft:stone_brick_stairs", stairs(TOWARD[out], "top"))
        for y in (2, 3):
            t.set(inside, y, 10, "minecraft:stone_bricks")
    # The porch: 2 stone posts, a roof of slabs that is the floor of the balcony, a railing of fences.
    for x in (5, 7):
        for y in (1, 2, 3):
            t.set(x, y, 4, "minecraft:stone_bricks" if y != 2 else "minecraft:stone_brick_wall")
    for x in (5, 6, 7):
        for z in (4, 5):
            t.set(x, 4, z, "minecraft:stone_brick_slab", {"type": "top", "waterlogged": "false"})
        t.set(x, 5, 4, "minecraft:dark_oak_fence")
    t.set(5, 5, 5, "minecraft:dark_oak_fence")
    t.set(7, 5, 5, "minecraft:dark_oak_fence")
    t.set(6, 3, 5, *HANGING_LANTERN)
    front_door(t, 6, 6, "dark_oak")
    t.set(6, 3, 6, "minecraft:chiseled_stone_bricks")
    wood_door(t, 6, 5, 6, "north", "dark_oak")
    # Windows: tall windows with stone sills on the ground floor, windows with shutters on the upper storey.
    for x in (2, 4, 8, 10):
        window(t, x, 2, 6, "north", height=2, sill="minecraft:stone_brick_stairs")
        window(t, x, 6, 6, "north", shutters="dark_oak")
    for x in (2, 4, 8, 10):
        window(t, x, 2, 15, "south", height=2)
        window(t, x, 6, 15, "south")
    for z in (7, 13):
        window(t, 1, 2, z, "west", height=2)
        window(t, 11, 2, z, "east", height=2)
        window(t, 1, 6, z, "west")
        window(t, 11, 6, z, "east")
    # Ground floor: the long table with chairs, the kitchen corner, chests, the stair to the upper storey.
    for x in (3, 4, 5):
        cloth_table(t, x, 1, 11, "dark_oak", "minecraft:white_carpet")
        chair(t, x, 1, 10, "north", "dark_oak")
        chair(t, x, 1, 12, "south", "dark_oak")
    t.set(10, 1, 14, "minecraft:furnace", {"facing": "west", "lit": "false"})
    t.set(10, 1, 13, "minecraft:crafting_table")
    t.set(8, 1, 14, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(2, 1, 14, "minecraft:bookshelf")
    t.set(2, 2, 14, "minecraft:bookshelf")
    t.set(3, 1, 14, "minecraft:bookshelf")
    stair_run(t, 7, 1, 10, "south", 4, "minecraft:dark_oak_stairs")
    for x, z in ((4, 8), (8, 8), (4, 13), (8, 13)):
        t.set(x, 3, z, *HANGING_LANTERN)
    # Upper storey: 4 beds along the back wall, 3 along the front wall, chests and lanterns.
    for x in (2, 4, 9):
        bed_at(t, x, 5, 13, HOME_BED_COLOR, "south")
    for x in (2, 4, 8, 10):
        bed_at(t, x, 5, 8, HOME_BED_COLOR, "north")
    t.set(10, 5, 11, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(3, 5, 10, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    for x, z in ((3, 9), (9, 9), (3, 12), (9, 12)):
        t.set(x, 8, z, *HANGING_LANTERN)
    t.set(4, 10, 11, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    house_sign(t, 4, 1)
    return t


def manor_tower():
    """Manor B, the tower manor (base, 17 x 21): a brick house of 2 storeys with stone corners and bands under a
    steep roof of green copper, and a square tower of 4 storeys at the front east corner with a copper spire. A
    forecourt with a gate is in front, and a walled orchard is on the east side. Beds: 7 on the upper storey of the
    house, 1 in the tower."""
    rng = random.Random(3502)
    t = open_ground(17, 30, 21)
    # The forecourt: z 0..5, a brick wall with a gate at x 7..9, pillars with lanterns.
    for x in range(17):
        if x not in (7, 8, 9):
            t.set(x, 1, 0, "minecraft:bricks")
            t.set(x, 2, 0, *slab("minecraft:stone_brick_slab"))
    for x in (6, 10):
        for y in (1, 2, 3):
            t.set(x, y, 0, "minecraft:stone_bricks")
        t.set(x, 4, 0, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    for z in range(0, 6):
        t.set(0, 1, z, "minecraft:bricks")
        t.set(0, 2, z, *slab("minecraft:stone_brick_slab"))
        t.set(8, 0, z, "minecraft:stone_bricks")
    # The house: x 1..9, z 6..19. Bricks, stone corners, stone bands at the layers 1 and 5.
    floor_fill(t, 1, 6, 9, 19, 0, lambda p: "minecraft:stone_bricks" if p[0] in (1, 9) or p[1] in (6, 19)
               else "minecraft:spruce_planks")

    def brick(x, y, z, corner):
        if corner:
            return "minecraft:stone_bricks"
        return "minecraft:stone_bricks" if y in (1, 5) else "minecraft:bricks"
    walls(t, 1, 6, 9, 19, 1, 9, brick)
    floor_fill(t, 2, 7, 8, 18, 4, "minecraft:spruce_planks")
    top = gable_roof(t, 0, 10, 5, 20, 10, COPPER, rise=2, hollow_ridge=True)
    solid_ridge(t, 5, top, 5, 20, COPPER[2])
    top -= 1
    for z in (6, 19):
        gable_wall(t, 0, 10, z, 10, 2, lambda p: ("minecraft:bricks", None), hollow_ridge=True)
        window(t, 5, 13, z, "north" if z == 6 else "south", height=2)
    floor_fill(t, 2, 7, 8, 18, 9, "minecraft:spruce_planks")
    # The tower: x 10..14, z 4..8, 5 storeys, floors at the layers 4, 8, 12 and 16, a copper spire.
    floor_fill(t, 10, 4, 14, 8, 0, "minecraft:stone_bricks")
    walls(t, 10, 4, 14, 8, 1, 20, lambda x, y, z, c: "minecraft:stone_bricks" if c or y in (1, 8, 16, 20)
          else "minecraft:bricks")
    for y in (4, 8, 12, 16):
        floor_fill(t, 11, 5, 13, 7, y, "minecraft:spruce_planks")
    # The spire: a hip roof of copper that ends in a full block, open under it to the top floor.
    hip_roof(t, 9, 15, 3, 9, 21, COPPER)
    t.set(12, 24, 6, "minecraft:air")
    t.set(12, 23, 6, COPPER[2])
    for y in (2, 6, 10, 14, 18):
        window(t, 12, y, 4, "north", height=2)
        window(t, 14, y, 6, "east", height=2)
    # The door of the house and the door from the house to the tower on the upper storey.
    front_door(t, 8, 6, "dark_oak")
    t.set(8, 3, 6, "minecraft:chiseled_stone_bricks")
    for y in (5, 6):
        t.set(9, y, 7, "minecraft:air")
    wood_door(t, 10, 5, 7, "east", "dark_oak")
    # Windows of the house with stone sills.
    for x in (3, 5):
        window(t, x, 2, 6, "north", height=2, sill="minecraft:stone_brick_stairs")
    for x in (3, 5, 7):
        window(t, x, 6, 6, "north", height=2, sill="minecraft:stone_brick_stairs")
    for z in (9, 12, 15, 18):
        window(t, 1, 2, z, "west", height=2)
        window(t, 1, 6, z, "west", height=2)
        window(t, 9, 2, z, "east", height=2)
        window(t, 9, 6, z, "east", height=2)
    # The chimneys: a stack on the back gable, with the hearth in the back wall.
    stack(t, 4, 20, 6, 20, 1, top + 2, "minecraft:bricks")
    t.set(5, 1, 19, *LIT_CAMPFIRE)
    t.set(5, 2, 19, "minecraft:bricks")
    t.set(5, 2, 18, "minecraft:brick_stairs", stairs("south", "top"))
    t.set(4, 1, 18, "minecraft:bricks")
    t.set(6, 1, 18, "minecraft:bricks")
    # The orchard on the east side: a brick wall, fruit trees of oak with leaves, grass and flowers.
    for z in range(9, 21):
        t.set(16, 1, z, "minecraft:bricks")
        t.set(16, 2, z, *slab("minecraft:stone_brick_slab"))
    for x in range(10, 17):
        t.set(x, 1, 20, "minecraft:bricks")
        t.set(x, 2, 20, *slab("minecraft:stone_brick_slab"))
    for cx, cz in ((12, 11), (13, 16)):
        for y in (1, 2, 3):
            t.set(cx, y, cz, "minecraft:oak_log", LOG_Y)
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                for y in (4, 5):
                    if (dx, dz) == (0, 0) and y == 4:
                        t.set(cx, y, cz, "minecraft:oak_log", LOG_Y)
                    elif y == 4 or (dx == 0 or dz == 0):
                        t.set(cx + dx, y, cz + dz, *hedge())
    for x, z in ((11, 18), (14, 10), (15, 13), (11, 14)):
        t.set(x, 1, z, ("minecraft:poppy", "minecraft:oxeye_daisy", "minecraft:cornflower", "minecraft:allium")
              [(x + z) % 4])
    t.set(15, 1, 19, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    t.set(11, 1, 9, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Ground floor: the hall with the long table, the kitchen, the stair.
    for z in (10, 11, 12):
        cloth_table(t, 4, 1, z, "spruce", "minecraft:green_carpet")
        chair(t, 3, 1, z, "west")
        chair(t, 5, 1, z, "east")
    t.set(8, 1, 17, "minecraft:furnace", {"facing": "west", "lit": "false"})
    t.set(8, 1, 16, "minecraft:crafting_table")
    t.set(8, 1, 15, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(2, 1, 7, "minecraft:bookshelf")
    t.set(2, 2, 7, "minecraft:bookshelf")
    stair_run(t, 7, 1, 9, "south", 4, "minecraft:spruce_stairs")
    for z in (8, 11, 14, 17):
        t.set(5, 3, z, *HANGING_LANTERN)
    # Upper storey: 7 beds along the walls, chests, lanterns.
    for z in (8, 11, 14, 17):
        bed_at(t, 3, 5, z, HOME_BED_COLOR, "west")
    for z in (14, 17):
        bed_at(t, 7, 5, z, HOME_BED_COLOR, "east")
    bed_at(t, 5, 5, 17, HOME_BED_COLOR, "south")
    t.set(8, 5, 11, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    for z in (8, 11, 14, 17):
        t.set(5, 8, z, *HANGING_LANTERN)
    for z in (9, 15):
        t.set(5, 10, z, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # The tower: a bed and a chest on the first storey, lanterns on each storey.
    bed_at(t, 13, 5, 5, HOME_BED_COLOR, "south")
    t.set(11, 5, 5, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    for y in (3, 7, 11, 15):
        t.set(12, y, 6, *HANGING_LANTERN)
    t.set(12, 17, 6, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    house_sign(t, 11, 1)
    return t


def villa_courtyard():
    """Manor C, the courtyard villa (Sunreach, 17 x 21): a ring of rooms of smooth sandstone around a courtyard with
    an arcade of columns and a pool. The roof of red tiles slopes out to the street and in to the courtyard. The door
    in the middle of the front opens on a hall to the arcade. Beds: 3 in each side wing, 1 in the back hall."""
    rng = random.Random(3503)
    t = open_ground(17, 12, 21)
    floor_fill(t, 0, 2, 16, 20, 0, "minecraft:smooth_sandstone")
    # The outer walls (x 0..16, z 2..20) and the inner walls (x 4..12, z 6..16), 5 layers high.

    def outer(x, y, z, corner):
        if corner:
            return "minecraft:cut_sandstone"
        return "minecraft:terracotta" if y == 5 else "minecraft:sandstone" if y == 1 else "minecraft:smooth_sandstone"
    walls(t, 0, 2, 16, 20, 1, 5, outer)
    walls(t, 4, 6, 12, 16, 1, 4, lambda x, y, z, c: "minecraft:cut_sandstone" if c else "minecraft:smooth_sandstone")
    # The arcade: columns on the ring x 6..10, z 8..14 under the inner eave, the courtyard inside it.
    for x, z in ring(6, 8, 10, 14):
        if (x + z) % 2 == 0:
            for y in (1, 2, 3):
                t.set(x, y, z, "minecraft:sandstone_wall" if y == 2 else "minecraft:cut_sandstone")
    floor_fill(t, 7, 9, 9, 13, 0, "minecraft:smooth_sandstone")
    # The pool in the middle of the courtyard, palms in 2 corners.
    for z in (10, 11, 12):
        t.set(8, 0, z, "minecraft:water")
    for x, z in ((7, 9), (9, 13)):
        for y in (1, 2, 3, 4):
            t.set(x, y, z, "minecraft:jungle_log", LOG_Y)
        for dx, dz in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
            t.set(x + dx, 5, z + dz, "minecraft:jungle_leaves", {"distance": "7", "persistent": "true",
                                                               "waterlogged": "false"})
    # The roof: an outer hip of red tiles (rings 0..2), a flat top, and an inner slope down to the courtyard.
    for k in range(3):
        x0, x1, z0, z1, y = k, 16 - k, 2 + k, 20 - k, 6 + k
        for x, z in ring(x0, z0, x1, z1):
            if (x, z) in ((x0, z0), (x1, z0), (x0, z1), (x1, z1)):
                state = {**stairs("south" if z == z0 else "north"),
                         "shape": "outer_left" if (x == x0) == (z == z0) else "outer_right"}
            elif z == z0:
                state = stairs("south")
            elif z == z1:
                state = stairs("north")
            elif x == x0:
                state = stairs("east")
            else:
                state = stairs("west")
            t.set(x, y, z, RED_TILES[0], state)
    for x, z in ring(3, 5, 13, 17):
        t.set(x, 7, z, "minecraft:red_sandstone")
    for k, y in ((4, 7), (5, 6)):
        x0, x1, z0, z1 = k, 16 - k, 2 + k, 20 - k
        for x, z in ring(x0, z0, x1, z1):
            if x in (x0, x1) and z in (z0, z1):
                t.set(x, y, z, "minecraft:red_sandstone")
            elif z == z0:
                t.set(x, y, z, RED_TILES[0], stairs("north"))
            elif z == z1:
                t.set(x, y, z, RED_TILES[0], stairs("south"))
            elif x == x0:
                t.set(x, y, z, RED_TILES[0], stairs("west"))
            else:
                t.set(x, y, z, RED_TILES[0], stairs("east"))
    for x, z in ring(6, 8, 10, 14):
        if (x + z) % 2 == 0:
            t.set(x, 4, z, "minecraft:cut_sandstone")
        t.set(x, 5, z, "minecraft:smooth_sandstone")
    # The ceilings of the rooms under the outer roof.
    for x in range(1, 16):
        for z in range(3, 20):
            if not (4 <= x <= 12 and 6 <= z <= 16) and t.get(x, 6, z) in (None, "minecraft:air"):
                t.set(x, 6, z, "minecraft:smooth_sandstone")
    for x in range(5, 12):
        for z in range(7, 16):
            if not (6 <= x <= 10 and 8 <= z <= 14) and t.get(x, 5, z) in (None, "minecraft:air"):
                t.set(x, 5, z, "minecraft:smooth_sandstone")
    # The door, the hall to the arcade, the doors of the wings and of the back hall.
    front_door(t, 8, 2, "jungle")
    t.set(8, 3, 2, "minecraft:chiseled_sandstone")
    for y in (1, 2):
        t.set(8, y, 6, "minecraft:air")
        t.set(4, y, 11, "minecraft:air")
        t.set(12, y, 11, "minecraft:air")
        t.set(8, y, 16, "minecraft:air")
    t.set(8, 3, 6, "minecraft:chiseled_sandstone")
    for x in (5, 11):
        for y in (1, 2, 3):
            t.set(x, y, 5, "minecraft:smooth_sandstone")
            t.set(x, y, 17, "minecraft:smooth_sandstone")
    for x in (3, 13):
        for y in (1, 2, 3):
            t.set(x, y, 5, "minecraft:smooth_sandstone")
    for x in (2, 4, 12, 14):
        window(t, x, 2, 2, "north", height=2)
    for z in (5, 9, 13, 17):
        window(t, 0, 2, z, "west", height=2)
        window(t, 16, 2, z, "east", height=2)
    for x in (4, 8, 12):
        window(t, x, 2, 20, "south", height=2)
    for x in (6, 10):
        for y in (2, 3):
            t.set(x, y, 2, "minecraft:cut_sandstone")
        t.set(x, 1, 1, potted("cactus"))
    # Wings: 3 beds against the outer wall of each side wing, chests, lanterns.
    for z in (8, 11, 14):
        bed_at(t, 2, 1, z, HOME_BED_COLOR, "west")
        bed_at(t, 14, 1, z, HOME_BED_COLOR, "east")
    t.set(1, 1, 16, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(15, 1, 16, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    # The back hall: a bed, the table with stools, bookshelves.
    bed_at(t, 2, 1, 18, HOME_BED_COLOR, "west")
    for x in (6, 7, 8, 9, 10):
        cloth_table(t, x, 1, 18, "acacia", "minecraft:orange_carpet")
    for x in (13, 14):
        t.set(x, 1, 19, "minecraft:bookshelf")
    # The front range: the kitchen on the west (an oven and a flue), a store on the east.
    t.set(1, 1, 3, *LIT_CAMPFIRE)
    t.set(1, 2, 3, "minecraft:sandstone_stairs", stairs("west", "top"))
    for y in (3, 4, 5):
        t.set(1, y, 3, "minecraft:sandstone")
    stack(t, 1, 3, 1, 3, 6, 9, "minecraft:cut_sandstone")
    t.set(2, 1, 3, "minecraft:furnace", {"facing": "east", "lit": "false"})
    t.set(1, 1, 5, "minecraft:crafting_table")
    t.set(15, 1, 3, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(15, 1, 4, "minecraft:decorated_pot", {"facing": "west", "cracked": "false", "waterlogged": "false"})
    # Light: lanterns under the ceilings of the rooms and of the arcade.
    for x, z in ((2, 4), (8, 4), (14, 4), (2, 10), (2, 15), (14, 10), (14, 15), (4, 19), (8, 19), (12, 19)):
        t.set(x, 5, z, *HANGING_LANTERN)
    for x, z in ((5, 7), (11, 7), (5, 15), (11, 15), (8, 7), (8, 15), (5, 11), (11, 11)):
        t.set(x, 4, z, *HANGING_LANTERN)
    house_sign(t, 11, 1)
    path_to_door(t, 8, 2, "minecraft:smooth_sandstone")
    return t


CATALOGUE.update({
    "manor_hall": CataloguePiece("home", manor_hall, {"houses": 0}),
    "manor_tower": CataloguePiece("home", manor_tower, {"houses": 0}),
    "villa_courtyard": CataloguePiece("home", villa_courtyard, {"houses": 0}, ("sunreach",), "sunreach"),
})


# ---------------------------------------------------------------- job buildings of the catalogue

# The job buildings of the catalogue (batch 4): each type has a signature that a player reads from the street, and
# each form of a type has its own silhouette and its own materials. Each building is the house-workshop of its job: 2
# beds and the job sign with the emblem of the job. Form A is in the base style (9 x 9). Form B is in the Valeholm style
# (9 x 17). Form C is in the Sunreach style (9 x 13).
BAKER = ("baker", "minecraft:bread")
GRANITE_ROOF = ("minecraft:polished_granite_stairs", "minecraft:polished_granite_slab", "minecraft:polished_granite")
MUD_ROOF = ("minecraft:mud_brick_stairs", "minecraft:mud_brick_slab", "minecraft:mud_bricks")
DEEPSLATE_BRICKS = ("minecraft:deepslate_brick_stairs", "minecraft:deepslate_brick_slab", "minecraft:deepslate_bricks")
LIT_SMOKER = ("minecraft:smoker", {"facing": "north", "lit": "true"})


def job_sign_on(t, x, y, z, job, icon, facing="north", form="post", emblem=None, size=None):
    """The job sign of a job building at (x, y, z). The form of the frame: "post" on the ground, "wall" on an arm out of
    a wall (facing points away from the wall), "hanging" under the block above. The size: see building_sign."""
    job_sign(t, x, y, z, job, icon, facing, emblem)
    extra = {**({"form": form} if form != "post" else {}), **({"size": size} if size else {})}
    if extra:
        (name, props), nbt = t.blocks[(x, y, z)]
        t.blocks[(x, y, z)] = ((name, tuple(sorted({**dict(props), **extra}.items()))), nbt)


def dome(t, cells, y0, block, rises=(2,), cap=None):
    """A hollow dome over a set of positions (x, z). Each ring is the edge of the set (see edge), and the next ring is
    1 block in. rises gives the number of layers of each ring, from the outside in: a ring with no value has 1 layer.
    The last layer (no position inside the edge) is full and gets cap, else block. block is a state or a function of the
    position. Returns the top layer."""
    layer, y, k = set(cells), y0, 0
    while layer:
        inner = layer - edge(layer)
        for _ in range(rises[k] if k < len(rises) else 1):
            for (x, z) in (edge(layer) if inner else layer):
                state = cap if cap and not inner else (block((x, y, z)) if callable(block) else block)
                put(t, x, y, z, state)
            y += 1
        layer, k = inner, k + 1
    return y - 1


def firewood(t, x0, z0, x1, z1, y0, y1, wood="spruce"):
    """A stack of firewood: logs along x on the box."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            for y in range(y0, y1 + 1):
                t.set(x, y, z, f"minecraft:{wood}_log", {"axis": "x"})


def counter(t, x0, x1, z, y=1, top="minecraft:spruce_slab"):
    """A shop counter: top slabs on the row z from x0 to x1."""
    for x in range(x0, x1 + 1):
        t.set(x, y, z, top, {"type": "top", "waterlogged": "false"})


# The bakeries (the baker): a dome oven of bricks or stone outside the house, with a short chimney and a lit smoker
# (the glow of the fire) in its mouth, and a counter of bread on the street. Inside: the smoker, the table to knead the
# dough (a crafting table), barrels of flour and 2 beds.


def oven_dome(t, cells, block, mouth, chimney_at, chimney_top, rises=(2,), cap=None):
    """A dome oven over the positions cells, from the layer 1: the mouth (x, z, facing) gets a lit smoker, and a short
    chimney of the state block goes up from the top of the dome at chimney_at (x, z) to the layer chimney_top, with
    a lit campfire on it (the smoke). Returns the top layer of the dome."""
    top = dome(t, cells, 1, block, rises, cap)
    mx, mz, facing = mouth
    t.set(mx, 1, mz, "minecraft:smoker", {"facing": facing, "lit": "true"})
    if chimney_at is None:
        return top
    cx, cz = chimney_at
    for y in range(top, chimney_top + 1):
        put(t, cx, y, cz, block((cx, y, cz)) if callable(block) else block)
    t.set(cx, chimney_top + 1, cz, *LIT_CAMPFIRE)
    return top


def bakery_bakehouse():
    """Bakery A, the bakehouse (9 x 9, base): a narrow house of ochre daub in an oak frame, with a steep roof of red
    granite tiles and its gable to the street. A round oven of white lime stands at the street on the east side, with a
    mouth of bricks and a short brick chimney. The roof goes 1 block out over the front, above a counter of bread."""
    rng = random.Random(1401)
    t = open_ground(9, 13, 9)
    # Floor of the house and the yard.
    floor_fill(t, 0, 2, 4, 8, 0, lambda p: rubble(rng) if p[0] in (0, 4) or p[1] in (2, 8) else "minecraft:oak_planks")
    for z in range(0, 2):
        t.set(4, 0, z, "minecraft:dirt_path")
        t.set(3, 0, z, "minecraft:dirt_path")
    floor_fill(t, 0, 1, 2, 1, 0, "minecraft:packed_mud")
    # Walls: x 0..4, z 2..8. A course of stone bricks, ochre daub, stripped oak posts and beams.
    walls(t, 0, 2, 4, 8, 1, 4, lambda x, y, z, corner: (OAK_STRIPPED, LOG_Y) if corner or (z == 5 and x in (0, 4))
          else (OAK_STRIPPED, {"axis": "x" if z in (2, 8) else "z"}) if y == 4
          else "minecraft:stone_bricks" if y == 1 else OCHRE)
    # Roof: red granite tiles, ridge along z, rise 2, 1 block out over the front.
    top = gable_roof(t, 0, 4, 1, 8, 4, GRANITE_ROOF, rise=2, hollow_ridge=True)
    solid_ridge(t, 2, top, 1, 8, GRANITE_ROOF[2])
    for z in (2, 8):
        gable_wall(t, 0, 4, z, 4, 2, hollow_ridge=True,
                   block=lambda p: (OCHRE, None) if p[0] != 2 else (OAK_STRIPPED, LOG_Y))
    t.set(2, 6, 2, "minecraft:glass_pane")
    # Door, windows and the hatch of the shop over the counter.
    wood_door(t, 3, 1, 2, "north", "oak")
    window(t, 2, 2, 2, "north")
    t.set(1, 1, 2, "minecraft:oak_slab", {"type": "top", "waterlogged": "false"})
    t.set(1, 2, 2, "minecraft:air")
    t.set(1, 3, 2, *trapdoor("oak", "north", "top", True))
    for z in (4, 6):
        window(t, 0, 2, z, "west")
    window(t, 4, 2, 6, "east")
    window(t, 2, 2, 8, "south")
    # The counter of bread under the front eave: a hay bale (the sheaves), a cake, a barrel of flour.
    counter(t, 0, 1, 1, top="minecraft:oak_slab")
    t.set(1, 2, 1, "minecraft:cake", {"bites": "0"})
    t.set(0, 2, 1, "minecraft:hay_block", LOG_Y)
    t.set(2, 1, 1, *BARREL)
    t.set(0, 3, 1, *HANGING_LANTERN)
    # The oven: a round dome of white lime east of the house, at the street, with the mouth to the street.
    cells = [(x, z) for x in range(5, 9) for z in range(1, 5) if x in (6, 7) or z in (2, 3)]
    oven_dome(t, cells, "minecraft:calcite", (6, 1, "north"), (7, 3), 5)
    for x, y in ((7, 1), (6, 2), (7, 2)):
        t.set(x, y, 1, "minecraft:bricks")
    t.set(5, 2, 2, "minecraft:brick_stairs", stairs("east"))
    t.set(8, 2, 2, "minecraft:brick_stairs", stairs("west"))
    for y in range(3, 6):
        t.set(7, y, 3, "minecraft:bricks")
    t.set(6, 1, 2, *LIT_CAMPFIRE)
    # The shoulder of the dome: stairs of white stone around the top.
    for x, z, facing in ((5, 2, "east"), (5, 3, "east"), (8, 2, "west"), (8, 3, "west"), (6, 4, "north"),
                         (7, 4, "north"), (6, 1, "south"), (7, 1, "south")):
        t.set(x, 3, z, "minecraft:polished_diorite_stairs", stairs(facing))
    # Firewood for the oven and sacks of flour behind it.
    firewood(t, 8, 6, 8, 8, 1, 2)
    firewood(t, 7, 7, 7, 8, 1, 1)
    t.set(5, 1, 8, "minecraft:white_wool")
    t.set(6, 1, 8, "minecraft:white_wool")
    # Inside: the smoker against the oven wall, the kneading table, barrels of flour, 2 beds and a lantern.
    t.set(3, 1, 4, "minecraft:smoker", {"facing": "west", "lit": "true"})
    t.set(1, 1, 3, "minecraft:crafting_table")
    t.set(1, 1, 4, *BARREL)
    bed_at(t, 1, 1, 6, HOME_BED_COLOR, "south")
    bed_at(t, 3, 1, 6, HOME_BED_COLOR, "south")
    t.set(2, 6, 5, *HANGING_LANTERN)
    t.set(2, 3, 7, *wall_torch("north"))
    job_sign_on(t, 8, 1, 0, *BAKER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def bakery_hall():
    """Bakery B, the bake hall (Valeholm, 9 x 17): a large dome oven of fieldstone stands in the front yard, with its
    mouth to the street and a tall chimney of dark bricks at its back. Counters of bread stand at the street on the 2
    sides of the oven. The house of the baker is behind it: walls of dark logs on a mossy plinth and a steep roof of
    bricks with crossed horns on the gables."""
    rng = random.Random(1402)
    t = open_ground(9, 15, 17)
    # The yard: a path around the oven, from the street to the door of the house.
    for x in range(9):
        for z in range(1, 8):
            if x in (0, 1, 7, 8) or z in (6, 7):
                t.set(x, 0, z, "minecraft:dirt_path" if x in (0, 1) or z in (6, 7) else "minecraft:coarse_dirt")
    # The oven: a dome of rubble on a disc of 5 blocks, the mouth to the street, a fire inside.
    cells = sorted(disc(4, 3, 2.3))
    cells = [(x, z) for x, z in cells if 0 <= x < 9 and 1 <= z]
    oven_dome(t, cells, lambda p: rubble(rng, 0.3), (4, 1, "north"), None, 0, rises=(2, 2))
    t.set(4, 2, 1, "minecraft:stone_brick_stairs", stairs("south", "top"))
    t.set(3, 2, 1, "minecraft:stone_bricks")
    t.set(5, 2, 1, "minecraft:stone_bricks")
    t.set(4, 1, 2, *LIT_CAMPFIRE)
    # The chimney of dark bricks at the back of the oven, higher than the eaves of the house.
    stack(t, 4, 5, 4, 6, 1, 9, DEEPSLATE_BRICKS[2])
    t.set(4, 10, 6, "minecraft:air")
    t.set(4, 10, 5, *LIT_CAMPFIRE)
    # Counters of bread on the 2 sides of the oven, under small roofs on posts.
    for x, post in ((0, 0), (8, 8)):
        for z in (1, 2):
            t.set(x, 1, z, "minecraft:spruce_slab", {"type": "top", "waterlogged": "false"})
        log_post(t, post, 3, 1, 2, STRIPPED)
        for xx in (x, 1 if x == 0 else 7):
            for z in (1, 2, 3):
                t.set(xx, 3, z, "minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"})
        t.set(post, 3, 3, "minecraft:spruce_planks")
    t.set(0, 2, 1, "minecraft:hay_block", LOG_Y)
    t.set(0, 2, 2, "minecraft:cake", {"bites": "0"})
    t.set(8, 2, 1, "minecraft:hay_block", LOG_Y)
    t.set(8, 2, 2, "minecraft:cake", {"bites": "0"})
    t.set(1, 2, 3, *wall_torch("east"))
    t.set(7, 2, 3, *wall_torch("west"))
    t.set(0, 1, 4, *BARREL)
    t.set(0, 1, 5, "minecraft:white_wool")
    firewood(t, 8, 4, 8, 5, 1, 2)
    # The house: walls x 1..7, z 8..16, a plinth of mossy rubble and horizontal dark logs.
    floor_fill(t, 1, 8, 7, 16, 0, lambda p: rubble(rng, 0.4) if p[0] in (1, 7) or p[1] in (8, 16)
               else "minecraft:spruce_planks")
    walls(t, 1, 8, 7, 16, 1, 4, lambda x, y, z, corner: (DARK_STRIPPED, LOG_Y) if corner
          else rubble(rng, 0.5) if y == 1
          else (DARK_STRIPPED, {"axis": "x" if z in (8, 16) else "z"}))
    top = gable_roof(t, 0, 8, 7, 16, 4, TILE_ROOF, rise=1)
    for z in (8, 16):
        gable_wall(t, 0, 8, z, 4, 1, lambda p: ("minecraft:spruce_planks", None) if p[0] != 4 else (SPRUCE_LOG, LOG_Y))
    # Crossed horns on the 2 gables.
    for z in (7, 16):
        t.set(3, top, z, "minecraft:spruce_stairs", stairs("west"))
        t.set(5, top, z, "minecraft:spruce_stairs", stairs("east"))
    wood_door(t, 4, 1, 8, "north")
    t.set(4, 3, 8, DARK_STRIPPED, {"axis": "x"})
    window(t, 2, 2, 8, "north")
    window(t, 6, 2, 8, "north")
    t.set(4, 6, 8, "minecraft:glass_pane")
    for z in (11, 14):
        window(t, 1, 2, z, "west")
        window(t, 7, 2, z, "east")
    # Inside: the kneading table, a smoker, barrels of flour and a chest, a table, 2 beds at the back.
    t.set(2, 1, 9, "minecraft:crafting_table")
    t.set(6, 1, 9, "minecraft:smoker", {"facing": "west", "lit": "false"})
    t.set(2, 1, 10, *BARREL)
    t.set(2, 2, 10, *BARREL)
    t.set(6, 1, 10, *BARREL)
    cloth_table(t, 4, 1, 12, cloth=None)
    t.set(4, 2, 12, "minecraft:cake", {"bites": "0"})
    chair(t, 3, 1, 12, "west")
    chair(t, 5, 1, 12, "east")
    bed_at(t, 2, 1, 14, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 14, HOME_BED_COLOR, "south")
    t.set(6, 1, 13, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    for z in (10, 14):
        t.set(4, 7, z, *HANGING_LANTERN)
    t.set(2, 5, 7, *HANGING_LANTERN)
    t.set(6, 5, 7, *HANGING_LANTERN)
    job_sign_on(t, 1, 1, 0, *BAKER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def dress_walls(t, x0, z0, x1, z1, y0, y1, plain, pier, piers=(), base=None, band=None, band_y=None):
    """The second and third materials of the plain walls of a box (Sunreach): piers of pier at the corners and at the
    positions piers (x, z), a course of base at the layer y0 and a band at the layer band_y. Only the plain blocks
    change: the doors, the windows and the logs stay."""
    for x, z in ring(x0, z0, x1, z1):
        is_pier = (x in (x0, x1) and z in (z0, z1)) or (x, z) in piers
        for y in range(y0, y1 + 1):
            if t.get(x, y, z) != plain:
                continue
            if is_pier:
                t.set(x, y, z, pier)
            elif y == band_y and band:
                t.set(x, y, z, band)
            elif y == y0 and base:
                t.set(x, y, z, base)


def merlons(t, x0, z0, x1, z1, y, block, cap=None):
    """A parapet with merlons on the edge of the box x0..x1, z0..z1 at the layer y: a block on the corners and on every
    other position, and a cap (a slab, optional) on the corners."""
    for x, z in ring(x0, z0, x1, z1):
        corner = x in (x0, x1) and z in (z0, z1)
        if corner or (x + z) % 2 == 0:
            t.set(x, y, z, block)
        if corner and cap:
            t.set(x, y + 1, z, *slab(cap))


def trapdoor_awning(t, xs, y, z, wood, out):
    """A flat awning of closed trapdoors on the top half of the layer y, at the row z, over each x of xs. out is the
    side of the street."""
    for x in xs:
        t.set(x, y, z, *trapdoor(wood, out, "top"))


def sun_buttress(t, x, z, top, block, stair_name, wall):
    """A buttress at (x, z) against a wall in the direction wall: a column of block from the layer 1 to top - 1 and a
    stair at the layer top that rises to the wall."""
    for y in range(1, top):
        t.set(x, y, z, block)
    t.set(x, top, z, stair_name, stairs(wall))


def bakery_court():
    """Bakery C, the oven court (Sunreach, 9 x 13): a tall round oven of orange terracotta in a front court, with a
    white band and the smoke at its top. A counter of bread is under a blue awning at the street. The house of packed
    mud with a flat roof and a parapet of mud bricks is at the back of the court."""
    rng = random.Random(1403)
    t = open_ground(9, 11, 13)
    floor_fill(t, 0, 1, 8, 4, 0, lambda p: "minecraft:packed_mud" if (p[0] + p[1]) % 3 else "minecraft:mud_bricks")
    for z in range(0, 5):
        t.set(4, 0, z, "minecraft:smooth_sandstone")
    # The oven: a round tower of terracotta on 4 x 4 positions, 4 layers high, with a white band.
    cells = [(x, z) for x in range(0, 4) for z in range(1, 5) if x in (1, 2) or z in (2, 3)]
    oven_dome(t, cells, lambda p: "minecraft:white_terracotta" if p[1] == 3 else "minecraft:orange_terracotta",
              (1, 1, "north"), (2, 3), 6, rises=(4,))
    for (x, z), facing in (((1, 2), "south"), ((2, 2), "south"), ((1, 3), "north"), ((2, 3), "north")):
        t.set(x, 5, z, "minecraft:red_sandstone_stairs", stairs(facing))
    t.set(2, 1, 1, "minecraft:terracotta")
    t.set(1, 2, 1, "minecraft:terracotta")
    t.set(2, 2, 1, "minecraft:terracotta")
    t.set(1, 1, 2, *LIT_CAMPFIRE)
    # The counter of bread under a blue awning, on fence posts at the street.
    counter(t, 6, 8, 2, top="minecraft:acacia_slab")
    t.set(6, 2, 2, "minecraft:hay_block", LOG_Y)
    t.set(7, 2, 2, "minecraft:cake", {"bites": "0"})
    t.set(8, 2, 2, "minecraft:hay_block", LOG_Y)
    for x in (6, 8):
        t.set(x, 1, 1, "minecraft:acacia_fence")
        t.set(x, 2, 1, "minecraft:acacia_fence")
    for x in range(6, 9):
        t.set(x, 3, 1, "minecraft:light_blue_wool" if x % 2 else "minecraft:white_wool")
        t.set(x, 3, 2, "minecraft:light_blue_wool" if x % 2 else "minecraft:white_wool")
        t.set(x, 3, 3, "minecraft:light_blue_wool" if x % 2 else "minecraft:white_wool")
    t.set(7, 2, 3, *HANGING_LANTERN)
    t.set(8, 1, 4, "minecraft:white_wool")
    t.set(7, 1, 4, *BARREL)
    # The house: walls x 0..8, z 5..12 of packed mud on a course of mud bricks, a white band under a flat roof. The
    # back half (z 9..12) has an upper room, and the front half has a roof terrace with a parapet.
    floor_fill(t, 0, 5, 8, 12, 0, "minecraft:mud_bricks")
    walls(t, 0, 5, 8, 12, 1, 4, lambda x, y, z, corner: "minecraft:mud_bricks" if y == 1 or corner
          else "minecraft:calcite" if y == 4 else "minecraft:packed_mud")
    floor_fill(t, 0, 5, 8, 12, 5, "minecraft:mud_bricks")
    floor_fill(t, 1, 6, 7, 11, 5, "minecraft:smooth_sandstone")
    walls(t, 1, 9, 7, 12, 6, 8, lambda x, y, z, corner: "minecraft:mud_bricks" if corner
          else "minecraft:calcite" if y == 8 else "minecraft:packed_mud")
    floor_fill(t, 1, 9, 7, 12, 9, "minecraft:mud_bricks")
    for x, z in ring(1, 9, 7, 12):
        t.set(x, 10, z, "minecraft:mud_brick_slab", {"type": "bottom", "waterlogged": "false"})
    for x, z in ring(0, 5, 8, 12):
        if z < 9 or x in (0, 8) or z == 12:
            t.set(x, 6, z, "minecraft:mud_brick_wall") if z < 9 or not (1 <= x <= 7) else None
    for z in range(9, 13):
        t.set(0, 6, z, "minecraft:mud_brick_wall")
        t.set(8, 6, z, "minecraft:mud_brick_wall")
    for x in (2, 4, 6):
        window(t, x, 7, 9, "north")
    # Beams out of the front wall (vigas) and blue shutters.
    for x in (1, 3, 5, 7):
        t.set(x, 4, 4, "minecraft:stripped_acacia_log", {"axis": "z"})
    wood_door(t, 4, 1, 5, "north", "acacia")
    t.set(4, 3, 5, "minecraft:calcite")
    for x in (2, 6):
        window(t, x, 2, 5, "north")
        t.set(x, 3, 5, "minecraft:light_blue_terracotta")
    for z in (7, 10):
        window(t, 0, 2, z, "west")
        window(t, 8, 2, z, "east")
    # The terrace: flat loaves dry on white cloths, a lantern on a post.
    for x in (2, 3, 5, 6):
        t.set(x, 6, 7, "minecraft:white_carpet")
    t.set(1, 6, 6, "minecraft:mud_brick_wall")
    t.set(1, 7, 6, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    t.set(7, 6, 6, "minecraft:mud_brick_wall")
    t.set(7, 7, 6, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Inside: the kneading table, a smoker, barrels and sacks of flour, a table with 2 stools, a rug, 2 beds at the
    # back, shelves of bread (barrels and hay) on the east wall.
    t.set(1, 1, 6, "minecraft:smoker", {"facing": "east", "lit": "true"})
    t.set(1, 2, 6, "minecraft:mud_bricks")
    t.set(1, 3, 6, "minecraft:mud_brick_wall")
    t.set(7, 1, 6, "minecraft:crafting_table")
    t.set(1, 1, 7, *BARREL)
    t.set(7, 1, 7, *BARREL)
    t.set(7, 2, 7, "minecraft:hay_block", LOG_Y)
    t.set(7, 1, 8, "minecraft:white_wool")
    t.set(7, 2, 8, "minecraft:white_wool")
    cloth_table(t, 4, 1, 8, "acacia", "minecraft:light_blue_carpet")
    chair(t, 3, 1, 8, "west", "acacia")
    chair(t, 5, 1, 8, "east", "acacia")
    for x in range(3, 6):
        t.set(x, 1, 10, "minecraft:orange_carpet")
    bed_at(t, 1, 1, 10, HOME_BED_COLOR, "south")
    bed_at(t, 7, 1, 10, HOME_BED_COLOR, "south")
    t.set(4, 1, 11, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(2, 3, 11, "minecraft:acacia_slab", {"type": "top", "waterlogged": "false"})
    t.set(6, 3, 11, "minecraft:acacia_slab", {"type": "top", "waterlogged": "false"})
    t.set(2, 4, 11, potted("cactus"))
    for z in (7, 10):
        t.set(4, 4, z, *HANGING_LANTERN)
    t.set(4, 8, 11, *HANGING_LANTERN)
    # Depth and materials: piers of smooth sandstone, merlons of calcite on the 2 parapets, awnings of acacia over the
    # door and the windows.
    dress_walls(t, 0, 5, 8, 12, 1, 3, "minecraft:packed_mud", "minecraft:smooth_sandstone", piers=((0, 9), (8, 9)))
    merlons(t, 0, 5, 8, 12, 6, "minecraft:calcite", "minecraft:smooth_sandstone_slab")
    merlons(t, 1, 9, 7, 12, 10, "minecraft:calcite")
    trapdoor_awning(t, (2, 4, 6), 3, 4, "acacia", "north")
    job_sign_on(t, 6, 1, 0, *BAKER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "bakery_bakehouse": CataloguePiece("bakery", bakery_bakehouse, {"jobs": 1}),
    "bakery_hall": CataloguePiece("bakery", bakery_hall, {"jobs": 2}, ("valeholm",), "valeholm"),
    "bakery_court": CataloguePiece("bakery", bakery_court, {"jobs": 2}, ("sunreach",), "sunreach"),
})
CATALOGUE_REPLACES.add("job_baker")


# The butcheries (the butcher): hams that hang at the street (cocoa pods on a meat rail of jungle logs), the hatch of a
# cold cellar, and the chimney of a smoker. Inside: the smokers, a chopping block, barrels and 2 beds.
BUTCHER = ("butcher", "minecraft:cooked_beef")
NETHER_ROOF = ("minecraft:nether_brick_stairs", "minecraft:nether_brick_slab", "minecraft:nether_bricks")
MEAT = ("minecraft:cocoa", "minecraft:weeping_vines")
MEAT_RAIL = "minecraft:stripped_jungle_log"
CHOPPING_BLOCK = ("minecraft:stripped_oak_log", LOG_Y)


def meat_rail(t, xs, y, z, side, hams):
    """A meat rail: a beam of stripped jungle logs along x at the row z and the layer y, over each x of xs. A ham (a
    ripe cocoa pod) hangs on the side of the rail at each x of hams. side is the direction from the rail to the hams."""
    dx, dz = SIDES[side]
    for x in xs:
        t.set(x, y, z, MEAT_RAIL, {"axis": "x"})
    for x in hams:
        t.set(x, y, z + dz, MEAT[0], {"age": "2", "facing": TOWARD[side]})


def cellar_hatch(t, cells, frame="minecraft:stone_bricks", wood="spruce"):
    """The hatch of a cold cellar in the ground: closed trapdoors at the layer 0 on the cells, in a frame of stone on
    the cells around them that are free at the layer 0."""
    for (x, z) in cells:
        t.set(x, 0, z, *trapdoor(wood, "north", "top"))
    for (x, z) in edge({(x + dx, z + dz) for (x, z) in cells for dx in (-1, 0, 1) for dz in (-1, 0, 1)}):
        if (x, z) not in cells and t.inside(x, 0, z):
            t.set(x, 0, z, frame)


def butcher_shambles():
    """Butcher A, the shambles shop (9 x 9, base): a shop of grey stone with the eaves to the street and an upper
    storey of red planks in a dark frame. The upper storey juts out 1 block over the street, and the meat hangs under
    the jetty: hams on a meat rail at the street. The hatch of the cold cellar is in the ground
    at the shop front. The chimney of the smoker goes up the back wall. The roof is dark red brick."""
    rng = random.Random(1501)
    t = open_ground(9, 15, 9)
    floor_fill(t, 0, 1, 8, 1, 0, "minecraft:polished_andesite")
    floor_fill(t, 0, 2, 8, 8, 0, lambda p: "minecraft:polished_andesite" if (p[0] + p[1]) % 2 else
               "minecraft:smooth_stone")
    t.set(4, 0, 0, "minecraft:dirt_path")
    t.set(3, 0, 0, "minecraft:dirt_path")
    # Ground floor: walls x 0..8, z 2..8, y 1..3 of polished andesite with stone brick corners.
    walls(t, 0, 2, 8, 8, 1, 3, lambda x, y, z, corner: "minecraft:stone_bricks" if corner or x in (3, 5) and z == 2
          else "minecraft:polished_andesite")
    # The upper floor (layer 4) goes 1 block out over the street (z 1), on the ends of dark oak joists.
    floor_fill(t, 0, 1, 8, 8, 4, "minecraft:spruce_planks")
    for x in range(0, 9, 2):
        t.set(x, 4, 1, DARK_STRIPPED, {"axis": "z"})
    # Upper storey: walls x 0..8, z 1..8, y 5..7, red planks in a frame of dark oak.
    walls(t, 0, 1, 8, 8, 5, 7, lambda x, y, z, corner: (DARK_STRIPPED, LOG_Y) if corner or (x in (2, 6) and z == 1)
          or (x == 4 and z == 8) else (DARK_STRIPPED, {"axis": "x" if z in (1, 8) else "z"}) if y == 7
          else "minecraft:mangrove_planks")
    # Roof: dark red brick, eaves to the street, ridge along x.
    top = gable_roof(t, 0, 8, 0, 8, 7, NETHER_ROOF, rise=1, along="x")
    for x in (0, 8):
        gable_wall(t, 0, 8, x, 7, 1, lambda p: ("minecraft:mangrove_planks", None) if p[2] != 4
                   else (DARK_STRIPPED, LOG_Y), along="x")
    t.set(0, 9, 4, "minecraft:glass_pane")
    t.set(8, 9, 4, "minecraft:glass_pane")
    # The shop front: a door, 2 counters with open shutters above them, the meat under the jetty.
    wood_door(t, 4, 1, 2, "north", "dark_oak")
    for x in (1, 2, 6, 7):
        t.set(x, 1, 2, "minecraft:dark_oak_slab", {"type": "top", "waterlogged": "false"})
        t.set(x, 2, 2, "minecraft:air")
        t.set(x, 3, 2, *trapdoor("dark_oak", "north", "top", True))
    # The meat rail under the jetty, with the hams on its street side.
    meat_rail(t, (0, 1, 2, 3, 5, 6, 7, 8), 3, 1, "north", (1, 2, 3, 5, 6, 7))
    t.set(4, 3, 1, *HANGING_LANTERN)
    # The hatch of the cold cellar, at the street in front of the east counter, and a block of ice by it.
    cellar_hatch(t, [(6, 1), (7, 1)])
    t.set(8, 1, 1, "minecraft:packed_ice")
    # The upper storey: windows with shutters to the street, a stair up on the east side.
    for x in (1, 3, 5, 7):
        window(t, x, 6, 1, "north")
    for z in (3, 6):
        window(t, 0, 6, z, "west")
        window(t, 8, 6, z, "east")
    for x in (1, 7):
        window(t, x, 2, 8, "south")
    stair_run(t, 7, 1, 7, "north", 3, "minecraft:spruce_stairs")
    # The smoker chimney: a stack of stone up the back wall, from the smokers to above the ridge.
    stack(t, 3, 8, 3, 8, 1, top + 1, lambda p: rubble(rng) if p[1] < 8 else "minecraft:stone_bricks")
    t.set(3, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "true"})
    t.set(2, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "false"})
    # The shop: a chopping block, a barrel of salt, a crafting table, the counter row.
    t.set(2, 1, 4, *CHOPPING_BLOCK)
    t.set(2, 2, 4, "minecraft:spruce_pressure_plate", {"powered": "false"})
    t.set(1, 1, 3, *BARREL)
    t.set(1, 1, 7, *BARREL)
    t.set(6, 1, 3, "minecraft:crafting_table")
    t.set(1, 1, 5, "minecraft:packed_ice")
    for x in (2, 5):
        t.set(x, 3, 5, *HANGING_LANTERN)
    # Upper storey: 2 beds at the back, a chest, a lantern.
    bed_at(t, 1, 5, 6, HOME_BED_COLOR, "south")
    bed_at(t, 3, 5, 6, HOME_BED_COLOR, "south")
    t.set(1, 5, 2, "minecraft:chest", {"facing": "south", "type": "single", "waterlogged": "false"})
    t.set(4, 10, 4, *HANGING_LANTERN)
    job_sign_on(t, 0, 4, 0, *BUTCHER, form="wall", size="standard")
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def butcher_smokehouse():
    """Butcher B, the smokehouse (Valeholm, 9 x 17): a square stone tower at the street with a cap of stone and the
    smoke at its top: the meat hangs in it over the fire. The smoker is in its front wall. A root cellar under a mound
    of turf, with a stone face and a plank door, stands on the other side of the yard. The long house behind has walls
    of light spruce logs, a dark roof and a porch where the meat hangs."""
    rng = random.Random(1502)
    t = open_ground(9, 17, 17)
    for x in range(3, 6):
        for z in range(1, 8):
            t.set(x, 0, z, "minecraft:dirt_path" if x == 4 else "minecraft:coarse_dirt")
    # The smokehouse tower: x 0..2, z 1..3, a cap of stone brick stairs, a fire inside and the meat over it.
    floor_fill(t, 0, 1, 2, 3, 0, "minecraft:cobblestone")
    walls(t, 0, 1, 2, 3, 1, 8, lambda x, y, z, corner: "minecraft:stone_bricks" if corner and y % 2
          else rubble(rng, 0.3))
    for y in (3, 6):
        t.set(1, y, 1, "minecraft:iron_bars")
        t.set(2, y, 2, "minecraft:iron_bars")
    floor_fill(t, 0, 1, 2, 3, 9, "minecraft:stone_bricks")
    steep_hip_roof(t, 0, 2, 1, 3, 9, ("minecraft:stone_brick_stairs", "minecraft:stone_brick_slab",
                                      "minecraft:stone_bricks"), rise=1)
    t.set(1, 9, 2, "minecraft:stone_bricks")
    t.set(1, 10, 2, "minecraft:stone_bricks")
    t.set(1, 11, 2, *LIT_CAMPFIRE)
    t.set(1, 1, 2, *LIT_CAMPFIRE)
    t.set(1, 8, 2, "minecraft:stone_bricks")
    # The last age: the vine does not grow.
    t.set(1, 7, 2, MEAT[1], {"age": "25"})
    t.set(1, 1, 1, "minecraft:smoker", {"facing": "north", "lit": "true"})
    t.set(1, 2, 1, "minecraft:stone_brick_stairs", stairs("south", "top"))
    job_sign_on(t, 1, 5, 0, *BUTCHER, form="wall")
    # The root cellar: a mound of turf on x 6..8, z 1..4 with a stone face and a plank door to the street, and ice.
    for x in range(6, 9):
        for z in range(1, 5):
            for y in (1, 2):
                t.set(x, y, z, "minecraft:dirt" if z > 1 else rubble(rng, 0.4))
            t.set(x, 3, z, TURF if z > 1 else "minecraft:moss_block")
    for x, z in ((7, 2), (7, 3), (6, 3), (8, 3)):
        t.set(x, 4 if (x, z) == (7, 3) else 3, z, TURF)
    for x in range(6, 9):
        t.set(x, 3, 1, "minecraft:stone_brick_slab", {"type": "bottom", "waterlogged": "false"})
    t.set(7, 1, 1, *trapdoor("spruce", "south", is_open=True))
    t.set(7, 2, 1, *trapdoor("spruce", "south", is_open=True))
    t.set(7, 1, 2, "minecraft:packed_ice")
    t.set(7, 2, 2, "minecraft:packed_ice")
    for x, z in ((6, 4), (8, 2)):
        t.set(x, 4, z, "minecraft:fern")
    t.set(7, 5, 3, "minecraft:short_grass")
    # The house: walls x 1..7, z 8..16 of horizontal spruce logs on a rubble plinth, a dark roof with its gable to the
    # street, and a porch (z 6..7) under the front of the roof.
    floor_fill(t, 1, 8, 7, 16, 0, lambda p: rubble(rng) if p[0] in (1, 7) or p[1] in (8, 16)
               else "minecraft:spruce_planks")
    floor_fill(t, 1, 6, 7, 7, 0, "minecraft:spruce_planks")
    walls(t, 1, 8, 7, 16, 1, 4, lambda x, y, z, corner: (SPRUCE_LOG, LOG_Y) if corner
          else rubble(rng) if y == 1 else (STRIPPED, {"axis": "x" if z in (8, 16) else "z"}))
    top = gable_roof(t, 0, 8, 6, 16, 4, ROOF_DARK, rise=1)
    for z in (8, 16):
        gable_wall(t, 0, 8, z, 4, 1, lambda p: ("minecraft:spruce_planks", None))
    for x in (1, 7):
        log_post(t, x, 6, 1, 3, SPRUCE_LOG)
    # The meat of the porch: a meat rail between the 2 posts, with hams on its 2 sides.
    meat_rail(t, range(2, 7), 3, 6, "north", (2, 3, 5, 6))
    for x in (2, 3, 5, 6):
        t.set(x, 3, 7, MEAT[0], {"age": "2", "facing": "north"})
    wood_door(t, 4, 1, 8, "north")
    t.set(4, 3, 8, STRIPPED, {"axis": "x"})
    for x in (2, 6):
        window(t, x, 3, 8, "north")
    for z in (11, 14):
        window(t, 1, 2, z, "west")
        window(t, 7, 2, z, "east")
    # Inside: a chopping block, a smoker, barrels of salt, a crafting table, 2 beds at the back.
    t.set(2, 1, 9, *CHOPPING_BLOCK)
    t.set(6, 1, 9, "minecraft:smoker", {"facing": "west", "lit": "false"})
    t.set(6, 1, 10, *BARREL)
    t.set(2, 1, 11, "minecraft:crafting_table")
    t.set(6, 1, 12, *BARREL)
    bed_at(t, 2, 1, 14, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 14, HOME_BED_COLOR, "south")
    for z in (10, 14):
        t.set(4, top - 1, z, *HANGING_LANTERN)
    t.set(4, top - 1, 7, *HANGING_LANTERN)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def butcher_icehouse():
    """Butcher C, the tiled shop with an ice house (Sunreach, 9 x 13): a white shop with bands of cyan tiles and a
    flat roof. A red and white awning shades the street front, with the meat under it. A white dome on the roof is the
    ice house, and a white chimney goes up from the smokers. The hatch of the cold cellar is in the ground under the
    awning."""
    rng = random.Random(1503)
    t = open_ground(9, 13, 13)
    floor_fill(t, 0, 1, 8, 2, 0, "minecraft:smooth_sandstone")
    t.set(4, 0, 0, "minecraft:smooth_sandstone")
    # The shop: walls x 0..8, z 3..12, y 1..4: white with a band of cyan tiles at the foot and at the top.
    floor_fill(t, 0, 3, 8, 12, 0, lambda p: "minecraft:white_terracotta" if (p[0] + p[1]) % 2 else
               "minecraft:cyan_terracotta")
    walls(t, 0, 3, 8, 12, 1, 5, lambda x, y, z, corner: "minecraft:cyan_terracotta" if y in (1, 5) and not corner
          else "minecraft:smooth_quartz" if corner else "minecraft:calcite")
    floor_fill(t, 0, 3, 8, 12, 6, "minecraft:smooth_quartz")
    for x, z in ring(0, 3, 8, 12):
        t.set(x, 7, z, "minecraft:diorite_wall")
    # The awning: red and white wool from the wall over the street front, on 2 posts.
    for x in range(0, 9):
        for z in (1, 2):
            t.set(x, 4, z, "minecraft:red_wool" if x % 2 == 0 else "minecraft:white_wool")
    for x in (0, 8):
        for y in (1, 2, 3):
            t.set(x, y, 1, "minecraft:birch_fence")
    # The shop front: a door and 2 wide counters.
    wood_door(t, 4, 1, 3, "north", "birch")
    for x in (1, 2, 6, 7):
        t.set(x, 1, 3, "minecraft:quartz_slab", {"type": "top", "waterlogged": "false"})
        t.set(x, 2, 3, "minecraft:air")
        t.set(x, 3, 3, "minecraft:air")
    # The meat rail under the awning: hams hang on its street side, and on its shop side over the 2 counters.
    meat_rail(t, range(0, 9), 3, 2, "south", (1, 2, 6, 7))
    for x in (1, 2, 3, 5, 6, 7):
        t.set(x, 3, 1, MEAT[0], {"age": "2", "facing": "south"})
    # The hatch of the cold cellar under the awning: iron trapdoors in a stone frame, with ice by it.
    for x in (1, 2):
        t.set(x, 0, 1, "minecraft:iron_trapdoor", {"facing": "north", "half": "top", "open": "false", "powered": "false",
                                                   "waterlogged": "false"})
    t.set(7, 1, 1, "minecraft:packed_ice")
    # The ice house: a white dome on the roof (x 2..6, z 6..10) with a band of light blue, and the smoker chimney.
    cells = [(x, z) for x, z in disc(4, 8, 2.3)]
    dome(t, cells, 7, lambda p: "minecraft:light_blue_terracotta" if p[1] == 7 else "minecraft:calcite",
         rises=(2, 1))
    for x, z in cells:
        for y in range(7, 10):
            if t.get(x, y, z) in (None, "minecraft:air"):
                t.set(x, y, z, "minecraft:packed_ice")
    t.set(4, 7, 6, "minecraft:iron_bars")
    stack(t, 7, 11, 7, 11, 7, 9, "minecraft:smooth_quartz")
    for x in (1, 7):
        window(t, x, 3, 12, "south")
    for z in (6, 9):
        window(t, 0, 3, z, "west")
        window(t, 8, 3, z, "east")
    # Inside: the shop (z 4..7) and the beds at the back (z 10..11).
    t.set(1, 1, 5, *CHOPPING_BLOCK)
    t.set(7, 1, 11, "minecraft:smoker", {"facing": "west", "lit": "true"})
    t.set(7, 1, 10, "minecraft:smoker", {"facing": "west", "lit": "false"})
    t.set(7, 1, 5, "minecraft:crafting_table")
    t.set(1, 1, 7, *BARREL)
    t.set(7, 1, 7, *BARREL)
    t.set(1, 1, 8, "minecraft:packed_ice")
    t.set(1, 2, 8, "minecraft:packed_ice")
    cloth_table(t, 3, 1, 6, "birch", "minecraft:red_carpet")
    cloth_table(t, 5, 1, 6, "birch", "minecraft:white_carpet")
    bed_at(t, 2, 1, 10, HOME_BED_COLOR, "south")
    bed_at(t, 4, 1, 10, HOME_BED_COLOR, "south")
    for z in (5, 9):
        t.set(4, 5, z, *HANGING_LANTERN)
    job_sign_on(t, 6, 1, 0, *BUTCHER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "butcher_shambles": CataloguePiece("butcher", butcher_shambles, {"jobs": 1}),
    "butcher_smokehouse": CataloguePiece("butcher", butcher_smokehouse, {"jobs": 2}, ("valeholm",), "valeholm"),
    "butcher_icehouse": CataloguePiece("butcher", butcher_icehouse, {"jobs": 2}, ("sunreach",), "sunreach"),
})
CATALOGUE_REPLACES.add("job_butcher")


# The carpenter shops (the carpenter): an open timber yard at the street, with stacks of logs and a saw frame (a log
# on 2 trestles, under a frame of posts with the saw). Finished goods stand at the door: barrels, a chest, chairs.
# Inside: a crafting table, a stonecutter (the saw bench), barrels, a chest and 2 beds.
CARPENTER = ("carpenter", "minecraft:crafting_table")


def log_pile(t, x0, z0, x1, z1, height, wood, axis="x"):
    """A pile of logs on the box x0..x1, z0..z1 with the logs along the axis: each layer is 1 block narrower across the
    logs than the layer under it, up to height layers. The logs are the material of the job (see job_material): the
    biome variants keep them."""
    for k in range(height):
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                across = z if axis == "x" else x
                low, high = (z0, z1) if axis == "x" else (x0, x1)
                if low + k // 2 <= across <= high - (k + 1) // 2:
                    job_material(t, x, 1 + k, z, f"minecraft:{wood}_log", {"axis": axis})


def saw_frame(t, x0, x1, z, wood="spruce", log="minecraft:stripped_oak_log"):
    """A saw frame along x from x0 to x1 at the row z: a log on 2 trestles (fences) at the layer 2, a post at the middle
    behind the log (z + 1) with a beam at the layer 4, and the saw (a stonecutter) under the log at the middle. The
    stonecutter is open on the side z - 1."""
    mid = (x0 + x1) // 2
    for x in (x0, x1):
        t.set(x, 1, z, f"minecraft:{wood}_fence")
    for x in range(x0, x1 + 1):
        job_material(t, x, 2, z, log, {"axis": "x"})
    t.set(mid, 1, z, "minecraft:stonecutter", {"facing": "north"})
    for y in (1, 2, 3):
        t.set(mid, y, z + 1, f"minecraft:{wood}_fence")
    t.set(mid, 4, z + 1, f"minecraft:{wood}_planks")
    t.set(mid, 4, z, f"minecraft:{wood}_planks")
    t.set(mid, 3, z, "minecraft:chain", {"axis": "y", "waterlogged": "false"})


def carpenter_yard():
    """Carpenter A, the timber yard (9 x 9, base): an open yard at the street with a tall saw frame on the west side and
    a pile of birch logs on the east side. The workshop behind has walls of birch planks in an oak frame, a steep roof of
    dark oak with its gable to the street, and an open bay of 3 blocks that shows the workbench. Barrels (the goods
    of the carpenter) stand at the bay."""
    rng = random.Random(1601)
    t = open_ground(9, 14, 9)
    floor_fill(t, 0, 1, 8, 3, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.6 else "minecraft:dirt_path")
    for z in range(0, 4):
        t.set(4, 0, z, "minecraft:dirt_path")
    # The saw frame: a log on 2 trestles along z (x 1, z 1..3), the saw under it, and a gantry of 2 posts and a beam.
    for z in (1, 3):
        t.set(1, 1, z, "minecraft:oak_fence")
        log_post(t, 0, z, 1, 4, OAK_STRIPPED)
    for z in (1, 2, 3):
        t.set(1, 2, z, "minecraft:stripped_birch_log", {"axis": "z"})
        t.set(0, 5, z, OAK_STRIPPED, {"axis": "z"})
        t.set(1, 5, z, "minecraft:oak_slab", {"type": "bottom", "waterlogged": "false"})
    t.set(1, 1, 2, "minecraft:stonecutter", {"facing": "east"})
    t.set(1, 4, 2, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(1, 3, 2, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    # The log pile: x 6..8, z 1..3, birch logs along x, and 2 oak logs on their ends.
    log_pile(t, 6, 1, 8, 3, 3, "birch")
    for z in (1, 3):
        t.set(5, 1, z, "minecraft:oak_log", LOG_Y)
    t.set(5, 2, 1, "minecraft:oak_log", LOG_Y)
    # The workshop: walls x 1..7, z 4..8, birch planks in an oak frame, gable to the street, an open bay x 3..5.
    floor_fill(t, 1, 4, 7, 8, 0, lambda p: rubble(rng) if p[0] in (1, 7) or p[1] in (4, 8) else "minecraft:oak_planks")
    walls(t, 1, 4, 7, 8, 1, 4, lambda x, y, z, corner: (OAK_STRIPPED, LOG_Y) if corner or (x in (2, 6) and z == 4)
          else (OAK_STRIPPED, {"axis": "x" if z in (4, 8) else "z"}) if y == 4
          else rubble(rng) if y == 1 else "minecraft:birch_planks")
    top = gable_roof(t, 0, 8, 3, 8, 4, ROOF_DARK, rise=2, hollow_ridge=True)
    solid_ridge(t, 4, top, 3, 8, ROOF_DARK[2])
    for z in (4, 8):
        gable_wall(t, 0, 8, z, 4, 2, hollow_ridge=True,
                   block=lambda p: ("minecraft:birch_planks", None) if p[0] != 4 else (OAK_STRIPPED, LOG_Y))
    for x in (3, 4, 5):
        for y in (1, 2, 3):
            t.set(x, y, 4, "minecraft:air")
        t.set(x, 0, 4, "minecraft:oak_planks")
    for y in (6, 7):
        t.set(3, y, 4, "minecraft:glass_pane")
        t.set(5, y, 4, "minecraft:glass_pane")
    for z in (6,):
        window(t, 1, 2, z, "west")
        window(t, 7, 2, z, "east")
    window(t, 4, 2, 8, "south")
    # The goods at the bay: barrels and a chair.
    t.set(3, 1, 3, *BARREL)
    t.set(3, 2, 3, *BARREL)
    chair(t, 5, 1, 3, "south", "birch")
    t.set(2, 3, 3, *wall_torch("north"))
    # Inside: the workbench (a crafting table) and a chest of tools, barrels, 2 beds against the back wall.
    t.set(2, 1, 5, "minecraft:crafting_table")
    t.set(6, 1, 5, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(4, 1, 7, *BARREL)
    bed_at(t, 2, 1, 6, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 6, HOME_BED_COLOR, "south")
    t.set(3, 8, 6, *HANGING_LANTERN)
    job_sign_on(t, 7, 1, 0, *CARPENTER, size="standard")
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def turf_roof(t, rng, x0, x1, z0, z1, y, plants=0.3):
    """A turf roof over the box x0..x1 (across) and z0..z1 (along the ridge), with its eaves at the layer y: each ring
    is 1 block in and 1 layer up, of moss blocks with earth under them, and ferns and grass on some steps. Returns the
    layer of the top of the ridge."""
    k = 0
    while x0 + k <= x1 - k:
        for x in {x0 + k, x1 - k}:
            for z in range(z0, z1 + 1):
                t.set(x, y + k, z, TURF)
                if k:
                    t.set(x, y + k - 1, z, "minecraft:dirt")
                if x0 + k < x1 - k and rng.random() < plants and 0 < k:
                    t.set(x, y + k + 1, z, "minecraft:fern" if rng.random() < 0.5 else "minecraft:short_grass")
        k += 1
    return y + k - 1


def carpenter_lumber_yard():
    """Carpenter B, the lumber yard (Valeholm, 9 x 17): long piles of spruce logs and a tall saw trestle with a log
    on it fill the front of the plot. An open shed with a turf roof on posts shelters the workbench and the saw bench
    on the west side. The house of the carpenter behind has walls of fieldstone and spruce boards and a turf roof."""
    rng = random.Random(1602)
    t = open_ground(9, 13, 17)
    floor_fill(t, 0, 1, 8, 8, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.5 else "minecraft:podzol")
    for z in range(0, 9):
        t.set(4, 0, z, "minecraft:dirt_path")
        t.set(5, 0, z, "minecraft:dirt_path")
    # The log piles on the east side, along z, and a pile of plank stacks.
    log_pile(t, 6, 1, 8, 7, 3, "spruce", axis="z")
    for x in range(6, 9):
        t.set(x, 1, 8, "minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"})
    # The open shed on the west side: x 0..3, z 2..7, posts at the corners, a turf roof that slopes to the west.
    for x, z in ((0, 2), (3, 2), (0, 7), (3, 7)):
        log_post(t, x, z, 1, 3, SPRUCE_LOG)
    for z in range(1, 9):
        for x in range(0, 4):
            t.set(x, 4 if x < 2 else 5, z, TURF)
        t.set(2, 4, z, "minecraft:dirt")
        t.set(3, 4, z, "minecraft:dirt")
    for z in range(1, 9):
        if rng.random() < 0.4:
            t.set(0, 5, z, "minecraft:fern")
    log_beam(t, 0, 1, 0, 8, 3, STRIPPED)
    # Under the shed: the saw bench (a log on trestles over a stonecutter), the workbench and barrels of nails.
    for z in (3, 5):
        t.set(1, 1, z, "minecraft:spruce_fence")
    for z in (3, 4, 5):
        t.set(1, 2, z, "minecraft:stripped_spruce_log", {"axis": "z"})
    t.set(1, 1, 4, "minecraft:stonecutter", {"facing": "east"})
    t.set(2, 1, 7, "minecraft:crafting_table")
    t.set(1, 1, 7, *BARREL)
    t.set(2, 3, 4, *HANGING_LANTERN)
    # The house: walls x 1..7, z 10..16, fieldstone up to the layer 2 and spruce boards above, a turf roof.
    floor_fill(t, 1, 10, 7, 16, 0, lambda p: rubble(rng) if p[0] in (1, 7) or p[1] in (10, 16)
               else "minecraft:spruce_planks")
    walls(t, 1, 10, 7, 16, 1, 4, lambda x, y, z, corner: (SPRUCE_LOG, LOG_Y) if corner
          else rubble(rng, 0.4) if y <= 2 else "minecraft:spruce_planks")
    top = turf_roof(t, rng, 0, 8, 9, 16, 4)
    for z in (10, 16):
        gable_wall(t, 0, 8, z, 4, 1, lambda p: ("minecraft:spruce_planks", None) if p[0] != 4 else (SPRUCE_LOG, LOG_Y))
    for z in (9, 16):
        t.set(3, top, z, "minecraft:spruce_stairs", stairs("west"))
        t.set(5, top, z, "minecraft:spruce_stairs", stairs("east"))
    wood_door(t, 4, 1, 10, "north")
    t.set(4, 3, 10, STRIPPED, {"axis": "x"})
    window(t, 2, 3, 10, "north")
    window(t, 6, 3, 10, "north")
    for z in (12, 14):
        window(t, 1, 3, z, "west")
        window(t, 7, 3, z, "east")
    # Goods at the door: barrels and a chair.
    t.set(3, 1, 9, *BARREL)
    chair(t, 6, 1, 9, "south")
    # Inside: a crafting table, a chest of tools, barrels, a table, 2 beds at the back.
    t.set(2, 1, 11, "minecraft:crafting_table")
    t.set(6, 1, 11, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(6, 1, 12, *BARREL)
    cloth_table(t, 3, 1, 13, cloth=None)
    t.set(3, 2, 13, "minecraft:spruce_pressure_plate", {"powered": "false"})
    chair(t, 2, 1, 13, "west")
    bed_at(t, 2, 1, 15, HOME_BED_COLOR, "east")
    bed_at(t, 5, 1, 15, HOME_BED_COLOR, "east")
    for z in (12, 14):
        t.set(4, top - 1, z, *HANGING_LANTERN)
    job_sign_on(t, 2, 1, 0, *CARPENTER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def carpenter_pergola():
    """Carpenter C, the wood shop with a pergola (Sunreach, 9 x 13): a pergola of acacia beams shades the front yard,
    with a saw frame, stacks of planks and a pile of jungle logs under it. The shop behind has walls of cut red
    sandstone, a flat roof with a parapet and the ends of acacia beams out of the front wall."""
    rng = random.Random(1603)
    t = open_ground(9, 10, 13)
    floor_fill(t, 0, 1, 8, 5, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.4 else "minecraft:sand")
    for z in range(0, 6):
        t.set(4, 0, z, "minecraft:smooth_red_sandstone")
    # The pergola: acacia posts at the corners and the middle of the sides, beams at the layer 4, slats on them.
    for x, z in ((0, 1), (8, 1), (0, 5), (8, 5), (3, 1), (5, 1)):
        log_post(t, x, z, 1, 3, "minecraft:stripped_acacia_log")
    for z in (1, 5):
        log_beam(t, 0, z, 8, z, 4, "minecraft:stripped_acacia_log")
    for x in range(0, 9, 2):
        for z in range(1, 6):
            if t.get(x, 4, z) in (None, "minecraft:air"):
                t.set(x, 4, z, "minecraft:acacia_slab", {"type": "bottom", "waterlogged": "false"})
    # Under the pergola: the saw frame on the west side, planks on the east side, a pile of jungle logs.
    saw_frame(t, 0, 2, 3, "acacia", "minecraft:stripped_jungle_log")
    for y in (1, 2):
        t.set(6, y, 2, "minecraft:acacia_planks")
        t.set(7, y, 2, "minecraft:acacia_planks")
    t.set(6, 3, 2, "minecraft:acacia_slab", {"type": "bottom", "waterlogged": "false"})
    log_pile(t, 6, 3, 8, 4, 2, "jungle")
    # The shop: walls x 0..8, z 6..12 of cut red sandstone on a course of red sandstone, a flat roof and a parapet.
    floor_fill(t, 0, 6, 8, 12, 0, "minecraft:smooth_red_sandstone")
    walls(t, 0, 6, 8, 12, 1, 4, lambda x, y, z, corner: "minecraft:red_sandstone" if y == 1 or corner
          else "minecraft:smooth_sandstone" if y == 4 else "minecraft:cut_red_sandstone")
    floor_fill(t, 0, 6, 8, 12, 5, "minecraft:smooth_red_sandstone")
    for x, z in ring(0, 6, 8, 12):
        t.set(x, 6, z, "minecraft:red_sandstone_wall")
    wood_door(t, 4, 1, 6, "north", "acacia")
    for x in (2, 6):
        window(t, x, 2, 6, "north", shutters="jungle")
    for z in (8, 11):
        window(t, 0, 2, z, "west")
        window(t, 8, 2, z, "east")
    # Goods at the door: barrels and chairs.
    t.set(3, 1, 5, *BARREL)
    chair(t, 5, 1, 5, "south", "acacia")
    # Inside: a crafting table, a chest of tools, barrels, 2 beds at the back, a rug.
    t.set(1, 1, 7, "minecraft:crafting_table")
    t.set(7, 1, 7, "minecraft:chest", {"facing": "west", "type": "single", "waterlogged": "false"})
    t.set(7, 1, 8, *BARREL)
    t.set(1, 1, 8, "minecraft:stonecutter", {"facing": "east"})
    for x in range(3, 6):
        for z in (9, 10):
            t.set(x, 1, z, "minecraft:red_carpet")
    bed_at(t, 1, 1, 10, HOME_BED_COLOR, "south")
    bed_at(t, 7, 1, 10, HOME_BED_COLOR, "south")
    for z in (8, 10):
        t.set(4, 4, z, *HANGING_LANTERN)
    t.set(4, 3, 4, *HANGING_LANTERN)
    # Depth and materials: piers of smooth sandstone on the sides, blue lintels over the front windows, merlons of
    # smooth sandstone on the parapet, an awning of jungle trapdoors over the door.
    dress_walls(t, 0, 6, 8, 12, 2, 3, "minecraft:cut_red_sandstone", "minecraft:smooth_sandstone",
                piers=((0, 9), (8, 9), (4, 12)))
    for x in (2, 6):
        t.set(x, 3, 6, "minecraft:light_blue_terracotta")
    merlons(t, 0, 6, 8, 12, 6, "minecraft:smooth_sandstone", "minecraft:smooth_sandstone_slab")
    trapdoor_awning(t, (3, 4, 5), 3, 5, "jungle", "north")
    job_sign_on(t, 7, 1, 0, *CARPENTER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "carpenter_yard": CataloguePiece("carpenter", carpenter_yard, {"jobs": 1}),
    "carpenter_lumber_yard": CataloguePiece("carpenter", carpenter_lumber_yard, {"jobs": 2}, ("valeholm",), "valeholm"),
    "carpenter_pergola": CataloguePiece("carpenter", carpenter_pergola, {"jobs": 2}, ("sunreach",), "sunreach"),
})
CATALOGUE_REPLACES.add("job_carpenter")


# The mason yards (the mason): a crane at the street (a mast of logs with a jib, a chain and a block of stone that
# hangs from it), stacks of cut blocks and an arch that is not finished. Inside: a stonecutter, a crafting table,
# barrels and 2 beds.
MASON = ("mason", "minecraft:stone_bricks")
STONE_ROOF = ("minecraft:stone_brick_stairs", "minecraft:stone_brick_slab", "minecraft:stone_bricks")
TUFF_ROOF = ("minecraft:tuff_brick_stairs", "minecraft:tuff_brick_slab", "minecraft:tuff_bricks")


def crane(t, x, z, top, jib, load, wood="spruce", drop=2):
    """A crane: a mast of logs at (x, z) from the layer 1 to the layer top, a jib of logs at the layer top from the
    mast to (jib_x, jib_z), a brace (a stair under the jib), a chain from the end of the jib down drop layers, and the
    load (a block of stone) under the chain."""
    log = f"minecraft:stripped_{wood}_log"
    log_post(t, x, z, 1, top, log)
    jx, jz = jib
    log_beam(t, x, z, jx, jz, top, log)
    t.set(x, top, z, log, LOG_Y)
    dx = (jx > x) - (jx < x)
    dz = (jz > z) - (jz < z)
    toward = next(side for side, (sx, sz) in SIDES.items() if (sx, sz) == (dx, dz))
    t.set(x + dx, top - 1, z + dz, f"minecraft:{wood}_stairs", stairs(TOWARD[toward], "top"))
    for k in range(1, drop + 1):
        t.set(jx, top - k, jz, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(jx, top - drop - 1, jz, *block(load))


def cut_stack(t, cells, blocks):
    """Stacks of cut blocks: each cell (x, z, height) gets height blocks from the list, in turn. The blocks are the
    material of the job (see job_material): the biome variants keep them."""
    k = 0
    for x, z, height in cells:
        for y in range(1, height + 1):
            job_material(t, x, y, z, *block(blocks[k % len(blocks)]))
            k += 1


def mason_yard():
    """Mason A, the stone yard (9 x 9, base): a crane with a jib over the yard and a block of stone on its chain,
    stacks of cut blocks and an arch that is not finished, at the street. The workshop behind has walls of tuff bricks
    with corners of chiseled tuff and a roof of stone slabs with its eaves to the street."""
    rng = random.Random(1701)
    t = open_ground(9, 13, 9)
    floor_fill(t, 0, 1, 8, 4, 0, lambda p: "minecraft:cobblestone" if rng.random() < 0.3 else "minecraft:coarse_dirt")
    for z in range(0, 5):
        t.set(4, 0, z, "minecraft:stone_bricks")
    # The crane: a mast at (1, 2), a jib to the east over the yard, the block on the chain.
    crane(t, 1, 2, 8, (3, 2), "minecraft:chiseled_stone_bricks", "spruce", drop=3)
    for z in (1, 3):
        t.set(1, 1, z, "minecraft:spruce_stairs", stairs("south" if z == 1 else "north"))
    t.set(0, 1, 2, "minecraft:spruce_stairs", stairs("east"))
    # Stacks of cut blocks on the west side and an arch that is not finished on the east side.
    cut_stack(t, [(0, 4, 2), (1, 4, 1), (0, 1, 1)], ["minecraft:stone_bricks", "minecraft:smooth_stone",
                                                     "minecraft:chiseled_stone_bricks"])
    t.set(2, 1, 4, "minecraft:smooth_stone_slab", {"type": "bottom", "waterlogged": "false"})
    for y in (1, 2, 3):
        t.set(6, y, 2, "minecraft:stone_bricks")
        t.set(8, y, 2, "minecraft:stone_bricks")
    t.set(6, 4, 2, "minecraft:stone_brick_stairs", stairs("west", "top"))
    t.set(8, 4, 2, "minecraft:stone_brick_stairs", stairs("east", "top"))
    t.set(7, 1, 2, "minecraft:spruce_fence")
    t.set(7, 2, 2, "minecraft:spruce_fence")
    t.set(7, 3, 2, "minecraft:spruce_planks")
    cut_stack(t, [(6, 4, 1), (7, 4, 2), (8, 4, 1)], ["minecraft:stone_bricks", "minecraft:mossy_stone_bricks"])
    # The workshop: walls x 0..8, z 5..8 of tuff bricks with chiseled tuff corners, eaves to the street.
    floor_fill(t, 0, 5, 8, 8, 0, "minecraft:polished_tuff")
    walls(t, 0, 5, 8, 8, 1, 4, lambda x, y, z, corner: "minecraft:chiseled_tuff_bricks" if corner
          else "minecraft:polished_tuff" if y == 1 else "minecraft:tuff_bricks")
    top = gable_roof(t, 4, 8, 0, 8, 4, STONE_ROOF, rise=1, along="x")
    for x in (0, 8):
        gable_wall(t, 4, 8, x, 4, 1, lambda p: ("minecraft:tuff_bricks", None), along="x")
    wood_door(t, 4, 1, 5, "north", "spruce")
    t.set(4, 3, 5, "minecraft:chiseled_tuff")
    window(t, 2, 2, 5, "north")
    window(t, 6, 2, 5, "north")
    window(t, 0, 2, 7, "west")
    window(t, 8, 2, 7, "east")
    t.set(3, 3, 4, *wall_torch("north"))
    t.set(5, 3, 4, *wall_torch("north"))
    # Inside: the stonecutter, a crafting table, barrels, 2 beds against the back wall.
    t.set(1, 1, 6, "minecraft:stonecutter", {"facing": "east"})
    t.set(7, 1, 6, "minecraft:crafting_table")
    t.set(1, 1, 7, *BARREL)
    bed_at(t, 3, 1, 7, HOME_BED_COLOR, "east")
    bed_at(t, 6, 1, 7, HOME_BED_COLOR, "west")
    t.set(2, top - 1, 6, *HANGING_LANTERN)
    t.set(6, top - 1, 6, *HANGING_LANTERN)
    job_sign_on(t, 2, 1, 0, *MASON)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def mason_quarry():
    """Mason B, the quarry yard (Valeholm, 9 x 17): a gantry crane of logs spans the yard, with a block of mossy stone
    on its chain over the stacks of cut blocks. A heap of rough stone is on the other side of the path. The house of
    the mason behind is of dark stone (cobbled deepslate) with corners of stone bricks, under a light hip roof of stone
    tiles."""
    rng = random.Random(1702)
    t = open_ground(9, 14, 17)
    floor_fill(t, 0, 1, 8, 9, 0, lambda p: "minecraft:cobblestone" if rng.random() < 0.35 else "minecraft:coarse_dirt")
    for z in range(0, 10):
        t.set(4, 0, z, "minecraft:stone_bricks")
    # The gantry crane: 2 posts at x 1 and x 7 (z 3), a beam at the layer 7, braces, a chain and the load at x 6.
    for x in (1, 7):
        log_post(t, x, 3, 1, 6, SPRUCE_LOG)
        for z in (2, 4):
            t.set(x, 1, z, "minecraft:spruce_stairs", stairs("south" if z == 2 else "north"))
    log_beam(t, 0, 3, 8, 3, 7, "minecraft:stripped_dark_oak_log")
    t.set(2, 6, 3, "minecraft:spruce_stairs", stairs("west", "top"))
    for y in (6, 5):
        t.set(6, y, 3, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(6, 4, 3, "minecraft:mossy_stone_bricks")
    # Stacks of cut blocks under the load, and a heap of rough stone on the west side.
    cut_stack(t, [(6, 3, 1), (6, 5, 2), (7, 5, 1), (8, 5, 3), (6, 7, 1), (7, 7, 2), (8, 7, 2), (8, 1, 1)],
              ["minecraft:stone_bricks", "minecraft:mossy_stone_bricks", "minecraft:cracked_stone_bricks"])
    heap = {(x, z): h for (x, z), h in {(0, 6): 3, (1, 6): 2, (0, 7): 2, (1, 7): 2, (2, 6): 1, (0, 5): 2, (1, 5): 1,
                                         (2, 7): 1, (0, 8): 1, (1, 8): 1}.items()}
    for (x, z), h in heap.items():
        for y in range(1, h + 1):
            t.set(x, y, z, rng.choice(("minecraft:cobblestone", "minecraft:andesite", "minecraft:stone",
                                       "minecraft:mossy_cobblestone")))
    # The house: walls x 1..7, z 10..16 of cobbled deepslate with stone brick corners, a hip roof of stone bricks.
    floor_fill(t, 1, 10, 7, 16, 0, "minecraft:spruce_planks")
    walls(t, 1, 10, 7, 16, 1, 4, lambda x, y, z, corner: "minecraft:stone_bricks" if corner
          else "minecraft:cobbled_deepslate" if y < 4 else "minecraft:polished_deepslate")
    steep_hip_roof(t, 0, 8, 9, 16, 4, STONE_ROOF, rise=1)
    stack(t, 6, 15, 6, 15, 1, 7, lambda p: "minecraft:cobbled_deepslate")
    wood_door(t, 4, 1, 10, "north")
    t.set(4, 3, 10, "minecraft:polished_deepslate")
    for x in (2, 6):
        window(t, x, 2, 10, "north")
    for z in (12, 14):
        window(t, 1, 2, z, "west")
        window(t, 7, 2, z, "east")
    t.set(3, 3, 9, *wall_torch("north"))
    t.set(5, 3, 9, *wall_torch("north"))
    # Inside: the stonecutter, a crafting table, barrels, a table, 2 beds at the back.
    t.set(2, 1, 11, "minecraft:stonecutter", {"facing": "east"})
    t.set(6, 1, 11, "minecraft:crafting_table")
    t.set(6, 1, 12, *BARREL)
    t.set(2, 1, 12, *BARREL)
    cloth_table(t, 4, 1, 13, cloth="minecraft:gray_carpet")
    bed_at(t, 2, 1, 14, HOME_BED_COLOR, "south")
    bed_at(t, 5, 1, 14, HOME_BED_COLOR, "south")
    for z in (11, 14):
        t.set(4, 5, z, *HANGING_LANTERN)
    job_sign_on(t, 2, 1, 0, *MASON)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def mason_arcade():
    """Mason C, the sandstone yard (Sunreach, 9 x 13): a crane of acacia at the street corner, with its jib over the
    street and a block of chiseled sandstone on the chain. Blocks of cut sandstone wait in the yard, by an arch that is
    not finished. The house of the mason behind has a front of 3 arches (a loggia) of cut sandstone and a flat roof."""
    rng = random.Random(1703)
    t = open_ground(9, 12, 13)
    floor_fill(t, 0, 1, 8, 5, 0, lambda p: "minecraft:sand" if rng.random() < 0.4 else "minecraft:smooth_sandstone")
    for z in range(0, 6):
        t.set(4, 0, z, "minecraft:cut_sandstone")
    # The crane: a mast of acacia at (0, 3), a jib to the street (0, 1) at the layer 8, the load over the yard.
    crane(t, 0, 3, 8, (0, 1), "minecraft:chiseled_sandstone", "acacia", drop=3)
    for x, z, facing in ((1, 3, "west"), (0, 4, "north")):
        t.set(x, 1, z, "minecraft:acacia_stairs", stairs(facing))
    # Blocks of cut sandstone and an arch that is not finished.
    cut_stack(t, [(1, 1, 1), (2, 1, 2), (1, 5, 2), (2, 5, 1), (3, 5, 1)],
              ["minecraft:cut_sandstone", "minecraft:chiseled_sandstone", "minecraft:smooth_sandstone"])
    for y in (1, 2, 3):
        t.set(6, y, 2, "minecraft:cut_sandstone")
        t.set(8, y, 2, "minecraft:cut_sandstone")
    t.set(6, 4, 2, "minecraft:sandstone_stairs", stairs("west", "top"))
    t.set(7, 4, 2, "minecraft:chiseled_sandstone")
    t.set(7, 1, 2, "minecraft:acacia_fence")
    t.set(7, 2, 2, "minecraft:acacia_fence")
    t.set(7, 3, 2, "minecraft:acacia_planks")
    t.set(8, 4, 2, "minecraft:sandstone_slab", {"type": "bottom", "waterlogged": "false"})
    cut_stack(t, [(6, 4, 1), (8, 4, 2)], ["minecraft:cut_sandstone", "minecraft:sandstone"])
    # The house: walls x 0..8, z 6..12 of smooth sandstone with cut sandstone pillars, a loggia of 3 arches in front
    # (z 6, x 1..7) before the front wall (z 8), a flat roof with a parapet.
    floor_fill(t, 0, 6, 8, 12, 0, "minecraft:smooth_sandstone")
    walls(t, 0, 8, 8, 12, 1, 5, lambda x, y, z, corner: "minecraft:cut_sandstone" if corner
          else "minecraft:orange_terracotta" if y == 1 else "minecraft:smooth_sandstone")
    for x in (0, 8):
        for z in (6, 7):
            for y in range(1, 6):
                t.set(x, y, z, "minecraft:cut_sandstone" if z == 6 else "minecraft:smooth_sandstone")
    for x in (2, 6):
        log_post(t, x, 6, 1, 3, "minecraft:cut_sandstone")
    for x in (1, 3, 5, 7):
        t.set(x, 4, 6, "minecraft:sandstone_stairs", stairs("east" if x in (1, 5) else "west", "top"))
    for x in (2, 4, 6):
        t.set(x, 4, 6, "minecraft:cut_sandstone")
    t.set(4, 4, 6, "minecraft:chiseled_sandstone")
    for x in range(0, 9):
        t.set(x, 5, 6, "minecraft:cut_sandstone")
    floor_fill(t, 0, 6, 8, 12, 6, "minecraft:smooth_sandstone")
    for x, z in ring(0, 6, 8, 12):
        t.set(x, 7, z, "minecraft:sandstone_wall")
    for x in (2, 6):
        t.set(x, 0, 7, "minecraft:cut_sandstone")
    wood_door(t, 4, 1, 8, "north", "acacia")
    for x in (2, 6):
        window(t, x, 2, 8, "north", shutters="acacia")
    for z in (10,):
        window(t, 0, 2, z, "west")
        window(t, 8, 2, z, "east")
    t.set(4, 5, 7, *HANGING_LANTERN)
    # Inside: the stonecutter, a crafting table, barrels, 2 beds at the back.
    t.set(1, 1, 9, "minecraft:stonecutter", {"facing": "east"})
    t.set(7, 1, 9, "minecraft:crafting_table")
    t.set(7, 1, 10, *BARREL)
    bed_at(t, 2, 1, 10, HOME_BED_COLOR, "south")
    bed_at(t, 5, 1, 10, HOME_BED_COLOR, "south")
    t.set(4, 5, 10, *HANGING_LANTERN)
    job_sign_on(t, 7, 1, 0, *MASON)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "mason_yard": CataloguePiece("mason", mason_yard, {"jobs": 1}),
    "mason_quarry": CataloguePiece("mason", mason_quarry, {"jobs": 2}, ("valeholm",), "valeholm"),
    "mason_arcade": CataloguePiece("mason", mason_arcade, {"jobs": 2}, ("sunreach",), "sunreach"),
})
CATALOGUE_REPLACES.add("job_mason")


# The fisher huts (the fisher): a boat, nets on tall poles (cobwebs high up, out of the reach of a walk) and racks of
# drying fish (fences with white and gray cloths, and dried kelp). Inside: barrels of fish, a smoker, a chest and 2
# beds.
FISHER = ("fisher", "minecraft:cod")
PRISMARINE_ROOF = ("minecraft:dark_prismarine_stairs", "minecraft:dark_prismarine_slab", "minecraft:dark_prismarine")
DEEPSLATE_ROOF = ("minecraft:cobbled_deepslate_stairs", "minecraft:cobbled_deepslate_slab",
                  "minecraft:cobbled_deepslate")


def boat(t, x0, z0, length, y=1, wood="spruce", along="z", prow=0):
    """A boat of blocks on the layer y, 3 blocks wide, from (x0, z0) along z (x0..x0 + 2 across) or along x (z0..z0 + 2
    across): slabs in the middle (the bottom boards and the seats), stairs on the 2 sides, a stair at the bow (the
    first row) and one at the stern. prow: the number of extra blocks that go up at the bow (a high prow). The boat is
    the material of the job (see job_material): the biome variants keep its wood."""
    stair = f"minecraft:{wood}_stairs"

    def put_at(a, b, yy, name, props):
        if along == "z":
            job_material(t, x0 + b, yy, z0 + a, name, props)
        else:
            job_material(t, x0 + a, yy, z0 + b, name, props)

    fwd, back = ("north", "south") if along == "z" else ("west", "east")
    left, right = ("east", "west") if along == "z" else ("south", "north")
    for a in range(1, length - 1):
        put_at(a, 0, y, stair, stairs(left))
        put_at(a, 2, y, stair, stairs(right))
        put_at(a, 1, y, f"minecraft:{wood}_slab", {"type": "bottom", "waterlogged": "false"})
    put_at(0, 1, y, stair, stairs(back))
    put_at(length - 1, 1, y, stair, stairs(fwd))
    for k in range(prow):
        put_at(0, 1, y + 1 + k, f"minecraft:{wood}_fence" if k < prow - 1 else f"minecraft:{wood}_planks", None)


def net_poles(t, poles, low, high, wood="spruce"):
    """Nets on poles: a fence post from the layer 1 (or from the floor under it) to the layer high at each pole, and
    cobwebs between 2 poles in a row from the layer low to the layer high. The nets stay high: a walk under them does
    not go into a cobweb."""
    (xa, za), (xb, zb) = poles
    for x, z in poles:
        y = 1
        while t.get(x, y - 1, z) in (None, "minecraft:air") and y > 1:
            y -= 1
        for yy in range(y, high + 2):
            t.set(x, yy, z, f"minecraft:{wood}_fence")
    for x in range(min(xa, xb), max(xa, xb) + 1):
        for z in range(min(za, zb), max(za, zb) + 1):
            if (x, z) in poles:
                continue
            for y in range(low, high + 1):
                t.set(x, y, z, "minecraft:cobweb")
            t.set(x, high + 1, z, f"minecraft:{wood}_fence")


def fish_rack(t, x0, x1, z, y=1, wood="spruce"):
    """A rack of drying fish along x: 2 posts, a rail at the layer y + 2, white and gray cloths (banners) on the front
    of the rail (the side z - 1), and dried kelp on the rail."""
    for x in (x0, x1):
        for yy in range(y, y + 2):
            t.set(x, yy, z, f"minecraft:{wood}_fence")
    for x in range(x0, x1 + 1):
        t.set(x, y + 2, z, f"minecraft:stripped_{wood}_log", {"axis": "x"})
    for k, x in enumerate(range(x0 + 1, x1)):
        t.set(x, y + 2, z - 1, "minecraft:light_gray_wall_banner" if k % 2 else "minecraft:white_wall_banner",
              {"facing": "north"})
        t.set(x, y + 3, z, "minecraft:dried_kelp_block")


def fisher_stilts():
    """Fisher A, the stilt hut (9 x 9, base): a hut of pale birch boards on a deck on oak stilts, with a roof of dark
    sea stone (dark prismarine). A stair goes up to the deck from the street. The boat lies under the deck, and a net
    hangs between 2 tall poles at the street."""
    rng = random.Random(1801)
    t = open_ground(9, 12, 9)
    floor_fill(t, 0, 1, 8, 8, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.5 else "minecraft:mud")
    # The deck: x 0..8, z 3..8 at the layer 3, on stilts.
    floor_fill(t, 0, 3, 8, 8, 3, "minecraft:birch_planks")
    for x in (0, 8):
        for z in (3, 6, 8):
            log_post(t, x, z, 1, 3, "minecraft:oak_log")
    for x in (2, 6):
        log_post(t, x, 8, 1, 2, "minecraft:oak_log")
    stair_run(t, 1, 1, 0, "south", 3, "minecraft:birch_stairs")
    for x in range(0, 9):
        if x != 1:
            t.set(x, 4, 3, "minecraft:birch_fence")
    t.set(0, 4, 4, "minecraft:birch_fence")
    t.set(8, 4, 4, "minecraft:birch_fence")
    # The hut: walls x 1..7, z 5..8, y 4..7, birch planks in a frame of stripped oak, eaves to the street.
    walls(t, 1, 5, 7, 8, 4, 7, lambda x, y, z, corner: (OAK_STRIPPED, LOG_Y) if corner
          else (OAK_STRIPPED, {"axis": "x" if z in (5, 8) else "z"}) if y == 7 else "minecraft:birch_planks")
    top = gable_roof(t, 4, 8, 0, 8, 7, PRISMARINE_ROOF, rise=1, along="x")
    for x in (1, 7):
        gable_wall(t, 4, 8, x, 7, 1, lambda p: ("minecraft:birch_planks", None), along="x")
    wood_door(t, 4, 4, 5, "north", "birch")
    for x in (2, 6):
        window(t, x, 5, 5, "north", shutters=None)
    t.set(1, 5, 7, "minecraft:glass_pane")
    t.set(7, 5, 7, "minecraft:glass_pane")
    t.set(4, 5, 8, "minecraft:glass_pane")
    # On the deck: a barrel of fish, a chest, dried kelp on the rail.
    t.set(7, 4, 4, *BARREL)
    t.set(4, 6, 4, *HANGING_LANTERN)
    # Under the deck: the boat on the ground, and lanterns under the deck.
    boat(t, 3, 4, 5, 1, "spruce")
    for x in (2, 6):
        t.set(x, 2, 5, *HANGING_LANTERN)
    # The net between 2 tall poles at the street, east of the path.
    net_poles(t, [(5, 1), (8, 1)], 3, 4)
    t.set(6, 1, 2, *BARREL)
    # Inside: 2 beds, a barrel, a smoker for the fish, a lantern.
    bed_at(t, 2, 4, 6, HOME_BED_COLOR, "south")
    bed_at(t, 6, 4, 6, HOME_BED_COLOR, "south")
    t.set(4, 4, 7, *BARREL)
    job_sign_on(t, 7, 1, 0, *FISHER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def fisher_boathouse():
    """Fisher B, the boathouse (Valeholm, 9 x 17): a long shed of dark boards with its gable open to the street, and a
    longboat with a high prow inside it. Nets hang between tall poles at the street, on the 2 sides of the gable. The house of the fisher behind has a roof of rough dark stone."""
    rng = random.Random(1802)
    t = open_ground(9, 14, 17)
    floor_fill(t, 0, 1, 8, 16, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.5 else "minecraft:podzol")
    # The boathouse: x 1..7, z 1..10, posts and side walls of dark oak boards, the front gable open, a dark roof.
    floor_fill(t, 1, 1, 7, 10, 0, "minecraft:spruce_planks")
    for z in range(1, 11):
        for x in (1, 7):
            for y in range(1, 4):
                if z in (1, 4, 7, 10):
                    t.set(x, y, z, SPRUCE_LOG, LOG_Y)
                elif y < 3:
                    t.set(x, y, z, "minecraft:dark_oak_planks")
    for z in (2, 3, 5, 6, 8, 9):
        for x in (1, 7):
            t.set(x, 3, z, "minecraft:air")
    top = gable_roof(t, 0, 8, 1, 10, 4, DEEPSLATE_ROOF, rise=2, hollow_ridge=True)
    solid_ridge(t, 4, top, 1, 10, DEEPSLATE_ROOF[2])
    log_beam(t, 1, 1, 7, 1, 4, "minecraft:stripped_dark_oak_log")
    for z in (1, 10):
        gable_wall(t, 0, 8, z, 4, 2, hollow_ridge=True, block=lambda p: ("minecraft:dark_oak_planks", None))
    for y in (6, 7):
        t.set(4, y, 1, "minecraft:glass_pane")
    # The longboat: x 4..6, z 2..7, the bow to the street with a high prow. The walk goes along x 2..3. A builder
    # stands on a scaffolding behind the stern to put the roof over the boat.
    boat(t, 4, 2, 6, 1, "spruce", prow=3)
    for z in (4, 7):
        t.set(2, 3, z, *wall_torch("east"))
        t.set(6, 3, z, *wall_torch("west"))
    # Lanterns under the beam of the open gable: the boat shows in the light from the street.
    for x in (2, 6):
        t.set(x, 3, 1, *HANGING_LANTERN)
    # Nets between tall poles at the street, on the 2 sides of the open gable.
    net_poles(t, [(0, 0), (2, 0)], 3, 4)
    net_poles(t, [(6, 0), (8, 0)], 3, 4)
    # The house: walls x 1..7, z 12..16, a plinth of mossy rubble, spruce logs, the same dark roof.
    floor_fill(t, 1, 12, 7, 16, 0, "minecraft:spruce_planks")
    walls(t, 1, 12, 7, 16, 1, 4, lambda x, y, z, corner: (SPRUCE_LOG, LOG_Y) if corner
          else rubble(rng, 0.4) if y == 1 else (STRIPPED, {"axis": "x" if z in (12, 16) else "z"}))
    top2 = gable_roof(t, 0, 8, 11, 16, 4, DEEPSLATE_ROOF, rise=1)
    for z in (12, 16):
        gable_wall(t, 0, 8, z, 4, 1, lambda p: ("minecraft:spruce_planks", None))
    wood_door(t, 4, 1, 12, "north")
    window(t, 2, 2, 12, "north")
    window(t, 6, 2, 12, "north")
    window(t, 1, 2, 14, "west")
    window(t, 7, 2, 14, "east")
    # Inside: 2 beds, barrels of fish, a smoker, a chest.
    bed_at(t, 2, 1, 14, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 14, HOME_BED_COLOR, "south")
    t.set(2, 1, 13, *BARREL)
    t.set(6, 1, 13, "minecraft:smoker", {"facing": "west", "lit": "false"})
    t.set(4, top2 - 1, 14, *HANGING_LANTERN)
    job_sign_on(t, 3, 1, 1, *FISHER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def fisher_blue_house():
    """Fisher C, the blue house (Sunreach, 9 x 13): a house of white plaster with blue bands with a flat roof, at the back of a
    yard of sand. A boat lies on the sand at the street, racks of drying fish stand on the west side, and a net hangs
    between 2 poles over the boat."""
    rng = random.Random(1803)
    t = open_ground(9, 10, 13)
    floor_fill(t, 0, 1, 8, 6, 0, lambda p: "minecraft:smooth_sandstone" if rng.random() < 0.3 else "minecraft:sandstone")
    for z in range(0, 7):
        t.set(4, 0, z, "minecraft:cut_sandstone")
    # The boat on the sand, along z, east of the path, with a net over it between 2 poles.
    boat(t, 6, 1, 5, 1, "birch")
    net_poles(t, [(5, 1), (8, 1)], 3, 4, "birch")
    # Racks of drying fish on the west side.
    fish_rack(t, 0, 3, 3, 1, "birch")
    fish_rack(t, 0, 3, 6, 1, "birch")
    # The house: walls x 0..8, z 7..12 of light blue terracotta with white corners and bands, a flat roof.
    floor_fill(t, 0, 7, 8, 12, 0, "minecraft:birch_planks")
    walls(t, 0, 7, 8, 12, 1, 4, lambda x, y, z, corner: "minecraft:light_blue_concrete" if y in (1, 4) and not corner
          else "minecraft:white_concrete")
    floor_fill(t, 0, 7, 8, 12, 5, "minecraft:white_concrete")
    for x, z in ring(0, 7, 8, 12):
        t.set(x, 6, z, "minecraft:diorite_wall")
    wood_door(t, 4, 1, 7, "north", "birch")
    for x in (2, 6):
        window(t, x, 2, 7, "north")
        t.set(x, 3, 6, *trapdoor("birch", "north", "top", True))
    for z in (9, 11):
        window(t, 0, 2, z, "west")
        window(t, 8, 2, z, "east")
    t.set(3, 3, 6, *wall_torch("north"))
    t.set(5, 3, 6, *wall_torch("north"))
    # Inside: 2 beds, barrels of fish, a smoker, a chest, a table.
    bed_at(t, 1, 1, 10, HOME_BED_COLOR, "south")
    bed_at(t, 7, 1, 10, HOME_BED_COLOR, "south")
    t.set(1, 1, 8, *BARREL)
    t.set(1, 2, 8, *BARREL)
    t.set(7, 1, 8, "minecraft:smoker", {"facing": "west", "lit": "false"})
    cloth_table(t, 4, 1, 10, "birch", "minecraft:light_blue_carpet")
    t.set(4, 1, 11, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
    t.set(4, 4, 9, *HANGING_LANTERN)
    job_sign_on(t, 1, 1, 0, *FISHER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "fisher_stilts": CataloguePiece("fisher", fisher_stilts, {"jobs": 1}),
    "fisher_boathouse": CataloguePiece("fisher", fisher_boathouse, {"jobs": 2}, ("valeholm",), "valeholm"),
    "fisher_blue_house": CataloguePiece("fisher", fisher_blue_house, {"jobs": 2}, ("sunreach",), "sunreach"),
})
CATALOGUE_REPLACES.add("job_fisher")


# The apiaries (the beekeeper): rows of hives on stands among many flowers. Inside: barrels of honey, a composter,
# candles, a crafting table and 2 beds.
BEEKEEPER = ("beekeeper", "minecraft:honey_bottle")
ACACIA_ROOF = ("minecraft:acacia_stairs", "minecraft:acacia_slab", "minecraft:acacia_planks")
MEADOW = ("minecraft:dandelion", "minecraft:cornflower", "minecraft:oxeye_daisy", "minecraft:allium",
          "minecraft:poppy", "minecraft:azure_bluet", "minecraft:blue_orchid", "minecraft:orange_tulip")


def hive(t, x, y, z, facing="north", nest=False):
    """A hive at (x, y, z): a beehive, or a bee nest for a hive in a log."""
    t.set(x, y, z, "minecraft:bee_nest" if nest else "minecraft:beehive", {"facing": facing, "honey_level": "0"})


def meadow(t, rng, cells, flowers=MEADOW, rate=0.8):
    """Flowers on the grass of the cells, with short grass between them."""
    for x, z in cells:
        if t.get(x, 1, z) not in (None, "minecraft:air"):
            continue
        k = rng.random()
        if k < rate:
            t.set(x, 1, z, rng.choice(flowers))
        elif k < rate + 0.1:
            t.set(x, 1, z, "minecraft:short_grass")


def apiary_cottage():
    """Beekeeper A, the apiary cottage (9 x 9, base): 2 rows of hives on posts in a meadow of flowers at the street,
    and a low cottage of honey-yellow daub in a birch frame behind it, with a roof of orange acacia and a ridge of
    honeycomb."""
    rng = random.Random(1901)
    t = open_ground(9, 12, 9)
    # The hives: 2 rows on fence posts, on the 2 sides of the path.
    for x in (0, 2, 6, 8):
        for z in (1, 3):
            t.set(x, 1, z, "minecraft:spruce_fence")
            hive(t, x, 2, z)
    for z in range(0, 5):
        t.set(4, 0, z, "minecraft:dirt_path")
    meadow(t, rng, [(x, z) for x in range(0, 9) for z in range(1, 5) if x != 4])
    # The cottage: walls x 1..7, z 5..8, yellow daub in a birch frame, an acacia roof with its eaves to the street.
    floor_fill(t, 1, 5, 7, 8, 0, lambda p: rubble(rng) if p[0] in (1, 7) or p[1] in (5, 8) else "minecraft:birch_planks")
    walls(t, 1, 5, 7, 8, 1, 3, lambda x, y, z, corner: ("minecraft:stripped_birch_log", LOG_Y) if corner
          or (x == 4 and z == 8) else rubble(rng) if y == 1 else "minecraft:yellow_terracotta")
    top = gable_roof(t, 4, 8, 0, 8, 3, ACACIA_ROOF, rise=1, along="x")
    for x in range(0, 9):
        t.set(x, top, 6, "minecraft:honeycomb_block")
    for x in (1, 7):
        gable_wall(t, 4, 8, x, 3, 1, lambda p: ("minecraft:yellow_terracotta", None), along="x")
    wood_door(t, 4, 1, 5, "north", "birch")
    for x in (2, 6):
        window(t, x, 2, 5, "north")
    window(t, 4, 2, 8, "south")
    t.set(1, 2, 7, "minecraft:glass_pane")
    t.set(7, 2, 7, "minecraft:glass_pane")
    t.set(3, 2, 4, *HANGING_LANTERN)
    t.set(5, 2, 4, *HANGING_LANTERN)
    # Inside: 2 beds against the back wall, barrels of honey, a composter, candles on a table.
    bed_at(t, 2, 1, 6, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 6, HOME_BED_COLOR, "south")
    # The column x 3 stays free under the ridge: the builders put a scaffolding there.
    t.set(5, 1, 6, *BARREL)
    t.set(4, 1, 7, "minecraft:composter", {"level": "0"})
    t.set(5, 2, 6, "minecraft:candle", {"candles": "3", "lit": "true", "waterlogged": "false"})
    t.set(1, 1, 4, "minecraft:crafting_table")
    job_sign_on(t, 7, 1, 0, *BEEKEEPER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def apiary_bee_wall():
    """Beekeeper B, the bee wall (Valeholm, 9 x 17): a long wall of fieldstone on the west side of a meadow of
    heather, with hives in its niches under a coping of stone (a bee bole wall). Bee nests stand on log stumps in the
    meadow. The log house of the beekeeper at the back has a roof of straw with a ridge of honeycomb."""
    rng = random.Random(1902)
    t = open_ground(9, 13, 17)
    for z in range(0, 11):
        t.set(4, 0, z, "minecraft:dirt_path")
    # The bee wall: x 0..1, z 1..9, 4 layers of rubble, 2 rows of niches with a hive in each, a coping of slabs.
    for z in range(1, 10):
        for x in (0, 1):
            for y in range(1, 5):
                t.set(x, y, z, rubble(rng, 0.35))
        t.set(0, 5, z, "minecraft:cobblestone_slab", {"type": "bottom", "waterlogged": "false"})
        t.set(1, 5, z, "minecraft:cobblestone_slab", {"type": "bottom", "waterlogged": "false"})
    for z in (2, 4, 6, 8):
        for y in (1, 3):
            hive(t, 1, y, z, "east")
    # Bee nests on log stumps in the meadow, east of the path.
    for x, z in ((6, 2), (8, 4), (6, 6), (8, 8), (6, 9)):
        t.set(x, 1, z, SPRUCE_LOG, LOG_Y)
        hive(t, x, 2, z, "west", nest=True)
    meadow(t, rng, [(x, z) for x in range(2, 9) for z in range(1, 10) if x != 4],
           ("minecraft:allium", "minecraft:cornflower", "minecraft:pink_tulip", "minecraft:oxeye_daisy",
            "minecraft:azure_bluet"), 0.7)
    # The house: walls x 1..7, z 11..16, spruce logs on a plinth of rubble, a roof of straw with a honeycomb ridge.
    floor_fill(t, 1, 11, 7, 16, 0, "minecraft:spruce_planks")
    walls(t, 1, 11, 7, 16, 1, 4, lambda x, y, z, corner: (SPRUCE_LOG, LOG_Y) if corner
          else rubble(rng) if y == 1 else (SPRUCE_LOG, {"axis": "x" if z in (11, 16) else "z"}))
    top = gable_roof(t, 0, 8, 10, 16, 4, THATCH, rise=1)
    for z in range(10, 17):
        t.set(4, top, z, "minecraft:honeycomb_block")
    for z in (11, 16):
        gable_wall(t, 0, 8, z, 4, 1, lambda p: ("minecraft:spruce_planks", None))
    wood_door(t, 4, 1, 11, "north")
    window(t, 2, 2, 11, "north")
    window(t, 6, 2, 11, "north")
    window(t, 1, 2, 13, "west")
    window(t, 7, 2, 13, "east")
    t.set(3, 3, 10, *wall_torch("north"))
    t.set(5, 3, 10, *wall_torch("north"))
    # Inside: 2 beds, barrels of honey, a composter, a crafting table, candles.
    bed_at(t, 2, 1, 14, HOME_BED_COLOR, "south")
    bed_at(t, 6, 1, 14, HOME_BED_COLOR, "south")
    t.set(2, 1, 12, *BARREL)
    t.set(2, 2, 12, "minecraft:honey_block")
    t.set(6, 1, 12, "minecraft:composter", {"level": "0"})
    t.set(6, 1, 13, "minecraft:crafting_table")
    t.set(6, 2, 13, "minecraft:candle", {"candles": "2", "lit": "true", "waterlogged": "false"})
    t.set(3, top - 2, 13, *HANGING_LANTERN)
    job_sign_on(t, 7, 1, 0, *BEEKEEPER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def apiary_roof():
    """Beekeeper C, the roof apiary (Sunreach, 9 x 13): a house of smooth sandstone with orange terracotta bands and a
    flat roof. 2 rows of hives stand on the roof terrace between boxes of flowers, and an outside stair goes up along
    the west wall. Pots of flowers and an orange awning are at the street."""
    rng = random.Random(1903)
    t = open_ground(9, 12, 13)
    floor_fill(t, 0, 1, 8, 3, 0, "minecraft:smooth_sandstone")
    for z in range(0, 4):
        t.set(4, 0, z, "minecraft:cut_sandstone")
    # The house: walls x 1..8, z 4..12, a flat roof at the layer 5 with a parapet.
    floor_fill(t, 1, 4, 8, 12, 0, "minecraft:smooth_sandstone")
    walls(t, 1, 4, 8, 12, 1, 4, lambda x, y, z, corner: "minecraft:cut_sandstone" if corner
          else "minecraft:orange_terracotta" if y == 4 else "minecraft:smooth_sandstone")
    floor_fill(t, 1, 4, 8, 12, 5, "minecraft:smooth_sandstone")
    for x, z in ring(1, 4, 8, 12):
        t.set(x, 6, z, "minecraft:sandstone_wall")
    # The outside stair along the west wall (x 0), from the street side up to the roof.
    stair_run(t, 0, 1, 3, "south", 5, "minecraft:sandstone_stairs")
    for z in range(8, 13):
        t.set(0, 5, z, "minecraft:smooth_sandstone")
    # The stair stands on a solid base: no dark place under it.
    for k in range(1, 10):
        for y in range(1, min(k, 4) + 1):
            t.set(0, y, 3 + k, "minecraft:smooth_sandstone")
    t.set(1, 6, 8, "minecraft:air")
    # The hives on the roof: 2 rows on posts, high over the parapet, with pots of flowers between them.
    for x in (2, 4, 6):
        for z in (6, 10):
            t.set(x, 6, z, "minecraft:acacia_fence")
            hive(t, x, 7, z, "north")
    for x in (3, 5, 7):
        for z in (6, 10):
            t.set(x, 6, z, potted("orange_tulip") if x == 5 else potted("blue_orchid"))
    # The front: a door, windows, an orange awning, pots of flowers.
    wood_door(t, 4, 1, 4, "north", "acacia")
    for x in (2, 6):
        window(t, x, 2, 4, "north")
    for x in range(2, 8):
        t.set(x, 3, 3, "minecraft:orange_wool" if x % 2 else "minecraft:white_wool")
    t.set(3, 2, 3, *HANGING_LANTERN)
    t.set(5, 2, 3, *HANGING_LANTERN)
    for x in (1, 2, 6, 7):
        t.set(x, 1, 1, potted("dandelion") if x % 2 else potted("cornflower"))
    for z in (7, 10):
        window(t, 8, 2, z, "east")
    # Inside: 2 beds, barrels of honey, a composter, a crafting table, a table with candles.
    bed_at(t, 2, 1, 10, HOME_BED_COLOR, "south")
    bed_at(t, 7, 1, 10, HOME_BED_COLOR, "south")
    t.set(2, 1, 5, *BARREL)
    t.set(2, 1, 6, *BARREL)
    t.set(7, 1, 5, "minecraft:composter", {"level": "0"})
    t.set(7, 1, 6, "minecraft:crafting_table")
    cloth_table(t, 5, 1, 8, "acacia", "minecraft:yellow_carpet")
    t.set(4, 4, 7, *HANGING_LANTERN)
    t.set(4, 4, 10, *HANGING_LANTERN)
    job_sign_on(t, 7, 1, 0, *BEEKEEPER)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "apiary_cottage": CataloguePiece("beekeeper", apiary_cottage, {"jobs": 1}),
    "apiary_bee_wall": CataloguePiece("beekeeper", apiary_bee_wall, {"jobs": 2}, ("valeholm",), "valeholm"),
    "apiary_roof": CataloguePiece("beekeeper", apiary_roof, {"jobs": 2}, ("sunreach",), "sunreach"),
})
CATALOGUE_REPLACES.add("job_beekeeper")


# The granaries (the village building "storehouse"): a raised floor and a door in the gable with a hoist beam, a chain
# and a load on it. Inside: barrels, hay bales and sacks. A granary has the storehouse sign and no bed.
STOREHOUSE = "storehouse"


def hoist(t, x, y, z, out="north", load=("minecraft:hay_block", LOG_Y), drop=2, beam=DARK_STRIPPED):
    """A hoist: a beam out of the wall at (x, y, z) in the direction out, a chain down from its end and the load under
    the chain."""
    dx, dz = SIDES[out]
    axis = "z" if dz else "x"
    t.set(x, y, z, beam, {"axis": axis})
    t.set(x + dx, y, z + dz, beam, {"axis": axis})
    for k in range(1, drop + 1):
        t.set(x + dx, y - k, z + dz, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(x + dx, y - drop - 1, z + dz, *load)


def granary_staddle():
    """Granary A, the staddle granary (9 x 9, base): a store of oak boards in a dark oak frame on staddle stones (stone
    posts), with its floor 1 block above the ground and a steep roof of red tiles. Its gable faces the street, with
    the door on a landing and a hoist with a hay bale above it."""
    rng = random.Random(2001)
    t = open_ground(9, 13, 9)
    # The staddle stones: stone posts under the floor, the floor of spruce planks at the layer 2.
    floor_fill(t, 1, 2, 7, 8, 2, "minecraft:spruce_planks")
    for x in (1, 4, 7):
        for z in (2, 5, 8):
            t.set(x, 1, z, "minecraft:stone_brick_wall")
    # Walls x 1..7, z 3..8, from the layer 3 to the layer 6: oak boards in a dark oak frame.
    walls(t, 1, 3, 7, 8, 3, 6, lambda x, y, z, corner: (DARK_STRIPPED, LOG_Y) if corner or (z == 3 and x in (2, 6))
          else (DARK_STRIPPED, {"axis": "x" if z in (3, 8) else "z"}) if y == 6 else "minecraft:oak_planks")
    top = gable_roof(t, 0, 8, 2, 8, 6, TILE_ROOF, rise=1)
    for z in (3, 8):
        gable_wall(t, 0, 8, z, 6, 1, lambda p: ("minecraft:oak_planks", None) if p[0] != 4 else (DARK_STRIPPED, LOG_Y))
    # The step from the street to the landing (z 2), the door, the gable door and the hoist.
    t.set(4, 1, 1, "minecraft:spruce_stairs", stairs("south"))
    wood_door(t, 4, 3, 3, "north", "dark_oak")
    t.set(4, 5, 3, DARK_STRIPPED, {"axis": "x"})
    t.set(4, 7, 3, "minecraft:dark_oak_trapdoor", {"facing": "north", "half": "bottom", "open": "true",
                                                    "powered": "false", "waterlogged": "false"})
    hoist(t, 4, 9, 3, "north", drop=2)
    for z in (5, 7):
        window(t, 1, 4, z, "west")
        window(t, 7, 4, z, "east")
    t.set(2, 7, 2, *HANGING_LANTERN)
    t.set(6, 7, 2, *HANGING_LANTERN)
    # Inside: barrels of grain along the walls, hay bales and sacks at the back, a lantern under the ridge.
    for x, z in ((2, 4), (2, 6), (6, 4), (6, 6), (2, 7)):
        t.set(x, 3, z, *BARREL)
    for x, z in ((5, 7), (6, 7)):
        t.set(x, 3, z, "minecraft:hay_block", LOG_Y)
    t.set(6, 4, 7, "minecraft:hay_block", LOG_Y)
    t.set(3, top - 2, 5, *HANGING_LANTERN)
    building_sign(t, 7, 1, 0, STOREHOUSE)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def granary_stabbur():
    """Granary B, the stabbur (Valeholm, 9 x 17): a store on spruce stilts. The upper storey of boards juts out 1 block
    on all the sides over the lower storey of logs. The roof of turf has crossed horns, and a stair goes up from the
    street to the door, under a hoist with a hay bale. Hay and firewood are at the back."""
    rng = random.Random(2002)
    t = open_ground(9, 15, 17)
    for z in range(0, 4):
        t.set(4, 0, z, "minecraft:dirt_path")
    # The stilts and the floor at the layer 3 (x 1..7, z 4..12).
    for x in (1, 4, 7):
        for z in (4, 8, 12):
            log_post(t, x, z, 1, 2, SPRUCE_LOG)
            t.set(x, 0, z, "minecraft:cobblestone")
    floor_fill(t, 1, 4, 7, 12, 3, "minecraft:spruce_planks")
    stair_run(t, 4, 1, 1, "south", 3, "minecraft:spruce_stairs")
    # The lower storey: walls x 2..6, z 5..11 of horizontal logs (layers 4 and 5), the door to the street.
    walls(t, 2, 5, 6, 11, 4, 5, lambda x, y, z, corner: (SPRUCE_LOG, LOG_Y) if corner
          else (STRIPPED, {"axis": "x" if z in (5, 11) else "z"}))
    wood_door(t, 4, 4, 5, "north")
    # The upper storey juts out: a floor at the layer 6 over x 1..7, z 4..12, board walls at the layers 7 and 8.
    floor_fill(t, 1, 4, 7, 12, 6, "minecraft:spruce_planks")
    walls(t, 1, 4, 7, 12, 7, 8, lambda x, y, z, corner: (SPRUCE_LOG, LOG_Y) if corner
          else "minecraft:spruce_planks" if y == 7 else (STRIPPED, {"axis": "x" if z in (4, 12) else "z"}))
    for x in (2, 6):
        t.set(x, 7, 4, "minecraft:spruce_trapdoor", {"facing": "north", "half": "bottom", "open": "true",
                                                     "powered": "false", "waterlogged": "false"})
    top = turf_roof(t, rng, 0, 8, 3, 13, 8)
    for z in (4, 12):
        gable_wall(t, 0, 8, z, 8, 1, lambda p: ("minecraft:spruce_planks", None) if p[0] != 4 else (SPRUCE_LOG, LOG_Y))
    # The hoist out of the front gable, over the stair, with a hay bale on its chain.
    hoist(t, 4, 9, 4, "north", drop=1)
    for z in (3, 13):
        t.set(3, top, z, "minecraft:spruce_stairs", stairs("west"))
        t.set(5, top, z, "minecraft:spruce_stairs", stairs("east"))
    # Inside: barrels of grain and hay in the lower storey, lanterns in the 2 storeys and under the floor.
    for x, z in ((3, 6), (5, 6), (3, 8), (5, 10), (3, 10)):
        t.set(x, 4, z, *BARREL)
    t.set(5, 4, 8, "minecraft:hay_block", LOG_Y)
    t.set(5, 5, 8, *HANGING_LANTERN)
    t.set(4, top - 1, 8, *HANGING_LANTERN)
    for x, z in ((2, 6), (6, 6), (2, 10), (6, 10)):
        t.set(x, 2, z, *HANGING_LANTERN)
    # The back: a stack of hay and firewood.
    for x in range(1, 4):
        for y in (1, 2):
            t.set(x, y, 15, "minecraft:hay_block", LOG_Y)
    t.set(2, 3, 15, "minecraft:hay_block", LOG_Y)
    firewood(t, 5, 14, 7, 15, 1, 2)
    building_sign(t, 7, 1, 0, STOREHOUSE)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def granary_warehouse():
    """Granary C, the warehouse (Sunreach, 9 x 13): a tall store of plain terracotta with corners of smooth sandstone
    and a flat roof. A loading door opens over the street door, with a hoist beam, a chain and a sack. Jars and sacks
    wait in the front yard."""
    rng = random.Random(2003)
    t = open_ground(9, 11, 13)
    floor_fill(t, 0, 1, 8, 2, 0, "minecraft:smooth_sandstone")
    # The store: walls x 0..8, z 3..12, layers 1..6, a flat roof at the layer 7 with a parapet.
    floor_fill(t, 0, 3, 8, 12, 0, "minecraft:smooth_sandstone")
    walls(t, 0, 3, 8, 12, 1, 6, lambda x, y, z, corner: "minecraft:smooth_sandstone" if corner or y == 6
          else "minecraft:terracotta")
    floor_fill(t, 0, 3, 8, 12, 7, "minecraft:smooth_sandstone")
    for x, z in ring(0, 3, 8, 12):
        t.set(x, 8, z, "minecraft:sandstone_wall")
    for x in (1, 3, 5, 7):
        t.set(x, 6, 2, "minecraft:stripped_acacia_log", {"axis": "z"})
    # The street door, the loading door over it and the hoist with a sack.
    wood_door(t, 4, 1, 3, "north", "acacia")
    t.set(4, 3, 3, "minecraft:smooth_sandstone")
    for y in (4, 5):
        t.set(4, y, 3, "minecraft:air")
    t.set(4, 3, 4, "minecraft:smooth_sandstone_slab", {"type": "top", "waterlogged": "false"})
    hoist(t, 4, 6, 3, "north", load=("minecraft:white_wool", None), drop=1, beam="minecraft:stripped_acacia_log")
    for z in (6, 9):
        window(t, 0, 2, z, "west")
        window(t, 8, 2, z, "east")
    for x in (2, 6):
        window(t, x, 2, 3, "north")
    # The yard: jars (decorated pots) and sacks.
    for x in (0, 1, 7, 8):
        t.set(x, 1, 1, "minecraft:decorated_pot", {"facing": "north", "cracked": "false", "waterlogged": "false"})
    t.set(1, 1, 2, "minecraft:white_wool")
    t.set(7, 1, 2, *BARREL)
    # Inside: rows of barrels, hay and sacks, lanterns.
    for x in (1, 7):
        for z in (5, 7, 9, 11):
            t.set(x, 1, z, *BARREL)
    for x in (3, 5):
        t.set(x, 1, 11, "minecraft:hay_block", LOG_Y)
    t.set(4, 1, 11, "minecraft:white_wool")
    for z in (6, 10):
        t.set(4, 6, z, *HANGING_LANTERN)
    t.set(4, 4, 4, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    # Depth and materials: piers of smooth sandstone and a course of cut sandstone, a blue band under the cornice,
    # corbels between the beam ends, buttresses at the front corners, merlons on the parapet, awnings over the
    # windows.
    dress_walls(t, 0, 3, 8, 12, 1, 5, "minecraft:terracotta", "minecraft:smooth_sandstone",
                piers=((0, 8), (8, 8), (4, 12)), base="minecraft:cut_sandstone", band="minecraft:light_blue_terracotta",
                band_y=5)
    for x in (0, 2, 6, 8):
        t.set(x, 6, 2, "minecraft:smooth_sandstone_stairs", stairs("south", "top"))
    for x in (0, 8):
        sun_buttress(t, x, 2, 3, "minecraft:smooth_sandstone", "minecraft:smooth_sandstone_stairs", "south")
    merlons(t, 0, 3, 8, 12, 8, "minecraft:cut_sandstone", "minecraft:smooth_sandstone_slab")
    trapdoor_awning(t, (2, 6), 3, 2, "acacia", "north")
    building_sign(t, 6, 1, 0, STOREHOUSE)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "granary_staddle": CataloguePiece("granary", granary_staddle, {"houses": 1}, type="storehouse"),
    "granary_stabbur": CataloguePiece("granary", granary_stabbur, {"houses": 1}, ("valeholm",), "valeholm",
                                      type="storehouse"),
    "granary_warehouse": CataloguePiece("granary", granary_warehouse, {"houses": 1}, ("sunreach",), "sunreach",
                                        type="storehouse"),
})


# The barracks (the village building "barracks"): a drill yard at the street with training dummies (a hay bale on a
# post, with a carved pumpkin head), a target, a rack of weapons and the banner of the faction (the village heart
# gives it its color). The bunk room has 4 beds. A barracks has the barracks sign.
BARRACKS_SIGN = "barracks"
BUNK_COLOR = "blue"


def dummy(t, x, z, facing="north"):
    """A training dummy: a fence post, a hay bale (the body) and a carved pumpkin (the head) that looks to facing."""
    t.set(x, 1, z, "minecraft:spruce_fence")
    t.set(x, 2, z, "minecraft:hay_block", LOG_Y)
    t.set(x, 3, z, "minecraft:carved_pumpkin", {"facing": facing})


def weapon_rack(t, x0, x1, z, wood="spruce"):
    """A rack of weapons along x: fences with a rail of slabs, and iron bars (the spears) between them."""
    for x in range(x0, x1 + 1):
        t.set(x, 1, z, f"minecraft:{wood}_fence" if x in (x0, x1) else "minecraft:iron_bars")
        t.set(x, 2, z, f"minecraft:{wood}_slab", {"type": "bottom", "waterlogged": "false"})


def barracks_yard():
    """Barracks A, the guard house with a drill yard (9 x 9, base): 2 training dummies and a target in the yard at the
    street, a rack of weapons, and the banner of the faction on a tall pole. The guard house behind has a ground floor
    of stone bricks with arrow slits, a timber top with a battlement walk of slabs, and the bunk room with 4 beds."""
    rng = random.Random(2101)
    t = open_ground(9, 14, 9)
    floor_fill(t, 0, 1, 8, 3, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.5 else "minecraft:dirt_path")
    # The yard: 2 dummies on the west side, a target on hay on the east side, a rack and the banner pole.
    dummy(t, 1, 1)
    dummy(t, 0, 3)
    t.set(7, 1, 1, "minecraft:hay_block", LOG_Y)
    t.set(7, 2, 1, "minecraft:target", {"power": "0"})
    t.set(8, 1, 1, "minecraft:hay_block", LOG_Y)
    weapon_rack(t, 6, 8, 3)
    for y in range(1, 6):
        t.set(2, y, 1, "minecraft:spruce_fence")
    t.set(2, 6, 1, "minecraft:spruce_planks")
    t.set(3, 5, 1, WALL_BANNER, {"facing": "east"})
    for x in (1, 7):
        t.set(x, 3, 3, "minecraft:red_wall_banner", {"facing": "north"})
    # The guard house: walls x 0..8, z 4..8, stone bricks up to the layer 4 with arrow slits, a timber top.
    floor_fill(t, 0, 4, 8, 8, 0, "minecraft:stone_bricks")
    walls(t, 0, 4, 8, 8, 1, 4, lambda x, y, z, corner: "minecraft:chiseled_stone_bricks" if corner and y == 4
          else stone_mix(rng, 0.2))
    walls(t, 0, 4, 8, 8, 5, 6, lambda x, y, z, corner: (DARK_STRIPPED, LOG_Y) if corner or x in (2, 4, 6) or z == 6
          else "minecraft:spruce_planks")
    top = gable_roof(t, 0, 8, 3, 8, 6, ROOF_DARK, rise=1)
    for z in (4, 8):
        gable_wall(t, 0, 8, z, 6, 1, lambda p: ("minecraft:spruce_planks", None))
    wood_door(t, 4, 1, 4, "north")
    t.set(4, 3, 4, "minecraft:stone_bricks")
    for x in (2, 6):
        t.set(x, 2, 4, "minecraft:iron_bars")
    for z in (6,):
        t.set(0, 2, z, "minecraft:iron_bars")
        t.set(8, 2, z, "minecraft:iron_bars")
    for x in (1, 3, 5, 7):
        window(t, x, 5, 4, "north")
    # The bunk room on the ground floor: 4 beds along the back wall, a chest and a barrel of arms, lanterns.
    for x in (1, 3, 5, 7):
        bed_at(t, x, 1, 6, BUNK_COLOR, "south")
    t.set(1, 1, 5, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(7, 1, 5, *BARREL)
    t.set(4, top - 1, 6, *HANGING_LANTERN)
    building_sign(t, 6, 1, 0, BARRACKS_SIGN)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


def barracks_hall():
    """Barracks B, the warrior hall (Valeholm, 9 x 17): a drill yard with 3 training dummies, a row of targets on hay
    and racks of spears, inside a low palisade of logs. The banner of the faction hangs on a tall pole at the street.
    The long hall behind has walls of dark logs, round shields (wall banners) on its front and a steep gray roof with crossed
    horns. The bunk room has 4 beds."""
    rng = random.Random(2102)
    t = open_ground(9, 14, 17)
    floor_fill(t, 0, 1, 8, 8, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.6 else "minecraft:podzol")
    for z in range(0, 9):
        t.set(4, 0, z, "minecraft:dirt_path")
    # The palisade: logs on the 2 sides of the yard, 2 layers high, sharp tops of fences.
    for z in range(2, 9):
        for x in (0, 8):
            t.set(x, 1, z, SPRUCE_LOG, LOG_Y)
            t.set(x, 2, z, "minecraft:spruce_fence")
    # The dummies on the west side, the targets on the east side, the spear racks.
    for z in (2, 4, 6):
        dummy(t, 2, z)
    for z in (3, 5):
        t.set(7, 1, z, "minecraft:hay_block", LOG_Y)
        t.set(7, 2, z, "minecraft:target", {"power": "0"})
    for z in (7,):
        t.set(7, 1, z, "minecraft:iron_bars")
        t.set(7, 2, z, "minecraft:spruce_slab", {"type": "bottom", "waterlogged": "false"})
    # The banner pole at the street.
    for y in range(1, 8):
        t.set(1, y, 1, "minecraft:spruce_fence")
    t.set(1, 8, 1, "minecraft:spruce_planks")
    t.set(2, 7, 1, WALL_BANNER, {"facing": "east"})
    # The hall: walls x 1..7, z 9..16 of dark logs on a mossy plinth, a steep roof of tuff with crossed horns.
    floor_fill(t, 1, 9, 7, 16, 0, "minecraft:spruce_planks")
    walls(t, 1, 9, 7, 16, 1, 4, lambda x, y, z, corner: (DARK_STRIPPED, LOG_Y) if corner
          else rubble(rng, 0.4) if y == 1 else (DARK_STRIPPED, {"axis": "x" if z in (9, 16) else "z"}))
    top = gable_roof(t, 0, 8, 8, 16, 4, TUFF_ROOF, rise=2, hollow_ridge=True)
    solid_ridge(t, 4, top, 8, 16, TUFF_ROOF[2])
    for z in (9, 16):
        gable_wall(t, 0, 8, z, 4, 2, hollow_ridge=True, block=lambda p: ("minecraft:spruce_planks", None))
    for z in (8, 16):
        t.set(3, top, z, "minecraft:spruce_stairs", stairs("west"))
        t.set(5, top, z, "minecraft:spruce_stairs", stairs("east"))
    wood_door(t, 4, 1, 9, "north")
    t.set(4, 3, 9, DARK_STRIPPED, {"axis": "x"})
    for x in (2, 6):
        t.set(x, 2, 8, "minecraft:red_wall_banner", {"facing": "north"})
        t.set(x, 3, 8, "minecraft:air")
    for z in (12, 14):
        t.set(1, 2, z, "minecraft:iron_bars")
        t.set(7, 2, z, "minecraft:iron_bars")
    # The bunk room: 4 beds with their heads to the side walls, a chest and barrels of arms, lanterns. The middle
    # column (x 4) stays free under the ridge for the scaffolding of the builders.
    for z in (11, 13):
        bed_at(t, 3, 1, z, BUNK_COLOR, "west")
        bed_at(t, 5, 1, z, BUNK_COLOR, "east")
    t.set(2, 1, 15, "minecraft:chest", {"facing": "east", "type": "single", "waterlogged": "false"})
    t.set(6, 1, 15, *BARREL)
    t.set(6, 2, 15, *BARREL)
    t.set(3, 8, 12, *HANGING_LANTERN)
    t.set(5, 8, 14, *HANGING_LANTERN)
    for x, y, z in ((1, 5, 8), (7, 5, 8), (8, 3, 9), (0, 3, 9)):
        t.set(x, y, z, *HANGING_LANTERN)
    building_sign(t, 6, 1, 0, BARRACKS_SIGN)
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")
    return t


CATALOGUE.update({
    "barracks_yard": CataloguePiece("barracks", barracks_yard, {"houses": 1}, type="barracks"),
    "barracks_hall": CataloguePiece("barracks", barracks_hall, {"houses": 1}, ("valeholm",), "valeholm",
                                    type="barracks"),
})


# The fishing ports of the maritime villages: a fishing hut, a fish market and a smokehouse for each culture, 9 x 9. In
# the pool of the houses, each one takes the place of the piece with the same use of MARITIME (see CataloguePiece). The
# nets dry on tall frames outside, next to the street. The hut has the job sign of the fisher.
FISH_MARKET_SIGN = "market"
DARK_BOARD_ROOF = ("minecraft:dark_oak_stairs", "minecraft:dark_oak_slab", "minecraft:dark_oak_planks")


def street_door(t):
    """The connector of a building of the port, in the middle of the street row."""
    t.jigsaw(4, 1, 0, "north_up", HOUSE_FRONT, "minecraft:empty", "minecraft:empty", "minecraft:air")


def hut_inside(t):
    """The room of a fishing hut (x 2..6, z 5..7): 2 beds with their heads to the back wall, a smoker between them and
    a barrel of fish."""
    bed_at(t, 2, 1, 6, "cyan", "south")
    bed_at(t, 6, 1, 6, "cyan", "south")
    t.set(4, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "false"})
    t.set(2, 1, 5, *BARREL)


def fish_stalls(t, wood, cloth):
    """The stalls of a fish market: on each side, a counter with the catch (dried kelp and a cloth) along the aisle, and
    a tank of water, a barrel and a smoker at the back."""
    for x in (2, 6):
        for z in (3, 4, 5):
            t.set(x, 1, z, f"minecraft:{wood}_slab", {"type": "top", "waterlogged": "false"})
        t.set(x, 2, 3, f"minecraft:{cloth}_carpet")
        t.set(x, 2, 4, "minecraft:dried_kelp_block")
        t.set(x, 2, 5, f"minecraft:{cloth}_carpet")
        t.set(x, 1, 7, *BARREL)
    for x in (1, 7):
        t.set(x, 1, 6, "minecraft:water_cauldron", {"level": "3"})
    t.set(4, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "false"})


def smoke_room(t, y_rack):
    """The room of a smokehouse (x 2..6, z 5..7): 3 smokers at the back wall, racks of fish on chains over them, and 2
    barrels in the front corners."""
    for x in (2, 4, 6):
        t.set(x, 1, 7, "minecraft:smoker", {"facing": "north", "lit": "true" if x == 4 else "false"})
        t.set(x, y_rack, 7, "minecraft:dried_kelp_block")
        t.set(x, y_rack + 1, 7, "minecraft:iron_chain", {"axis": "y", "waterlogged": "false"})
    for x in (2, 6):
        t.set(x, 1, 5, *BARREL)


def fishing_hut_ashmark():
    """The fishing hut of Ashmark: a timber frame house with white daub on a plinth of rubble, with a slate roof along the
    street. A net dries on a frame on the west side of a yard of stone, and a rack of fish stands on the east side."""
    rng = random.Random(2201)
    t = open_ground(9, 10, 9)
    floor_fill(t, 0, 0, 8, 3, 0, lambda p: rubble(rng, 0.4))
    path_to_door(t, 4, 4, "minecraft:stone_bricks")
    floor_fill(t, 1, 4, 7, 8, 0, "minecraft:spruce_planks")
    frame_wall(t, 1, 7, 4, 8, 1, 4, (3, 5, 6), beam_y=4)
    for x, z in ring(1, 4, 7, 8):
        t.set(x, 1, z, rubble(rng, 0.4))
    top = gable_roof(t, 3, 8, 0, 8, 4, SLATE_ROOF, rise=1, along="x")
    for x in (1, 7):
        gable_wall(t, 3, 8, x, 4, 1, lambda p: (DAUB, None), along="x")
    wood_door(t, 4, 1, 4, "north", "dark_oak")
    t.set(4, 3, 4, DARK_LOG, {"axis": "x"})
    for x in (2, 6):
        window(t, x, 2, 4, "north")
    for x, out in ((1, "west"), (7, "east")):
        window(t, x, 2, 6, out)
    hut_inside(t)
    t.set(4, top - 1, 6, *HANGING_LANTERN)
    net_poles(t, [(0, 2), (3, 2)], 3, 4, "dark_oak")
    fish_rack(t, 5, 8, 2, 1, "dark_oak")
    t.set(8, 1, 3, *BARREL)
    t.set(8, 2, 3, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    job_sign_on(t, 1, 1, 0, *FISHER)
    street_door(t)
    return t


def fishing_hut_valeholm():
    """The fishing hut of Valeholm: a cabin of dark logs under a steep roof of rough stone, with its gable and crossed
    horns to the street. Nets dry on 2 tall frames at the street, one on each side of the door."""
    rng = random.Random(2202)
    t = open_ground(9, 14, 9)
    floor_fill(t, 0, 0, 8, 3, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.5 else "minecraft:podzol")
    path_to_door(t, 4, 4)
    floor_fill(t, 1, 4, 7, 8, 0, "minecraft:spruce_planks")
    walls(t, 1, 4, 7, 8, 1, 4, lambda x, y, z, corner: (SPRUCE_LOG, LOG_Y) if corner
          else rubble(rng, 0.5) if y == 1 else (DARK_STRIPPED, {"axis": "x" if z in (4, 8) else "z"}))
    top = gable_roof(t, 0, 8, 3, 8, 4, DEEPSLATE_ROOF, rise=2, hollow_ridge=True)
    solid_ridge(t, 4, top, 3, 8, DEEPSLATE_ROOF[2])
    for z in (4, 8):
        gable_wall(t, 0, 8, z, 4, 2, hollow_ridge=True, block=lambda p: ("minecraft:spruce_planks", None))
    t.set(3, top, 3, "minecraft:spruce_stairs", stairs("west"))
    t.set(5, top, 3, "minecraft:spruce_stairs", stairs("east"))
    wood_door(t, 4, 1, 4, "north")
    t.set(4, 3, 4, DARK_STRIPPED, {"axis": "x"})
    t.set(4, 7, 4, "minecraft:glass_pane")
    for x, out in ((1, "west"), (7, "east")):
        window(t, x, 2, 6, out)
    hut_inside(t)
    t.set(4, top - 2, 6, *HANGING_LANTERN)
    net_poles(t, [(0, 1), (2, 1)], 3, 5)
    net_poles(t, [(6, 1), (8, 1)], 3, 5)
    for x in (2, 6):
        t.set(x, 3, 3, *wall_torch("north"))
    t.set(8, 1, 3, *BARREL)
    job_sign_on(t, 7, 1, 0, *FISHER)
    street_door(t)
    return t


def fishing_hut_sunreach():
    """The fishing hut of Sunreach: a white house with blue bands and a flat roof with a parapet. A small boat lies on the
    sand of the yard on the east side, and a net dries on a frame on the west side."""
    rng = random.Random(2203)
    t = open_ground(9, 9, 9)
    floor_fill(t, 0, 0, 8, 3, 0,
               lambda p: "minecraft:smooth_sandstone" if rng.random() < 0.3 else "minecraft:sandstone")
    path_to_door(t, 4, 4, "minecraft:cut_sandstone")
    floor_fill(t, 1, 4, 7, 8, 0, "minecraft:birch_planks")
    walls(t, 1, 4, 7, 8, 1, 4, lambda x, y, z, corner: "minecraft:light_blue_concrete" if y in (1, 4) and not corner
          else "minecraft:white_concrete")
    floor_fill(t, 1, 4, 7, 8, 5, "minecraft:white_concrete")
    for x, z in ring(1, 4, 7, 8):
        t.set(x, 6, z, "minecraft:diorite_wall")
    wood_door(t, 4, 1, 4, "north", "birch")
    for x in (2, 6):
        window(t, x, 2, 4, "north")
    for x, out in ((1, "west"), (7, "east")):
        window(t, x, 2, 6, out)
    for x in (3, 5):
        t.set(x, 3, 3, *wall_torch("north"))
    hut_inside(t)
    t.set(4, 4, 6, *HANGING_LANTERN)
    net_poles(t, [(0, 2), (3, 2)], 3, 4, "birch")
    boat(t, 6, 0, 4, 1, "birch")
    t.set(0, 1, 3, *BARREL)
    job_sign_on(t, 1, 1, 0, *FISHER)
    street_door(t)
    return t


def fish_market_ashmark():
    """The fish market of Ashmark: a hall on dark oak posts with stone plinths, open on 3 sides, under a slate hip
    roof."""
    rng = random.Random(2204)
    t = open_ground(9, 10, 9)
    floor_fill(t, 0, 0, 8, 8, 0, lambda p: stone_mix(rng, 0.3))
    for x in (1, 7):
        for z in (2, 8):
            hall_post(t, x, z, 4)
        log_beam(t, x, 3, x, 7, 4, DARK_LOG)
    log_beam(t, 2, 2, 6, 2, 4, DARK_LOG)
    walls_back(t, lambda x, y: rubble(rng, 0.4) if y == 1 else DAUB, (DARK_LOG, {"axis": "x"}))
    hip_roof(t, 0, 8, 1, 8, 5, SLATE_ROOF)
    fish_stalls(t, "dark_oak", "light_gray")
    for z in (3, 6):
        t.set(4, 5, z, "minecraft:air")
    log_beam(t, 2, 5, 6, 5, 4, DARK_LOG)
    t.set(4, 3, 5, *HANGING_LANTERN)
    for x in (3, 5):
        t.set(x, 3, 2, *HANGING_LANTERN)
    building_sign(t, 7, 1, 0, FISH_MARKET_SIGN)
    street_door(t)
    return t


def walls_back(t, block, beam):
    """The back wall of a hall (z 8, x 2..6): block(x, y) on the layers 1 to 3, and a beam at the layer 4."""
    for x in range(2, 7):
        for y in range(1, 4):
            put(t, x, y, 8, block(x, y))
        put(t, x, 4, 8, beam)


def fish_market_valeholm():
    """The fish market of Valeholm: an open hall of logs under a steep dark roof with its gable to the street. A net
    hangs high in the gable."""
    rng = random.Random(2205)
    t = open_ground(9, 15, 9)
    floor_fill(t, 0, 0, 8, 8, 0, lambda p: "minecraft:spruce_planks" if 1 <= p[0] <= 7 and p[1] > 1
               else "minecraft:coarse_dirt" if rng.random() < 0.6 else "minecraft:podzol")
    for x in (1, 7):
        for z in (2, 8):
            log_post(t, x, z, 1, 4, SPRUCE_LOG)
        log_beam(t, x, 3, x, 7, 4, DARK_STRIPPED)
    log_beam(t, 2, 2, 6, 2, 4, DARK_STRIPPED)
    log_beam(t, 2, 5, 6, 5, 4, DARK_STRIPPED)
    walls_back(t, lambda x, y: (DARK_STRIPPED, {"axis": "x"}), (DARK_STRIPPED, {"axis": "x"}))
    top = gable_roof(t, 0, 8, 1, 8, 4, DARK_BOARD_ROOF, rise=2, hollow_ridge=True)
    solid_ridge(t, 4, top, 1, 8, DARK_BOARD_ROOF[2])
    gable_wall(t, 0, 8, 8, 4, 2, hollow_ridge=True, block=lambda p: ("minecraft:spruce_planks", None))
    for x in (3, 5):
        t.set(x, top, 1, "minecraft:dark_oak_stairs", stairs("west" if x == 3 else "east"))
    for x in range(3, 6):
        for y in (5, 6):
            t.set(x, y, 2, "minecraft:cobweb")
    fish_stalls(t, "spruce", "gray")
    t.set(4, 3, 5, *HANGING_LANTERN)
    for x in (3, 5):
        t.set(x, 3, 2, *HANGING_LANTERN)
    building_sign(t, 7, 1, 0, FISH_MARKET_SIGN)
    street_door(t)
    return t


def fish_market_sunreach():
    """The fish market of Sunreach: an arcade of sandstone with a flat roof and merlons, and an awning of blue and white
    cloth along the street."""
    t = open_ground(9, 9, 9)
    floor_fill(t, 0, 0, 8, 8, 0, lambda p: "minecraft:cut_sandstone" if (p[0] + p[1]) % 2 else
               "minecraft:smooth_sandstone")
    for x in (1, 7):
        for z in (2, 8):
            for y in range(1, 5):
                t.set(x, y, z, "minecraft:cut_sandstone" if y in (1, 4) else "minecraft:smooth_sandstone")
        for z in range(3, 8):
            t.set(x, 4, z, "minecraft:cut_sandstone")
        t.set(x, 3, 3, "minecraft:smooth_sandstone_stairs", stairs("north", "top"))
        t.set(x, 3, 7, "minecraft:smooth_sandstone_stairs", stairs("south", "top"))
    for x in range(2, 7):
        t.set(x, 4, 2, "minecraft:cut_sandstone")
    t.set(2, 3, 2, "minecraft:smooth_sandstone_stairs", stairs("west", "top"))
    t.set(6, 3, 2, "minecraft:smooth_sandstone_stairs", stairs("east", "top"))
    walls_back(t, lambda x, y: "minecraft:light_blue_concrete" if y == 2 else "minecraft:white_concrete",
               "minecraft:cut_sandstone")
    floor_fill(t, 1, 2, 7, 8, 5, "minecraft:smooth_sandstone")
    merlons(t, 1, 2, 7, 8, 6, "minecraft:cut_sandstone")
    for x in range(1, 8):
        t.set(x, 4, 1, "minecraft:light_blue_wool" if x % 2 else "minecraft:white_wool")
    fish_stalls(t, "birch", "light_blue")
    t.set(4, 4, 5, *HANGING_LANTERN)
    for x in (3, 5):
        t.set(x, 3, 1, *HANGING_LANTERN)
    building_sign(t, 7, 1, 0, FISH_MARKET_SIGN)
    street_door(t)
    return t


def smokehouse_ashmark():
    """The smokehouse of Ashmark: a house of bricks with stone corners and a slate roof. A broad chimney goes up from the
    smokers at the back wall. A rack of fish stands in the yard."""
    rng = random.Random(2206)
    t = open_ground(9, 14, 9)
    floor_fill(t, 0, 0, 8, 3, 0, lambda p: rubble(rng, 0.4))
    path_to_door(t, 4, 4, "minecraft:stone_bricks")
    floor_fill(t, 1, 4, 7, 8, 0, "minecraft:stone_bricks")
    walls(t, 1, 4, 7, 8, 1, 4, lambda x, y, z, corner: stone_mix(rng, 0.3) if corner or y == 1 else brick(rng))
    gable_roof(t, 3, 8, 0, 8, 4, SLATE_ROOF, rise=1, along="x")
    for x in (1, 7):
        gable_wall(t, 3, 8, x, 4, 1, lambda p: (brick(rng), None), along="x")
    stack(t, 3, 8, 5, 8, 1, 9, lambda p: stone_mix(rng, 0.2) if p[1] < 5 else brick(rng))
    for x in (3, 5):
        t.set(x, 10, 8, "minecraft:stone_brick_wall")
    wood_door(t, 4, 1, 4, "north", "dark_oak")
    for x in (2, 6):
        t.set(x, 2, 4, "minecraft:iron_bars")
    smoke_room(t, 3)
    t.set(4, 5, 6, *HANGING_LANTERN)
    fish_rack(t, 0, 3, 2, 1, "dark_oak")
    firewood(t, 6, 3, 7, 3, 1, 2, "dark_oak")
    t.set(6, 3, 3, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
    building_sign(t, 7, 1, 0, STOREHOUSE)
    street_door(t)
    return t


def smokehouse_valeholm():
    """The smokehouse of Valeholm: a tall cabin of logs on a high plinth of rubble, with a steep hip roof. A chimney of
    rubble goes out of the back of the roof. A rack of fish stands on each side of the path."""
    rng = random.Random(2207)
    t = open_ground(9, 16, 9)
    floor_fill(t, 0, 0, 8, 3, 0, lambda p: "minecraft:coarse_dirt" if rng.random() < 0.5 else "minecraft:podzol")
    path_to_door(t, 4, 4)
    floor_fill(t, 1, 4, 7, 8, 0, "minecraft:cobblestone")
    walls(t, 1, 4, 7, 8, 1, 5, lambda x, y, z, corner: (SPRUCE_LOG, LOG_Y) if corner
          else rubble(rng, 0.5) if y <= 2 else (STRIPPED, {"axis": "x" if z in (4, 8) else "z"}))
    top = steep_hip_roof(t, 0, 8, 3, 8, 5, DEEPSLATE_ROOF) - 1
    # The top ring goes 1 layer down onto the ring below it: thus the roof has no hole under it.
    for x, z in ring(2, 5, 6, 6):
        t.blocks[(x, top, z)] = t.blocks[(x, top + 1, z)]
        t.set(x, top + 1, z, *AIR)
    stack(t, 4, 7, 4, 7, top - 1, top + 1, lambda p: rubble(rng, 0.3))
    wood_door(t, 4, 1, 4, "north")
    t.set(4, 3, 4, STRIPPED, {"axis": "x"})
    for x in (2, 6):
        t.set(x, 3, 4, "minecraft:iron_bars")
    smoke_room(t, 4)
    for x in (3, 5):
        t.set(x, 3, 5, *wall_torch("south"))
        t.set(x, 3, 3, *wall_torch("north"))
    fish_rack(t, 0, 2, 2)
    fish_rack(t, 6, 8, 2)
    building_sign(t, 7, 1, 0, STOREHOUSE)
    street_door(t)
    return t


def smokehouse_sunreach():
    """The smokehouse of Sunreach: a white room with a blue band, a dome of terracotta on its flat roof and the smoke at
    the top of the dome. A rack of fish stands in the yard of sandstone."""
    rng = random.Random(2208)
    t = open_ground(9, 13, 9)
    floor_fill(t, 0, 0, 8, 3, 0,
               lambda p: "minecraft:smooth_sandstone" if rng.random() < 0.3 else "minecraft:sandstone")
    path_to_door(t, 4, 4, "minecraft:cut_sandstone")
    floor_fill(t, 1, 4, 7, 8, 0, "minecraft:cut_sandstone")
    walls(t, 1, 4, 7, 8, 1, 5, lambda x, y, z, corner: "minecraft:cut_sandstone" if corner or y == 1
          else "minecraft:light_blue_concrete" if y == 5 else "minecraft:white_concrete")
    floor_fill(t, 2, 5, 6, 7, 5, "minecraft:smooth_sandstone")
    floor_fill(t, 3, 5, 5, 7, 6, "minecraft:smooth_sandstone")
    floor_fill(t, 3, 5, 5, 7, 7, "minecraft:smooth_sandstone")
    top = dome(t, disc(4, 6, 2.3), 6, "minecraft:orange_terracotta", rises=(2,), cap="minecraft:cut_sandstone")
    t.set(4, top + 1, 6, *LIT_CAMPFIRE)
    wood_door(t, 4, 1, 4, "north", "birch")
    for x in (2, 6):
        t.set(x, 3, 4, "minecraft:iron_bars")
    smoke_room(t, 3)
    t.set(4, 4, 6, *HANGING_LANTERN)
    for x in (3, 5):
        t.set(x, 3, 3, *wall_torch("north"))
    fish_rack(t, 5, 8, 2, 1, "birch")
    t.set(0, 1, 3, *BARREL)
    t.set(0, 2, 3, *BARREL)
    t.set(1, 1, 3, *BARREL)
    building_sign(t, 1, 1, 0, STOREHOUSE)
    street_door(t)
    return t


# The buildings of the fishing ports, by the piece of MARITIME that they replace. The weights are the weights of
# MARITIME_HOUSES.
for _piece, _weight, _type, _builds in (
        ("house_fishing_hut", 3, None, (fishing_hut_ashmark, fishing_hut_valeholm, fishing_hut_sunreach)),
        ("house_fish_market", 1, None, (fish_market_ashmark, fish_market_valeholm, fish_market_sunreach)),
        ("house_smokehouse", 1, "storehouse", (smokehouse_ashmark, smokehouse_valeholm, smokehouse_sunreach))):
    for _culture, _build in zip(("ashmark", "valeholm", "sunreach"), _builds):
        CATALOGUE[_build.__name__] = CataloguePiece("fishing_port", _build, {"houses": _weight}, ("maritime",),
                                                    _culture, _type, _culture, f"village/maritime/{_piece}")


def write_village_piece(item):
    """Writes a piece of a variant: item is the index of the variant in all_variants() + [CAVE] and the name of the
    piece. Returns the path of the file, or None for the piece of an imported building."""
    index, name = item
    v = (all_variants() + [CAVE])[index]
    build = v.pieces[name]
    path = os.path.join(DATA, "structure", *v.path("").split("/"), *(name + ".nbt").split("/"))
    os.makedirs(os.path.dirname(path), exist_ok=True)
    raw = build() if name in STEP_NAMES else wall_beds(build())
    t = framed(v.apply(cave_lit(raw, name) if v.cave else raw), v.culture, blades=not v.cave,
               others=() if v.cave else step_family(v, name))
    check_bed_heads(t, v.path(name))
    check_sign_space(t, v.path(name))
    check_bed_walls(t, v.path(name))
    if path in imported_files():
        return None
    t.write(path)
    return path


def main():
    imported = imported_files()
    storeys.add_tiers()
    cellars.add_cellars()
    check_home_steps()
    check_cliff_houses()
    check_stone_pieces()
    for index, v in enumerate(all_variants() + [CAVE]):
        for path in in_parallel(write_village_piece, [(index, name) for name in v.pieces]):
            if path is not None:
                print("wrote", os.path.normpath(path))
        for name, data in pools(v).items():
            write_json(os.path.join(WORLDGEN, "template_pool", *v.path(name).split("/")) + ".json", data)
        for name, data in processor_lists(v).items():
            write_json(os.path.join(WORLDGEN, "processor_list", *v.path(name).split("/")) + ".json", data)
    write_json(os.path.join(WORLDGEN, "structure", "village.json"), structure())
    write_catalogue()
    for path, meta in {**building_files(), **catalogue_files()}.items():
        if path not in imported:
            write_json(path, meta)
    check_traps()
    write_json(os.path.join(PALETTES, "village.json"), palette_file())
    write_json(os.path.join(DATA, "tags", "worldgen", "biome", "has_village.json"),
               {"values": [biome for v in VARIANTS for biome in v.biomes]})
    os.makedirs(TEST_OUT, exist_ok=True)
    for name, build in TEST_PIECES.items():
        path = os.path.join(TEST_OUT, *(name + ".nbt").split("/"))
        os.makedirs(os.path.dirname(path), exist_ok=True)
        connect(build()).write(path)
        print("wrote", os.path.normpath(path))
    for name, meta in TEST_BUILDING_FILES.items():
        write_json(os.path.join(TEST_BUILDINGS, name + ".json"), meta)


# The homes and the trade houses import this module by its name: a run as a script gives them the same module.
sys.modules.setdefault("village", sys.modules[__name__])
import banks  # noqa: E402,F401
import capitals  # noqa: E402,F401
import cathedrals  # noqa: E402,F401
import chapels  # noqa: E402,F401
import homes  # noqa: E402,F401
import inns  # noqa: E402,F401
import landmarks  # noqa: E402,F401
import cellars  # noqa: E402
import stores  # noqa: E402,F401
import watermills  # noqa: E402,F401
import storeys  # noqa: E402
import trades  # noqa: E402,F401

if __name__ == "__main__":
    main()
