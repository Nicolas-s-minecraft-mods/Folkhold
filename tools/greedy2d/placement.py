"""Placement of the buildings on their plots.

A `Placer` reads the state of the plan at its creation: the ground, the walls, the streets and the plots in use. It
gives the candidates of a building type, tests them and puts a building on its plot. The step of the large plots and
the step of the buildings use the same class.
"""
from grid import INF, Prefix, bfs_distance, dilate, window_range

DIRECTIONS = {"N": (0, -1), "E": (1, 0), "S": (0, 1), "W": (-1, 0)}
GAP = 1


def _rect(facing, ex, ey, sx, sy):
    """Give the top-left cell of a footprint from its entrance cell and its facing (the side with the entrance)."""
    if facing == "N":
        return ex - sx // 2, ey + 1
    if facing == "S":
        return ex - sx // 2, ey - sy
    if facing == "W":
        return ex + 1, ey - sy // 2
    return ex - sx, ey - sy // 2


def _door(facing, x0, y0, sx, sy):
    """Give the cell in front of the middle of the entrance side."""
    if facing == "N":
        return x0 + sx // 2, y0 - 1
    if facing == "S":
        return x0 + sx // 2, y0 + sy
    if facing == "W":
        return x0 - 1, y0 + sy // 2
    return x0 + sx, y0 + sy // 2


def _distance(a, b):
    """Distance between the nearest cells of 2 rectangles: 1 when they touch, 0 when they overlap."""
    dx = max(b["x"] - (a["x"] + a["w"]), a["x"] - (b["x"] + b["w"]), -1) + 1
    dy = max(b["y"] - (a["y"] + a["h"]), a["y"] - (b["y"] + b["h"]), -1) + 1
    return max(dx, dy, 0)


def type_order(types):
    """The names of the types in the order of the placement."""
    return sorted(types, key=lambda t: (types[t].get("priority", 99), t))


def water_distance(site):
    """The distance of each dry cell to the water, 40 cells at most."""
    return bfs_distance(site, [i for i in range(site.size ** 2) if site.water[i]], lambda j: not site.water[j],
                        limit=40)


