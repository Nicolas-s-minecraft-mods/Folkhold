"""The storeys of the buildings of the catalogue: the pieces of the tiers 2 and 3 of a home or a house-workshop.

The builder of a catalogue building makes the piece of tier 1 in its own form. raise_home puts a storey on its house
body. The house body is the box of walls around the beds (see Body). The blocks of the building stay, except the blocks
of the new stair. Thus the builders change the building in place:

- The roof goes up with the height of the storey. The roof is the group of blocks that touch each other above the walls
  of the body, with its eaves. A chimney goes up through the new storey.
- The walls of the new storey are a copy of the walls of the storey below, with a wall block in the place of a door, an
  opening or a work block.
- The other parts of the building (the yard, the sheds, the objects of the trade) do not change.
- A stair goes up to the new floor. The storey has HOME_BEDS beds, a light, and a job post in a house-workshop.

The stair, the beds and the post go to the first positions where a walk from the street reaches each work block and each
bed, with no trap.
"""
import collections
import dataclasses
import itertools

import village as v

AIR = "minecraft:air"
# The blocks of a roof that a chimney does not have.
TILES = ("_stairs", "_slab", "_trapdoor", "_carpet")
# The layers of a chimney next to a house above the walls of the house.
CHIMNEY = 3
# The blocks of an awning: it stays over the door and the shop front.
AWNING = ("_carpet", "_wool")
# The blocks on a wall that are not a part of it.
NOT_WALL = ("_bed", "torch", "_sign", "_trapdoor", "_fence_gate", "_banner", "lantern", "_carpet", "_door", "ladder",
            "cocoa", "tripwire_hook")
# The number of stairs that the search tries, and the number of positions for each bed.
STAIRS = 400
BEDS = 12
# The number of pieces of tier 2 that the search tries for a piece of tier 3.
SECONDS = 40
# The house bodies of the buildings whose walls do not come from village.walls: x0, z0, x1, z1 and the top of the walls.
BODIES = {
    "blacksmith_lean_to": (3, 2, 7, 8, 4),
    "blacksmith_yard": (0, 3, 8, 8, 4),
    "blacksmith_house": (1, 1, 7, 8, 8),
    "stables_barn": (0, 4, 8, 8, 3),
    "stables_long": (1, 1, 7, 10, 4),
    "stables_yard": (0, 9, 12, 15, 5),
    "fishing_hut_ashmark": (1, 4, 7, 8, 4),
}
# The house bodies with a loft: x0, z0, x1, z1 and the layer of the floor of the loft.
LOFTS = {
    "cottage_stone": (1, 2, 7, 7, 4),
    "cottage_daub": (1, 2, 7, 7, 4),
    "home_stave_house": (1, 1, 7, 7, 4),
    "sawyer_saw_hall": (1, 2, 7, 8, 4),
    "sawyer_spruce_saw_hall": (1, 2, 7, 8, 4),
}
# The homes with 1 tier only. A hut stays small, a town house has 2 upper storeys, a manor is the
# largest home, and a mill has the height of its wheel or of its sails.
ONE_TIER = {
    "hut_turf", "hut_wattle", "hut_dome", "shepherd_wool_tent", "digger_turf_hall",
    "townhouse_jettied", "townhouse_brick", "townhouse_loggia", "manor_hall", "manor_tower", "villa_courtyard",
    "timber_watermill", "turf_watermill", "noria_mill", "smock_windmill", "red_windmill", "white_windmill",
}
# The homes with no space for a stair next to the beds and the work blocks: they also have 1 tier only.
SMALL = {
    "herbalist_garden", "herbalist_glasshouse", "herbalist_tower", "stables_side", "stables_court", "bakery_bakehouse",
    "mason_yard", "mason_arcade", "fisher_stilts", "apiary_cottage", "fishing_hut_sunreach", "tanner_drying_loft",
    "shepherd_fold_house", "fletcher_arrow_lane", "miner_mine_head", "digger_bay_yard", "smelter_furnace_house",
    "gold_smelter_furnace_house", "lumberjack_lodge", "lumberjack_acacia_lodge", "lumberjack_birch_lodge",
    "lumberjack_cherry_lodge", "lumberjack_dark_oak_lodge", "lumberjack_jungle_lodge", "lumberjack_mangrove_lodge",
    "lumberjack_spruce_lodge", "blacksmith_hammer", "herbalist_tree_house", "home_straw_cottage", "home_turret_house",
    "home_twin_house", "forager_mushroom_cottage", "forager_moss_lodge", "forager_cactus_house",
}
# The weight of a house of SMALL next to the shared house of its job.
SMALL_WEIGHT = 4
# The blocks under the roof that the pieces of the tiers 2 and 3 do not have: a builder below the ridge needs the space.
IN_THE_WAY = {"farmer_farmstead": [(4, 5, 5)]}
# The homes with space for 1 new storey only: they have the tiers 1 and 2.
TWO_TIERS = {"dyer_cloth_gallery", "farmer_farmstead", "gardener_trellis_house", "gardener_jungle_trellis_house"}


