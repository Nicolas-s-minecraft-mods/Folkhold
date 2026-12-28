"""The chapels of the villages of Valeholm and Sunreach, smaller than the churches of the towns (see landmarks.py). An
import registers them in the CATALOGUE of village.py."""
import random

import village as v
from landmarks import AIR, BRASS, PLAIN, altar, landmark
from trades import kit

WHITE = "minecraft:calcite"
PLASTER = "minecraft:white_concrete"
BLUE = "minecraft:light_blue_concrete"


def turf_chapel():
    """The turf chapel (Valeholm, 9 x 17): a small chapel under a roof of turf that comes down near the ground, with a
    white front and a red door. A gate with a bell stands at the street, in a low wall of stones around the yard."""
    rng = random.Random(1338)
    t = v.open_ground(9, 17, 17)
    log, plank = v.DARK_LOG, "minecraft:spruce_planks"
    # The chapel: walls of stones, a roof of turf, 2 white gables.
    v.floor_fill(t, 1, 6, 7, 15, 0, plank)
    v.walls(t, 1, 6, 7, 15, 1, 3, lambda x, y, z, corner: (log, v.LOG_Y) if corner else WHITE if z in (6, 15)
            else v.rubble(rng))
    top = v.turf_roof(t, rng, 0, 8, 7, 14, 3)
    for z in (6, 15):
        v.gable_roof(t, 0, 8, z, z, 3, kit.BIRCH_ROOF)
        v.gable_wall(t, 0, 8, z, 3, 1, lambda p: (WHITE, None))
        t.set(4, 5, z, "minecraft:glass_pane")
    # The turret on the ridge, with its spire.
    for x in (3, 4, 5):
        for z in (7, 8, 9):
            for y in range(top - 1, top + 3):
                v.put(t, x, y, z, (log, v.LOG_Y) if x != 4 and z != 8 else WHITE)
    v.hip_roof(t, 2, 6, 6, 10, top + 3, kit.DARK_ROOF)
    for y in (top + 4, top + 5, top + 6):
        t.set(4, y, 8, kit.DARK_ROOF[2])
    t.set(4, top + 7, 8, "minecraft:lightning_rod", {"facing": "up", "powered": "false", "waterlogged": "false"})
    for z in (7, 9):
        t.set(4, top + 1, z, "minecraft:glass_pane")
    # The yard: a low wall, the gate with its bell, the plants.
    for z in range(1, 6):
        for x in (0, 8):
            t.set(x, 1, z, "minecraft:mossy_cobblestone_wall" if (x + z) % 3 == 0 else "minecraft:cobblestone_wall")
    for x in (1, 2, 6, 7):
        t.set(x, 1, 1, "minecraft:cobblestone_wall")
    for x in (3, 5):
        v.log_post(t, x, 1, 1, 4, log)
    v.log_beam(t, 3, 1, 5, 1, 5, log)
    v.gable_roof(t, 2, 6, 0, 2, 5, kit.DARK_ROOF)
    v.bell(t, 4, 4, 1, "ceiling")
    for x, z, plant in ((1, 3, "fern"), (1, 4, "cornflower"), (6, 3, "oxeye_daisy"), (7, 4, "fern"), (6, 5, "cornflower")):
        t.set(x, 1, z, f"minecraft:{plant}")
    kit.jigsaw_door(t, 4, 6, "mangrove", path="minecraft:gravel")
    v.building_sign(t, 4, 3, 5, "church", form="board", size="large")
    v.window(t, 6, 2, 6, "north")
    # Inside: the aisle, the benches, the altar and the light.
    for z in range(7, 13):
        t.set(4, 1, z, "minecraft:red_carpet")
    for z in (8, 10, 12):
        for x in (2, 3, 5, 6):
            t.set(x, 1, z, "minecraft:spruce_stairs", v.stairs("north"))
    altar(t, 4, 14, "minecraft:polished_andesite", "minecraft:polished_andesite_stairs")
    for z in (9, 13):
        v.log_beam(t, 2, z, 6, z, 4, log)
        kit.lamp(t, 4, z, 3)
    v.window(t, 2, 2, 15, "south")
    v.window(t, 6, 2, 15, "south")
    return t


