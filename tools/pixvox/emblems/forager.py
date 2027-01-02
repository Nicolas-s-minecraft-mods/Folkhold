"""Sign emblem "forager". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A red mushroom with white dots, and a small one."""
    p.poly([(8, 11), (13, 11), (13.5, 20.5), (7, 20.5)], "cream")
    p.poly([(1, 11), (2, 6.5), (6, 2.5), (10.5, 1.3), (15, 2.5), (19, 6.5), (20, 11), (16, 12.7), (5, 12.7)], "red")
    p.rect(5, 11.6, 16, 13, "cream", bevel=False, tone=-1)
    for x, y, r in ((6, 6.5, 1.6), (12, 4.3, 1.5), (15.8, 8, 1.6), (10.5, 9, 1.2)):
        p.disc(x, y, r, r, "white", bevel=False, tone=1)
    p.rect(16.5, 17, 18.5, 20.5, "cream")
    p.poly([(14.6, 17.6), (15.5, 15.3), (17.5, 14.4), (19.6, 15.3), (20.6, 17.6)], "red")


def build():
    return emblem("forager", draw)
