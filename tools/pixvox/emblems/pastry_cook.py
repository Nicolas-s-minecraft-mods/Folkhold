"""Sign emblem "pastry_cook". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A cake of 2 layers with icing and a candle."""
    p.rect(2, 12, 20, 20, "tan")
    p.rect(2, 15.5, 20, 17, "red", bevel=False)
    p.poly([(2, 9), (20, 9), (20, 13), (18, 14.5), (16, 12.5), (14, 14.5), (12, 12.5), (10, 14.5), (8, 12.5),
            (6, 14.5), (4, 12.5), (2, 13.5)], "white")
    p.rect(10, 4.5, 12, 9, "blue")
    p.disc(11, 2.8, 1.1, 1.8, "yellow", bevel=False)
    for x in (4.5, 16.5):
        p.disc(x + 0.5, 8.5, 1.5, 1.5, "red")
    p.rect(1, 20, 21, 21, "stone", bevel=False)


def build():
    return emblem("pastry_cook", draw)
