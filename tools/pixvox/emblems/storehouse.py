"""Sign emblem "storehouse". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A barrel with iron bands."""
    p.poly([(5, 1.5), (17, 1.5), (19.3, 7), (19.3, 15), (17, 20.5), (5, 20.5), (2.7, 15), (2.7, 7)], "wood")
    for x in (7, 11, 15):
        p.line([(x, 2), (x, 20)], 1, "wood", bevel=False, tone=-2)
    p.rect(3.6, 4.3, 18.4, 6.4, "steel", tone=-1)
    p.rect(3.6, 15.6, 18.4, 17.7, "steel", tone=-1)
    p.disc(11, 11, 1.6, 1.6, "dark")


def build():
    return emblem("storehouse", draw)
