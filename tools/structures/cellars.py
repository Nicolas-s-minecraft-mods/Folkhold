"""The cellars of the homes of the catalogue: a home of the highest tier with a room under its ground floor.

A village with too few plots for its level uses these pieces (see TallerHomes in the world mod). The piece has the
blocks of the home at the same positions, HEIGHT layers higher in the file. The room is under the house body of the
ground floor:

- The layer 0 is the floor. The walls stand on the edge of the house body. The ground floor of the home is the ceiling.
- A stair goes down from the ground floor. The room has HOME_BEDS beds, a light and barrels against the walls: more
  barrels in a larger room.
- The template has no block out of the walls below the ground: the terrain stays there.

The stair and the beds go to the first positions where a walk from the street reaches each work block and each bed, with
no trap. A home with no such positions gets no cellar.
"""
import dataclasses

import storeys as s
import village as v

# The layers that a cellar adds below the home: the floor and 3 layers of air.
HEIGHT = 4
# The blocks of the walls, the floor and the stair: the stone of the culture, else COBBLE.
COBBLE = ("minecraft:cobblestone", "minecraft:stone_bricks", "minecraft:cobblestone_stairs")
STONES = {"sunreach": ("minecraft:sandstone", "minecraft:cut_sandstone", "minecraft:sandstone_stairs")}
# The number of floor cells of the room for each barrel.
CELLS_PER_BARREL = 10
SUFFIX = "_cellar"
# The boxes of the walls of the cellars of the homes with round or thick walls, or with 2 rooms: x0, z0, x1, z1.
BOXES = {
    "hut_turf": (0, 1, 6, 7),
    "hut_wattle": (1, 1, 7, 7),
    "hut_dome": (0, 1, 6, 7),
    "farmhouse_byre": (1, 2, 7, 8),
}
# The pool of the pieces with a cellar: the village plan does not place them.
POOL = "homes_cellar"


def ground_body(piece, t):
    """The house body of the ground floor of a home: the largest box of walls that stands on the ground."""
    name = piece.first or next(name for name, other in v.CATALOGUE.items() if other is piece)
    first = v.CATALOGUE[name].build()
    if name in BOXES:
        boxes = [BOXES[name]]
    elif name in s.LOFTS:
        boxes = [s.LOFTS[name][:4]]
    elif name in s.BODIES:
        boxes = [s.BODIES[name][:4]]
    else:
        boxes = [body[:4] for body in first.bodies if body[4] <= 1]
    boxes = [box for box in boxes if box[2] - box[0] >= 4 and box[3] - box[1] >= 4]
    if not boxes:
        raise ValueError("no house body on the ground")
    x0, z0, x1, z1 = max(boxes, key=lambda box: (box[2] - box[0]) * (box[3] - box[1]))
    return s.Body(x0, z0, x1, z1, 0, HEIGHT, True)


def dig(t, body, stones):
    """The template with an empty room under its house body, with the walls and the floor of the stones."""
    wall, floor, _ = stones
    sx, sy, sz = t.size
    out = type(t)(sx, sy + HEIGHT, sz)
    out.blocks = {(x, y + HEIGHT, z): entry for (x, y, z), entry in t.blocks.items()}
    out.fixed = {(x, y + HEIGHT, z) for x, y, z in t.fixed}
    for x, z in body.ring():
        for y in range(HEIGHT):
            out.set(x, y, z, wall)
    # The water of the yard has a block below it.
    for (x, y, z), entry in t.blocks.items():
        if y == 0 and entry[0][0] == "minecraft:water" and (x, HEIGHT - 1, z) not in out.blocks:
            out.set(x, HEIGHT - 1, z, wall)
    for x, z in body.cells():
        out.set(x, 0, z, floor)
        for y in range(1, HEIGHT):
            out.set(x, y, z, s.AIR)
        if not v.full_block(out, (x, HEIGHT, z)) or "water" in s.name_at(out, x, HEIGHT, z):
            raise ValueError(f"the ground floor has no full block at {x} {z}")
    return out


def under(home, lower):
    """The template of a home with the cellar of another template: the blocks below the ground floor and the hole of the
    stair in the ground floor."""
    sx, sy, sz = home.size
    out = type(home)(sx, sy + HEIGHT, sz)
    out.blocks = {(x, y + HEIGHT, z): entry for (x, y, z), entry in home.blocks.items()}
    out.fixed = {(x, y + HEIGHT, z) for x, y, z in home.fixed} | {pos for pos in lower.fixed if pos[1] < HEIGHT}
    out.blocks.update({pos: entry for pos, entry in lower.blocks.items()
                       if pos[1] < HEIGHT or pos[1] == HEIGHT and entry[0][0] == s.AIR})
    return out


