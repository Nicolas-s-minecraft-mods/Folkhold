"""Sign emblem "miner". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """Two crossed pickaxes."""
    for side in (1, -1):
        def at(points, side=side):
            return [(11 + side * (x - 11), y) for x, y in points]
        p.line(at([(4, 20), (16, 6)]), 2.1, "wood" if side == 1 else "dark", tone=0 if side == 1 else 1)
        p.poly(at([(8.5, 2), (13.5, 1.8), (18, 4), (20.2, 8.5), (20, 13.2), (17.8, 9), (15, 6.3), (11.8, 4.3)]),
               "steel" if side == 1 else "iron")


def build():
    return emblem("miner", draw)