@dataclasses.dataclass(frozen=True)
class Body:
    """The house body of a building: the walls stand on the edge of the box x0..x1, z0..z1.

    - low: the layer of the floor of the top storey. base: the layer of the floor of the next storey.
    - flat: true for a flat roof, which is the floor of the next storey at the layer base.
    - loft: true for a house with a loft at the layer base: the new storey goes between the storey below and the loft.
      The stair to the loft gets a copy in the new storey.
    """
    x0: int
    z0: int
    x1: int
    z1: int
    low: int
    base: int
    flat: bool
    loft: bool = False

    @property
    def height(self):
        return self.base - self.low

    def box(self, x, z):
        return self.x0 <= x <= self.x1 and self.z0 <= z <= self.z1

    def inside(self, x, z):
        return self.x0 < x < self.x1 and self.z0 < z < self.z1

    def near(self, x, z):
        """True for a position in the box or 1 block out of it."""
        return self.x0 - 1 <= x <= self.x1 + 1 and self.z0 - 1 <= z <= self.z1 + 1

    def out(self, x, z):
        """The direction out of the box at a position next to it."""
        return (x > self.x1) - (x < self.x0), (z > self.z1) - (z < self.z0)

    def corner(self, x, z):
        return x in (self.x0, self.x1) and z in (self.z0, self.z1)

    def cells(self):
        return [(x, z) for z in range(self.z1 - 1, self.z0, -1) for x in range(self.x0 + 1, self.x1)]

    def ring(self):
        return [(x, z) for z in range(self.z0, self.z1 + 1) for x in range(self.x0, self.x1 + 1)
                if not self.inside(x, z)]

    def next(self):
        """The body with the new storey."""
        return dataclasses.replace(self, low=self.base, base=self.base + self.height)


def name_at(t, x, y, z):
    return v.state_at(t, x, y, z)[0]


def body_of(t):
    """The house body of a template: the highest box of walls (see village.walls) with a bed in it."""
    beds = [pos for pos, ((name, props), _) in t.blocks.items() if v.is_bed_head(name, dict(props))]
    best = None
    for x0, z0, x1, z1, _, top in t.bodies:
        count = sum(x0 < x < x1 and z0 < z < z1 for x, _, z in beds)
        if count and x1 - x0 >= 4 and z1 - z0 >= 3 and (best is None or (top, count) > best[0]):
            best = (top, count), (x0, z0, x1, z1, top)
    if best is None:
        raise ValueError("no house body")
    return body_at(t, *best[1])


def body_at(t, x0, z0, x1, z1, top):
    """The house body with the walls x0..x1, z0..z1 up to the layer top."""
    body = Body(x0, z0, x1, z1, 0, top, False)
    cells = body.cells()

    def floors(y):
        """The part of the cells with a floor at a layer and a free block above it."""
        return sum(v.walk(v.state_at(t, x, y, z)) == "on" and v.full_block(t, (x, y, z)) for x, z in cells) / len(cells)
    if floors(top + 1) > 0.8:
        body = dataclasses.replace(body, base=top + 1, flat=True)
    elif floors(top) > 0.8 and len(covered(t, body, top + 1)) < len(cells) / 2:
        # The box of the walls has the layer of a flat roof.
        body = dataclasses.replace(body, base=top, flat=True)
    low = next((y for y in range(body.base - 3, 0, -1) if floors(y) > 0.4), 0)
    return dataclasses.replace(body, low=low)


