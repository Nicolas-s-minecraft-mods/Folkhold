"""Site model of the 2D greedy prototype (the terrain).

A site is a square grid of cells. One cell is one block. Each cell has a height in blocks, a water flag and a barrier
code. The seeded generator makes a site from a preset name. The same preset and the same seed give the same site.
"""
import math
import random

# Barrier codes of a cell.
NONE = 0
CLIFF = 1
CREVASSE = 2

PRESETS = ("flat", "slope", "mountain", "river", "coast", "crevasse")

# Water level of the river and the coast presets.
WATER_LEVEL = 62


class Site:
    """A height grid with water and natural barriers.

    The grids are flat lists. The index of the cell (x, y) is y * size + x.
    """

    def __init__(self, size, heights, water, barrier, name="custom", seed=0, cliff_drop=3):
        self.size = size
        self.heights = heights
        self.water = water
        self.barrier = barrier
        self.name = name
        self.seed = seed
        self.cliff_drop = cliff_drop

    def index(self, x, y):
        return y * self.size + x

    def inside(self, x, y):
        return 0 <= x < self.size and 0 <= y < self.size

    def height(self, x, y):
        return self.heights[y * self.size + x]

    def neighbors4(self, i):
        """Give the indexes of the 4 neighbors of the cell i that are in the grid."""
        n = self.size
        x, y = i % n, i // n
        if x > 0:
            yield i - 1
        if x < n - 1:
            yield i + 1
        if y > 0:
            yield i - n
        if y < n - 1:
            yield i + n

    def blocked(self, i):
        """A cell with water or a barrier is not ground for a building or a street."""
        return self.water[i] or self.barrier[i] != NONE

    def summary(self):
        cells = self.size * self.size
        return {
            "name": self.name,
            "seed": self.seed,
            "size": self.size,
            "min_height": min(self.heights),
            "max_height": max(self.heights),
            "water_cells": sum(1 for w in self.water if w),
            "cliff_cells": sum(1 for b in self.barrier if b == CLIFF),
            "crevasse_cells": sum(1 for b in self.barrier if b == CREVASSE),
            "cells": cells,
        }


class _Noise:
    """Seeded value noise with smooth steps between the lattice points."""

    def __init__(self, rng, size, period, octaves=3):
        self.layers = []
        for octave in range(octaves):
            p = max(2.0, period / (2 ** octave))
            count = int(size / p) + 3
            values = [rng.uniform(-1.0, 1.0) for _ in range(count * count)]
            self.layers.append((p, count, values, 0.5 ** octave))
        self.norm = sum(layer[3] for layer in self.layers)

    def at(self, x, y):
        total = 0.0
        for p, count, values, weight in self.layers:
            fx, fy = x / p, y / p
            ix, iy = int(fx), int(fy)
            tx, ty = fx - ix, fy - iy
            tx = tx * tx * (3 - 2 * tx)
            ty = ty * ty * (3 - 2 * ty)
            a = values[iy * count + ix]
            b = values[iy * count + ix + 1]
            c = values[(iy + 1) * count + ix]
            d = values[(iy + 1) * count + ix + 1]
            top = a + (b - a) * tx
            bottom = c + (d - c) * tx
            total += (top + (bottom - top) * ty) * weight
        return total / self.norm


def _terrace(value, step, steep):
    """Cut a height into flat shelves. The part `steep` of each step is a steep face."""
    base = math.floor(value / step) * step
    f = (value - base) / step
    flat = 1.0 - steep
    if f < flat:
        return base + f / flat * step * 0.1
    return base + step * 0.1 + (f - flat) / steep * step * 0.9


def mark_cliffs(size, heights, barrier, cliff_drop):
    """Mark as a cliff each cell that is `cliff_drop` blocks or more above a 4-neighbor.

    The top cell of the face is the cliff. A crevasse cell keeps its code.
    """
    for y in range(size):
        for x in range(size):
            i = y * size + x
            if barrier[i] != NONE:
                continue
            h = heights[i]
            for nx, ny in ((x - 1, y), (x + 1, y), (x, y - 1), (x, y + 1)):
                if 0 <= nx < size and 0 <= ny < size and h - heights[ny * size + nx] >= cliff_drop:
                    barrier[i] = CLIFF
                    break


def generate(preset, seed, size=200, cliff_drop=3):
    """Make a site from a preset name and a seed."""
    if preset not in PRESETS:
        raise ValueError("unknown preset: %s (known: %s)" % (preset, ", ".join(PRESETS)))
    rng = random.Random("%s:%d" % (preset, seed))
    angle = rng.uniform(0, 2 * math.pi)
    dx, dy = math.cos(angle), math.sin(angle)
    noise = _Noise(rng, size, 48)
    fine = _Noise(rng, size, 20, octaves=2)
    line = _Noise(rng, size * 2, 40, octaves=2)
    phase = rng.uniform(0, 2 * math.pi)
    c = size / 2.0
    heights = [0] * (size * size)
    water = [False] * (size * size)
    barrier = [NONE] * (size * size)
    for y in range(size):
        for x in range(size):
            i = y * size + x
            along = (x - c) * dx + (y - c) * dy
            across = -(x - c) * dy + (y - c) * dx
            n = noise.at(x, y)
            if preset == "flat":
                h = 64 + 2.5 * n
            elif preset == "slope":
                h = 66 + 0.12 * along + 4 * n
            elif preset == "mountain":
                base = 80 + 0.35 * along + 10 * n + 3 * fine.at(x, y)
                h = _terrace(base, 8, 0.2)
            elif preset == "river":
                h = 67 + 3 * n + 0.04 * along
                centre = 0.18 * size * math.sin(along / 40.0 + phase) + 10 * line.at(along + size, 3)
                dist = abs(across - centre)
                if dist < 5 + 1.5 * fine.at(x, y):
                    water[i] = True
                    h = WATER_LEVEL
                else:
                    h = max(WATER_LEVEL + 1, h - max(0.0, 5.0 - (dist - 5) * 0.25))
            elif preset == "coast":
                h = WATER_LEVEL + 0.22 * (along + 0.25 * size) + 5 * n + 2 * line.at(across + size, 5)
                if h < WATER_LEVEL:
                    water[i] = True
                    h = WATER_LEVEL
            else:  # crevasse
                h = 65 + 0.05 * along + 3 * n
                centre = 0.12 * size + 8 * line.at(along + size, 7)
                if abs(across - centre) < 2.0 + 1.2 * (fine.at(x, y) + 1):
                    barrier[i] = CREVASSE
                    h -= 18
            heights[i] = int(round(h))
    mark_cliffs(size, heights, barrier, cliff_drop)
    return Site(size, heights, water, barrier, preset, seed, cliff_drop)


def from_rows(rows, cliff_drop=3):
    """Make a small site from text rows, for the tests.

    Each character is one cell: a digit 0 to 9 is a height, `~` is water at height 0, `#` is a crevasse at height 0.
    The grid must be square.
    """
    size = len(rows)
    heights, water, barrier = [], [], []
    for row in rows:
        if len(row) != size:
            raise ValueError("the grid must be square")
        for ch in row:
            heights.append(int(ch) if ch.isdigit() else 0)
            water.append(ch == "~")
            barrier.append(CREVASSE if ch == "#" else NONE)
    mark_cliffs(size, heights, barrier, cliff_drop)
    return Site(size, heights, water, barrier, "rows", 0, cliff_drop)
