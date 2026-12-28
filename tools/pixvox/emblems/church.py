"""Sign emblem "church". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A bell with its beam."""
    p.rect(3, 1.5, 19, 4, "wood")
    p.disc(11, 18.7, 2, 2, "gold", tone=-1)
    p.poly([(8.5, 4), (13.5, 4), (15.5, 7), (16.3, 13), (19.5, 17.5), (2.5, 17.5), (5.7, 13), (6.5, 7)], "gold")
    p.rect(5.6, 13, 16.4, 14, "gold", bevel=False, tone=-1)
    p.line([(8.6, 7), (8, 12)], 1.2, "gold", bevel=False, tone=2)


def build():
    return emblem("church", draw)
