#!/usr/bin/env python3
"""Compare rule sets on several sites and seeds.

Example:
    python3 tools/greedy2d/compare.py --rules baseline draft draft-band_street --seeds 1 2 3 --out out/compare

`draft-band_street` is the rule set `draft` with the rule `band_street` off.

The command writes `compare.json` (the measures of each run), `compare.md` (the mean values for each site and rule
set) and, for the first seed, one sheet of result images for each site.
"""
import argparse
import json
import multiprocessing
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import render  # noqa: E402
import run  # noqa: E402
import terrain  # noqa: E402

LARGE = ("barracks", "warehouse", "apartment", "pen", "church", "town_hall", "market_hall", "inn", "manor", "stables",
         "windmill")

COLUMNS = [
    ("buildings", "built", lambda m: m["buildings"]),
    ("missing", "missing", lambda m: m["missing"]),
    ("street access", "access", lambda m: m["street_access_share"]),
    ("walk to plaza (mean)", "plaza", lambda m: m["walk_to_plaza"]["mean"]),
    ("walk to gate (mean)", "gate", lambda m: m["walk_to_gate"]["mean"]),
    ("detour to plaza (p90)", "detour", lambda m: m["detour_to_plaza"]["p90"]),
    ("homes with no walk to a gate", "no gate", lambda m: m["homes_with_no_walk_to_gate"]),
    ("walk to gate (p90)", "gate p90", lambda m: m["walk_to_gate"]["p90"]),
    ("large buildings missing", "large missing", lambda m: sum(
        max(0, v["target"] - v["placed"]) for t, v in m["buildings_by_type"].items() if t in LARGE)),
    ("spare plots", "spare", lambda m: m["spare_plots"]),
    ("beds of the target", "beds", lambda m: m["beds"]["placed"] / max(1, m["beds"]["target"])),
    ("parts of the street network", "parts", lambda m: m["street_parts"]),
    ("walled area built", "cover", lambda m: m["walled_share_built"]),
    ("outer band built", "band", lambda m: m["bands"][-1]["cover"] if len(m["bands"]) > 1 else None),
    ("palisade cells", "palisade", lambda m: m["walls"][-1]["palisade"]),
    ("natural barrier cells", "natural", lambda m: m["walls"][-1]["natural"]),
    ("palisade climb", "climb", lambda m: m["walls"][-1]["palisade_climb"]),
    ("gates", "gates", lambda m: m["gates"]),
]


def mean(values):
    values = [v for v in values if v is not None]
    if not values:
        return None
    return round(sum(values) / len(values), 2)


def one_run(job):
    """Make one plan. Give its measures and, when the job asks for it, its image."""
    site, name, seed, level, size, scale, data, footprints, image = job
    base, *off = name.split("-")
    path = os.path.join(HERE, "rules", base + ".json")
    plan, result = run.run(site, seed, level, path, None, scale, size, [(rule, False) for rule in off], images=False,
                           data=data, footprints=footprints)
    result["rules"] = name
    side = size * scale
    return result, run.result_image(plan, scale).crop((0, 0, side, side + render.BANNER)) if image else None


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--sites", nargs="+", default=list(terrain.PRESETS), choices=terrain.PRESETS)
    parser.add_argument("--rules", nargs="+", default=["classic", "baseline", "dense", "loose"])
    parser.add_argument("--seeds", nargs="+", type=int, default=[1, 2, 3])
    parser.add_argument("--level", default="town")
    parser.add_argument("--size", type=int, default=240)
    parser.add_argument("--scale", type=int, default=2)
    parser.add_argument("--data", default=None, help="file of the building types (default: buildings.json)")
    parser.add_argument("--footprint", action="append", default=[], type=run.footprint, metavar="TYPE=WxD")
    parser.add_argument("--jobs", type=int, default=os.cpu_count(), help="runs at the same time")
    parser.add_argument("--out", default="out/compare")
    args = parser.parse_args(argv)
    os.makedirs(args.out, exist_ok=True)
    jobs = [(site, rules, seed, args.level, args.size, args.scale, args.data, args.footprint, seed == args.seeds[0])
            for site in args.sites for rules in args.rules for seed in args.seeds]
    with multiprocessing.Pool(args.jobs) as pool:
        done = pool.map(one_run, jobs, chunksize=1)
    runs = [result for result, _ in done]
    for site in args.sites:
        images = [image for job, (_, image) in zip(jobs, done) if image and job[0] == site]
        render.save(render.sheet(images, len(images)), os.path.join(args.out, "compare-%s.png" % site))
    with open(os.path.join(args.out, "compare.json"), "w", encoding="utf-8") as f:
        json.dump(runs, f, indent=2, sort_keys=True)
        f.write("\n")
    lines = ["Mean values of %d seeds (%s), level %s." % (len(args.seeds), ", ".join(map(str, args.seeds)),
                                                          args.level), "",
             "| site | rules | " + " | ".join(short for _, short, _ in COLUMNS) + " |",
             "|---|---|" + "---|" * len(COLUMNS)]
    for site in args.sites + ["all"]:
        for rules in args.rules:
            subset = [r for r in runs if site in (r["site"], "all") and r["rules"] == rules]
            cells = []
            for _, _, get in COLUMNS:
                v = mean([get(r) for r in subset])
                cells.append("-" if v is None else ("%g" % v))
            lines.append("| %s | %s | %s |" % (site, rules, " | ".join(cells)))
    lines += ["", "Columns: " + "; ".join("%s = %s" % (short, label) for label, short, _ in COLUMNS) + "."]
    with open(os.path.join(args.out, "compare.md"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print("\n".join(lines))


if __name__ == "__main__":
    main()
