"""Sign emblem "tinker". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A lantern with a warm light."""
    p.ring(11, 4, 3, 2.7, 1.3, "iron")
    p.poly([(7, 5), (15, 5), (17, 8), (5, 8)], "iron")
    p.rect(5.5, 8, 16.5, 18, "yellow", bevel=False)
    p.disc(11, 13.5, 3.5, 4, "yellow", bevel=False, tone=2)
    p.disc(11, 14.5, 1.4, 2.4, "orange", bevel=False)
    p.rect(5, 8, 6.5, 18, "iron")
    p.rect(15.5, 8, 17, 18, "iron")
    p.rect(4, 18, 18, 20.5, "iron")


def build():
    return emblem("tinker", draw)
