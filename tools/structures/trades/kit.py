"""The parts that the trade houses share: the house bodies, the roofs, the yards, the lights and the signs.

A trade house is a house-workshop of the catalogue (see CATALOGUE in village.py). Its builder makes one template from
the parts of this module. The street is on the north side (z = 0), and the floor is the layer 0.

Rules of the parts (see docs/knowledge/village-houses.md):
- The roof and the walls have a difference of lightness, in each biome variant.
- The edge of the roof is a second material, and the roof goes 1 block out of the walls.
- The object of the trade stands at the street, or it is higher than the roof.
"""
import dataclasses

import village as v

AIR = "minecraft:air"
OAK_ROOF = ("minecraft:oak_stairs", "minecraft:oak_slab", "minecraft:oak_planks")
BIRCH_ROOF = ("minecraft:birch_stairs", "minecraft:birch_slab", "minecraft:birch_planks")
MANGROVE_ROOF = ("minecraft:mangrove_stairs", "minecraft:mangrove_slab", "minecraft:mangrove_planks")
TUFF_ROOF = v.TUFF_ROOF
DARK_ROOF = v.ROOF_DARK
SPRUCE_ROOF = v.SPRUCE_ROOF
BRICK_ROOF = v.TILE_ROOF
MUD_ROOF = v.MUD_ROOF
THATCH = ("minecraft:bamboo_mosaic_stairs", "minecraft:bamboo_mosaic_slab", "minecraft:bamboo_mosaic")


def log(wood, stripped=True):
    return f"minecraft:{'stripped_' if stripped else ''}{wood}_log"


@dataclasses.dataclass(frozen=True)
class Look:
    """The materials of a house. Each value is the name of a block, except the roofs (stair, slab, full block).

    - base: the lowest layer of the walls. wall: the panels. post: the log of the frame.
    - roof: the roof. edge: the 2 end rows of the roof, or None for the material of the roof.
    - gable: the walls under the roof, or None for the material of the walls.
    - floor: the floor. wood: the wood of the doors, the shutters and the fences.
    - logs: True for walls of horizontal logs: wall is then the name of a log.
    """
    base: str
    wall: str
    post: str
    roof: tuple
    edge: tuple | None = None
    gable: str | None = None
    floor: str = "minecraft:spruce_planks"
    wood: str = "spruce"
    logs: bool = False


def across(x0, z0, x1, z1, along):
    """The ends of a box across the ridge and along the ridge: (a0, a1, b0, b1)."""
    return (x0, x1, z0, z1) if along == "z" else (z0, z1, x0, x1)


def house(t, look, x0, z0, x1, z1, top, along="z", rise=1, out=(1, 1), verge=(1, 1), posts=(), y0=1, floor=True):
    """A house body with a gable roof. Returns the layer of the top of the ridge.

    - The walls are on the edge of the box x0..x1, z0..z1, from the layer y0 to the layer top. A post stands at each
      corner and at each position of posts (x, z), and a beam closes the walls at the layer top.
    - The ridge goes along z or x. rise is the number of layers of the roof for each block.
    - out is the number of blocks of the roof past the 2 long walls (the low side first). verge is the same for the 2
      gables. The top of the walls is the first layer of the roof with an eave of 1 block.
    """
    if floor:
        v.floor_fill(t, x0, z0, x1, z1, y0 - 1, lambda p: look.base if p[0] in (x0, x1) or p[1] in (z0, z1)
                     else look.floor)

    def wall(x, y, z, corner):
        side = {"axis": "x" if z in (z0, z1) else "z"}
        if corner or (x, z) in posts:
            return look.post, v.LOG_Y
        if y == top:
            return look.post, side
        if y == y0:
            return look.base
        return (look.wall, side) if look.logs else look.wall
    v.walls(t, x0, z0, x1, z1, y0, top, wall)
    a0, a1, b0, b1 = across(x0, z0, x1, z1, along)
    r0, r1, e0, e1 = a0 - out[0], a1 + out[1], b0 - verge[0], b1 + verge[1]
    eave = top if out[0] else top + 1
    ridge = v.gable_roof(t, r0, r1, e0, e1, eave, look.roof, rise, along, hollow_ridge=rise > 1)
    if look.edge:
        for row in {e0, e1}:
            v.gable_roof(t, r0, r1, row, row, eave, look.edge, rise, along, hollow_ridge=rise > 1)
    middle = (r0 + r1) // 2
    if rise > 1 and (r1 - r0) % 2 == 0:
        # One row of full blocks closes the roof: a builder on a scaffolding under it reaches it.
        v.solid_ridge(t, middle, ridge, e0, e1, look.roof[2], along)
        for row in (e0, e1) if look.edge else ():
            v.solid_ridge(t, middle, ridge, row, row, look.edge[2], along)
        ridge -= 1
    fill = look.gable or look.wall

    def gable(pos):
        a = pos[0] if along == "z" else pos[2]
        if a == middle and (r1 - r0) % 2 == 0:
            return look.post, v.LOG_Y
        if fill.endswith("_log"):
            return fill, {"axis": "x" if along == "z" else "z"}
        return fill, None
    for row in (b0, b1):
        v.gable_wall(t, r0, r1, row, eave, rise, gable, along, hollow_ridge=rise > 1)
    return ridge


