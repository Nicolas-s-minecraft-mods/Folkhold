"""Sign emblem "farm". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A scythe."""
    p.line([(5, 20.5), (17, 4)], 2, "wood")
    p.line([(8, 12.5), (11.5, 14.5)], 1.6, "wood")
    p.poly([(18.6, 5.5), (17, 2.2), (12, 1.3), (6.5, 2.8), (1.5, 8.5), (7, 5.8), (12, 5), (16, 6)], "steel")


def build():
    return emblem("farm", draw)