class Placer:
    """Candidates and plots of the building types, for the state of the plan at the creation of the object.

    Rule `street_access`: the entrance is on a street, or `setback` cells or less from it. Off: the candidates are all
    the footprints on a grid of 2 cells.
    Rule `building_slope`: the height range of the footprint is `max_slope` of the type or less. With
    `long_side` and `long_step`, the limit goes up 1 block for each `long_step` cells of the longest side above
    `long_side`. The game then needs a base or a terrace under the building.
    Rule `placement_rules`: the distances of the type (plaza, gate, water).
    Rule `neighbor_rules`: the `avoid` rule of the type.
    Rule `pack`: a candidate with more blocked cells around it comes first (`weight` cells of cost at most).
    Rule `gate_rows`: no plot is `reach` cells or less from a gate, on the 2 axes. The rows of the gate go there.
    Rule `floor_gap`: the height difference between the ground of the footprint and the street at the entrance is `max`
    blocks or less.
    Rule `plaza_frontage`: an entrance on the edge of the plaza is an entrance on a street.
    """

    def __init__(self, plan):
        self.plan = plan
        site = self.site = plan.site
        n = site.size
        self.types = plan.buildings_data["types"]
        self.access = plan.rule("street_access")
        self.slope = plan.rule("building_slope")
        self.placing = plan.rule("placement_rules")
        self.neighbors = plan.rule("neighbor_rules")
        self.pack = plan.rule("pack")
        self.floor = plan.rule("floor_gap")
        self._gate = None
        self._water = None
        self._ranges = {}
        walls = set()
        for wall in plan.walls:
            walls |= wall["cells"]
        near_wall = dilate(n, [i in walls for i in range(n * n)], 1)
        rows = plan.rule("gate_rows")
        gates = set(plan.gates) if rows else set()
        near_gate = dilate(n, [i in gates for i in range(n * n)], rows["reach"] if rows else 0)
        plaza = set(plan.plaza_cells)
        self.frontage = plan.streets | plaza if plan.rule("plaza_frontage") else plan.streets
        self.bad = [not plan.inside[i] or site.blocked(i) or near_wall[i] or near_gate[i]
                    or i in plan.streets or i in plaza or i in plan.occupied for i in range(n * n)]
        self.prefix = Prefix(n, self.bad)

    def gate_distance(self, i):
        if self._gate is None:
            plan = self.plan
            self._gate = bfs_distance(plan.site, plan.gates, lambda j: plan.inside[j])
        return self._gate[i]

    def water_distance(self, i):
        if self._water is None:
            self._water = water_distance(self.site)
        return self._water[i]

    def street_candidates(self, name, footprint=None):
        """The candidates with the entrance on a street, the best candidate first.

        `footprint` replaces the footprint of the type.
        """
        n = self.site.size
        w, d = footprint or self.types[name]["footprint"]
        anchors = []
        edges = sorted(i for i in self.frontage if any(j not in self.frontage for j in self.site.neighbors4(i)))
        for facing in "NESW":
            sx, sy = (w, d) if facing in "NS" else (d, w)
            ox, oy = DIRECTIONS[facing]
            # A plot can have its entrance in line with 2 edges of a street. The nearest edge gives its path.
            for setback in range(self.access.get("setback", 1) + 1):
                for s in edges:
                    # The entrance cell is the street cell, or the cell between the street and the footprint.
                    x0, y0 = _rect(facing, s % n - ox * setback, s // n - oy * setback, sx, sy)
                    anchors.append((facing, sx, sy, x0, y0, setback))
        return self._select(name, anchors, self._on_street)

    def ground_candidates(self, name, step, allowed, footprint=None):
        """The candidates on a grid of `step` cells. `allowed(e)` tests the entrance cell."""
        n = self.site.size
        w, d = footprint or self.types[name]["footprint"]
        anchors = []
        for facing in "NESW":
            sx, sy = (w, d) if facing in "NS" else (d, w)
            for y0 in range(0, n - sy, step):
                for x0 in range(0, n - sx, step):
                    anchors.append((facing, sx, sy, x0, y0, 0))
        return self._select(name, anchors, lambda facing, ex, ey, setback: allowed(ey * n + ex))

    def candidates(self, name, footprint=None):
        if self.access:
            return self.street_candidates(name, footprint)
        return self.ground_candidates(name, 2, lambda e: not self.bad[e] or e in self.plan.streets, footprint)

    def _on_street(self, facing, ex, ey, setback):
        """True when the entrance is on a street, or when a short path of free cells goes to a street."""
        n = self.site.size
        if setback == 0:
            return ey * n + ex in self.frontage
        ox, oy = DIRECTIONS[facing]
        path = [(ey + oy * k) * n + ex + ox * k for k in range(setback)]
        fx, fy = ex + ox * setback, ey + oy * setback
        return not any(c in self.frontage or self.bad[c] for c in path) and self.site.inside(fx, fy) \
            and fy * n + fx in self.frontage

    def _select(self, name, anchors, entrance_ok):
        """Keep the anchors that obey the rules of the type. Sort them by the preference of the type."""
        site = self.site
        n = site.size
        t = self.types[name]
        result = []
        seen = set()
        for facing, sx, sy, x0, y0, setback in anchors:
            key = (facing, x0, y0)
            if key in seen:
                continue
            seen.add(key)
            if self.prefix.count(x0, y0, sx, sy):
                continue
            if self.slope:
                if (sx, sy) not in self._ranges:
                    self._ranges[(sx, sy)] = window_range(site, sx, sy)
                if self._ranges[(sx, sy)][y0 * n + x0] > self._slope_limit(t, max(sx, sy)):
                    continue
            ex, ey = _door(facing, x0, y0, sx, sy)
            if not site.inside(ex, ey) or not entrance_ok(facing, ex, ey, setback):
                continue
            e = ey * n + ex
            centre = (y0 + sy // 2) * n + x0 + sx // 2
            if self.placing and not self._distances_ok(t.get("rules", {}), x0, y0, sx, sy, e, centre):
                continue
            if self.floor and self._floor_gap(facing, x0, y0, sx, sy, ex, ey, setback) > self.floor["max"]:
                continue
            score = self._preference(t.get("prefer", "plaza"), e, centre)
            if self.pack:
                # Free cells in a ring of 2 cells around the footprint: a footprint against a street, a wall or the
                # edge of the ground leaves no strip of ground that is too thin for a building.
                ring = self.prefix.count(x0 - 2, y0 - 2, sx + 4, sy + 4) - self.prefix.count(x0, y0, sx, sy)
                total = (sx + 4) * (sy + 4) - sx * sy
                score -= self.pack["weight"] * ring / total
            result.append((score, y0 * n + x0, facing, x0, y0, sx, sy, e, setback))
        result.sort()
        return result

    def _floor_gap(self, facing, x0, y0, sx, sy, ex, ey, setback):
        """The largest height difference between the ground of a footprint and the street at its entrance.

        Near the plaza, a street goes up or down 1 block at most for each cell away from the plaza.
        """
        n = self.site.size
        ox, oy = DIRECTIONS[facing]
        x, y = ex + ox * setback, ey + oy * setback
        px, py, size = self.plan.plaza
        away = max(0, px - x, x - (px + size - 1), py - y, y - (py + size - 1))
        height = self.plan.plaza_height
        floor = min(max(self.site.heights[y * n + x], height - away), height + away)
        return max(abs(self.site.heights[z * n + c] - floor) for z in range(y0, y0 + sy) for c in range(x0, x0 + sx))

    def _slope_limit(self, t, side):
        limit = t.get("max_slope", 3)
        if "long_side" in self.slope:
            limit += max(0, side - self.slope["long_side"]) // self.slope["long_step"]
        return limit

    def _distances_ok(self, rules, x0, y0, sx, sy, e, centre):
        site = self.site
        cost = self.plan.cost
        c = cost[e] if cost[e] != INF else cost[centre]
        if "max_plaza_distance" in rules and not c <= rules["max_plaza_distance"]:
            return False
        if "min_plaza_distance" in rules and c < rules["min_plaza_distance"]:
            return False
        if "max_gate_distance" in rules:
            gd = self.gate_distance(e)
            if gd is None or gd > rules["max_gate_distance"]:
                return False
        if "max_water_distance" in rules:
            sides = [(x0 - 1, y0 + sy // 2), (x0 + sx, y0 + sy // 2), (x0 + sx // 2, y0 - 1), (x0 + sx // 2, y0 + sy)]
            near = [self.water_distance(site.index(x, y)) for x, y in sides if site.inside(x, y)]
            near = [d for d in near if d is not None]
            if not near or min(near) > rules["max_water_distance"]:
                return False
        return True

    def _preference(self, prefer, e, centre):
        cost = self.plan.cost
        base = cost[centre] if cost[centre] != INF else cost[e]
        if base == INF:
            base = 1e6
        if prefer == "gate":
            gd = self.gate_distance(e)
            return gd if gd is not None else 1e6
        if prefer == "water":
            wd = self.water_distance(centre)
            return wd if wd is not None else 1e6
        return -base if prefer in ("edge", "wall") else base

    def fits(self, name, cand):
        """True when no plot is in the way and the `avoid` rules are good."""
        n = self.site.size
        occupied = self.plan.occupied
        _, _, facing, x0, y0, sx, sy, e, setback = cand
        for y in range(y0 - GAP, y0 + sy + GAP):
            for x in range(x0 - GAP, x0 + sx + GAP):
                if self.site.inside(x, y) and y * n + x in occupied:
                    return False
        ox, oy = DIRECTIONS[facing]
        if any(e + (oy * n + ox) * k in occupied for k in range(max(1, setback))):
            return False
        if self.neighbors:
            box = {"x": x0, "y": y0, "w": sx, "h": sy}
            for b in self.plan.buildings:
                for one, other in ((name, b["type"]), (b["type"], name)):
                    avoid = self.types[one].get("rules", {}).get("avoid")
                    if avoid and other in avoid["types"] and _distance(box, b) < avoid["distance"]:
                        return False
        return True

    def place(self, name, cand, spare=False):
        """Put the building on its plot. A spare plot is free ground for a later home."""
        n = self.site.size
        _, _, facing, x0, y0, sx, sy, e, setback = cand
        self.plan.occupied.update(y * n + x for y in range(y0, y0 + sy) for x in range(x0, x0 + sx))
        ox, oy = DIRECTIONS[facing]
        self.plan.occupied.update(e + (oy * n + ox) * k for k in range(setback))
        self.plan.buildings.append({"type": name, "x": x0, "y": y0, "w": sx, "h": sy, "facing": facing,
                                    "entrance": e, "setback": setback, "spare": spare, "tier": 1})


def _all_candidates(placer, name, small):
    """The candidates of a type. With `small`, the small plots come after all the large plots."""
    found = placer.candidates(name)
    if small and "small_footprint" in placer.types[name]:
        found += placer.candidates(name, placer.types[name]["small_footprint"])
    return found


def _place_first(placer, name, found, count):
    """Place `count` buildings or less on the first candidates that fit. Give the number of buildings."""
    placed = 0
    for cand in found:
        if placed >= count:
            break
        if placer.fits(name, cand):
            placer.place(name, cand)
            placed += 1
    return placed


def _on_any_ground(t, max_slope):
    """The type with no limit for its distances to the plaza and to a gate, and with a higher slope limit."""
    limits = ("min_plaza_distance", "max_plaza_distance", "max_gate_distance")
    rules = {key: value for key, value in t.get("rules", {}).items() if key not in limits}
    return dict(t, rules=rules, max_slope=max(t.get("max_slope", 3), max_slope))


def _place_with_lanes(plan, types, name, count, full):
    """Place `count` buildings or less on free ground, each with a new lane. Give the number of buildings.

    `full` has the footprints with no plot on the free ground.
    """
    from streets import find_inner_gates, place_with_lane  # streets.py imports this module

    key = tuple(types[name]["footprint"])
    dry = "max_water_distance" not in types[name].get("rules", {})
    reach = plan.rule("any_ground")["lane_reach"]
    placed = 0
    while placed < count and key not in full:
        if not place_with_lane(plan, name, reach, 1, types):
            if dry:
                full.add(key)
            break
        placed += 1
    if placed:
        find_inner_gates(plan)
    return placed


def place_buildings(plan):
    """Place the buildings that have no plot yet, type by type, in the order of priority.

    The planner sorts the candidates by the preference of the type and places the first candidates that fit.
    Rule `small_footprints`: when no plot is free for the footprint of a type, its `small_footprint` takes the place.
    Rule `any_ground`: when no plot is free in the limits of a type, the best plot out of these limits takes its place.
    The height range of this plot is `max_slope` of the rule or less. A type of the water stays near the water.
    When no such plot is free along the streets, the building goes on free ground. A new lane of `lane_reach` cells or
    less from a street goes to its entrance.
    Rule `fill_band`: after the targets, add plots of the filler type until the plots cover `cover` of the walled area.
    """
    data = plan.buildings_data
    fill = plan.rule("fill_band")
    small = plan.rule("small_footprints")
    loose = plan.rule("any_ground")
    placer = Placer(plan)
    filler = data.get("filler")
    pool = []
    full = set()
    for name in type_order(data["types"]):
        want = plan.targets_by_type[name]
        placed = sum(1 for b in plan.buildings if b["type"] == name)
        if placed >= want and name != filler:
            continue
        found = _all_candidates(placer, name, small)
        if name == filler:
            pool = found
        placed += _place_first(placer, name, found, want - placed)
        if loose and placed < want:
            limits = placer.types
            placer.types = types = dict(limits, **{name: _on_any_ground(limits[name], loose["max_slope"])})
            found = _all_candidates(placer, name, small)
            placer.types = limits
            placed += _place_first(placer, name, found, want - placed)
            lanes = _place_with_lanes(plan, types, name, want - placed, full)
            if lanes:
                placed += lanes
                placer = Placer(plan)
                pool = _all_candidates(placer, filler, small) if filler else pool
        if placed < want:
            plan.note("buildings: %s %d of %d" % (name, placed, want))
    if fill and filler:
        inside_cells = sum(1 for v in plan.inside if v)
        area = sum(b["w"] * b["h"] for b in plan.buildings)
        added = 0
        for cand in pool:
            if area >= fill["cover"] * inside_cells:
                break
            if placer.fits(filler, cand):
                placer.place(filler, cand, spare=True)
                area += cand[5] * cand[6]
                added += 1
        plan.note("fill: %d more %s" % (added, filler))
    plan.note("buildings: %d" % len(plan.buildings))
