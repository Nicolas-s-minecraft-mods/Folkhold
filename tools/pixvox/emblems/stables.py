"""Sign emblem "stables". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """The head of a horse with a bridle."""
    p.poly([(10, 4), (12, 1.3), (13, 4), (17, 7), (19.5, 13), (20, 20.7), (9, 20.7), (10.5, 15), (10, 12.5), (6.5, 14.8),
            (3, 15), (1.5, 12.8), (3, 9.5), (7, 6.5)], "wood")
    p.poly([(13, 2.8), (17, 5), (20.5, 11), (20.8, 20.7), (18, 20.7), (17.3, 12), (14, 7)], "dark")
    p.line([(6, 7.3), (7.5, 14)], 1.2, "red", bevel=False)
    p.line([(6.7, 10), (13, 9), (15, 14)], 1.1, "red", bevel=False)
    p.dots([(9, 7)], "black")
    p.dots([(3, 12)], "black")


def build():
    return emblem("stables", draw)
