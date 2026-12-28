"""Sign emblem "fletcher". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A bow and an arrow."""
    p.line([(4.5, 2), (4.5, 20)], 1, "cream", bevel=False)
    p.line([(4.5, 1.8), (9, 3), (12.5, 6.5), (13.5, 11), (12.5, 15.5), (9, 19), (4.5, 20.2)], 2, "wood")
    p.rect(12.4, 9.3, 14.6, 12.7, "red")
    p.rect(2, 10.4, 18, 11.6, "plank", bevel=False, tone=1)
    p.poly([(17, 8), (21, 11), (17, 14)], "steel")
    p.poly([(1, 8.5), (4, 8.5), (6, 11), (4, 13.5), (1, 13.5), (2.5, 11)], "white")


def build():
    return emblem("fletcher", draw)
