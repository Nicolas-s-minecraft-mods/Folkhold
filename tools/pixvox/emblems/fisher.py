"""Sign emblem "fisher". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A fish with scales."""
    p.poly([(15, 11), (20.8, 5), (19.5, 11), (20.8, 17)], "blue", tone=-1)
    p.poly([(7, 7), (10, 3), (14, 6.5)], "blue", tone=-1)
    p.poly([(8, 15), (10.5, 18.5), (13, 15)], "blue", tone=-1)
    p.disc(9, 11, 8, 5, "blue")
    p.poly([(2, 12.5), (15, 12.5), (12, 15), (8.5, 16), (4.5, 15)], "white", bevel=False)
    p.line([(6.8, 7.5), (7.8, 11), (6.8, 14.5)], 1, "blue", bevel=False, tone=-2)
    p.dots([(9, 9), (11, 9), (13, 9), (10, 11), (12, 11), (14, 11)], "blue", tone=2)
    p.dots([(4, 9)], "black")
    p.dots([(4, 8), (5, 9), (3, 9), (4, 10)], "white", tone=1)


def build():
    return emblem("fisher", draw)
