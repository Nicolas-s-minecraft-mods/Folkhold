"""Sign emblem "tavern". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A tankard of ale with foam."""
    p.ring(15.5, 12.5, 5, 5, 2.2, "steel")
    p.poly([(3, 7), (16, 7), (16.5, 20.5), (2.5, 20.5)], "wood")
    for x in (6, 9.5, 13):
        p.line([(x, 8), (x, 20)], 1, "wood", bevel=False, tone=-2)
    p.rect(2.7, 10, 16.3, 11.7, "gold")
    p.rect(2.5, 17.3, 16.5, 19, "gold")
    for x, y, r in ((4.5, 5.2, 2.7), (9, 4, 2.9), (13.5, 5, 2.8)):
        p.disc(x, y, r, r, "cream", tone=1)
    p.rect(3, 5.5, 16, 7.5, "cream", bevel=False, tone=1)
    p.poly([(5, 7), (7.5, 7), (7, 10.5), (5.5, 10.5)], "cream", bevel=False, tone=1)


def build():
    return emblem("tavern", draw)
