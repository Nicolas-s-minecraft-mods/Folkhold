"""Sign emblem "bank". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A purse with gold coins."""
    p.poly([(6.5, 2), (9, 3.3), (11, 1.8), (13, 3.3), (15.5, 2), (13.5, 6), (8.5, 6)], "tan")
    p.poly([(8.5, 6.5), (13.5, 6.5), (18, 11), (19.3, 16), (17, 20), (5, 20), (2.7, 16), (4, 11)], "tan")
    p.rect(7.5, 5.5, 14.5, 7.4, "red")
    p.disc(11, 13.5, 3.4, 3.4, "gold")
    p.rect(10, 12, 12, 15, "gold", bevel=False, tone=-2)
    p.disc(17.7, 18.2, 3, 2.6, "gold", tone=1)


def build():
    return emblem("bank", draw)