def flat_house(t, x0, z0, x1, z1, top, wall, pier, base=None, band=None, floor="minecraft:smooth_sandstone",
               roof=None, y0=1):
    """A Sunreach house body with a flat roof: plain walls to the layer top, piers at the corners, a course of base at
    the lowest layer, a band at the layer top, and the roof at the layer top + 1."""
    v.floor_fill(t, x0, z0, x1, z1, y0 - 1, floor)
    v.walls(t, x0, z0, x1, z1, y0, top, lambda x, y, z, corner: pier if corner else base if base and y == y0
            else band if band and y == top else wall)
    v.floor_fill(t, x0, z0, x1, z1, top + 1, lambda p: pier if p[0] in (x0, x1) or p[1] in (z0, z1) else roof or floor)


def parapet(t, x0, z0, x1, z1, y, kind, block, skip=()):
    """The parapet of a flat roof at the layer y. kind: "edge" (a low edge of slabs), "wall" (a wall with openings) or
    "merlons" (a block on every other position). skip: the positions (x, z) with no block."""
    for x, z in v.ring(x0, z0, x1, z1):
        corner = x in (x0, x1) and z in (z0, z1)
        if (x, z) in skip or kind == "merlons" and not corner and (x + z) % 2:
            continue
        v.put(t, x, y, z, v.slab(block) if kind == "edge" else block)


def shade(t, x0, z0, x1, z1, y0, y, colors, wood="acacia"):
    """A shade of striped wool at the layer y on 4 posts of fence from the layer y0."""
    for x in (x0, x1):
        for z in (z0, z1):
            for level in range(y0, y):
                t.set(x, level, z, f"minecraft:{wood}_fence")
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            t.set(x, y, z, f"minecraft:{colors[(x - x0) % len(colors)]}_wool")


def awning(t, xs, y, z, colors, depth=1, out="north"):
    """An awning of striped carpets on trapdoors over the row z: the shop front or the shade of a door."""
    step = -1 if out == "north" else 1
    for x in xs:
        for k in range(depth):
            t.set(x, y, z + step * k, *v.trapdoor("acacia", out, "top"))
            t.set(x, y + 1, z + step * k, f"minecraft:{colors[x % len(colors)]}_carpet")


def thatch(t, x0, x1, z0, z1, y, along="z", ridge=SPRUCE_ROOF):
    """A roof of straw over the box, with its ridge and its eaves as in gable_roof, and a ridge roll of wood. Returns
    the layer of the top of the ridge. The straw is bamboo mosaic and not hay: the village looks for the pen of a
    shepherd round the bales of hay (see VillagePens), and a roof of hay looks like a closed yard."""
    top = v.gable_roof(t, x0, x1, z0, z1, y, THATCH, along=along)
    middle = (x0 + x1) // 2
    for b in range(z0, z1 + 1):
        for a in range(middle, x1 - (middle - x0) + 1):
            t.set(*((a, top, b) if along == "z" else (b, top, a)), *v.slab(ridge[1]))
    return top


