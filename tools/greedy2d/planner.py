"""Greedy village planner of the 2D prototype.

The plan has 7 steps. Each step is one function that reads the plan and adds its part:

1. `place_plaza`: the plaza on flat ground near the middle of the site.
2. `grow_region`: the ground of the village, the nearest good ground first.
3. `plan_walls`: the walls around the region. A natural barrier replaces the palisade.
4. `place_gates`: the gates of the outer wall.
5. `lay_streets`: the streets from the plaza to the gates, the ring streets and the lanes.
6. `place_buildings`: the buildings along the streets, type by type.
7. `prune_streets`: the lane ends that serve no building go away.

The rules come from a rules file (see `rules/`). A rule with `"enabled": false` is off. The building types and the
level targets come from `buildings.json`. A new building type needs no change in this file.
"""
import heapq
import json
import math
import os

HERE = os.path.dirname(os.path.abspath(__file__))
INF = float("inf")
SQRT2 = math.sqrt(2.0)
DIRECTIONS = {"N": (0, -1), "E": (1, 0), "S": (0, 1), "W": (-1, 0)}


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
        self.inner_gates = []      # cells of the gates of the inner walls
        self.streets = set()
        self.street_paths = []     # center lines, for the measures
        self.street_kinds = {}     # cell -> "main", "ring" or "lane"
        self.buildings = []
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


# Grid helpers

def _neighbors8(n, i):
    x, y = i % n, i // n
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
        nx, ny = x + dx, y + dy
        if 0 <= nx < n and 0 <= ny < n:
            yield ny * n + nx, (SQRT2 if dx and dy else 1.0), dx, dy


def _corner_ok(site, i, j, dx, dy, step):
    """A diagonal move needs one free side cell with steps in the limit, so a 4-neighbor path exists."""
    hs = site.heights
    limit = step["blocks"] if step else None
    for k in (i + dx, i + dy * site.size):
        if site.blocked(k):
            continue
        if limit is None or (abs(hs[k] - hs[i]) <= limit and abs(hs[j] - hs[k]) <= limit):
            return True
    return False


def bfs_distance(site, sources, passable, limit=None, diagonal=False):
    """Give the step count from the nearest source for each cell (None: not reached).

    The steps go to the 4 neighbors, or to the 8 neighbors when `diagonal` is true.
    """
    n = site.size
    dist = [None] * (n * n)
    frontier = []
    for s in sources:
        if dist[s] is None:
            dist[s] = 0
            frontier.append(s)
    d = 0
    while frontier and (limit is None or d < limit):
        d += 1
        nxt = []
        for i in frontier:
            near = (k for k, _, _, _ in _neighbors8(site.size, i)) if diagonal else site.neighbors4(i)
            for j in near:
                if dist[j] is None and passable(j):
                    dist[j] = d
                    nxt.append(j)
        frontier = nxt
    return dist


def _dilate(n, mask, r):
    """Square dilation of a mask by r cells (separable, with prefix counts)."""
    if r <= 0:
        return list(mask)
    rows = [False] * (n * n)
    for y in range(n):
        base = y * n
        pre = [0] * (n + 1)
        for x in range(n):
            pre[x + 1] = pre[x] + (1 if mask[base + x] else 0)
        for x in range(n):
            rows[base + x] = pre[min(n, x + r + 1)] - pre[max(0, x - r)] > 0
    out = [False] * (n * n)
    for x in range(n):
        pre = [0] * (n + 1)
        for y in range(n):
            pre[y + 1] = pre[y] + (1 if rows[y * n + x] else 0)
        for y in range(n):
            out[y * n + x] = pre[min(n, y + r + 1)] - pre[max(0, y - r)] > 0
    return out


def _erode(n, mask, r):
    return [not v for v in _dilate(n, [not v for v in mask], r)]


def _component(site, mask, start):
    """Keep the 4-connected part of the mask that holds `start`."""
    n = site.size
    keep = [False] * (n * n)
    if not mask[start]:
        return keep
    keep[start] = True
    stack = [start]
    while stack:
        i = stack.pop()
        for j in site.neighbors4(i):
            if mask[j] and not keep[j]:
                keep[j] = True
                stack.append(j)
    return keep


