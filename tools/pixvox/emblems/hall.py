"""Sign emblem "hall". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A flag with a gold sun on a pole."""
    p.rect(3, 2, 5, 21, "wood")
    p.disc(4, 2.2, 1.6, 1.2, "gold")
    p.poly([(5, 3.5), (12, 4.5), (20.5, 3.5), (17.5, 8.5), (20.5, 14), (12, 14.5), (5, 13.5)], "red")
    p.disc(11.5, 9, 2.3, 2.3, "gold")
    p.dots([(11, 5), (11, 12), (7, 8), (15, 8), (8, 5), (14, 5), (8, 11), (14, 11)], "gold")


def build():
    return emblem("hall", draw)
