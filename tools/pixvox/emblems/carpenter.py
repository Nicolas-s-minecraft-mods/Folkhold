"""Sign emblem "carpenter". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A hammer and a set square."""
    p.poly([(2, 20.5), (2, 5), (5, 5), (5, 17.5), (17.5, 17.5), (17.5, 20.5)], "plank")
    p.dots([(3, 8), (3, 11), (3, 14), (7, 19), (10, 19), (13, 19)], "dark")
    p.line([(8.5, 16), (15.5, 6.5)], 2.1, "wood")
    p.poly([(10.8, 4.5), (13.5, 1.5), (20.5, 7), (18.2, 9.7)], "steel")
    p.line([(19, 5.5), (20.7, 8.5)], 1.3, "iron")


def build():
    return emblem("carpenter", draw)
