"""Sign emblem "house". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A house with a red roof and a chimney."""
    p.rect(15, 2.5, 18, 8, "stone")
    p.rect(3.5, 10, 18.5, 20.5, "cream")
    p.poly([(11, 1.5), (21, 11), (19, 12.5), (11, 5.5), (3, 12.5), (1, 11)], "red")
    p.poly([(11, 4.5), (18.5, 11.5), (3.5, 11.5)], "red", bevel=False, tone=-1)
    p.rect(9, 14, 13, 20.5, "wood")
    p.dots([(12, 17)], "gold", tone=1)
    for x in (5, 15):
        p.rect(x, 14, x + 2.4, 17, "blue", tone=1)


def build():
    return emblem("house", draw)
