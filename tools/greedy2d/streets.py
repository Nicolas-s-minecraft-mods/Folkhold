"""Streets of the plan: main streets, plots of the large buildings, streets of the bands, lanes and prune."""
import heapq
import math

from grid import INF, Prefix, bfs_distance, dilate, neighbors8, plaza_center, window_range
from placement import DIRECTIONS, Placer, type_order


def street_cost(plan):
    """Give the largest step of a street in blocks (None: no limit) and the cost of a block of climb."""
    rule = plan.rule("street_slope")
    if rule:
        return rule["max_step"], rule["slope_cost"]
    return None, plan.rules["rules"].get("street_slope", {}).get("slope_cost", 4.0)


def _street_path(plan, sources, goal_test, passable, heuristic=None, extra=None):
    """Find the cheapest 4-neighbor path from the sources to a cell that passes goal_test.

    The cost of a step is 1 plus `slope_cost` for each block of climb, and half of it on a street.
    `extra(j)` gives one more cost for the cell j.
    Rule `street_slope`: a step is `max_step` blocks or less.
    Rule `straight_streets`: each turn costs `turn_cost`. Thus a street has long straight parts.
    """
    site = plan.site
    n = site.size
    hs = site.heights
    max_step, slope_cost = street_cost(plan)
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
            if extra:
                step += extra(j)
            nc = c + step
            if nc < best.get((j, nd), INF):
                best[(j, nd)] = nc
                parent[(j, nd)] = (i, d)
                heapq.heappush(heap, (nc + (heuristic(j) if heuristic else 0.0), nc, j, nd))
    return None


def _add_street(plan, path, kind):
    """Add a center line and widen it to 3 cells.

    The street does not go on a plot.
    Rule `side_slope`: it does not go on a side cell with a step of more than `max_step` blocks. Thus a lane that ends
    on a side cell has a walk to the center line.
    """
    site = plan.site
    rule = plan.rule("side_slope")
    plan.street_paths.append((kind, path))
    for i in path:
        for j in [i] + list(site.neighbors4(i)):
            if j not in plan.occupied and plan.inside[j] and not site.blocked(j) \
                    and (j not in plan.walls[-1]["cells"] or j == i) \
                    and (not rule or abs(site.heights[j] - site.heights[i]) <= rule["max_step"]):
                if j not in plan.streets:
                    plan.streets.add(j)
                    plan.street_kinds[j] = kind


def _passable_to(plan, goal):
    """The ground of a street that goes to the gate `goal`. A street crosses the outer wall at its gate only."""
    outer = plan.walls[-1]["cells"]
    return lambda j: plan.inside[j] and not plan.site.blocked(j) and (j not in outer or j == goal)


