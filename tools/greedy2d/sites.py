#!/usr/bin/env python3
"""Write one sheet with the images of all the site presets.

Example:
    python3 tools/greedy2d/sites.py --seed 3 --out out/
"""
import argparse
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import render  # noqa: E402
import terrain  # noqa: E402


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--seed", type=int, default=3)
    parser.add_argument("--size", type=int, default=240, help="site size in cells (one cell is one block)")
    parser.add_argument("--scale", type=int, default=1, help="pixels for each cell")
    parser.add_argument("--out", default="out")
    args = parser.parse_args(argv)
    os.makedirs(args.out, exist_ok=True)
    images = []
    for preset in terrain.PRESETS:
        site = terrain.generate(preset, args.seed, args.size)
        images.append(render.site_image(site, args.scale))
        print(json.dumps(site.summary(), sort_keys=True))
    render.save(render.sheet(images, 3), os.path.join(args.out, "sites.png"))


if __name__ == "__main__":
    main()