def _fill_holes(site, mask):
    """Add to the mask each cell that the border of the grid cannot reach through cells out of the mask."""
    n = site.size
    outside = [False] * (n * n)
    stack = []
    for k in range(n):
        for i in (k, (n - 1) * n + k, k * n, k * n + n - 1):
            if not mask[i] and not outside[i]:
                outside[i] = True
                stack.append(i)
    while stack:
        i = stack.pop()
        for j in site.neighbors4(i):
            if not mask[j] and not outside[j]:
                outside[j] = True
                stack.append(j)
    return [not o for o in outside]


def _window_range(site, sx, sy):
    """Give the height range (max - min) of each window of sx x sy cells, by its top-left cell."""
    n = site.size
    hs = site.heights

    def slide(values, w, pick):
        # Sliding window max or min of width w with a monotonic queue.
        out = [0] * (len(values) - w + 1)
        q = []
        head = 0
        for k, v in enumerate(values):
            while len(q) > head and pick(values[q[-1]], v):
                q.pop()
            q.append(k)
            if q[head] <= k - w:
                head += 1
            if k >= w - 1:
                out[k - w + 1] = values[q[head]]
        return out

    def window(pick):
        rows = [slide(hs[y * n:(y + 1) * n], sx, pick) for y in range(n)]
        cols = n - sx + 1
        result = {}
        for x in range(cols):
            column = [rows[y][x] for y in range(n)]
            for y, v in enumerate(slide(column, sy, pick)):
                result[y * n + x] = v
        return result

    hi = window(lambda a, b: a <= b)
    lo = window(lambda a, b: a >= b)
    return {k: hi[k] - lo[k] for k in hi}


class _Prefix:
    """Count of marked cells in a rectangle, in constant time."""

    def __init__(self, n, mask):
        self.n = n
        self.p = [0] * ((n + 1) * (n + 1))
        w = n + 1
        for y in range(n):
            run = 0
            for x in range(n):
                run += 1 if mask[y * n + x] else 0
                self.p[(y + 1) * w + x + 1] = self.p[y * w + x + 1] + run

    def count(self, x0, y0, sx, sy):
        if x0 < 0 or y0 < 0 or x0 + sx > self.n or y0 + sy > self.n:
            return sx * sy
        w = self.n + 1
        x1, y1 = x0 + sx, y0 + sy
        return self.p[y1 * w + x1] - self.p[y0 * w + x1] - self.p[y1 * w + x0] + self.p[y0 * w + x0]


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