def covered(t, body, start):
    """The cells of a body with a block at the layer start or above it."""
    return {(x, z) for x, z in body.cells() if any(name_at(t, x, y, z) != AIR for y in range(start, t.size[1]))}


def loft_body(x0, z0, x1, z1, floor):
    """The house body with a loft: the floor of the loft is at the layer floor."""
    return Body(x0, z0, x1, z1, 0, floor, True, True)


def holes(t, body):
    """The cells of the hole in the floor of a loft."""
    return {(x, z) for x, z in body.cells() if body.loft and not v.full_block(t, (x, body.base, z))}


def roof_blocks(t, body):
    """The positions of the roof of a body: the blocks above the walls, and the blocks 1 block out of the walls that
    touch them. A block that stands on the ground is not a part of the roof."""
    start = body.base if body.flat else body.base + 1

    def filled(p):
        return p in t.blocks and t.blocks[p][0][0] != AIR
    roof = {(x, y, z) for x, y, z in t.blocks if body.box(x, z) and y >= start and filled((x, y, z))}
    todo = list(roof)
    while todo:
        x, y, z = todo.pop()
        for p in ((x + dx, y + dy, z + dz) for dx in (-1, 0, 1) for dy in (-1, 0, 1) for dz in (-1, 0, 1)):
            if p in roof or not filled(p) or body.box(p[0], p[2]) or not body.near(p[0], p[2]) \
                    or p[1] < (start + 1 if body.flat else start - 1):
                continue
            below = (p[0], p[1] - 1, p[2])
            name = t.blocks[p][0][0]
            tile = name.endswith(("_stairs", "_slab")) or name == t.blocks[(x, y, z)][0][0]
            if filled(below) and below not in roof and not tile or name.endswith(AWNING):
                continue
            roof.add(p)
            todo.append(p)
    hanging = {(x, y, z) for x, y, z in t.blocks if (x, y + 1, z) in roof and not body.box(x, z)
               and v.support_of(t.blocks[(x, y, z)][0][0], dict(t.blocks[(x, y, z)][0][1])) == (0, 1, 0)}
    return roof | hanging


def chimneys(t, body, roof):
    """The columns that go up from the storey below through the roof of a body, or 2 blocks out of its walls at most:
    position to the block of the column. A column 2 blocks out stands on the ground: the ridge of a
    shed is not a chimney. The columns next to such a column are a part of it."""
    def passes(x, z):
        names = [name_at(t, x, y, z) for y in range(body.base - 1, body.base + CHIMNEY + 1)]
        return AIR not in names and not any(name.endswith(TILES) for name in names) and not body.box(x, z)

    columns = {}
    todo = [(x, z) for x in range(body.x0 - 2, body.x1 + 3) for z in range(body.z0 - 2, body.z1 + 3)
            if passes(x, z) and (body.near(x, z) or all(name_at(t, x, y, z) != AIR for y in range(1, body.base)))]
    if not body.flat:
        for x, z in body.cells():
            names = [name_at(t, x, y, z) for y in range(body.base - 1, body.base + 2)]
            if AIR not in names and not any(name.endswith(TILES) for name in names):
                columns[(x, z)] = t.blocks[(x, body.base, z)]
    while todo:
        x, z = todo.pop()
        if (x, z) not in columns:
            columns[(x, z)] = t.blocks[(x, body.base, z)]
            todo += [(x + dx, z + dz) for _, dx, dz in v.STEP_SIDES if passes(x + dx, z + dz)]
    return columns


def is_wall(entry):
    return entry is not None and v.is_wall_block(entry[0][0]) and not entry[0][0].endswith(NOT_WALL) \
        and entry[0][0] != "minecraft:jigsaw"