def horns(t, x, y, z, wood="spruce"):
    """The crossed carved boards of a Valeholm gable, over the ridge at (x, y, z)."""
    t.set(x - 1, y, z, f"minecraft:{wood}_stairs", v.stairs("west"))
    t.set(x + 1, y, z, f"minecraft:{wood}_stairs", v.stairs("east"))


def notches(t, x0, z0, x1, z1, y0, top, name):
    """The crossed ends of the logs at the corners of a log house: on every other layer, a log goes 1 block out of
    each corner along x, and on the other layers along z."""
    for y in range(y0, top):
        for x, dx in ((x0, -1), (x1, 1)):
            for z, dz in ((z0, -1), (z1, 1)):
                pos, axis = ((x + dx, y, z), "x") if (y - y0) % 2 else ((x, y, z + dz), "z")
                if t.inside(*pos) and t.get(*pos) in (None, AIR):
                    t.set(*pos, name, {"axis": axis})


def entrance(t, x, z1, path="minecraft:dirt_path"):
    """The door connector in the middle of the street row, and the path from it to the door row z1 at the column x. The
    connector is in the middle in each house: the plot of a village is as wide as the house, so a house with its
    connector at a side goes out of its plot."""
    middle = t.size[0] // 2
    for step in range(min(x, middle), max(x, middle) + 1):
        t.set(step, 0, 0, path)
    v.path_to_door(t, x, z1, path)
    t.jigsaw(middle, 1, 0, "north_up", v.HOUSE_FRONT, "minecraft:empty", "minecraft:empty", AIR)


def jigsaw_door(t, x, z, wood="spruce", hinge="left", path="minecraft:dirt_path"):
    """The front door at (x, 1, z), with its entrance from the street (see entrance)."""
    entrance(t, x, z, path)
    v.wood_door(t, x, 1, z, "north", wood, hinge)


def lamp(t, x, z, y=2, drop=0):
    """A lantern that hangs over the position (x, y, z): under the first block above it, or drop blocks lower on a
    chain."""
    top = next((k for k in range(y, t.size[1]) if t.get(x, k, z) not in (None, AIR)), None)
    if top is None or top <= y:
        raise ValueError(f"No block for a lantern over {(x, y, z)}")
    for k in range(1, drop + 1):
        t.set(x, top - k, z, "minecraft:chain", {"axis": "y", "waterlogged": "false"})
    t.set(x, top - 1 - drop, z, *v.HANGING_LANTERN)


def beds(t, *places, y=1):
    """The beds of the home: each place is (x, z of the foot, facing)."""
    for x, z, facing in places:
        v.bed_at(t, x, y, z, v.HOME_BED_COLOR, facing)


def barrel(t, x, z, y=1, facing="up"):
    t.set(x, y, z, "minecraft:barrel", {"facing": facing, "open": "false"})


def crafting(t, x, z):
    t.set(x, 1, z, "minecraft:crafting_table")


def grindstone(t, x, z, facing="north"):
    t.set(x, 1, z, "minecraft:grindstone", {"face": "floor", "facing": facing})


def cutter(t, x, z, facing="north", y=1):
    t.set(x, y, z, "minecraft:stonecutter", {"facing": facing})


def chest(t, x, z, facing, y=1):
    t.set(x, y, z, "minecraft:chest", {"facing": facing, "type": "single", "waterlogged": "false"})


def heap(t, cells, block):
    """A heap: cells gives the height of each position (x, z). block is a name or a function of the position."""
    for (x, z), height in cells.items():
        for y in range(1, height + 1):
            t.set(x, y, z, block((x, y, z)) if callable(block) else block)


