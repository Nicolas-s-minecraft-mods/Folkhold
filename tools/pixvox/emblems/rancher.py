"""Sign emblem "rancher". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A horseshoe with its nails."""
    p.ring(11, 10.5, 9, 9, 4.2, "steel", start=140, end=40)
    p.poly([(3.6, 14.5), (7.5, 12.8), (8.7, 18), (9, 20.5), (4.5, 20.5)], "steel")
    p.poly([(18.4, 14.5), (14.5, 12.8), (13.3, 18), (13, 20.5), (17.5, 20.5)], "steel")
    p.dots([(4, 9), (6, 5), (10, 3), (11, 3), (15, 5), (17, 9), (5, 14), (16, 14)], "black")


def build():
    return emblem("rancher", draw)
