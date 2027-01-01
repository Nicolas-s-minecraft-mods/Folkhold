"""Sign emblem "herbalist". See _emblem.py."""
from _emblem import emblem, leaf


def draw(p):
    """A stone mortar with a pestle and a leaf."""
    p.line([(9.5, 11), (4.5, 2.8)], 2.6, "wood")
    leaf(p, 12.5, 11, 19.5, 2, 6)
    p.poly([(3.5, 11), (18.5, 11), (17.5, 15.5), (14, 18.3), (8, 18.3), (4.5, 15.5)], "stone")
    p.rect(2, 9.6, 20, 12, "stone", tone=1)
    p.poly([(8, 18), (14, 18), (16, 20.7), (6, 20.7)], "stone", tone=-1)


def build():
    return emblem("herbalist", draw)