def blue_chapel():
    """The blue chapel (Sunreach, 9 x 13): a small white house with a round blue dome. A wall with 3 bells goes up over
    the door, and a low white wall closes a yard with 2 olive bushes."""
    t = v.open_ground(9, 15, 13)
    x0, z0, x1, z1 = 1, 4, 7, 12
    v.floor_fill(t, 0, 0, 8, 3, 0, lambda p: "minecraft:cut_sandstone" if sum(p) % 2 else PLAIN)
    v.floor_fill(t, x0, z0, x1, z1, 0, PLAIN)
    v.walls(t, x0, z0, x1, z1, 1, 5, lambda x, y, z, corner: BLUE if y == 1 else PLASTER)
    drum = v.disc(4, 8, 3.2)
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            if (x, z) not in drum - v.edge(drum):
                t.set(x, 6, z, PLASTER)
    for x, z in v.edge(drum):
        t.set(x, 7, z, "minecraft:light_blue_stained_glass" if x == 4 or z == 8 else PLASTER)
    top = v.dome(t, drum, 8, BLUE, rises=(2, 1, 1), cap=BLUE)
    t.set(4, top + 1, 8, BRASS)
    # The wall of the bells over the door.
    for y, half in ((7, 3), (8, 3), (9, 3), (10, 2), (11, 1), (12, 1), (13, 0)):
        for x in range(4 - half, 5 + half):
            t.set(x, y, z0, PLASTER)
    for x, y in ((3, 7), (5, 7), (4, 9)):
        t.set(x, y, z0, AIR)
        t.set(x, y + 1, z0, AIR)
        v.bell(t, x, y + 1, z0, "ceiling", "north")
    for x in (1, 7):
        t.set(x, 10, z0, *v.slab("minecraft:quartz_slab"))
    t.set(4, 8, z0, "minecraft:sea_lantern")
    # The front: a blue door frame, the sign, the yard.
    for x in (3, 5):
        for y in (1, 2, 3):
            t.set(x, y, z0, BLUE)
    t.set(4, 3, z0, BLUE)
    t.set(4, 5, z0, "minecraft:light_blue_stained_glass")
    for x, y in ((3, 5), (5, 5), (4, 6)):
        t.set(x, y, z0, BLUE)
    kit.jigsaw_door(t, 4, z0, "warped", path=PLAIN)
    v.building_sign(t, 4, 3, 3, "church", form="board", size="large")
    for z in range(1, 4):
        for x in (0, 8):
            t.set(x, 1, z, PLASTER)
            t.set(x, 2, z, *v.slab("minecraft:quartz_slab"))
    for x in (1, 7):
        t.set(x, 1, 1, PLASTER)
        t.set(x, 2, 1, *v.slab("minecraft:quartz_slab"))
        t.set(x, 0, 2, *v.GRASS)
        t.set(x, 1, 2, "minecraft:azalea")
    for z in (7, 10):
        v.window(t, x0, 3, z, "west", height=2)
        v.window(t, x1, 3, z, "east", height=2)
    # Inside: the carpet, the benches, the altar and the light.
    for z in range(5, 11):
        t.set(4, 1, z, "minecraft:cyan_carpet")
    for z in (6, 8):
        for x in (2, 3, 5, 6):
            t.set(x, 1, z, "minecraft:birch_stairs", v.stairs("north"))
    altar(t, 4, 11, "minecraft:chiseled_quartz_block", "minecraft:smooth_quartz_stairs")
    kit.lamp(t, 4, 8, 4, 2)
    for x in (2, 6):
        kit.lamp(t, x, 10, 3)
        kit.lamp(t, x, 5, 3)
    return t


v.CATALOGUE["turf_chapel"] = landmark("church", turf_chapel, "valeholm")
v.CATALOGUE["blue_chapel"] = landmark("church", blue_chapel, "sunreach")
