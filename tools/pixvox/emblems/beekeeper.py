"""Sign emblem "beekeeper". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A straw hive with a bee."""
    for y, r in ((18.5, 8.6), (15.5, 8.2), (12.5, 7.2), (9.5, 5.6), (6.8, 3.5)):
        p.rect(10 - r, y - 1.6, 10 + r, y + 1.6, "straw")
    p.disc(10, 17.6, 2.3, 2.6, "black", bevel=False)
    p.rect(1, 20, 19, 21, "dark", bevel=False)
    p.disc(17, 5.5, 2.8, 2, "yellow", bevel=False)
    p.rect(16, 4, 17, 7, "black", bevel=False)
    p.rect(18, 4, 19, 7, "black", bevel=False)
    p.disc(16, 2.5, 1.5, 1.3, "white", tone=1)
    p.disc(18.7, 2.5, 1.3, 1.3, "white", tone=1)


def build():
    return emblem("beekeeper", draw)