def log_pile(t, x0, x1, z0, z1, name, tops=None, axis="z", fixed=False):
    """A pile of logs on the box x0..x1, z0..z1. tops gives the height of each column of the pile, from x0 (axis z) or
    from z0 (axis x). With fixed, the biome variants keep the wood."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            k = x - x0 if axis == "z" else z - z0
            for y in range(1, (tops[k] if tops else 2) + 1):
                (v.job_material if fixed else type(t).set)(t, x, y, z, name, {"axis": axis})


def keep_wood(t, wood):
    """The biome variants do not change the blocks of a wood: the material of the job (see job_material)."""
    names = tuple(f"minecraft:{prefix}{wood}_" for prefix in ("", "stripped_"))
    t.fixed.update(pos for pos, ((name, _), _) in t.blocks.items() if name.startswith(names))


def materials(t, cells):
    """Heaps of the material of the job, that the biome variants keep: each cell is (x, z, height, block)."""
    for x, z, height, block in cells:
        for y in range(1, height + 1):
            v.job_material(t, x, y, z, block)


def rails(t, x, z0, z1, y=1):
    """A track of rails along z at the column x."""
    for z in range(z0, z1 + 1):
        t.set(x, y, z, "minecraft:rail", {"shape": "north_south", "waterlogged": "false"})


def chain(t, x, z, y0, y1):
    for y in range(y0, y1 + 1):
        t.set(x, y, z, "minecraft:chain", {"axis": "y", "waterlogged": "false"})


def cloths(t, cells, top, colors, drop=2):
    """Cloths that hang under a beam: at each position (x, z), a strip of wool from the layer top down. drop is the
    length in blocks, or a list with one length for each position. A length of 0 leaves the position free.

    The strips are not banners: the village heart gives the banner of the faction to each banner of the village."""
    drops = drop if isinstance(drop, (list, tuple)) else [drop] * len(cells)
    for k, ((x, z), length) in enumerate(zip(cells, drops)):
        for y in range(top - length + 1, top + 1):
            t.set(x, y, z, f"minecraft:{colors[k % len(colors)]}_wool")


def loom(t, x, z, facing="north"):
    t.set(x, 1, z, "minecraft:loom", {"facing": facing})


def vat(t, x, z):
    t.set(x, 1, z, *v.WATER_CAULDRON)


def trade(kind, build, job, culture):
    """The catalogue entry of a trade house. An Ashmark house with more tiers replaces the shared house of the job (see
    storeys.add_tiers). In the other cultures, the shared house stays in the pool with a weight of 1."""
    def finished():
        return finish(build())
    if culture == "ashmark":
        v.CATALOGUE_REPLACES.add(f"job_{job}")
        return v.CataloguePiece(kind, finished, {"jobs": 1})
    return v.CataloguePiece(kind, finished, {"jobs": 4}, (culture,), culture)


def finish(t):
    """Makes sure that the entrance is free: a village does not place a house with no door connector. Then puts a wall
    torch at each dark place under a roof (see catalogue_dark_places), on the side of a wall next to the place. Returns
    the template."""
    connector = t.get(t.size[0] // 2, 1, 0)
    if (connector if isinstance(connector, str) else connector and connector[0]) != "minecraft:jigsaw":
        raise ValueError(f"No door connector in the middle of the street row: {connector}")
    while True:
        dark = v.catalogue_dark_places(t)
        if not dark:
            return t
        spots = ((x, y, z, side) for x, _, z in dark for y in (3, 2) for side in ("north", "south", "east", "west")
                 if t.get(x, y, z) == AIR and solid(t, x - v.SIDES[side][0], y, z - v.SIDES[side][1]))
        spot = next(spots, None)
        if spot is None:
            return t
        t.set(*spot[:3], *v.wall_torch(spot[3]))


def solid(t, x, y, z):
    """A full block that holds a torch on its side."""
    return t.inside(x, y, z) and t.get(x, y, z) is not None and v.collision(*v.state_at(t, x, y, z)) == v.FULL
