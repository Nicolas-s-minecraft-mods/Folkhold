"""Sign emblem "town_hall". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A key with a clover bow."""
    for x, y in ((11, 4.4), (7.4, 8), (14.6, 8)):
        p.disc(x, y, 3.1, 3.1, "gold")
    for x, y in ((11, 4.4), (7.4, 8), (14.6, 8)):
        p.cut(x, y, 1.1, 1.1)
    p.rect(9.8, 7, 12.2, 20.5, "gold")
    p.rect(12, 14, 16, 16, "gold")
    p.rect(12, 18, 17, 20.5, "gold")


def build():
    return emblem("town_hall", draw)
