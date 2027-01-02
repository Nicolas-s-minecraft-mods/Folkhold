"""Greedy village planner of the 2D prototype.

The plan has 11 steps. Each step is one function that reads the plan and adds its part. After the step 4,
`resolve_targets` gives the number of buildings of each type for the site.

1. `place_plaza`: the plaza on flat ground near the middle of the site.
2. `grow_region`: the ground of the village, the nearest good ground first.
3. `plan_walls`: the walls around the region. A natural barrier replaces the palisade.
4. `place_gates`: the gates of the outer wall, and the bridge gates and pier gates of the sides with no palisade.
5. `cross_river`: the steps 2 to 4 with a bridge in the village, when the village gets ground on the 2 banks.
6. `lay_main_streets`: the streets from the plaza to the gates.
7. `reserve_large_plots`: the plots of the large buildings, before the lanes cut the ground.
8. `lay_streets`: the streets of the bands and the lanes.
9. `place_buildings`: the other buildings along the streets, type by type.
10. `prune_streets`: the lane ends that serve no building go away.
11. `assign_tiers`: the tier of each building. A tier changes the beds and the jobs, not the footprint.

The steps 1 to 5 and 11 are in this file. The bridge is in `banks.py`. The steps of the streets and of the large plots are in `streets.py`, and the
step of the buildings is in `placement.py`. The rules come from a rules file (see `rules/`). A rule with
`"enabled": false` is off. The building types and the level targets come from a data file (`buildings.json` or
`catalogue.json`). A new building type or a new footprint needs no change in the code.
"""
import heapq
import json
import math
import os

from banks import far_bank, find_bridge, join_banks, with_deck
from grid import (INF, bfs_distance, component, corner_ok, dilate, erode, fill_holes, neighbors8, plaza_center,
                  window_range)
from placement import place_buildings, type_order, water_distance
from streets import lay_main_streets, lay_streets, prune_streets, reserve_large_plots, street_cost
from terrain import CREVASSE

HERE = os.path.dirname(os.path.abspath(__file__))


# Data files

def load_json(path):
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def load_rules(path):
    """Read a rules file. A file with `extends` starts from the rules of the other file in the same folder."""
    data = load_json(path)
    rules = {}
    if "extends" in data:
        base = load_rules(os.path.join(os.path.dirname(path), data["extends"] + ".json"))
        rules = {k: dict(v) for k, v in base["rules"].items()}
    for name, values in data.get("rules", {}).items():
        rules.setdefault(name, {}).update(values)
    return {"name": data.get("name", os.path.splitext(os.path.basename(path))[0]),
            "description": data.get("description", ""), "rules": rules}


def set_rule(rules, name, enabled):
    """Turn a rule on or off."""
    if name not in rules["rules"]:
        raise KeyError("unknown rule: %s" % name)
    rules["rules"][name]["enabled"] = enabled


def load_buildings(path=None):
    return load_json(path or os.path.join(HERE, "buildings.json"))


# The plan

class Plan:
    """The state of a plan. Each step adds its fields. `log` keeps one line for each decision of note."""

    def __init__(self, site, rules, buildings, level):
        if level not in buildings["levels"]:
            raise ValueError("unknown level: %s" % level)
        self.site = site
        self.rules = rules
        self.buildings_data = buildings
        self.level = level
        self.level_data = buildings["levels"][level]
        self.log = []
        self.plaza = None          # (x0, y0, size)
        self.plaza_cells = []
        self.plaza_height = 0
        self.cost = None           # cost from the plaza for each cell
        self.ranked = []           # the reachable cells, in the order of the cost
        self.targets = []          # number of cells inside each wall
        self.walls = []            # one dict for each wall, inner wall first
        self.inside = None         # mask of the outer wall
        self.gates = []            # cells of the gates of the outer wall
        self.gate_info = {}        # gate cell -> {"kind": "land", "bridge" or "pier", "span": cells out of the gate}
        self.bridge = None         # the bridge in the village, to the second bank
        self.inner_gates = []      # cells of the gates of the inner walls
        self.streets = set()
        self.street_paths = []     # center lines, for the measures
        self.street_kinds = {}     # cell -> "main", "ring", "band" or "lane"
        self.buildings = []
        self.occupied = set()      # cells of the plots and of their entrance paths
        self.targets_by_type = {}

    def rule(self, name):
        """Give the values of a rule, or None when the rule is off or absent."""
        values = self.rules["rules"].get(name)
        if not values or not values.get("enabled", True):
            return None
        return values

    def note(self, text):
        self.log.append(text)


