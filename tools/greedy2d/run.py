#!/usr/bin/env python3
"""Run the 2D greedy prototype on one site.

Example:
    python3 tools/greedy2d/run.py --site mountain --seed 3 --level town --out out/

The command writes one PNG file for each step of the plan, one PNG file for the result and `measures.json`.
The same arguments give the same files.
"""
import argparse
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import measures  # noqa: E402
import planner  # noqa: E402
import render  # noqa: E402
import terrain  # noqa: E402


def draw_step(name, plan, scale):
    """Make the image of the plan after the step `name`."""
    site = plan.site
    n = site.size
    canvas = render.Canvas(site, scale, "%s %d, %s, %s: %s" % (
        site.name, site.seed, plan.level, plan.rules["name"], name))
    marks, boxes, lines = [], [], []
    if plan.cost is not None and name == "region":
        reach = set(plan.ranked)
        canvas.tint([i for i in range(n * n) if i not in reach and not site.blocked(i)], (0, 0, 0), 0.45)
        outer = set(plan.ranked[:plan.targets[-1]])
        canvas.tint(outer, render.REGION, 0.35)
        if len(plan.targets) > 1:
            canvas.tint(plan.ranked[:plan.targets[0]], render.REGION, 0.3)
    if plan.walls and name != "region":
        canvas.tint([i for i in range(n * n) if not plan.inside[i] and not site.blocked(i)], (0, 0, 0), 0.3)
        for k, wall in enumerate(plan.walls):
            outer = k == len(plan.walls) - 1
            canvas.paint(wall["palisade"], render.PALISADE if outer else render.INNER_WALL)
            canvas.paint(wall["natural"], render.NATURAL)
    if plan.streets and name in ("streets", "buildings", "prune", "result"):
        canvas.paint(plan.streets, render.STREET)
    if plan.plaza_cells:
        canvas.paint(plan.plaza_cells, render.PLAZA)
    if plan.gates and name != "walls":
        r = scale + 3
        marks += [(g, render.GATE, r) for g in plan.gates]
        marks += [(g, render.INNER_WALL, r - 1) for g in plan.inner_gates]
    if plan.buildings and name in ("buildings", "prune", "result"):
        for b in plan.buildings:
            boxes.append((b["x"], b["y"], b["w"], b["h"], render.TYPE_COLORS.get(b["type"], (128, 128, 128))))
    if name == "result":
        for b in plan.buildings:
            if not measures.has_street_access(plan, b):
                marks.append((b["entrance"], (255, 0, 0), max(2, scale)))
    return canvas.image(marks, boxes, lines)


def legend(width):
    from PIL import Image, ImageDraw
    items = [("palisade", render.PALISADE), ("inner wall", render.INNER_WALL), ("natural barrier", render.NATURAL),
             ("street", render.STREET), ("plaza", render.PLAZA), ("water", render.WATER), ("cliff", render.CLIFF),
             ("crevasse", render.CREVASSE)]
    items += [(name.replace("_", " "), color) for name, color in render.TYPE_COLORS.items()]
    img = Image.new("RGB", (width, 14 * ((len(items) + 3) // 4) + 4), (250, 250, 245))
    draw = ImageDraw.Draw(img)
    col = width // 4
    for k, (label, color) in enumerate(items):
        x, y = (k % 4) * col + 4, (k // 4) * 14 + 3
        draw.rectangle([x, y, x + 9, y + 9], fill=color, outline=(0, 0, 0))
        draw.text((x + 13, y), label, fill=(0, 0, 0))
    return img


def result_image(plan, scale):
    from PIL import Image
    img = draw_step("result", plan, scale)
    leg = legend(img.size[0])
    out = Image.new("RGB", (img.size[0], img.size[1] + leg.size[1]), (255, 255, 255))
    out.paste(img, (0, 0))
    out.paste(leg, (0, img.size[1]))
    return out


def plan_data(plan):
    """The plan as data: plaza, gates, buildings and the decisions of note. A cell is [x, y]."""
    n = plan.site.size

    def cell(i):
        return [i % n, i // n]

    return {
        "site": plan.site.name,
        "seed": plan.site.seed,
        "level": plan.level,
        "rules": plan.rules,
        "plaza": {"x": plan.plaza[0], "y": plan.plaza[1], "size": plan.plaza[2], "height": plan.plaza_height},
        "gates": [cell(g) for g in plan.gates],
        "inner_gates": [cell(g) for g in plan.inner_gates],
        "streets": [{"kind": kind, "cells": [cell(i) for i in path]} for kind, path in plan.street_paths],
        "buildings": [dict(b, entrance=cell(b["entrance"])) for b in plan.buildings],
        "log": plan.log,
    }


def run(site_name, seed, level, rules_path, out, scale=3, size=240, toggles=(), images=True):
    """Make the plan, write the images and the measures. Give the plan and the measures."""
    rules = planner.load_rules(rules_path)
    for name, enabled in toggles:
        planner.set_rule(rules, name, enabled)
    if toggles:
        rules["name"] += "".join((" +" if on else " -") + name for name, on in toggles)
    buildings = planner.load_buildings()
    site = terrain.generate(site_name, seed, size)
    if out:
        os.makedirs(out, exist_ok=True)
    count = [0]

    def after(name, plan):
        count[0] += 1
        if images and out:
            render.save(draw_step(name, plan, scale), os.path.join(out, "%02d_%s.png" % (count[0], name)))

    if images and out:
        render.save(render.site_image(site, scale), os.path.join(out, "00_site.png"))
    plan = planner.plan_village(site, rules, buildings, level, after)
    result = measures.measure(plan)
    if out:
        if images:
            render.save(result_image(plan, scale), os.path.join(out, "result.png"))
        with open(os.path.join(out, "plan.json"), "w", encoding="utf-8") as f:
            json.dump(plan_data(plan), f, indent=2, sort_keys=True)
            f.write("\n")
        with open(os.path.join(out, "measures.json"), "w", encoding="utf-8") as f:
            json.dump(result, f, indent=2, sort_keys=True)
            f.write("\n")
    return plan, result


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--site", default="flat", choices=terrain.PRESETS)
    parser.add_argument("--seed", type=int, default=1)
    parser.add_argument("--level", default="village")
    parser.add_argument("--rules", default=os.path.join(HERE, "rules", "baseline.json"),
                        help="rules file (default: rules/baseline.json)")
    parser.add_argument("--on", action="append", default=[], metavar="RULE", help="turn a rule on")
    parser.add_argument("--off", action="append", default=[], metavar="RULE", help="turn a rule off")
    parser.add_argument("--size", type=int, default=240, help="site size in cells (one cell is one block)")
    parser.add_argument("--scale", type=int, default=3, help="pixels for each cell in the images")
    parser.add_argument("--out", default="out")
    args = parser.parse_args(argv)
    toggles = [(r, True) for r in args.on] + [(r, False) for r in args.off]
    _, result = run(args.site, args.seed, args.level, args.rules, args.out, args.scale, args.size, toggles)
    summary = {k: result[k] for k in ("buildings", "missing", "street_access_share", "walled_share_built")}
    summary["walk_to_plaza_mean"] = result["walk_to_plaza"]["mean"]
    summary["walk_to_gate_mean"] = result["walk_to_gate"]["mean"]
    print(json.dumps(summary, sort_keys=True))
    for line in result["log"]:
        print("  " + line)


if __name__ == "__main__":
    main()
