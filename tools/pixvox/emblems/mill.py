"""Sign emblem "mill". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """The 4 sails of a windmill."""
    for turn in range(4):
        def at(points, turn=turn):
            out = []
            for x, y in points:
                for _ in range(turn):
                    x, y = -y, x
                out.append((11 + x, 11 + y))
            return out
        p.poly(at([(0.5, -9.9), (5.5, -9.9), (5.5, -3), (0.5, -3)]), "white")
        p.line(at([(0.5, -6.5), (5.5, -6.5)]), 1, "wood", bevel=False)
        p.line(at([(3, -9.9), (3, -3)]), 1, "wood", bevel=False)
        p.line(at([(0, -9.9), (0, 0)]), 1.9, "wood")
    p.disc(11, 11, 2.2, 2.2, "gold")


def build():
    return emblem("mill", draw)
