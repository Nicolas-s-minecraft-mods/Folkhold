"""Sign emblem "blacksmith". See _emblem.py."""
from _emblem import anvil, emblem


def draw(p):
    """An anvil with a hammer over it."""
    anvil(p, 11)
    p.line([(9, 7.6), (20, 3.6)], 2, "wood")
    p.poly([(4, 4.3), (8.7, 1.8), (12, 8), (7.3, 10.3)], "steel")


def build():
    return emblem("blacksmith", draw)