def add_barrels(t, body, taken, holds):
    """Puts barrels against the walls of the room, side by side from the corner with the most free cells around it. A
    barrel stays only if holds(t) is true. A room with no free position for a barrel stays without it."""
    y = body.base + 1
    free = [(x, z) for x, z in body.cells() if (x, z) not in taken and s.name_at(t, x, y, z) == s.AIR]
    walls = [(x, z) for x, z in free if any(not body.inside(x + dx, z + dz) for dx, dz in v.SIDES.values())]
    corners = [(x, z) for x, z in walls if sum(not body.inside(x + dx, z + dz) for dx, dz in v.SIDES.values()) == 2]
    if not corners:
        return

    def distance(cell, other):
        return abs(cell[0] - other[0]) + abs(cell[1] - other[1])

    corner = max(corners, key=lambda cell: sum(distance(cell, other) <= 3 for other in free))
    count = len(body.cells()) // CELLS_PER_BARREL
    for x, z in sorted(walls, key=lambda cell: distance(cell, corner)):
        if count == 0:
            return
        t.set(x, y, z, "minecraft:barrel", {"facing": "up", "open": "false"})
        if holds(t):
            count -= 1
        else:
            t.set(x, y, z, s.AIR)


def cellars(t, body, stones):
    """The pieces with a cellar, the best stair first. The blocks above the ground floor do not change."""
    empty = dig(t, body, stones)
    known = [{(x, y + HEIGHT, z) for x, y, z in problems} for problems in v.traps(t)]
    dark = {(x, y + HEIGHT, z) for x, y, z in v.catalogue_dark_places(t)}

    def holds(out):
        return not s.lost(out) and s.beds_fit(out) and not set(v.catalogue_dark_places(out)) - dark \
            and not any(set(problems) - before for problems, before in zip(v.traps(out), known))

    for run in s.stair_runs(empty, body):
        cells, _, landing = run
        # The hole in the ground floor is under free positions: each block of the ground floor keeps its support.
        if any(s.name_at(empty, x, HEIGHT + dy, z) != s.AIR for x, z in (*cells, landing) for dy in (1, 2)):
            continue
        out, taken = s.with_stair(empty, body, run, stones[2], stones[0])
        if out is None or s.lost(out):
            continue
        low = dataclasses.replace(body, base=0)
        if not s.place_beds(out, low, taken) or not s.light(out, low, dark) or v.unsupported(out):
            continue
        if not holds(out):
            continue
        add_barrels(out, low, taken, holds)
        if all(out.blocks[pos] == entry for pos, entry in empty.blocks.items() if pos[1] > HEIGHT):
            yield out


def cellar_of(name):
    """The piece of a home with a cellar, or None when no cellar fits."""
    piece = v.CATALOGUE[name]
    t = piece.build()
    if piece.tier == 1:
        t = v.wall_beds(t)
    try:
        return next(cellars(t, ground_body(piece, t), STONES.get(piece.culture, COBBLE)), None)
    except ValueError:
        return None


def homes():
    """The names of the homes with no job sign, at their highest tier, of the catalogue."""
    firsts = {piece.first for piece in v.CATALOGUE.values() if piece.first}
    last = {}
    for name, piece in v.CATALOGUE.items():
        if piece.first and piece.tier > last.get(piece.first, (0, ""))[0]:
            last[piece.first] = (piece.tier, name)
    names = [name for name, piece in v.CATALOGUE.items() if piece.tier == 1 and name not in firsts
             and s.is_home(name, piece)] + [name for _, name in last.values()]
    return [name for name in sorted(names) if not v.has_job(v.CATALOGUE[name].build())]


def add_cellars():
    """Adds the homes with a cellar to the catalogue: <name of the home>_cellar. The field cellar of the metadata of the
    home gives the piece. The piece of a large house (weight 0, see CATALOGUE) also has the weight 0."""
    names = homes()
    for name, t in zip(names, v.in_parallel(cellar_of, names)):
        if t is not None:
            piece = v.CATALOGUE[name]
            v.CATALOGUE[f"{name}{SUFFIX}"] = dataclasses.replace(
                piece, build=lambda t=t: s.copy(t), pools={POOL: int(any(piece.pools.values()))}, replaces=None,
                first=None, cellar_of=name)