def common(t, body, x, y, z):
    """The most common full wall block of the row of the wall at (x, z) at a layer."""
    if z in (body.z0, body.z1) and x not in (body.x0, body.x1):
        row = [(i, y, z) for i in range(body.x0 + 1, body.x1)]
    else:
        row = [(x, y, i) for i in range(body.z0 + 1, body.z1)]
    counts = collections.Counter(t.blocks[p] for p in row if p in t.blocks and is_wall(t.blocks[p])
                                 and not v.is_window(t.blocks[p][0][0]))
    return max(sorted(counts, key=repr), key=counts.get) if counts else None


def lift(t, body, floor):
    """The template with an empty storey on its body: the walls, the floor and the roof."""
    height, base, hole = body.height, body.base, holes(t, body)
    sx, sy, sz = t.size
    out = type(t)(sx, sy + height, sz)
    roof = roof_blocks(t, body)
    columns = chimneys(t, body, roof)
    moved = {}
    for (x, y, z), entry in t.blocks.items():
        up = (x, y + height, z)
        if (x, z) in columns:
            moved[(x, y, z) if y <= base else up] = entry
        elif (x, y, z) in roof:
            moved[up] = entry
            dx, dz = body.out(x, z)
            goes_on = (dx or dz) and any((x + dx, y + dy, z + dz) in t.blocks
                                         and name_at(t, x + dx, y + dy, z + dz) != AIR for dy in (-1, 0, 1))
            if body.flat and y == base and body.box(x, z) or goes_on:
                moved[(x, y, z)] = entry
        elif not (body.box(x, z) and y > base):
            moved.setdefault((x, y, z), entry)
    out.blocks.update(moved)
    for (x, z), entry in columns.items():
        for y in range(base + 1, base + height + 1):
            out.blocks[(x, y, z)] = entry
    for x, z in body.cells():
        if (x, z) in columns:
            continue
        if (x, z) in hole:
            for y in range(body.low + 1, base + 1):
                climb = name_at(t, x, y, z).endswith(("_stairs", "ladder"))
                out.blocks[(x, y + height, z)] = t.blocks[(x, y, z)] if climb else ((AIR, ()), None)
            continue
        if not v.full_block(out, (x, base, z)):
            out.set(x, base, z, floor)
        for y in range(base + 1, base + height + (0 if body.flat else 1)):
            out.set(x, y, z, AIR)
    for x, z in body.ring():
        for y in range(body.low + 1, base + (0 if body.flat else 1)):
            source = y + 1 if y == body.low + 1 and height > 2 and not body.corner(x, z) else y
            entry = t.blocks.get((x, source, z))
            if not is_wall(entry) or not is_wall(t.blocks.get((x, y, z))):
                entry = common(t, body, x, source, z) or common(t, body, x, base - 1, z) \
                    or t.blocks[(body.x0, source, body.z0)]
            out.blocks[(x, y + height, z)] = entry
    close_gables(out, body)
    front_windows(out, t, body)
    # Air in the place of the old roof: a house that grows in place keeps the blocks where the piece has no block.
    for x, y, z in list(t.blocks):
        for layer in (y, y + height):
            out.blocks.setdefault((x, layer, z), ((AIR, ()), None))
    out.fixed = {pos if pos[1] <= base or pos not in roof else (pos[0], pos[1] + height, pos[2]) for pos in t.fixed}
    return out


def close_gables(t, body):
    """Puts wall blocks in the free positions between the walls of the new storey and the roof above them: the roof of a
    house can go on past the wall of the body, with no gable there."""
    top = body.base + body.height
    for x, z in body.ring():
        roof = [y for y in range(top + 1, t.size[1]) if name_at(t, x, y, z) != AIR]
        for y in range(top + 1, max(roof, default=0)):
            if name_at(t, x, y, z) == AIR:
                t.blocks[(x, y, z)] = common(t, body, x, body.base + 2, z)


def front_windows(t, before, body):
    """Puts 2 windows in the front wall of the new storey when it has none, with the block and the layers of the windows
    of the other walls."""
    layers = range(body.base + 1, body.base + body.height + 1)
    windows = sorted((y, t.blocks[(x, y, z)][0][0]) for x, z in body.ring() for y in layers
                     if v.is_window(name_at(t, x, y, z)) and z != body.z0)
    front = [x for x in range(body.x0 + 1, body.x1)]
    if not windows or any(v.is_window(name_at(t, x, y, body.z0)) for x in front for y in layers):
        return
    for x in (body.x0 + 2, body.x1 - 2):
        for y in sorted({y for y, _ in windows}):
            t.set(x, y, body.z0, windows[0][1])


