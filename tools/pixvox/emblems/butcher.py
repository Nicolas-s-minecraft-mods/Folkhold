"""Sign emblem "butcher". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A cleaver over a ham."""
    p.disc(13.5, 15.5, 6.5, 5, "pink")
    p.disc(15.5, 15, 2.8, 2.4, "red", bevel=False)
    p.disc(15.5, 15, 1.2, 1.2, "white", bevel=False)
    p.line([(7.5, 18.5), (3.5, 20)], 2, "white")
    p.disc(2.8, 19.3, 1.4, 1.4, "white")
    p.rect(1.5, 2, 12.5, 9.5, "steel")
    p.rect(1.5, 8, 12.5, 9.5, "white", bevel=False)
    p.cut(3.5, 4, 0.8, 0.8)
    p.rect(12.5, 3, 20.5, 5.7, "wood")
    p.dots([(14, 4), (18, 4)], "gold", tone=1)


def build():
    return emblem("butcher", draw)
