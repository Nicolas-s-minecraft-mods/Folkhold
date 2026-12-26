#!/usr/bin/env python3
"""Write the test sites of the Java village plan, with the plan of the prototype for each site.

Example:
    python3 tools/greedy2d/fixture.py core/src/test/resources/freeplan

Each site is a gray PNG file: the value of a pixel is the height of the cell above the lowest cell. The alpha channel
gives the ground: 255 for ground, 254 for water and 253 for a crevasse. `plans.json` gives the plan of each site with
the draft rules. The tests of the Java plan compare their plan with it.
"""
import argparse
import json
import os
import sys
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import planner  # noqa: E402
import terrain  # noqa: E402

SITES = (("flat", 1, "village"), ("slope", 1, "town"), ("mountain", 1, "town"), ("river", 1, "town"),
         ("coast", 1, "town"), ("crevasse", 3, "city"))
SIZE = 240


def make_plan(preset, seed, level):
    rules = planner.load_rules(os.path.join(HERE, "rules", "draft.json"))
    data = planner.load_buildings(os.path.join(HERE, "catalogue.json"))
    return planner.plan_village(terrain.generate(preset, seed, SIZE), rules, data, level)


def pixels(site):
    """The gray value and the alpha value of each cell."""
    low = min(site.heights)
    return [(h - low, 254 if w else 253 if b == terrain.CREVASSE else 255)
            for h, w, b in zip(site.heights, site.water, site.barrier)]


def checksum(cells, count):
    """The CRC-32 of one byte for each cell of the grid: 1 for a cell of the set."""
    return zlib.crc32(bytes(1 if i in cells else 0 for i in range(count)))


def ground(plan):
    """The part of the plan that `GroundPlan` gives."""
    n = plan.site.size
    walls = []
    for wall in plan.walls:
        inside = {i for i in range(n * n) if wall["mask"][i]}
        walls.append({name: {"cells": len(cells), "crc": checksum(cells, n * n)}
                      for name, cells in (("inside", inside), ("palisade", wall["palisade"]),
                                          ("natural", wall["natural"]))})
    return {
        "area": planner.level_area(plan),
        "shares": plan.level_data.get("ring_share", []),
        "plaza": {"x": plan.plaza[0], "z": plan.plaza[1],
                  "height": plan.plaza_height - min(plan.site.heights)},
        "walls": walls,
        "gates": [dict(plan.gate_info[g], cell=g) for g in plan.gates],
    }


def plans():
    return {"%s-%d" % (preset, seed): dict(level=level, **ground(make_plan(preset, seed, level)))
            for preset, seed, level in SITES}


def main(argv=None):
    from PIL import Image
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("out", help="folder of the test resources")
    args = parser.parse_args(argv)
    os.makedirs(args.out, exist_ok=True)
    for preset, seed, _ in SITES:
        site = terrain.generate(preset, seed, SIZE)
        image = Image.new("LA", (SIZE, SIZE))
        image.putdata(pixels(site))
        image.save(os.path.join(args.out, "%s-%d.png" % (preset, seed)))
    with open(os.path.join(args.out, "plans.json"), "w", encoding="utf-8") as f:
        json.dump(plans(), f, indent=1, sort_keys=True)
        f.write("\n")


if __name__ == "__main__":
    main()
