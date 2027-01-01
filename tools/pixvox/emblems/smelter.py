"""Sign emblem "smelter". See _emblem.py."""
from _emblem import emblem, ingot


def draw(p):
    """An iron ingot over a fire."""
    ingot(p, "steel")


def build():
    return emblem("smelter", draw)
