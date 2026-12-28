"""The second bank of a village: a bridge in the village, over the river next to it.

The bridge is a straight deck. In the copy of the site, the cells of the deck are ground at the level of the near bank.
Thus the steps of the region, of the walls, of the gates and of the streets go over the river with no other rule.
"""
import copy

from grid import INF, component

# The number of cells on each side of the middle of the deck. The 2 border cells have the rails.
HALF = 2
# The number of street cells on each side of the middle of the deck.
STREET_HALF = 1
# The ground at this distance from the 2 ends of the deck, in cells, stays in the wall.
APPROACH = 4


class Bridge:
    """A deck: the middle cell of its first row, the step to the next row, its number of rows and its level."""

    def __init__(self, first, step, rows, height, size):
        self.first = first
        self.step = step
        self.rows = rows
        self.height = height
        across = size if step in (1, -1) else 1
        self.cells = {first + step * k + across * o for k in range(rows) for o in range(-HALF, HALF + 1)}
        self.near = first - step
        self.far = first + step * rows


def _row(site, cell, step, half):
    """The cells of a row across the step, or None when the row goes out of the site."""
    n = site.size
    x, y = cell % n, cell // n
    along = (0, 1) if step in (1, -1) else (1, 0)
    cells = [(x + along[0] * o, y + along[1] * o) for o in range(-half, half + 1)]
    return [cy * n + cx for cx, cy in cells] if all(site.inside(cx, cy) for cx, cy in cells) else None


def _solid(site, row, height):
    return row is not None and all(not site.blocked(i) and abs(site.heights[i] - height) <= 1 for i in row)


def _bridge(site, near, step, max_span):
    """The bridge from a cell of the near bank along a straight line, or None."""
    n = site.size
    height = site.heights[near]
    if not _solid(site, _row(site, near, step, STREET_HALF), height):
        return None
    wet = False
    for k in range(1, max_span + 2):
        cell = near + step * k
        if not 0 <= cell < n * n or (step in (1, -1) and cell // n != near // n):
            return None
        if _solid(site, _row(site, cell, step, STREET_HALF), height):
            return Bridge(near + step, step, k - 1, height, n) if wet else None
        row = _row(site, cell, step, HALF)
        if row is None or any(not site.water[i] and site.heights[i] > height for i in row):
            return None
        wet = wet or site.water[cell]
    return None


def find_bridge(plan, rule):
    """The bridge with the shortest way from the plaza to a far bank with `min_bank` cells of ground or more."""
    site = plan.site
    n = site.size
    limit = (plan.rule("max_rise") or {"blocks": INF})["blocks"]
    banks = {}
    best = None
    for near in plan.ranked:
        for side, step in enumerate((1, -1, n, -n)):
            if best and plan.cost[near] >= best[0]:
                break
            bridge = _bridge(site, near, step, rule["max_span"])
            if not bridge or plan.cost[bridge.far] != INF or abs(site.heights[bridge.far] - plan.plaza_height) > limit:
                continue
            key = (plan.cost[near] + bridge.rows, near, side)
            if best and key >= best[:3]:
                continue
            if bridge.far not in banks:
                bank = _bank(plan, bridge.far, limit)
                banks.update(dict.fromkeys(bank, len(bank)))
            if banks[bridge.far] >= rule["min_bank"]:
                best = key + (bridge,)
    return best and best[3]


def _bank(plan, start, limit):
    """The ground with a walk from a cell."""
    site = plan.site
    hs = site.heights
    seen = {start}
    stack = [start]
    while stack:
        i = stack.pop()
        for j in site.neighbors4(i):
            if j not in seen and not site.blocked(j) and abs(hs[j] - hs[i]) <= 1 \
                    and abs(hs[j] - plan.plaza_height) <= limit:
                seen.add(j)
                stack.append(j)
    return seen


def with_deck(site, bridge):
    """A copy of the site with the deck as ground."""
    other = copy.copy(site)
    other.heights = list(site.heights)
    other.water = list(site.water)
    other.barrier = list(site.barrier)
    for i in bridge.cells:
        other.heights[i], other.water[i], other.barrier[i] = bridge.height, False, 0
    return other


def join_banks(plan, mask, target, start, min_bank):
    """The part of a mask with the plaza, with the far bank when the mask has `min_bank` cells or more there."""
    n = plan.site.size
    bridge = plan.bridge
    mask = [m and i not in bridge.cells for i, m in enumerate(mask)]
    near = component(plan.site, mask, start)
    both = list(mask)
    for i in bridge.cells:
        both[i] = True
    for i in plan.ranked[:target]:
        if any(max(abs(i % n - end % n), abs(i // n - end // n)) <= APPROACH for end in (bridge.near, bridge.far)):
            both[i] = True
    both = component(plan.site, both, start)
    far = sum(1 for i, b in enumerate(both) if b and not near[i] and i not in bridge.cells)
    return both if far >= min_bank else near


def far_bank(plan):
    """The cells in the outer wall on the far bank."""
    inside = [v and i not in plan.bridge.cells for i, v in enumerate(plan.inside)]
    return component(plan.site, inside, plan.bridge.far)
