"""Grid helpers of the planner: distances, masks, height windows and counts."""
import math

INF = float("inf")
SQRT2 = math.sqrt(2.0)


def neighbors8(n, i):
    x, y = i % n, i // n
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
        nx, ny = x + dx, y + dy
        if 0 <= nx < n and 0 <= ny < n:
            yield ny * n + nx, (SQRT2 if dx and dy else 1.0), dx, dy


def corner_ok(site, i, j, dx, dy, step):
    """A diagonal move needs one free side cell with steps in the limit, so a 4-neighbor path exists."""
    hs = site.heights
    limit = step["blocks"] if step else None
    for k in (i + dx, i + dy * site.size):
        if site.blocked(k):
            continue
        if limit is None or (abs(hs[k] - hs[i]) <= limit and abs(hs[j] - hs[k]) <= limit):
            return True
    return False


def bfs_distance(site, sources, passable, limit=None, diagonal=False, heights=None):
    """Give the step count from the nearest source for each cell (None: not reached).

    The steps go to the 4 neighbors, or to the 8 neighbors when `diagonal` is true. With `heights`, a step goes up or
    down 1 block at most.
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
            near = (k for k, _, _, _ in neighbors8(site.size, i)) if diagonal else site.neighbors4(i)
            for j in near:
                if dist[j] is None and passable(j) and (heights is None or abs(heights[j] - heights[i]) <= 1):
                    dist[j] = d
                    nxt.append(j)
        frontier = nxt
    return dist


def dilate(n, mask, r):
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


def erode(n, mask, r):
    return [not v for v in dilate(n, [not v for v in mask], r)]


def component(site, mask, start):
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


def fill_holes(site, mask):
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


def window_range(site, sx, sy):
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


class Prefix:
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


def plaza_center(plan):
    """Give the x and y of the middle cell of the plaza."""
    x0, y0, size = plan.plaza
    return x0 + size // 2, y0 + size // 2
