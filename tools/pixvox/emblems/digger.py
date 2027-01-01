"""Sign emblem "digger". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A shovel in a heap of sand."""
    p.line([(11, 3), (11, 12)], 2, "wood")
    p.rect(7.5, 1.5, 14.5, 3.5, "wood")
    p.poly([(7.5, 9.5), (14.5, 9.5), (14.5, 15), (11, 19), (7.5, 15)], "steel")
    p.poly([(1, 20.5), (3.5, 16.5), (7, 14.8), (10, 16), (14, 14.3), (18, 16.5), (20.8, 20.5)], "sand")
    p.dots([(5, 18), (9, 18), (13, 17), (16, 19), (11, 19)], "sand", tone=-2)


def build():
    return emblem("digger", draw)
