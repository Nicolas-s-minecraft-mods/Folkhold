"""Sign emblem "gardener". See _emblem.py."""
from _emblem import emblem, leaf


def draw(p):
    """A pumpkin with a leaf."""
    p.disc(5.5, 13.5, 4.5, 6.2, "orange", tone=-1)
    p.disc(16.5, 13.5, 4.5, 6.2, "orange", tone=-1)
    p.disc(8, 13.7, 4, 6.8, "orange")
    p.disc(14, 13.7, 4, 6.8, "orange")
    p.disc(11, 14, 3, 7, "orange", tone=1)
    p.line([(11, 7), (11, 4), (9, 1.8)], 2, "leaf")
    leaf(p, 12, 6, 20, 3, 5)


def build():
    return emblem("gardener", draw)
