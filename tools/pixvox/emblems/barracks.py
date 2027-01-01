"""Sign emblem "barracks". See _emblem.py."""
from _emblem import emblem, sword


def draw(p):
    """Two crossed swords over a blue shield."""
    sword(p, 3.2, 19.3, 19.6, 2.2)
    sword(p, 18.8, 19.3, 2.4, 2.2)
    p.poly([(5.8, 6), (16.2, 6), (16.2, 12), (14.5, 15.5), (11, 18.5), (7.5, 15.5), (5.8, 12)], "blue")
    p.rect(10, 7, 12, 16.5, "gold", bevel=False)
    p.rect(7, 9.5, 15, 11.5, "gold", bevel=False)


def build():
    return emblem("barracks", draw)