def stair_runs(t, body):
    """The stairs from the floor of the top storey to the new floor: the cells, the facing of each step and the landing.
    The stairs along the walls come first."""
    cells = set(body.cells())
    count = body.height - 1

    def free(cell):
        x, z = cell
        return v.walk(v.state_at(t, x, body.low, z)) == "on" and all(
            name_at(t, x, y, z) == AIR for y in range(body.low + 1, body.base))
    empty = {cell for cell in cells if free(cell)}
    runs = []

    def extend(run, facings):
        if len(run) == count + 1:
            walls = sum((x in (body.x0 + 1, body.x1 - 1)) + (z in (body.z0 + 1, body.z1 - 1)) for x, z in run[:-1])
            turns = sum(a != b for a, b in zip(facings, facings[1:]))
            runs.append((turns - walls, tuple(run), tuple(facings)))
            return
        for facing, dx, dz in v.STEP_SIDES:
            cell = (run[-1][0] + dx, run[-1][1] + dz)
            if cell not in run and cell in (empty if len(run) < count else cells):
                extend(run + [cell], facings + [facing])
    for cell in sorted(empty):
        extend([cell], [])
    return [(run[:-1], facings, run[-1]) for _, run, facings in sorted(runs)]


def copy(t):
    out = type(t)(*t.size)
    out.blocks = dict(t.blocks)
    out.fixed = set(t.fixed)
    return out


def with_stair(t, body, stairs, stair, support):
    """A copy of the template with a stair, and the positions that must stay free, or None when the head of a villager
    on the first step has no hole in the floor. A stair above the stair of the storey below has no support: a villager
    walks under it."""
    run, facings, landing = stairs
    above = name_at(t, run[0][0], body.low, run[0][1]) == AIR
    out = copy(t)
    for height, ((x, z), facing) in enumerate(zip(run, facings), start=1):
        for y in range(body.low + 1, body.low + height):
            out.set(x, y, z, AIR if above else support)
        out.set(x, body.low + height, z, stair, v.stairs(facing))
        out.set(x, body.base, z, AIR)
    dx, dz = v.SIDES[facings[0]]
    behind = (run[0][0] - dx, run[0][1] - dz)
    if body.height <= 3:
        if not body.inside(*behind):
            return None, None
        out.set(behind[0], body.base, behind[1], AIR)
    return out, set(run) | {behind, landing}


def sign_places(t):
    """The positions of the job signs on the walls in a house, and of their lanterns above them (see
    village.street_blades): a villager does not climb over a work block there."""
    signs = [pos for pos, ((name, props), _) in t.blocks.items()
             if v.is_job_sign(name) and dict(props).get("form") == "wall" and pos[2] > 1]
    return {(x, y + dy, z) for x, y, z in signs for dy in (0, 1)}


def lost(t):
    """The work blocks and the beds that no walk from the street reaches."""
    return v.unreachable(t, sign_places(t))


def place_beds(t, body, taken):
    """Puts the beds on the new floor. Returns False when they do not fit."""
    y = body.base + 1
    cells = [cell for cell in body.cells() if cell not in taken]
    for _ in range(v.HOME_BEDS):
        reached = v.reach(t, sign_places(t))
        tries = [(foot, (foot[0] + dx, foot[1] + dz), facing) for foot in cells for facing, dx, dz in v.STEP_SIDES]
        tries = [(foot, head, facing) for foot, head, facing in tries if head in cells and all(
            name_at(t, x, y, z) == AIR and name_at(t, x, y + 1, z) == AIR
            and v.walk(v.state_at(t, x, body.base, z)) == "on"
            for x, z in (foot, head)) and v.near_head(reached, head[0], y, head[1], facing)]
        tries.sort(key=lambda bed: not v.against_wall(t, (bed[1][0], y, bed[1][1]), bed[2]))
        for foot, head, facing in tries[:BEDS]:
            v.bed_at(t, foot[0], y, foot[1], v.HOME_BED_COLOR, facing)
            if not lost(t):
                cells = [cell for cell in cells if cell not in (foot, head)]
                taken |= {foot, head}
                break
            for x, z in (foot, head):
                t.set(x, y, z, AIR)
        else:
            return False
    return True