def plaza_center(plan):
    x0, y0, size = plan.plaza
    return x0 + size // 2, y0 + size // 2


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
        for j, length, dx, dy in _neighbors8(n, i):
            if done[j] or site.blocked(j):
                continue
            dh = abs(hs[j] - hs[i])
            if step and dh > step["blocks"]:
                continue
            if dx and dy and not _corner_ok(site, i, j, dx, dy, step):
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
        rng = _window_range(site, w, w)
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
            mask = _erode(n, _dilate(n, mask, r), r)
            mask = _dilate(n, _erode(n, mask, r), r)
            for i in plan.ranked[:target]:
                # The opening must not remove the cells near the plaza.
                if plan.cost[i] < 8:
                    mask[i] = True
        mask = [m and not site.blocked(i) for i, m in enumerate(mask)]
        mask = _fill_holes(site, _component(site, mask, start))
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
    n = site.size
    mask = plan.inside
    gx, gy = g % n, g // n
    starts = [j for j in site.neighbors4(g) if not mask[j] and not site.blocked(j)
              and abs(site.heights[j] - site.heights[g]) <= rule["max_step"]]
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
    """Select the gates of the outer wall on the palisade.

    Rule `gates`: `count` gates at most, `min_angle` degrees apart as seen from the plaza.
    Rule `gates_on_axis`: a gate is `max_offset` cells or less from one of the 4 axes of the plaza, one gate for each
    axis.
    Rule `gate_ground`: the ground out of a gate is walkable (see `_gate_ground`).
    A gate needs a street from the plaza with steps in the street limit.
    The best gate has the lowest cost from the plaza, plus a cost for the steep ground at the gate.
    """
    site = plan.site
    n = site.size
    hs = site.heights
    gates = plan.rule("gates") or {"count": 0, "min_angle": 60}
    axis = plan.rule("gates_on_axis")
    ground = plan.rule("gate_ground")
    cx, cy = plaza_center(plan)
    # A gate needs a street from the plaza: a 4-neighbor path with steps in the street limit.
    max_step, _ = _street_cost(plan)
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
    candidates = []
    for g in sorted(plan.walls[-1]["palisade"]):
        if g not in reach:
            continue
        x, y = g % n, g // n
        if axis:
            off = axis["max_offset"]
            if abs(x - cx) <= off and y != cy:
                sector = "N" if y < cy else "S"
            elif abs(y - cy) <= off and x != cx:
                sector = "W" if x < cx else "E"
            else:
                continue
        else:
            sector = None
        steep = max(abs(hs[j] - hs[g]) for j in site.neighbors4(g))
        score = (plan.cost[g] if plan.cost[g] != INF else 1e5) + 3.0 * steep
        candidates.append((score, g, sector))
    candidates.sort()
    chosen = []
    rejected = 0
    for score, g, sector in candidates:
        if len(chosen) >= gates["count"]:
            break
        angle = math.degrees(math.atan2(g // n - cy, g % n - cx))
        if axis:
            if any(s == sector for _, s, _ in chosen):
                continue
        else:
            if any(min(abs(angle - a), 360 - abs(angle - a)) < gates["min_angle"] for _, _, a in chosen):
                continue
        if ground and not _gate_ground(plan, g, ground):
            rejected += 1
            continue
        chosen.append((g, sector, angle))
    plan.gates = [g for g, _, _ in chosen]
    if len(plan.gates) < gates["count"]:
        plan.note("gates: %d of %d gates (%d positions with no ground out of the gate)" % (
            len(plan.gates), gates["count"], rejected))
    else:
        plan.note("gates: %d gates" % len(plan.gates))


# Step 5: streets

def _street_cost(plan):
    rule = plan.rule("street_slope")
    if rule:
        return rule["max_step"], rule["slope_cost"]
    return None, plan.rules["rules"].get("street_slope", {}).get("slope_cost", 4.0)


def _street_path(plan, sources, goal_test, passable, heuristic=None):
    """Find the cheapest 4-neighbor path from the sources to a cell that passes goal_test.

    The cost of a step is 1 plus `slope_cost` for each block of climb, and half of it on a street.
    Rule `street_slope`: a step is `max_step` blocks or less.
    Rule `straight_streets`: each turn costs `turn_cost`. Thus a street has long straight parts.
    """
    site = plan.site
    n = site.size
    hs = site.heights
    max_step, slope_cost = _street_cost(plan)
    straight = plan.rule("straight_streets")
    turn = straight["turn_cost"] if straight else 0.0
    # A state is a cell and the direction of the last move (0 to 3, or 4 at a source).
    best = {}
    parent = {}
    heap = []
    for s in sources:
        best[(s, 4)] = 0.0
        heapq.heappush(heap, ((heuristic(s) if heuristic else 0.0), 0.0, s, 4))
    while heap:
        _, c, i, d = heapq.heappop(heap)
        if c > best.get((i, d), INF):
            continue
        if goal_test(i):
            path = [i]
            state = (i, d)
            while state in parent:
                state = parent[state]
                path.append(state[0])
            path.reverse()
            return path
        x, y = i % n, i // n
        for nd, (dx, dy) in enumerate(((1, 0), (-1, 0), (0, 1), (0, -1))):
            nx, ny = x + dx, y + dy
            if not (0 <= nx < n and 0 <= ny < n):
                continue
            j = ny * n + nx
            if not passable(j):
                continue
            dh = abs(hs[j] - hs[i])
            if max_step is not None and dh > max_step:
                continue
            step = 1.0 + slope_cost * dh
            if j in plan.streets:
                step *= 0.5
            if d != 4 and nd != d:
                step += turn
            nc = c + step
            if nc < best.get((j, nd), INF):
                best[(j, nd)] = nc
                parent[(j, nd)] = (i, d)
                heapq.heappush(heap, (nc + (heuristic(j) if heuristic else 0.0), nc, j, nd))
    return None


def _add_street(plan, path, kind):
    """Add a center line and widen it to 3 cells."""
    site = plan.site
    plan.street_paths.append((kind, path))
    for i in path:
        for j in [i] + list(site.neighbors4(i)):
            if plan.inside[j] and not site.blocked(j) and (j not in plan.walls[-1]["cells"] or j == i):
                if j not in plan.streets:
                    plan.streets.add(j)
                    plan.street_kinds[j] = kind


def lay_streets(plan):
    """Lay the main streets, then the ring streets, then the lanes.

    Main streets: one path from the plaza to each gate. A main street that crosses an inner wall makes a gate there.
    Rule `ring_street`: in each band between 2 walls, a street at `offset` cells from the inner wall. A part with a
    step above the street limit is cut out.
    Rule `lanes`: a lane from the cell that is farthest from all streets, until each cell is `access_depth` cells or
    less from a street, or until `max_lanes` lanes.
    """
    site = plan.site
    n = site.size
    hs = site.heights
    outer = plan.walls[-1]["cells"]
    plaza = set(plan.plaza_cells)
    inner_cells = set()
    for wall in plan.walls[:-1]:
        inner_cells |= wall["cells"]

    def passable_to(goal):
        return lambda j: plan.inside[j] and not site.blocked(j) and (j not in outer or j == goal)

    for g in plan.gates:
        gx, gy = g % n, g // n
        path = _street_path(plan, plan.plaza_cells, lambda i, g=g: i == g, passable_to(g),
                            lambda i, gx=gx, gy=gy: 0.5 * (abs(i % n - gx) + abs(i // n - gy)))
        if path is None:
            plan.note("streets: no path with the slope limit to the gate at %d,%d" % (gx, gy))
            continue
        _add_street(plan, [i for i in path if i not in plaza], "main")

    ring = plan.rule("ring_street")
    if ring and len(plan.walls) > 1:
        for k in range(1, len(plan.walls)):
            band = [plan.walls[k]["mask"][i] and not plan.walls[k - 1]["mask"][i] for i in range(n * n)]
            sources = [i for i in plan.walls[k - 1]["cells"]]
            dist = bfs_distance(site, sources, lambda j: band[j] and not site.blocked(j)
                                and j not in plan.walls[k]["cells"], limit=ring["offset"] + 1, diagonal=True)
            line = {i for i in range(n * n) if dist[i] == ring["offset"]}
            max_step, _ = _street_cost(plan)
            if max_step is not None:
                line = {i for i in line if all(abs(hs[j] - hs[i]) <= max_step for j in site.neighbors4(i)
                                               if j in line)}
            # Keep the parts of 10 cells or more that touch a street.
            seen = set()
            kept = 0
            for i in sorted(line):
                if i in seen:
                    continue
                part, stack = [], [i]
                seen.add(i)
                while stack:
                    a = stack.pop()
                    part.append(a)
                    for b in _neighbors8(n, a):
                        if b[0] in line and b[0] not in seen:
                            seen.add(b[0])
                            stack.append(b[0])
                touches = any(j in plan.streets for a in part for j in site.neighbors4(a))
                if len(part) >= 10 and touches:
                    _add_street(plan, sorted(part), "ring")
                    kept += len(part)
            plan.note("ring street %d: %d of %d cells kept" % (k, kept, len(line)))

    lanes = plan.rule("lanes")
    if lanes:
        # A lane can cross an inner wall: the crossing is a gate of the inner wall.
        def ground(j):
            return plan.inside[j] and not site.blocked(j) and j not in outer and j not in plaza

        flat = _Prefix(n, [not ground(i) or i in inner_cells for i in range(n * n)])
        rng9 = _window_range(site, 9, 9)
        tried = set()
        added = 0
        while added < lanes["max_lanes"]:
            dist = bfs_distance(site, list(plan.streets) + plan.plaza_cells, ground)
            far = sorted((-(dist[i]), i) for i in range(n * n)
                         if dist[i] is not None and dist[i] > lanes["access_depth"] and i not in tried)
            start = None
            for _, i in far:
                x0, y0 = i % n - 4, i // n - 4
                if flat.count(x0, y0, 9, 9) == 0 and rng9.get(y0 * n + x0, 99) <= 3:
                    start = i
                    break
                tried.add(i)
            if start is None:
                break
            path = _street_path(plan, [start], lambda i: i in plan.streets or i in plaza, ground)
            if path is None:
                # No lane with the slope limit: do not try the cells near this cell again.
                sx, sy = start % n, start // n
                for j in range(n * n):
                    if dist[j] is not None and abs(j % n - sx) + abs(j // n - sy) <= lanes["access_depth"]:
                        tried.add(j)
                continue
            _add_street(plan, path, "lane")
            added += 1
        plan.note("lanes: %d" % added)
    find_inner_gates(plan)
    plan.note("streets: %d cells" % len(plan.streets))


def find_inner_gates(plan):
    """A street center line that crosses an inner wall makes a gate of the inner wall."""
    n = plan.site.size
    inner_cells = set()
    for wall in plan.walls[:-1]:
        inner_cells |= wall["cells"]
    plan.inner_gates = []
    for kind, path in plan.street_paths:
        for i in path:
            if i in inner_cells and not any(abs(i % n - g % n) + abs(i // n - g // n) < 4 for g in plan.inner_gates):
                plan.inner_gates.append(i)


# Step 6: buildings

def _rect(facing, ex, ey, setback, sx, sy):
    """Give the top-left cell of a footprint from its entrance cell and its facing (the side with the entrance)."""
    if facing == "N":
        return ex - sx // 2, ey + 1 + setback
    if facing == "S":
        return ex - sx // 2, ey - setback - sy
    if facing == "W":
        return ex + 1 + setback, ey - sy // 2
    return ex - setback - sx, ey - sy // 2


def _door(facing, x0, y0, sx, sy):
    """Give the cell in front of the middle of the entrance side."""
    if facing == "N":
        return x0 + sx // 2, y0 - 1
    if facing == "S":
        return x0 + sx // 2, y0 + sy
    if facing == "W":
        return x0 - 1, y0 + sy // 2
    return x0 + sx, y0 + sy // 2


def _gap(a, b):
    """Chebyshev gap in cells between 2 rectangles (0 when they touch or overlap)."""
    dx = max(b["x"] - (a["x"] + a["w"]), a["x"] - (b["x"] + b["w"]), -1) + 1
    dy = max(b["y"] - (a["y"] + a["h"]), a["y"] - (b["y"] + b["h"]), -1) + 1
    return max(dx, dy, 0)


class _Fields:
    """Distance fields that the placement rules read. Each field is made on the first use."""

    def __init__(self, plan):
        self.plan = plan
        self._gate = None
        self._water = None

    def gate(self):
        if self._gate is None:
            plan = self.plan
            self._gate = bfs_distance(plan.site, plan.gates, lambda j: plan.inside[j])
        return self._gate

    def water(self):
        if self._water is None:
            site = self.plan.site
            self._water = bfs_distance(site, [i for i in range(site.size ** 2) if site.water[i]],
                                       lambda j: not site.water[j], limit=40)
        return self._water


def place_buildings(plan):
    """Place the buildings of the level, type by type, in the order of priority.

    For each type, the candidates are the footprints with the entrance on a street, or with a short path of
    `setback` cells or less to a street, in the 4 facings. The planner sorts them by the preference of the type and
    places the first candidates that fit.
    Rule `street_access`: the entrance is on a street. Off: the candidates are all the footprints on a grid of 2 cells.
    Rule `building_slope`: the height range of the footprint is `max_slope` of the type or less.
    Rule `placement_rules`: the distances of the type (plaza, gate, water).
    Rule `neighbor_rules`: the `avoid` rule of the type.
    Rule `pack`: a candidate with more blocked cells around it comes first (`weight` cells of cost at most).
    Rule `fill_band`: after the targets, add the filler type until the buildings cover `cover` of the walled area.
    """
    site = plan.site
    n = site.size
    data = plan.buildings_data
    types = data["types"]
    counts = plan.level_data["counts"]
    access = plan.rule("street_access")
    slope = plan.rule("building_slope")
    placing = plan.rule("placement_rules")
    neighbors = plan.rule("neighbor_rules")
    fill = plan.rule("fill_band")
    pack = plan.rule("pack")
    fields = _Fields(plan)

    walls = set()
    for wall in plan.walls:
        walls |= wall["cells"]
    near_wall = _dilate(n, [i in walls for i in range(n * n)], 1)
    plaza = set(plan.plaza_cells)
    bad = [not plan.inside[i] or site.blocked(i) or near_wall[i] or i in plan.streets or i in plaza
           for i in range(n * n)]
    prefix = _Prefix(n, bad)
    ranges = {}
    occupied = [None] * (n * n)
    gap = 1
    street_edges = sorted(i for i in plan.streets if any(j not in plan.streets for j in site.neighbors4(i)))
    order = sorted(types, key=lambda t: (types[t].get("priority", 99), t))
    plan.targets_by_type = {t: counts.get(t, 0) for t in order}
    inside_cells = sum(1 for v in plan.inside if v)

    def candidates(name):
        t = types[name]
        w, d = t["footprint"]
        rules = t.get("rules", {})
        result = []
        seen = set()
        anchors = []
        for facing in "NESW":
            sx, sy = (w, d) if facing in "NS" else (d, w)
            if access:
                ox, oy = DIRECTIONS[facing]
                for s in street_edges:
                    for setback in range(access.get("setback", 1) + 1):
                        # The entrance cell is the street cell, or the cell between the street and the footprint.
                        ex, ey = s % n - ox * setback, s // n - oy * setback
                        x0, y0 = _rect(facing, ex, ey, 0, sx, sy)
                        anchors.append((facing, sx, sy, x0, y0, setback))
            else:
                for y0 in range(0, n - sy, 2):
                    for x0 in range(0, n - sx, 2):
                        anchors.append((facing, sx, sy, x0, y0, 0))
        for facing, sx, sy, x0, y0, setback in anchors:
            key = (facing, x0, y0)
            if key in seen:
                continue
            seen.add(key)
            if prefix.count(x0, y0, sx, sy):
                continue
            if slope:
                if (sx, sy) not in ranges:
                    ranges[(sx, sy)] = _window_range(site, sx, sy)
                if ranges[(sx, sy)][y0 * n + x0] > t.get("max_slope", 3):
                    continue
            ex, ey = _door(facing, x0, y0, sx, sy)
            if not site.inside(ex, ey):
                continue
            e = ey * n + ex
            if access:
                ox, oy = DIRECTIONS[facing]
                if setback == 0 and e not in plan.streets:
                    continue
                if setback:
                    # A short path from the entrance to the street: free cells, then a street cell.
                    path = [(ey + oy * k) * n + ex + ox * k for k in range(setback)]
                    fx, fy = ex + ox * setback, ey + oy * setback
                    if any(c in plan.streets or bad[c] for c in path) or not site.inside(fx, fy) \
                            or fy * n + fx not in plan.streets:
                        continue
            elif bad[e] and e not in plan.streets:
                continue
            centre = (y0 + sy // 2) * n + x0 + sx // 2
            if placing:
                c = plan.cost[e] if plan.cost[e] != INF else plan.cost[centre]
                if "max_plaza_distance" in rules and not c <= rules["max_plaza_distance"]:
                    continue
                if "min_plaza_distance" in rules and c < rules["min_plaza_distance"]:
                    continue
                if "max_gate_distance" in rules:
                    gd = fields.gate()[e]
                    if gd is None or gd > rules["max_gate_distance"]:
                        continue
                if "max_water_distance" in rules:
                    wd = fields.water()
                    corners = [(x0 - 1, y0 + sy // 2), (x0 + sx, y0 + sy // 2), (x0 + sx // 2, y0 - 1),
                               (x0 + sx // 2, y0 + sy)]
                    near = [wd[y * n + x] for x, y in corners if site.inside(x, y) and wd[y * n + x] is not None]
                    if not near or min(near) > rules["max_water_distance"]:
                        continue
            prefer = t.get("prefer", "plaza")
            base = plan.cost[centre] if plan.cost[centre] != INF else plan.cost[e]
            if base == INF:
                base = 1e6
            if prefer == "gate":
                gd = fields.gate()[e]
                score = gd if gd is not None else 1e6
            elif prefer == "water":
                wd = fields.water()[centre]
                score = wd if wd is not None else 1e6
            elif prefer in ("edge", "wall"):
                score = -base
            else:
                score = base
            if pack:
                # Free cells in a ring of 2 cells around the footprint: a footprint against a street, a wall or the
                # edge of the ground leaves no strip of ground that is too thin for a building.
                ring = prefix.count(x0 - 2, y0 - 2, sx + 4, sy + 4) - prefix.count(x0, y0, sx, sy)
                total = (sx + 4) * (sy + 4) - sx * sy
                score -= pack["weight"] * ring / total
            result.append((score, y0 * n + x0, facing, x0, y0, sx, sy, e, setback))
        result.sort()
        return result

    def fits(name, cand):
        _, _, facing, x0, y0, sx, sy, e, setback = cand
        for y in range(y0 - gap, y0 + sy + gap):
            for x in range(x0 - gap, x0 + sx + gap):
                if site.inside(x, y) and occupied[y * n + x] is not None:
                    return False
        ox, oy = DIRECTIONS[facing]
        for k in range(max(1, setback)):
            if occupied[e + (oy * n + ox) * k] is not None:
                return False
        if neighbors:
            avoid = types[name].get("rules", {}).get("avoid")
            if avoid:
                box = {"x": x0, "y": y0, "w": sx, "h": sy}
                for b in plan.buildings:
                    if b["type"] in avoid["types"] and _gap(box, b) < avoid["distance"]:
                        return False
                    if name in types[b["type"]].get("rules", {}).get("avoid", {}).get("types", []) \
                            and _gap(box, b) < types[b["type"]]["rules"]["avoid"]["distance"]:
                        return False
        return True

    def place(name, cand):
        _, _, facing, x0, y0, sx, sy, e, setback = cand
        k = len(plan.buildings)
        for y in range(y0, y0 + sy):
            for x in range(x0, x0 + sx):
                occupied[y * n + x] = k
        ox, oy = DIRECTIONS[facing]
        for k in range(setback):
            occupied[e + (oy * n + ox) * k] = -1
        plan.buildings.append({"type": name, "x": x0, "y": y0, "w": sx, "h": sy, "facing": facing,
                               "entrance": e, "setback": setback})

    pools = {}
    for name in order:
        want = counts.get(name, 0)
        if want <= 0 and name != data.get("filler"):
            continue
        pools[name] = candidates(name)
        placed = 0
        for cand in pools[name]:
            if placed >= want:
                break
            if fits(name, cand):
                place(name, cand)
                placed += 1
        if placed < want:
            plan.note("buildings: %s %d of %d" % (name, placed, want))
    if fill and data.get("filler"):
        name = data["filler"]
        area = sum(b["w"] * b["h"] for b in plan.buildings)
        added = 0
        for cand in pools.get(name) or candidates(name):
            if area >= fill["cover"] * inside_cells:
                break
            if fits(name, cand):
                place(name, cand)
                area += cand[5] * cand[6]
                added += 1
        plan.note("fill: %d more %s" % (added, name))
    plan.note("buildings: %d" % len(plan.buildings))


# Step 7: prune

def prune_streets(plan):
    """Remove the ends of the lanes that serve no building.

    Rule `prune_lanes`: a lane keeps the part from its junction to the last cell near the door of a building (2 cells
    or less from the end of the short path of the entrance).
    A lane that serves no building and holds no junction of a kept lane goes away. The planner then widens the kept
    center lines again.
    """
    rule = plan.rule("prune_lanes")
    if not rule:
        return
    site = plan.site
    n = site.size
    near = set()
    for b in plan.buildings:
        ox, oy = DIRECTIONS[b["facing"]]
        e = b["entrance"] + (oy * n + ox) * b["setback"]
        ex, ey = e % n, e // n
        for dy in range(-2, 3):
            for dx in range(-2, 3):
                if site.inside(ex + dx, ey + dy):
                    near.add((ey + dy) * n + ex + dx)
    needed = set()
    kept = []
    removed = 0
    for kind, path in reversed(plan.street_paths):
        if kind != "lane":
            kept.append((kind, path))
            continue
        # The path goes from the far end to the junction with the network.
        cut = None
        for k, i in enumerate(path):
            if i in near or i in needed:
                cut = k
                break
        if cut is None:
            removed += 1
            continue
        part = path[cut:]
        needed.update(part)
        kept.append((kind, part))
    kept.reverse()
    plan.streets = set()
    plan.street_kinds = {}
    plan.street_paths = []
    for kind, path in kept:
        _add_street(plan, path, kind)
    find_inner_gates(plan)
    plan.note("prune: %d lanes removed, %d street cells" % (removed, len(plan.streets)))


STEPS = (
    ("plaza", place_plaza),
    ("region", grow_region),
    ("walls", plan_walls),
    ("gates", place_gates),
    ("streets", lay_streets),
    ("buildings", place_buildings),
    ("prune", prune_streets),
)
