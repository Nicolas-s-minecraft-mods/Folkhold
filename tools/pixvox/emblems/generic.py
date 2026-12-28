"""Sign emblem "generic". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """An empty shield: the emblem of the blank job sign."""
    p.poly([(2, 1.5), (20, 1.5), (20, 11), (17, 16.5), (11, 20.7), (5, 16.5), (2, 11)], "dark")
    p.poly([(3.7, 3.2), (18.3, 3.2), (18.3, 10.6), (15.8, 15.2), (11, 18.6), (6.2, 15.2), (3.7, 10.6)], "plank",
           bevel=False)


def build():
    return emblem("generic", draw)