def beds_fit(t):
    """True if each bed passes the checks of the beds of village.py."""
    try:
        v.check_bed_heads(t, "")
        v.check_bed_walls(t, "")
    except SystemExit:
        return False
    return True


def place_post(t, body, taken):
    """Puts the job post of the new storey: the main work block of the job next to a wall, and a job sign on the wall
    above it. Returns False when no position fits."""
    y = body.base + 1
    (sign, _), _nbt = next(entry for _, entry in sorted(t.blocks.items()) if v.is_job_sign(entry[0][0]))
    work, props = v.main_work_block(t)
    for x, z in body.cells():
        if (x, z) in taken or v.walk(v.state_at(t, x, body.base, z)) != "on" \
                or any(name_at(t, x, y + dy, z) != AIR for dy in (0, 1)):
            continue
        for side, dx, dz in v.STEP_SIDES:
            if body.inside(x + dx, z + dz) or v.collision(*v.state_at(t, x + dx, y + 1, z + dz)) != v.FULL:
                continue
            t.set(x, y, z, work, {**props, "facing": v.TOWARD[side]} if props.get("facing") in v.TOWARD else props)
            t.set(x, y + 1, z, sign, {"facing": v.TOWARD[side], "form": "wall"})
            if not lost(t):
                return True
            for dy in (0, 1):
                t.set(x, y + dy, z, AIR)
    return False


def torch(t, x, y, z):
    """Puts a wall torch at a position next to a full wall block. Returns False when no torch fits."""
    if name_at(t, x, y, z) != AIR:
        return False
    for side, dx, dz in v.STEP_SIDES:
        if v.collision(*v.state_at(t, x + dx, y, z + dz)) == v.FULL:
            t.set(x, y, z, *v.wall_torch(v.TOWARD[side]))
            return True
    return False


def light(t, body, known):
    """Puts wall torches in the new storey, and at each dark place of the building: no monster spawns in it. Returns
    False when a place stays dark."""
    y = body.base + 2
    middle = (body.z0 + body.z1) // 2
    for x in (body.x0 + 1, body.x1 - 1):
        for z in sorted(range(body.z0 + 1, body.z1), key=lambda row: abs(row - middle)):
            if name_at(t, x, y - 1, z) == AIR and torch(t, x, y, z):
                break
    while dark := set(v.catalogue_dark_places(t)) - known:
        if not any(torch(t, x, y + dy, z) for x, y, z in sorted(dark) for dy in (2, 1)):
            return False
    return True


def raise_home(t, body, floor="minecraft:spruce_planks", stair="minecraft:spruce_stairs",
               support="minecraft:spruce_planks"):
    """The pieces of the tiers 2 and 3 of a building: the first piece of tier 2 that a storey fits on, else the first
    piece of tier 2 only. Raises ValueError when no stair and no beds fit in the body."""
    first = None
    for second, stairs in itertools.islice(storeys(t, body, floor, stair, support), SECONDS):
        try:
            return second, next(storeys(second, body.next(), floor, stair, support, stairs))[0]
        except ValueError:
            first = first or second
    return first,


def storeys(t, body, floor, stair, support, last=None):
    """The pieces of the next tier of a building with their stairs, the best stair first. last is the stair of the
    storey below: the first try is a stair above it."""
    empty = lift(t, body, floor)
    job = v.has_job(t)
    known = [set(problems) for problems in v.traps(t)]
    dark = set(v.catalogue_dark_places(t))
    seen = collections.Counter()
    found = False
    runs = [None] if body.loft else [last] * (last is not None) + stair_runs(empty, body)[:STAIRS]
    for run in runs:
        out, taken = (copy(empty), holes(t, body)) if body.loft else with_stair(empty, body, run, stair, support)
        if out is None:
            seen["hole"] += 1
            continue
        if lost(out):
            seen["walk"] += 1
            continue
        if not place_beds(out, body, taken):
            seen["beds"] += 1
            continue
        if job and not place_post(out, body, taken):
            seen["post"] += 1
            continue
        if not light(out, body, dark) or v.unsupported(out) or not beds_fit(out):
            seen["light"] += 1
            continue
        if any(set(problems) - before for problems, before in zip(v.traps(out), known)):
            seen["trap"] += 1
            continue
        found = True
        yield out, run
    if not found:
        raise ValueError(f"no stair fits: {dict(seen)}")


