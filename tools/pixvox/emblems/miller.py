"""Sign emblem "miller". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A sack of flour with an ear of wheat on it."""
    p.poly([(6, 1.5), (16, 1.5), (14, 6), (8, 6)], "cream", tone=1)
    p.poly([(7.5, 6), (14.5, 6), (18.5, 11), (19.5, 17), (17, 20.5), (5, 20.5), (2.5, 17), (3.5, 11)], "cream")
    p.rect(7, 5, 15, 7, "dark", bevel=False)
    p.line([(11, 19), (11, 9.5)], 1, "straw", bevel=False)
    for y in (11, 13.5, 16):
        p.line([(11, y + 1.5), (8, y - 0.5)], 1.5, "straw", bevel=False)
        p.line([(11, y + 1.5), (14, y - 0.5)], 1.5, "straw", bevel=False)


def build():
    return emblem("miller", draw)
