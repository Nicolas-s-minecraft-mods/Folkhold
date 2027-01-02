#!/usr/bin/env python3
"""Writes the Litematica test file of the JUnit test LitematicWriterTest (world mod).

Usage: python3 tools/schematics/fixture.py <output.litematic>

The file has one region of 5 x 3 x 4 blocks with 20 states, thus 5 bits for each palette index: some indexes start in
one long and end in the next long. The state of a position is state_of(x, y, z). The position 1 0 1 has a chest with
its block entity data.
"""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "structures"))
import litematic  # noqa: E402
import nbt  # noqa: E402

SIZE = (5, 3, 4)
STATES = 20
CHEST = (1, 0, 1)


def state_of(x, y, z):
    """The state index of a position: 0 is air, the other indexes are test blocks."""
    return (x * 3 + y * 5 + z * 11) % STATES


def template():
    t = nbt.Template(*SIZE)
    for x in range(SIZE[0]):
        for y in range(SIZE[1]):
            for z in range(SIZE[2]):
                index = state_of(x, y, z)
                if index:
                    t.set(x, y, z, f"minecraft:test_block_{index}", {"level": str(index % 4)})
    t.set(*CHEST, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"},
          {"id": "minecraft:chest"})
    return t


def main():
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    path = sys.argv[1]
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    if litematic.write(path, template(), "Writer test", "Folkhold", "The test file of the Litematica writer."):
        print("wrote", path)


if __name__ == "__main__":
    main()
