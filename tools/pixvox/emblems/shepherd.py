"""Sign emblem "shepherd". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A sheep."""
    for x in (6, 9, 13, 16):
        p.rect(x, 15, x + 1.8, 20.5, "black", tone=1)
    for x, y, r in ((7, 10, 3.6), (11, 8, 3.8), (15, 9, 3.6), (17, 12.5, 3), (12, 13, 4), (7.5, 13.5, 3.4)):
        p.disc(x, y, r, r, "white")
    p.disc(12, 11, 4.5, 3.5, "white", bevel=False)
    p.dots([(10, 10), (14, 12), (12, 8), (16, 10), (9, 13)], "white", tone=-1)
    p.poly([(1.5, 9), (3, 6.5), (6.5, 6.5), (7, 9.5), (5, 13.5), (3, 13.5)], "black", tone=1)
    p.line([(6, 7.5), (8.5, 8.5)], 1.4, "black", tone=1)
    p.dots([(4, 9)], "white", tone=1)
    p.disc(5.2, 5.8, 1.8, 1.4, "white")


def build():
    return emblem("shepherd", draw)