def is_home(name, piece):
    """True for a home or a house-workshop of the catalogue that the village plan can place."""
    t = piece.build()
    return bool(v.bed_count(t)) \
        and (piece.type or v.building_type(name, t)) in ("home", "job_post")


def tiers(name, piece):
    """The pieces of the tiers 2 and 3 of a catalogue building. Stops the script when no storey fits."""
    t = piece.build()
    bodies = t.bodies
    t = v.wall_beds(t)
    t.bodies = bodies
    if name in LOFTS:
        body = loft_body(*LOFTS[name])
    elif name in BODIES:
        body = body_at(t, *BODIES[name])
    else:
        body = body_of(t)
    for pos in IN_THE_WAY.get(name, ()):
        t.set(*pos, AIR)
    try:
        pieces = raise_home(t, body)
    except ValueError as problem:
        raise SystemExit(f"{name}: no storey fits on the house (see SMALL and BODIES): {problem}") from problem
    for tier, piece in enumerate(pieces, start=2):
        if covered(t, body, body.base) - covered(piece, body, body.base + body.height * (tier - 1)):
            raise SystemExit(f"{name}: the tier {tier} has a hole in its roof")
    if len(pieces) != (1 if name in TWO_TIERS else 2):
        raise SystemExit(f"{name}: {len(pieces)} storeys fit on the house (see TWO_TIERS)")
    return pieces


def tiers_of(name):
    """The pieces of the tiers 2 and 3 of the catalogue building with this name."""
    return tiers(name, v.CATALOGUE[name])


def add_tiers():
    """Adds the pieces of the tiers 2 and 3 of the homes and the house-workshops to the catalogue: <name>_step<tier>.
    They are in the pools jobs_step<tier> and homes_step<tier>: the village plan does not place them.
    The pieces of a large house (weight 0, see CATALOGUE) also have the weight 0.

    A house of a job in the base style takes the place of the shared house of the job only when it has 3 tiers. Else the
    shared house stays in the pool with a weight of 1, and the house of the catalogue has a weight of SMALL_WEIGHT:
    a village then has houses of the job that grow in place."""
    names = [name for name, piece in v.CATALOGUE.items()
             if piece.tier == 1 and name not in ONE_TIER | SMALL and is_home(name, piece)]
    for name, pieces in zip(names, v.in_parallel(tiers_of, names)):
        piece = v.CATALOGUE[name]
        for tier, t in enumerate(pieces, start=2):
            pool = f"{'jobs' if v.has_job(t) else 'homes'}_step{tier}"
            v.CATALOGUE[f"{name}_step{tier}"] = dataclasses.replace(
                piece, build=lambda t=t: copy(t), pools={pool: int(any(piece.pools.values()))}, replaces=None, tier=tier, first=name)
    growing = {job_of(piece) for piece in v.CATALOGUE.values() if piece.tier == 3 and v.BASE_STYLE in piece.styles}
    for name in sorted(SMALL | TWO_TIERS):
        piece = v.CATALOGUE[name]
        job = job_of(piece)
        if v.BASE_STYLE in piece.styles and job and job not in growing:
            v.CATALOGUE_REPLACES.discard(f"job_{job}")
            v.CATALOGUE[name] = dataclasses.replace(piece, pools={"jobs": SMALL_WEIGHT})


def job_of(piece):
    """The job of a house-workshop, with no namespace, or None for a home."""
    job = v.markers(v.wall_beds(piece.build()) if piece.tier == 1 else piece.build())[2]
    return job and job.split(":")[1]
