"""Sign emblem "gardener_jungle". See _emblem.py."""
from _emblem import emblem, leaf


def draw(p):
    """A cocoa pod on a leaf."""
    leaf(p, 5, 7, 20.5, 2.5, 8)
    p.line([(3, 2), (6, 5), (9, 8)], 1.5, "dark")
    p.poly([(8, 6.5), (12, 7.5), (14.5, 11.5), (14, 16), (11, 20.5), (7.5, 18.5), (4.5, 14.5), (5, 9.5)], "copper")
    p.line([(9.2, 8), (8, 13), (10, 19)], 1, "copper", bevel=False, tone=2)
    p.line([(11.5, 9), (11.5, 13.5), (11, 18.5)], 1, "copper", bevel=False, tone=-2)


def build():
    return emblem("gardener_jungle", draw)
