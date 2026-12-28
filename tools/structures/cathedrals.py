"""The great churches of a capital: 17 x 25, larger than each church of a town (see landmarks.py). An import registers them
in the CATALOGUE of village.py. Each church has a bell and the large sign over its door, and no bed."""
import random

import village as v
from landmarks import AIR, BRASS, PIER, PLAIN, SEA, WHITE, altar, beam, landmark, skirt
from trades import kit

ROD = ("minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
GLASS = "minecraft:light_blue_stained_glass"


def spire(t, x, z, y, rings, block):
    """A full spire around the column (x, z) from the layer y: each ring is (radius, layers), the wide ring first. A rod
    stands at the top. Returns the layer of the rod."""
    for radius, layers in rings:
        for _ in range(layers):
            for a in range(x - radius, x + radius + 1):
                for b in range(z - radius, z + radius + 1):
                    t.set(a, y, b, block)
            y += 1
    t.set(x, y, z, *ROD)
    return y


def benches(t, xs, zs, wood):
    for z in zs:
        for x in xs:
            t.set(x, 1, z, f"minecraft:{wood}_stairs", v.stairs("north"))


def twin_cathedral():
    """The twin cathedral (Ashmark, 17 x 25): 2 high towers with spires of slate stand at the street, with a rose of stained
    glass between them. Behind them, the nave has high windows between its buttresses, under a steep roof of slate."""
    rng = random.Random(1339)
    t = v.open_ground(17, 38, 25)
    mid, top = 8, 9

    def stone(x, y, z, corner):
        return v.rubble(rng, 0.2) if y == 1 else v.church_stone(rng)
    # The nave.
    v.floor_fill(t, 3, 4, 13, 23, 0, lambda p: "minecraft:stone_bricks" if p[0] == mid else "minecraft:polished_andesite")
    v.walls(t, 3, 4, 13, 23, 1, top, stone)
    ridge = v.gable_roof(t, 2, 14, 4, 23, top, v.ROOF_TILES, 2, hollow_ridge=True)
    v.solid_ridge(t, mid, ridge, 4, 23, v.ROOF_TILES[2])
    for z in (4, 23):
        v.gable_wall(t, 2, 14, z, top, 2, lambda p: (v.church_stone(rng), None), hollow_ridge=True)
    for z in (7, 11, 15, 19, 23):
        v.buttress(t, 2, z, 7, "west")
        v.buttress(t, 14, z, 7, "east")
    for z in (8, 10, 12, 14, 16, 18, 20, 22):
        for y in range(3, 8):
            glass = "minecraft:yellow_stained_glass" if y == 7 else GLASS
            t.set(3, y, z, glass)
            t.set(13, y, z, glass)
    # The window over the altar.
    for x in range(5, 12):
        for y in range(3, 13 - abs(x - mid)):
            if x % 2 == 0 or y > 9:
                t.set(x, y, 23, "minecraft:yellow_stained_glass" if y > 9 else GLASS)
    # The towers: 3 stages, the bells and the spires.
    for cx in (3, 13):
        for x in range(cx - 2, cx + 3):
            for z in range(1, 6):
                t.set(x, 0, z, "minecraft:stone_bricks")
        v.walls(t, cx - 2, 1, cx + 2, 5, 1, 24, stone)
        for y in (8, 16, 24):
            for x, z in v.ring(cx - 2, 1, cx + 2, 5):
                t.set(x, y, z, "minecraft:polished_andesite")
        v.floor_fill(t, cx - 1, 2, cx + 1, 4, 17, "minecraft:spruce_planks")
        for y in range(18, 23):
            for x, z in ((cx, 1), (cx, 5), (cx - 2, 3), (cx + 2, 3)):
                t.set(x, y, z, AIR)
        for y in (3, 4, 5, 11, 12, 13):
            t.set(cx, y, 1, GLASS)
        v.floor_fill(t, cx - 1, 2, cx + 1, 4, 24, "minecraft:spruce_planks")
        v.bell(t, cx, 23, 3, "ceiling")
        v.lantern(t, cx, 18, 3)
        for x in (cx - 2, cx + 2):
            for z in (1, 5):
                t.set(x, 25, z, "minecraft:polished_andesite")
                t.set(x, 26, z, "minecraft:stone_brick_wall")
        spire(t, cx, 3, 25, ((1, 6), (0, 6)), v.ROOF_TILES[2])
        for y in (25, 26):
            for x, z in ((cx - 2, 3), (cx + 2, 3), (cx, 1), (cx, 5)):
                t.set(x, y, z, v.ROOF_TILES[2])
        # The lowest part of the tower has no room: a full base.
        for x in range(cx - 1, cx + 2):
            for z in range(2, 5):
                for y in range(1, 17):
                    t.set(x, y, z, "minecraft:stone_bricks")
    # The front between the towers: the portal, the rose and the gallery.
    for x in range(6, 11):
        for y in range(1, 19):
            t.set(x, y, 3, "minecraft:polished_andesite" if y in (6, 14) else v.church_stone(rng))
        t.set(x, 0, 3, "minecraft:stone_bricks")
        t.set(x, 19, 3, "minecraft:stone_brick_wall" if x % 2 else "minecraft:polished_andesite")
    for x in range(6, 11):
        for y in range(7, 14):
            far = (x - mid) ** 2 + (y - 10) ** 2
            if far < 6.5:
                t.set(x, y, 3, "minecraft:yellow_stained_glass" if far == 0 else "minecraft:red_stained_glass" if far in (1, 2)
                      else GLASS)
    for x in (7, 8, 9):
        for y in range(1, 5):
            t.set(x, y, 4, AIR)
            if x != mid:
                t.set(x, y, 3, "minecraft:polished_andesite")
    kit.jigsaw_door(t, mid, 3, "dark_oak", path="minecraft:stone_bricks")
    v.building_sign(t, mid, 4, 2, "church", form="board", size="large")
    # Inside: the aisle, the benches, the altar, the light on the beams.
    for z in range(5, 20):
        t.set(mid, 1, z, "minecraft:red_carpet")
    benches(t, (5, 6, 7, 9, 10, 11), (9, 11, 13, 15, 17), "dark_oak")
    altar(t, mid, 21, "minecraft:polished_andesite", "minecraft:polished_andesite_stairs")
    for z in (7, 11, 15, 19):
        v.log_beam(t, 4, z, 12, z, top)
        for x in (5, 11):
            kit.lamp(t, x, z, 4, 3)
    return t


def great_stave_church():
    """The great stave church (Valeholm, 17 x 25): 4 steep roofs of dark shingles stand one over the other, and 3 turrets with
    spires stand on the ridge. A gallery goes around the nave. The edges of the gables and the dragon heads are red."""
    t = v.open_ground(17, 35, 25)
    plank, post, mid = "minecraft:spruce_planks", v.DARK_LOG, 8
    v.floor_fill(t, 1, 2, 15, 23, 0, lambda p: "minecraft:cobblestone" if p[0] in (1, 15) or p[1] in (2, 23) else plank)
    # The gallery and its roof, then the aisles and their roof.
    v.walls(t, 1, 2, 15, 23, 1, 3, lambda x, y, z, corner: (post, v.LOG_Y) if corner or x in (1, 15) and z % 4 == 2
            or z in (2, 23) and x in (5, 11) else "minecraft:cobblestone" if y == 1 else plank)
    skirt(t, 0, 1, 16, 24, 3, 3, kit.DARK_ROOF)
    for x in (3, 13):
        for z in (4, 8, 12, 16, 21):
            v.log_post(t, x, z, 1, 5, post)
    v.walls(t, 3, 4, 13, 21, 6, 8, lambda x, y, z, corner: (post, v.LOG_Y) if corner or x in (3, 13) and z % 4 == 0
            else plank)
    for z in (6, 10, 14, 18):
        for x in (3, 13):
            t.set(x, 7, z, "minecraft:glass_pane")
    beam(t, 3, 4, 13, 21, 5)
    skirt(t, 2, 3, 14, 22, 8, 3, kit.DARK_ROOF)
    # The nave: its posts, the high walls and the steep roof.
    beam(t, 5, 6, 11, 19, 10)
    v.walls(t, 5, 6, 11, 19, 11, 13, lambda x, y, z, corner: (post, v.LOG_Y) if corner or x in (5, 11) and z in (10, 15)
            else plank)
    for z in (8, 12, 13, 17):
        for x in (5, 11):
            t.set(x, 12, z, "minecraft:glass_pane")
    for x in (5, 11):
        for z in (6, 19):
            v.log_post(t, x, z, 1, 9, post)
    top = v.gable_roof(t, 4, 12, 5, 20, 13, kit.DARK_ROOF, 2, hollow_ridge=True)
    for row in (5, 20):
        v.gable_roof(t, 4, 12, row, row, 13, kit.MANGROVE_ROOF, 2, hollow_ridge=True)
    v.solid_ridge(t, mid, top, 5, 20, kit.DARK_ROOF[2])
    ridge = top - 1
    for z in (6, 19):
        v.gable_wall(t, 4, 12, z, 13, 2, lambda p: (post, v.LOG_Y) if p[0] == mid else (plank, None), hollow_ridge=True)
        for x, y in ((7, 12), (8, 12), (9, 12), (8, 15), (8, 16)):
            t.set(x, y, z, "minecraft:glass_pane")
    for z, out, back in ((4, "south", "north"), (21, "north", "south")):
        t.set(mid, ridge, z, "minecraft:mangrove_stairs", v.stairs(out, "top"))
        t.set(mid, ridge + 1, z, "minecraft:mangrove_stairs", v.stairs(back))
    # The large turret with the bell, and the 2 small turrets.
    for y in range(ridge - 2, ridge + 2):
        for x, z in v.ring(7, 11, 9, 13):
            t.set(x, y, z, plank)
        t.set(mid, y, 12, plank)
    for y in (ridge + 2, ridge + 3, ridge + 4):
        for x in (7, 9):
            for z in (11, 13):
                t.set(x, y, z, post, v.LOG_Y)
    v.lantern(t, mid, ridge + 2, 12)
    skirt(t, 6, 10, 10, 14, ridge + 5, 1, kit.DARK_ROOF)
    spire(t, mid, 12, ridge + 5, ((1, 4), (0, 5)), kit.DARK_ROOF[2])
    v.bell(t, mid, ridge + 4, 12, "ceiling")
    for z in (7, 18):
        spire(t, mid, z, ridge + 1, ((0, 4),), kit.DARK_ROOF[2])
        for x, dz, facing in ((-1, 0, "east"), (1, 0, "west"), (0, -1, "south"), (0, 1, "north")):
            t.set(mid + x, ridge + 1, z + dz, plank)
            t.set(mid + x, ridge + 2, z + dz, kit.DARK_ROOF[0], v.stairs(facing))
    # The porch in front of the door.
    for x in (6, 7, 8, 9, 10):
        t.set(x, 3, 1, plank)
        t.set(x, 4, 2, plank)
    for x in (7, 8, 9):
        t.set(x, 5, 2, plank)
    v.gable_roof(t, 4, 12, 1, 3, 3, kit.MANGROVE_ROOF)
    v.gable_wall(t, 4, 12, 1, 3, 1, lambda p: (plank, None))
    for x in (5, 11):
        v.log_post(t, x, 1, 1, 3, post)
    kit.jigsaw_door(t, mid, 2, "dark_oak")
    v.building_sign(t, mid, 3, 0, "church", form="board", size="large")
    for z in (4, 8, 12, 16, 20):
        for x in (1, 15):
            t.set(x, 2, z, "minecraft:glass_pane")
    for x in (3, 13):
        t.set(x, 2, 2, "minecraft:glass_pane")
        t.set(x, 1, 0, "minecraft:fern")
    # Inside: the aisle, the benches, the altar in front of a carved screen, the light.
    for z in range(3, 18):
        t.set(mid, 1, z, "minecraft:red_carpet")
    benches(t, (6, 7, 9, 10), (8, 10, 12, 14), "spruce")
    for x in range(6, 11):
        for y in range(1, 6):
            carved = x != mid
            t.set(x, y, 19, "minecraft:stripped_dark_oak_log" if carved else "minecraft:red_terracotta",
                  v.LOG_Y if carved else None)
    altar(t, mid, 18, "minecraft:polished_andesite", "minecraft:polished_andesite_stairs")
    for z in (8, 13, 18):
        v.log_beam(t, 6, z, 10, z, 10, post)
        kit.lamp(t, mid, z, 5, 3)
    for z in (6, 11, 16):
        for x in (2, 14):
            kit.lamp(t, x, z, 2)
    return t


def great_dome():
    """The great temple (Sunreach, 17 x 25): a court with an arcade and a pool opens on the street between 2 slim towers. The
    white hall behind it has a sea-green dome of 13 blocks, with 4 small domes at its corners."""
    t = v.open_ground(17, 25, 25)
    v.floor_fill(t, 0, 0, 16, 24, 0, PLAIN)
    # The hall.
    v.floor_fill(t, 1, 11, 15, 23, 0, lambda p: WHITE if sum(p) % 2 else PLAIN)
    v.walls(t, 0, 10, 16, 24, 1, 8, lambda x, y, z, corner: PIER if corner else SEA if y == 8
            else "minecraft:sandstone" if y == 1 else WHITE)
    drum = set(v.disc(8, 17, 6.3))
    for x in range(17):
        for z in range(10, 25):
            if (x, z) not in drum or (x, z) in v.edge(drum):
                t.set(x, 9, z, PLAIN)
    for x, z in v.ring(0, 10, 16, 24):
        if (x + z) % 2:
            t.set(x, 10, z, PIER)
    for x, z in v.edge(drum):
        for y in (10, 11, 12):
            t.set(x, y, z, GLASS if y == 11 and (x + z) % 2 else SEA if y == 12 else WHITE)
    top = v.dome(t, drum, 13, lambda p: PIER if p[1] == 13 else SEA, rises=(3, 2, 1, 1), cap=BRASS)
    t.set(8, top + 1, 17, *ROD)
    for x in (2, 14):
        for z in (12, 22):
            small = v.disc(x, z, 1.5)
            for a, b in small:
                t.set(a, 10, b, WHITE)
            v.dome(t, small, 11, SEA, rises=(1,), cap=BRASS)
    for z in (13, 17, 21):
        for x, out in ((0, "west"), (16, "east")):
            v.window(t, x, 3, z, out, height=3)
    for x in (5, 11):
        v.window(t, x, 3, 24, "south", height=3)
    # The court: an arcade on 2 sides, the front wall with the portal, the pool.
    for x in (0, 16):
        for z in range(1, 10):
            for y in range(1, 6):
                t.set(x, y, z, SEA if y == 5 else WHITE)
    for x0, x1 in ((1, 3), (13, 15)):
        inner = x1 if x0 == 1 else x0
        for x in range(x0, x1 + 1):
            for z in range(1, 10):
                t.set(x, 5, z, PLAIN)
        for z in (3, 5, 7, 9):
            for y in (1, 2, 3, 4):
                t.set(inner, y, z, PIER)
    for x in range(1, 16):
        for y in range(1, 7):
            t.set(x, y, 1, SEA if y == 5 else PIER if y == 6 else WHITE)
    for x in range(5, 12):
        for y in range(1, 11):
            frame = x in (5, 11) or y in (9, 10)
            arch = abs(x - 8) <= (2 if y < 5 else 7 - y)
            t.set(x, y, 1, PIER if frame else AIR if arch else SEA if (x + y) % 2 else WHITE)
    for x in (5, 7, 9, 11):
        t.set(x, 11, 1, PIER)
    for x in (7, 8, 9):
        for z in (4, 5, 6):
            t.set(x, 0, z, "minecraft:water" if x == 8 or z == 5 else "minecraft:cut_sandstone")
    # The door of the hall, in a high frame.
    for x in range(5, 12):
        for y in range(1, 12):
            t.set(x, y, 10, PIER if x in (5, 11) or y > 9 else SEA if y > 5 and (x + y) % 2 else WHITE)
    kit.entrance(t, 8, 3, PLAIN)
    for z in range(1, 4):
        t.set(8, 0, z, PLAIN)
    v.wood_door(t, 8, 1, 10, "north", "jungle")
    v.building_sign(t, 8, 4, 9, "church", form="board", size="large")
    # The 2 towers with the bells.
    for cx in (2, 14):
        for y in range(1, 19):
            for x in range(cx - 1, cx + 2):
                for z in (1, 2, 3):
                    corner = x != cx and z != 2
                    t.set(x, y, z, SEA if y in (6, 12, 17) else PIER if corner or y == 18 else WHITE)
        for y in (19, 20):
            for x in (cx - 1, cx + 1):
                for z in (1, 3):
                    t.set(x, y, z, PIER)
        for x in range(cx - 1, cx + 2):
            for z in (1, 2, 3):
                t.set(x, 21, z, PIER)
                if x == cx or z == 2:
                    t.set(x, 22, z, SEA)
        t.set(cx, 23, 2, SEA)
        t.set(cx, 24, 2, BRASS)
        v.bell(t, cx, 20, 2, "ceiling")
        v.lantern(t, cx, 19, 2)
    # Inside: the columns, the carpets, the altar, the light.
    for x in (3, 13):
        for z in (12, 22):
            for y in range(1, 9):
                t.set(x, y, z, PIER)
    for z in range(11, 21):
        t.set(8, 1, z, "minecraft:cyan_carpet")
    benches(t, (4, 5, 6, 10, 11, 12), (14, 16, 18), "birch")
    altar(t, 8, 22, "minecraft:chiseled_quartz_block", "minecraft:smooth_quartz_stairs")
    kit.lamp(t, 8, 17, 9, 6)
    for x in (2, 14):
        for z in (14, 20):
            kit.lamp(t, x, z, 4, 2)
    for x in (2, 14):
        for z in (5, 8):
            kit.lamp(t, x, z, 3)
    return t


v.CATALOGUE["twin_cathedral"] = landmark("church", twin_cathedral, v.BASE_CULTURE)
v.CATALOGUE["great_stave_church"] = landmark("church", great_stave_church, "valeholm")
v.CATALOGUE["great_dome"] = landmark("church", great_dome, "sunreach")
