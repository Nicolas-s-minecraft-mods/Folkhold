"""Sign emblem "weaver". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A loom with a cloth of red and blue."""
    p.rect(2, 1.5, 4, 20.5, "wood")
    p.rect(18, 1.5, 20, 20.5, "wood")
    p.rect(1.2, 2.5, 20.8, 5, "plank")
    for x in (5, 7, 9, 11, 13, 15):
        p.rect(x + 0.5, 5, x + 1.5, 10, "cream", bevel=False)
    p.rect(5, 10, 17, 18, "red")
    p.rect(5, 12, 17, 13, "yellow", bevel=False)
    p.rect(5, 15, 17, 16, "yellow", bevel=False)
    p.dots([(6, 13), (8, 14), (10, 13), (12, 14), (14, 13), (7, 14), (9, 13), (11, 14), (13, 13), (15, 14)], "blue",
           tone=1)
    p.rect(1.2, 17.5, 20.8, 19.5, "plank")


def build():
    return emblem("weaver", draw)
