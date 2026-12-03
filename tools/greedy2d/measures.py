"""Measures of a plan of the 2D greedy prototype.

The walk measures use a path search on the grid. A walker moves to the 8 neighbor cells. A diagonal move costs
1.414 and needs the 2 side cells free. A step between 2 cells is `walk_step` blocks or less. A walker does not cross
water, a barrier, a building or a wall cell. A street cell on a wall is a gate, and the walker crosses it.
"""
import heapq
import math

INF = float("inf")
HOMES = ("detached_home", "apartment")


def walk_grid(plan):
    """Give the passable flag of each cell for a walker."""
    site = plan.site
    n = site.size
    passable = [not site.blocked(i) for i in range(n * n)]
    for wall in plan.walls:
        for i in wall["cells"]:
            if i not in plan.streets:
                passable[i] = False
    for b in plan.buildings:
        for y in range(b["y"], b["y"] + b["h"]):
            for x in range(b["x"], b["x"] + b["w"]):
                passable[y * n + x] = False
    for g in plan.gates + plan.inner_gates:
        passable[g] = True
    return passable


def walk_distance(site, passable, sources, walk_step=1):
    """Dijkstra from the sources on the walk grid. Give the walk length to each cell (inf: no path)."""
    n = site.size
    hs = site.heights
    dist = [INF] * (n * n)
    heap = []
    for s in sources:
        if passable[s]:
            dist[s] = 0.0
            heap.append((0.0, s))
    heapq.heapify(heap)
    while heap:
        d, i = heapq.heappop(heap)
        if d > dist[i]:
            continue
        x, y = i % n, i // n
        for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
            nx, ny = x + dx, y + dy
            if not (0 <= nx < n and 0 <= ny < n):
                continue
            j = ny * n + nx
            if not passable[j] or abs(hs[j] - hs[i]) > walk_step:
                continue
            if dx and dy:
                if not passable[y * n + nx] or not passable[ny * n + x]:
                    continue
                nd = d + math.sqrt(2.0)
            else:
                nd = d + 1.0
            if nd < dist[j]:
                dist[j] = nd
                heapq.heappush(heap, (nd, j))
    return dist


def _stats(values):
    if not values:
        return {"count": 0, "mean": None, "p90": None, "max": None}
    v = sorted(values)
    return {"count": len(v), "mean": round(sum(v) / len(v), 1), "p90": round(v[min(len(v) - 1, int(0.9 * len(v)))], 1),
            "max": round(v[-1], 1)}


def door_street(plan, building):
    """Give the cell where the short path from the entrance meets the street (the entrance with no setback)."""
    n = plan.site.size
    dx, dy = {"N": (0, -1), "E": (1, 0), "S": (0, 1), "W": (-1, 0)}[building["facing"]]
    return building["entrance"] + (dy * n + dx) * building.get("setback", 0)


def has_street_access(plan, building):
    """True when the short path from the entrance ends on a street cell, or when the entrance touches a street."""
    e = building["entrance"]
    if door_street(plan, building) in plan.streets or e in plan.streets:
        return True
    return any(j in plan.streets for j in plan.site.neighbors4(e))


def palisade_climb(plan, wall):
    """Sum of the height steps between neighbor palisade cells (each pair one time)."""
    site = plan.site
    n = site.size
    total = 0
    for i in wall["palisade"]:
        x = i % n
        for j in (i + 1 if x < n - 1 else None, i + n if i + n < n * n else None):
            if j is not None and j in wall["palisade"]:
                total += abs(site.heights[j] - site.heights[i])
    return total


def measure(plan):
    """Give the measures of a plan as a dict that json can write."""
    site = plan.site
    n = site.size
    step_rule = plan.rule("max_step")
    walk_step = step_rule["blocks"] if step_rule else 1
    passable = walk_grid(plan)
    for b in plan.buildings:
        passable[b["entrance"]] = True
    from_plaza = walk_distance(site, passable, plan.plaza_cells, walk_step)
    from_gates = walk_distance(site, passable, plan.gates, walk_step) if plan.gates else [INF] * (n * n)
    cx = plan.plaza[0] + plan.plaza[2] // 2
    cy = plan.plaza[1] + plan.plaza[2] // 2

    by_type = {}
    for t, want in plan.targets_by_type.items():
        by_type[t] = {"target": want, "placed": 0}
    for b in plan.buildings:
        by_type.setdefault(b["type"], {"target": 0, "placed": 0})["placed"] += 1
    access = [has_street_access(plan, b) for b in plan.buildings]

    homes = [b for b in plan.buildings if b["type"] in HOMES]
    plaza_walk, gate_walk, detour = [], [], []
    no_plaza = no_gate = 0
    for b in homes:
        e = b["entrance"]
        if from_plaza[e] == INF:
            no_plaza += 1
        else:
            plaza_walk.append(from_plaza[e])
            straight = math.hypot(e % n - cx, e // n - cy) - plan.plaza[2] / 2.0
            if straight > 5:
                detour.append(from_plaza[e] / straight)
        if from_gates[e] == INF:
            no_gate += 1
        else:
            gate_walk.append(from_gates[e])

    inside = sum(1 for v in plan.inside if v) if plan.inside else 0
    built = sum(b["w"] * b["h"] for b in plan.buildings)
    streets_inside = sum(1 for i in plan.streets if plan.inside[i])
    bands = []
    for k, wall in enumerate(plan.walls):
        mask = wall["mask"]
        prev = plan.walls[k - 1]["mask"] if k else None
        cells = sum(1 for i in range(n * n) if mask[i] and not (prev and prev[i]))
        area = 0
        for b in plan.buildings:
            i = (b["y"] + b["h"] // 2) * n + b["x"] + b["w"] // 2
            if mask[i] and not (prev and prev[i]):
                area += b["w"] * b["h"]
        bands.append({"cells": cells, "cover": round(area / cells, 3) if cells else 0.0})
    hs = site.heights
    max_street_step = 0
    for kind, path in plan.street_paths:
        for a, b in zip(path, path[1:]):
            max_street_step = max(max_street_step, abs(hs[a] - hs[b]))
    walls = []
    for wall in plan.walls:
        walls.append({"palisade": len(wall["palisade"]), "natural": len(wall["natural"]),
                      "palisade_climb": palisade_climb(plan, wall)})
    return {
        "site": site.name,
        "seed": site.seed,
        "level": plan.level,
        "rules": plan.rules["name"],
        "buildings": len(plan.buildings),
        "buildings_by_type": by_type,
        "missing": sum(max(0, v["target"] - v["placed"]) for v in by_type.values()),
        "street_access_share": round(sum(access) / len(access), 3) if access else 0.0,
        "homes": len(homes),
        "walk_to_plaza": _stats(plaza_walk),
        "walk_to_gate": _stats(gate_walk),
        "detour_to_plaza": _stats(detour),
        "homes_with_no_walk_to_plaza": no_plaza,
        "homes_with_no_walk_to_gate": no_gate,
        "walled_cells": inside,
        "walled_share_built": round(built / inside, 3) if inside else 0.0,
        "walled_share_used": round((built + streets_inside + len(plan.plaza_cells)) / inside, 3) if inside else 0.0,
        "bands": bands,
        "walls": walls,
        "gates": len(plan.gates),
        "inner_gates": len(plan.inner_gates),
        "street_cells": len(plan.streets),
        "max_street_step": max_street_step,
        "log": plan.log,
    }
