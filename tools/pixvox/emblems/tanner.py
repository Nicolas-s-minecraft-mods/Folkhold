"""Sign emblem "tanner". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A hide with its 4 legs and its tail."""
    p.poly([(8.5, 1.5), (13.5, 1.5), (14, 4.5), (17, 4.5), (20.5, 2.5), (21, 6), (17.3, 9), (17.3, 13), (21, 16),
            (20.5, 19.5), (17, 17.5), (13.5, 18), (12, 21), (10, 21), (8.5, 18), (5, 17.5), (1.5, 19.5), (1, 16),
            (4.7, 13), (4.7, 9), (1, 6), (1.5, 2.5), (5, 4.5), (8, 4.5)], "copper")
    p.poly([(9, 5.5), (13, 5.5), (15, 9), (15, 13.5), (12.5, 16.5), (9.5, 16.5), (7, 13.5), (7, 9)], "tan",
           bevel=False)
    p.line([(11, 6.5), (11, 15.5)], 1, "tan", bevel=False, tone=-1)
    p.dots([(8, 10), (13, 8), (13, 13)], "tan", tone=1)


def build():
    return emblem("tanner", draw)