def lay_main_streets(plan):
    """Lay one street from the plaza to each gate. A main street that crosses an inner wall makes a gate there."""
    n = plan.site.size
    plaza = set(plan.plaza_cells)
    for g in plan.gates:
        gx, gy = g % n, g // n
        path = _street_path(plan, plan.plaza_cells, lambda i, g=g: i == g, _passable_to(plan, g),
                            lambda i, gx=gx, gy=gy: 0.5 * (abs(i % n - gx) + abs(i // n - gy)))
        if path is None:
            plan.note("streets: no path with the slope limit to the gate at %d,%d" % (gx, gy))
            continue
        _add_street(plan, [i for i in path if i not in plaza], "main")


def _free_ground(plan):
    """The test of the ground of a lane: in the outer wall, 2 cells or more from a plot, out of the plaza."""
    n = plan.site.size
    outer = plan.walls[-1]["cells"]
    plaza = set(plan.plaza_cells)
    near = dilate(n, [i in plan.occupied for i in range(n * n)], 1) if plan.occupied else [False] * (n * n)
    return lambda j: plan.inside[j] and not plan.site.blocked(j) and j not in outer and j not in plaza and not near[j]


def _home_depth(plan):
    """The depth of the plot of the most common home. The spaces between the streets come from it."""
    data = plan.buildings_data
    return data["types"][data["filler"]]["footprint"][1]


def reserve_large_plots(plan):
    """Give the large buildings their plots, before the lanes cut the ground.

    Rule `large_plots`: a type is large when its footprint is `factor` times the footprint of the home or more. A large
    building takes a plot with its entrance on a street. When no plot is free there, it takes a plot on free ground,
    `reach` cells or less from a street, and a lane goes to its entrance.
    """
    rule = plan.rule("large_plots")
    if not rule:
        return
    data = plan.buildings_data
    types = data["types"]
    area = {t: types[t]["footprint"][0] * types[t]["footprint"][1] for t in types}
    placer = Placer(plan)
    for name in type_order(types):
        want = plan.targets_by_type[name]
        if name == data["filler"] or not want or area[name] < rule["factor"] * area[data["filler"]]:
            continue
        placed = 0
        for cand in placer.street_candidates(name):
            if placed >= want:
                break
            if placer.fits(name, cand):
                placer.place(name, cand)
                placed += 1
        while placed < want and place_with_lane(plan, name, rule["reach"], 3):
            placed += 1
            placer = Placer(plan)
        plan.note("large plots: %s %d of %d" % (name, placed, want))


def place_with_lane(plan, name, reach, step, types=None):
    """Place a building on free ground and lay a lane from its entrance to a street. Give False when none fits.

    The search tests a position every `step` cells. `types` replaces the building types of the plan.
    """
    placer = Placer(plan)
    placer.types = types or placer.types
    ground = _free_ground(plan)
    plaza = set(plan.plaza_cells)
    dist = bfs_distance(plan.site, sorted(plan.streets) + plan.plaza_cells, ground, limit=reach)
    found = placer.ground_candidates(name, step, lambda e: dist[e] is not None and ground(e))
    # The length of the lane is a part of the cost of a candidate.
    found = sorted((cand[0] + dist[cand[7]],) + cand[1:] for cand in found)
    tries = 0
    for cand in found:
        if tries >= 20:
            break
        if not placer.fits(name, cand):
            continue
        tries += 1
        _, _, _, x0, y0, sx, sy, e, _ = cand
        n = plan.site.size

        def off_plot(j):
            return not (x0 - 1 <= j % n <= x0 + sx and y0 - 1 <= j // n <= y0 + sy)

        path = _street_path(plan, [e], lambda i: i in plan.streets or i in plaza,
                            lambda j: j in plaza or ground(j) and off_plot(j))
        if path is not None and len(path) <= 2 * reach:
            placer.place(name, cand)
            _add_street(plan, path, "lane")
            return True
    return False


def lay_streets(plan):
    """Lay the streets of the bands, then the lanes, then find the gates of the inner walls."""
    _lay_ring_streets(plan)
    _lay_band_streets(plan)
    _lay_lanes(plan)
    find_inner_gates(plan)
    plan.note("streets: %d cells" % len(plan.streets))


def _lay_ring_streets(plan):
    """Rule `ring_street`: in each band between 2 walls, a street at `offset` cells from the inner wall.

    A part with a step above the street limit is cut out.
    """
    site = plan.site
    n = site.size
    hs = site.heights
    ring = plan.rule("ring_street")
    if ring and len(plan.walls) > 1:
        for k in range(1, len(plan.walls)):
            band = [plan.walls[k]["mask"][i] and not plan.walls[k - 1]["mask"][i] for i in range(n * n)]
            sources = [i for i in plan.walls[k - 1]["cells"]]
            dist = bfs_distance(site, sources, lambda j: band[j] and not site.blocked(j)
                                and j not in plan.walls[k]["cells"], limit=ring["offset"] + 1, diagonal=True)
            line = {i for i in range(n * n) if dist[i] == ring["offset"]}
            max_step, _ = street_cost(plan)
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
                    for b in neighbors8(n, a):
                        if b[0] in line and b[0] not in seen:
                            seen.add(b[0])
                            stack.append(b[0])
                touches = any(j in plan.streets for a in part for j in site.neighbors4(a))
                if len(part) >= 10 and touches:
                    _add_street(plan, sorted(part), "ring")
                    kept += len(part)
            plan.note("ring street %d: %d of %d cells kept" % (k, kept, len(line)))


def _lay_band_streets(plan):
    """Rule `band_street`: in each band between 2 walls, a street that connects the main streets.

    The street is a path search from each main street to the next one around the plaza. It obeys the slope limit. The
    line at `offset` cells from the inner wall (`auto`: the depth of a home plus 4) is the cheapest ground. Each cell
    away from this line costs `off_line`. Thus the street goes around a cliff and does not stop.
    """
    rule = plan.rule("band_street")
    if not rule:
        return
    site = plan.site
    n = site.size
    cx, cy = plaza_center(plan)
    offset = _home_depth(plan) + 4 if rule["offset"] == "auto" else rule["offset"]
    ground = _free_ground(plan)
    turn = 2 * math.pi

    def angle(i):
        return math.atan2(i // n - cy, i % n - cx) % turn

    for k in range(1, len(plan.walls)):
        inner = plan.walls[k - 1]
        band = plan.walls[k]["mask"]
        dist = bfs_distance(site, sorted(inner["cells"]), lambda j: band[j] and not inner["mask"][j], diagonal=True)
        anchors = set()
        for kind, path in plan.street_paths:
            cells = [i for i in path if kind == "main" and dist[i] and ground(i)]
            if cells:
                anchors.add(min(cells, key=lambda i: (abs(dist[i] - offset), i)))
        anchors = sorted(anchors, key=angle)
        joined = 0
        for a, b in zip(anchors, anchors[1:] + anchors[:1]):
            if a == b:
                continue
            # The path stays in the sector between the 2 main streets, with a margin of 15 degrees.
            start, width = angle(a) - turn / 24, (angle(b) - angle(a)) % turn + turn / 12
            path = _street_path(plan, [a], lambda i, b=b: i == b,
                                lambda j, s=start, w=width: dist[j] and ground(j) and (angle(j) - s) % turn <= w,
                                extra=lambda j: rule["off_line"] * abs(dist[j] - offset))
            if path is not None:
                _add_street(plan, path, "band")
                joined += 1
        plan.note("band street %d: %d of %d parts" % (k, joined, len(anchors) if len(anchors) > 1 else 0))


def _lay_lanes(plan):
    """Rule `lanes`: a lane from the cell that is farthest from all streets, until each cell is near a street.

    The limit is `access_depth` cells (`auto`: the depth of a home plus 2, thus 2 rows of homes between 2 lanes), or
    `max_lanes` lanes. A lane can cross an inner wall: the crossing is a gate of the inner wall.
    """
    lanes = plan.rule("lanes")
    if not lanes:
        return
    site = plan.site
    n = site.size
    plaza = set(plan.plaza_cells)
    inner_cells = set()
    for wall in plan.walls[:-1]:
        inner_cells |= wall["cells"]
    depth = _home_depth(plan) + 2 if lanes["access_depth"] == "auto" else lanes["access_depth"]
    ground = _free_ground(plan)
    flat = Prefix(n, [not ground(i) or i in inner_cells for i in range(n * n)])
    rng9 = window_range(site, 9, 9)
    tried = set()
    added = 0
    while added < lanes["max_lanes"]:
        dist = bfs_distance(site, list(plan.streets) + plan.plaza_cells, ground)
        far = sorted((-(dist[i]), i) for i in range(n * n)
                     if dist[i] is not None and dist[i] > depth and i not in tried)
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
                if dist[j] is not None and abs(j % n - sx) + abs(j // n - sy) <= depth:
                    tried.add(j)
            continue
        _add_street(plan, path, "lane")
        added += 1
    plan.note("lanes: %d" % added)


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


def prune_streets(plan):
    """Remove the ends of the lanes that serve no building.

    Rule `prune_lanes`: a lane keeps the part from its junction to the last cell near the door of a building (2 cells
    or less from the end of the short path of the entrance).
    Rule `joined_lanes`: the part also goes to each junction with the side of the lane. Thus the network stays in one
    part.
    A lane that serves no building and holds no junction of a kept lane goes away. The planner then widens the kept
    center lines again.
    """
    rule = plan.rule("prune_lanes")
    if not rule:
        return
    joined = plan.rule("joined_lanes")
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
        if joined:
            # The path can end on the side of the other street: its center line is on a neighbor cell.
            needed.update(site.neighbors4(part[-1]))
        kept.append((kind, part))
    kept.reverse()
    plan.streets = set()
    plan.street_kinds = {}
    plan.street_paths = []
    for kind, path in kept:
        _add_street(plan, path, kind)
    find_inner_gates(plan)
    plan.note("prune: %d lanes removed, %d street cells" % (removed, len(plan.streets)))
