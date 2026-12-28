"""Sign emblem "market". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A pair of scales."""
    p.rect(10, 3, 12, 19, "gold")
    p.disc(11, 2.6, 1.6, 1.4, "gold")
    p.rect(2.5, 4.5, 19.5, 6.3, "gold")
    p.poly([(7, 18.5), (15, 18.5), (16.5, 20.7), (5.5, 20.7)], "gold", tone=-1)
    for x in (4.7, 17.3):
        p.line([(x, 6.5), (x - 2.4, 12)], 1, "steel", bevel=False, tone=-1)
        p.line([(x, 6.5), (x + 2.4, 12)], 1, "steel", bevel=False, tone=-1)
        p.poly([(x - 3.6, 12), (x + 3.6, 12), (x + 2, 15), (x - 2, 15)], "gold")


def build():
    return emblem("market", draw)