def plan_village(site, rules, buildings, level, steps=None):
    """Run all the steps. `steps` gets a call after each step with the name of the step and the plan."""
    plan = Plan(site, rules, buildings, level)
    for name, step in STEPS:
        step(plan)
        if steps:
            steps(name, plan)
    return plan


# Step 1: plaza

def place_plaza(plan):
    """Put the plaza on the flat position with the most good ground around it.

    Rule `heart_search`: test positions on a grid near the middle. Off: the plaza is at the middle.
    Rule `plaza_flat`: the height range in the plaza is `max_range` blocks or less.
    """
    site = plan.site
    n = site.size
    flat = plan.rule("plaza_flat")
    size = (flat or plan.rules["rules"].get("plaza_flat", {})).get("size", 13)
    search = plan.rule("heart_search")
    rise = (plan.rule("max_rise") or {}).get("blocks", 12)
    c = n // 2
    candidates = [(c, c)]
    if search:
        r, step = search["radius"], search["step"]
        for dy in range(-r, r + 1, step):
            for dx in range(-r, r + 1, step):
                if (dx or dy) and dx * dx + dy * dy <= r * r:
                    candidates.append((c + dx, c + dy))
    best = None
    for cx, cy in candidates:
        x0, y0 = cx - size // 2, cy - size // 2
        if x0 < 0 or y0 < 0 or x0 + size > n or y0 + size > n:
            continue
        cells = [(y0 + y) * n + x0 + x for y in range(size) for x in range(size)]
        if any(site.blocked(i) for i in cells):
            continue
        hs = sorted(site.heights[i] for i in cells)
        if flat and hs[-1] - hs[0] > flat["max_range"]:
            continue
        h = hs[len(hs) // 2]
        score = 0
        if search:
            sr = search["score_radius"]
            for y in range(cy - sr, cy + sr + 1, 4):
                for x in range(cx - sr, cx + sr + 1, 4):
                    if site.inside(x, y) and (x - cx) ** 2 + (y - cy) ** 2 <= sr * sr:
                        i = y * n + x
                        if not site.blocked(i) and abs(site.heights[i] - h) <= rise:
                            score += 1
        key = (-score, (cx - c) ** 2 + (cy - c) ** 2, cy, cx)
        if best is None or key < best[0]:
            best = (key, x0, y0, cells, h)
    if best is None:
        x0 = y0 = c - size // 2
        cells = [(y0 + y) * n + x0 + x for y in range(size) for x in range(size)]
        hs = sorted(site.heights[i] for i in cells)
        best = (None, x0, y0, cells, hs[len(hs) // 2])
        plan.note("plaza: no flat position, the plaza is at the middle")
    _, x0, y0, cells, h = best
    plan.plaza = (x0, y0, size)
    plan.plaza_cells = cells
    plan.plaza_height = h
    plan.note("plaza: at %d,%d, height %d" % (x0 + size // 2, y0 + size // 2, h))


# Step 2: region

def level_area(plan):
    """The number of cells that the buildings of the level need, divided by the target cover."""
    types = plan.buildings_data["types"]
    total = 0
    for name, count in plan.level_data["counts"].items():
        w, d = types[name]["footprint"]
        total += w * d * count
    return int(total / plan.level_data.get("cover", 0.22)) + len(plan.plaza_cells)


def grow_region(plan):
    """Flood the ground from the plaza. Take the cells with the lowest cost until the level has its area.

    Rule `max_step`: a step between 2 neighbor cells is `blocks` or less.
    Rule `max_rise`: a cell is `blocks` or less above or below the plaza.
    Rule `usable_ground`: count only the cells with flat ground around them (see the code) in the area of the level.
    Rule `summed_cost`: the cost of a cell is the cost of the path from the plaza, with `rise_cost` for each block of
    climb. Off: the cost is local, the distance to the plaza plus the rise above the plaza (a priority flood).
    """
    site = plan.site
    n = site.size
    hs = site.heights
    step = plan.rule("max_step")
    rise = plan.rule("max_rise")
    summed = plan.rule("summed_cost")
    rise_cost = (summed or plan.rules["rules"].get("summed_cost", {})).get("rise_cost", 2.0)
    cx, cy = plaza_center(plan)
    ph = plan.plaza_height
    cost = [INF] * (n * n)
    heap = []
    for i in plan.plaza_cells:
        cost[i] = 0.0
        heap.append((0.0, i))
    heapq.heapify(heap)
    done = [False] * (n * n)
    ranked = []
    while heap:
        c, i = heapq.heappop(heap)
        if done[i]:
            continue
        done[i] = True
        ranked.append(i)
        for j, length, dx, dy in neighbors8(n, i):
            if done[j] or site.blocked(j):
                continue
            dh = abs(hs[j] - hs[i])
            if step and dh > step["blocks"]:
                continue
            if dx and dy and not corner_ok(site, i, j, dx, dy, step):
                continue
            if rise and abs(hs[j] - ph) > rise["blocks"]:
                continue
            if summed:
                nc = c + length + rise_cost * dh
            else:
                x, y = j % n, j // n
                nc = max(c, math.hypot(x - cx, y - cy) + rise_cost * abs(hs[j] - ph))
            if nc < cost[j]:
                cost[j] = nc
                heapq.heappush(heap, (nc, j))
    plan.cost = cost
    plan.ranked = ranked
    area = level_area(plan)
    walls = plan.level_data.get("walls", 1)
    shares = list(plan.level_data.get("ring_share", [])) + [1.0]
    shares = shares[-walls:] if len(shares) >= walls else [1.0] * walls
    usable = plan.rule("usable_ground")
    if usable:
        # Count only the cells where a window of `window` cells has a height range of `max_range` or less.
        w = usable["window"]
        rng = window_range(site, w, w)
        good = [False] * (n * n)
        for k, r in rng.items():
            if r <= usable["max_range"]:
                x0, y0 = k % n, k // n
                good[(y0 + w // 2) * n + x0 + w // 2] = True
    plan.targets = []
    for s in shares:
        want = int(area * s)
        if not usable:
            plan.targets.append(min(len(ranked), want))
            continue
        count = 0
        cut = len(ranked)
        for k, i in enumerate(ranked):
            count += 1 if good[i] else 0
            if count >= want:
                cut = k + 1
                break
        plan.targets.append(cut)
    if plan.targets[-1] >= len(ranked):
        plan.note("region: short ground, all %d reachable cells" % len(ranked))
    plan.note("region: %d reachable cells, area %d, targets %s" % (len(ranked), area, plan.targets))


# Step 3: walls

def plan_walls(plan):
    """Make one wall for each target area, inner wall first.

    Rule `wall_smooth`: close and open the area with a square of `radius` cells, then fill the holes.
    Rule `natural_barriers`: a wall cell next to water, a cliff or a crevasse gets no palisade.
    """
    site = plan.site
    n = site.size
    smooth = plan.rule("wall_smooth")
    natural = plan.rule("natural_barriers")
    start = plan.plaza_cells[len(plan.plaza_cells) // 2]
    masks = []
    for target in plan.targets:
        mask = [False] * (n * n)
        for i in plan.ranked[:target]:
            mask[i] = True
        if smooth:
            r = smooth["radius"]
            mask = erode(n, dilate(n, mask, r), r)
            mask = dilate(n, erode(n, mask, r), r)
            for i in plan.ranked[:target]:
                # The opening must not remove the cells near the plaza.
                if plan.cost[i] < 8:
                    mask[i] = True
        mask = [m and not site.blocked(i) for i, m in enumerate(mask)]
        if plan.bridge:
            mask = join_banks(plan, mask, target, start, plan.rule("two_banks")["min_bank"])
        else:
            mask = component(site, mask, start)
        mask = fill_holes(site, mask)
        masks.append(mask)
    for k in range(len(masks) - 2, -1, -1):
        masks[k] = [a and b for a, b in zip(masks[k], masks[k + 1])]
    plan.walls = []
    for mask in masks:
        cells, palisade, nat = set(), set(), set()
        for i in range(n * n):
            if not mask[i] or site.blocked(i):
                continue
            x, y = i % n, i // n
            edge = x == 0 or y == 0 or x == n - 1 or y == n - 1
            barrier = False
            for j in site.neighbors4(i):
                if not mask[j]:
                    edge = True
                    if site.blocked(j) or abs(site.heights[j] - site.heights[i]) >= site.cliff_drop:
                        barrier = True
            if edge:
                cells.add(i)
                if natural and barrier:
                    nat.add(i)
                else:
                    palisade.add(i)
        plan.walls.append({"mask": mask, "cells": cells, "palisade": palisade, "natural": nat})
    plan.inside = masks[-1]
    for k, wall in enumerate(plan.walls):
        plan.note("wall %d: %d cells inside, palisade %d, natural %d" % (
            k + 1, sum(wall["mask"]), len(wall["palisade"]), len(wall["natural"])))


# Step 4: gates

def _gate_ground(plan, g, rule):
    """True when the ground out of the gate g is walkable for `run` cells, with steps of `max_step` blocks or less."""
    site = plan.site
    starts = [j for j in site.neighbors4(g) if not plan.inside[j] and not site.blocked(j)
              and abs(site.heights[j] - site.heights[g]) <= rule["max_step"]]
    return _walk_out(plan, starts, g, rule)


def _walk_out(plan, starts, origin, rule):
    """True when a walk out of the walls from the cells `starts` gets `run` cells away from the cell `origin`."""
    site = plan.site
    n = site.size
    mask = plan.inside
    gx, gy = origin % n, origin // n
    seen = set(starts)
    stack = list(starts)
    budget = rule["run"] * rule["run"] * 4
    while stack and budget > 0:
        budget -= 1
        i = stack.pop()
        if max(abs(i % n - gx), abs(i // n - gy)) >= rule["run"]:
            return True
        for j in site.neighbors4(i):
            if j not in seen and not mask[j] and not site.blocked(j) \
                    and abs(site.heights[j] - site.heights[i]) <= rule["max_step"]:
                seen.add(j)
                stack.append(j)
    return False


def place_gates(plan):
    """Select the gates of the outer wall.

    A gate needs a street from the plaza with steps in the street limit. The best gate has the lowest cost from the
    plaza, plus a cost for the steep ground at the gate.
    Rule `gates`: `count` gates at most, `min_angle` degrees apart as seen from the plaza.
    Rule `gates_on_axis`: a gate is `max_offset` cells or less from one of the 4 axes of the plaza, one gate for each
    axis.
    Rule `gate_ground`: the ground out of a gate is walkable (see `_gate_ground`).
    Rule `water_gates`: a natural barrier next to water or to a crevasse can also have a gate (see `_crossing`). A
    bridge gate is a candidate, as a gate of the palisade. A village with no bridge gets `piers` pier gates more.
    Rule `gate_spread`: see `_spread_gates`. It replaces `min_angle`.
    """
    site = plan.site
    gates = plan.rule("gates") or {"count": 0, "min_angle": 60}
    ground = plan.rule("gate_ground")
    water = plan.rule("water_gates")
    reach = _street_reach(plan)
    outer = plan.walls[-1]
    found = [(g, "land", []) for g in outer["palisade"] if g in reach]
    piers = []
    if water:
        for g in outer["natural"] & reach:
            for j in site.neighbors4(g):
                # The street comes straight to the gate, from its other side.
                behind = g - (j - g)
                if plan.inside[j] or behind not in reach or behind in outer["cells"]:
                    continue
                crossing = _crossing(plan, g, j - g, water)
                if crossing:
                    (piers if crossing[0] == "pier" else found).append((g,) + crossing)
    candidates = []
    for g, kind, span in found:
        # The far bank of a bridge can be at another height: only the ground of a land gate counts.
        steep = max(abs(site.heights[j] - site.heights[g]) for j in site.neighbors4(g)) if kind == "land" else 0
        score = (plan.cost[g] if plan.cost[g] != INF else 1e5) + 3.0 * steep + len(span)
        candidates.append((score, g, kind, span))
    candidates.sort()

    def good(candidate):
        return candidate[2] != "land" or not ground or _gate_ground(plan, candidate[1], ground)

    if plan.rule("gate_spread"):
        chosen = _spread_gates(plan, candidates, good, reach, gates["count"], plan.rule("gate_spread")["min_gain"])
    else:
        chosen = _gates_by_angle(plan, candidates, good, gates)
    if water and piers and all(kind != "bridge" for _, _, kind, _ in chosen):
        piers.sort(key=lambda p: (plan.cost[p[0]], p[0], p[2]))
        chosen += [(0, g, kind, span) for g, kind, span in piers[:water["piers"]]]
    plan.gates = [g for _, g, _, _ in chosen]
    plan.gate_info = {g: {"kind": kind, "span": span} for _, g, kind, span in chosen}
    plan.note("gates: %d of %d gates (%d bridges), %d piers" % (
        sum(1 for c in chosen if c[2] != "pier"), gates["count"], sum(1 for c in chosen if c[2] == "bridge"),
        sum(1 for c in chosen if c[2] == "pier")))


def _street_reach(plan):
    """The cells with a street from the plaza: a 4-neighbor path with steps in the street limit."""
    site = plan.site
    hs = site.heights
    max_step, _ = street_cost(plan)
    outer = plan.walls[-1]["cells"]
    reach = set(plan.plaza_cells)
    stack = list(plan.plaza_cells)
    while stack:
        i = stack.pop()
        for j in site.neighbors4(i):
            if j not in reach and plan.inside[j] and not site.blocked(j) \
                    and (max_step is None or abs(hs[j] - hs[i]) <= max_step):
                reach.add(j)
                if j not in outer:
                    stack.append(j)
    return reach


def _gates_by_angle(plan, candidates, good, gates):
    """The first good candidates, with an angle between them or one for each axis of the plaza."""
    n = plan.site.size
    cx, cy = plaza_center(plan)
    axis = plan.rule("gates_on_axis")
    chosen = []
    used = []
    for candidate in candidates:
        if len(chosen) >= gates["count"]:
            break
        x, y = candidate[1] % n, candidate[1] // n
        if axis:
            off = axis["max_offset"]
            if abs(x - cx) <= off and y != cy:
                sector = "N" if y < cy else "S"
            elif abs(y - cy) <= off and x != cx:
                sector = "W" if x < cx else "E"
            else:
                continue
            if sector in used:
                continue
        else:
            sector = math.degrees(math.atan2(y - cy, x - cx))
            if any(min(abs(sector - a), 360 - abs(sector - a)) < gates["min_angle"] for a in used):
                continue
        if good(candidate):
            chosen.append(candidate)
            used.append(sector)
    return chosen


def _spread_gates(plan, candidates, good, reach, count, min_gain):
    """Rule `gate_spread`: each new gate is the candidate that makes the walk from the ground to a gate the shortest.

    The planner takes the best good candidate of each square of 12 cells. It measures the walk from these candidates to
    a sample of the ground. The search stops at `count` gates, or when a new gate makes the mean walk shorter by less
    than the share `min_gain`. In a village with 2 banks, one land gate or more is on the far bank: the last gate goes
    there when no other gate does.
    """
    site = plan.site
    n = site.size
    squares = {}
    for c in candidates:
        key = (c[1] % n // 12, c[1] // n // 12)
        if key not in squares and good(c):
            squares[key] = c
    sample = [i for i in sorted(reach) if i % n % 4 == 0 and i // n % 4 == 0]
    pool = []
    for c in sorted(squares.values()):
        dist = bfs_distance(site, [c[1]], reach.__contains__, heights=site.heights)
        pool.append((c, [INF if dist[i] is None else dist[i] for i in sample]))
    chosen = []
    walk = [4.0 * n] * len(sample)
    bank = far_bank(plan) if plan.bridge else None

    def far(c):
        return bank and bank[c[1]] and c[2] == "land"

    def best(options):
        return min((sum(map(min, walk, pool[k][1])), k) for k in options)

    while pool and len(chosen) < count:
        # The gates of the far bank, when the village has 2 banks and no gate there yet.
        missing = [] if any(map(far, chosen)) else [k for k, (c, _) in enumerate(pool) if far(c)]
        total, k = best(missing if missing and len(chosen) == count - 1 else range(len(pool)))
        if total > (1 - min_gain) * sum(walk):
            if not missing:
                break
            _, k = best(missing)
        c, dist = pool.pop(k)
        chosen.append(c)
        walk = list(map(min, walk, dist))
    return chosen


def _crossing(plan, g, step, rule):
    """Look out of the natural barrier cell g along a straight line, `step` cells apart in the grid.

    Give ("bridge", cells) when walkable ground is `max_span` cells or less away on the other side of the water or of
    the crevasse. Its height is `max_rise` blocks or less from the gate. Give ("pier", cells) when the line has
    `pier` cells of water and no other bank. Else give None.
    """
    site = plan.site
    n = site.size
    x, y = g % n, g // n
    dx, dy = {1: (1, 0), -1: (-1, 0), n: (0, 1), -n: (0, -1)}[step]
    span = []
    for k in range(1, rule["max_span"] + 2):
        if not site.inside(x + dx * k, y + dy * k):
            break
        j = g + step * k
        if plan.inside[j]:
            return None
        if not site.blocked(j):
            ground = {"run": rule["run"], "max_step": 1}
            if any(site.water[i] or site.barrier[i] == CREVASSE for i in span) \
                    and abs(site.heights[j] - site.heights[g]) <= rule["max_rise"] and _walk_out(plan, [j], j, ground):
                return "bridge", span
            break
        span.append(j)
    wet = 0
    while wet < len(span) and site.water[span[wet]]:
        wet += 1
    return ("pier", span[:rule["pier"]]) if wet >= rule["pier"] else None


# Step 5: second bank

def cross_river(plan):
    """Rule `two_banks`: the village has ground on the 2 banks of a river, with a bridge in the village.

    The bridge is `max_span` cells long or shorter. The village stays on one bank when the ground in its outer wall on
    the far bank has less than `min_bank` cells, or when no land gate is there.
    """
    rule = plan.rule("two_banks")
    bridge = find_bridge(plan, rule) if rule else None
    if not bridge:
        return
    fields = ("site", "cost", "ranked", "targets", "walls", "inside", "gates", "gate_info", "bridge")
    one_bank = {name: getattr(plan, name) for name in fields}
    plan.bridge = bridge
    plan.site = with_deck(plan.site, bridge)
    grow_region(plan)
    plan_walls(plan)
    place_gates(plan)
    bank = far_bank(plan)
    if any(bank[g] and plan.gate_info[g]["kind"] == "land" for g in plan.gates):
        plan.note("second bank: a bridge of %d cells" % bridge.rows)
        return
    for name, value in one_bank.items():
        setattr(plan, name, value)
    plan.note("second bank: too small, or no land gate there")


# Targets

def resolve_targets(plan):
    """Give the number of buildings of each type for this site.

    A type with the field `without_water` needs water near the village. On a site with no such water, the type of this
    field replaces it. With the value null, the site has no building of this type.
    """
    types = plan.buildings_data["types"]
    counts = dict.fromkeys(type_order(types), 0)
    counts.update(plan.level_data["counts"])
    for name in list(counts):
        if "without_water" not in types[name] or not counts[name]:
            continue
        limit = types[name]["rules"]["max_water_distance"]
        distance = water_distance(plan.site)
        if not any(inside and d is not None and d <= limit for inside, d in zip(plan.inside, distance)):
            other = types[name]["without_water"]
            plan.note("targets: no water for %s, %s in its place" % (name, other or "nothing"))
            if other:
                counts[other] += counts[name]
            counts[name] = 0
    plan.targets_by_type = counts


# Tiers

def tier_values(plan, building):
    """The beds and the jobs of a building at its tier. A spare plot has no building yet."""
    tiers = plan.buildings_data["types"][building["type"]].get("tiers", [])
    if building["spare"] or not tiers:
        return {"beds": 0, "jobs": 0}
    return tiers[min(building["tier"], len(tiers)) - 1]


def assign_tiers(plan):
    """Rule `tiers`: raise the buildings until the village has the beds and the jobs of its level.

    Each building starts at the tier 1. While the beds or the jobs are short, the building with the lowest tier goes up
    one tier, the nearest to the plaza first. The footprint does not change. `max_tier` is the limit of the tier.
    """
    rule = plan.rule("tiers")
    if not rule:
        return
    types = plan.buildings_data["types"]
    raised = 0
    for key in ("beds", "jobs"):
        want = plan.level_data.get(key, 0)
        have = sum(tier_values(plan, b)[key] for b in plan.buildings)
        while have < want:
            best = None
            for b in plan.buildings:
                tiers = types[b["type"]].get("tiers", [])
                if b["spare"] or b["tier"] >= min(len(tiers), rule["max_tier"]) \
                        or tiers[b["tier"]][key] <= tiers[b["tier"] - 1][key]:
                    continue
                order = (b["tier"], plan.cost[b["entrance"]], b["y"], b["x"])
                if best is None or order < best[0]:
                    best = (order, b)
            if best is None:
                break
            before = tier_values(plan, best[1])[key]
            best[1]["tier"] += 1
            have += tier_values(plan, best[1])[key] - before
            raised += 1
        plan.note("tiers: %d %s of %d" % (have, key, want))
    plan.note("tiers: %d steps up" % raised)


STEPS = (
    ("plaza", place_plaza),
    ("region", grow_region),
    ("walls", plan_walls),
    ("gates", place_gates),
    ("second_bank", cross_river),
    ("targets", resolve_targets),
    ("main_streets", lay_main_streets),
    ("large_plots", reserve_large_plots),
    ("streets", lay_streets),
    ("buildings", place_buildings),
    ("prune", prune_streets),
    ("tiers", assign_tiers),
)
