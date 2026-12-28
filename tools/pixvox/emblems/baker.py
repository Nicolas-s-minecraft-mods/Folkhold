"""Sign emblem "baker". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A round loaf with 3 cuts."""
    p.poly([(1, 13), (2, 9), (5, 6.5), (11, 5.5), (17, 6.5), (20, 9), (21, 13), (19.5, 16.5), (2.5, 16.5)], "tan")
    p.rect(3, 15, 19, 16.5, "copper", bevel=False)
    for x in (4.5, 9.5, 14.5):
        p.line([(x + 1.5, 7.5), (x, 12)], 1.7, "cream", bevel=False)
        p.line([(x + 3, 8), (x + 1.5, 12)], 1, "copper", bevel=False)


def build():
    return emblem("baker", draw)
