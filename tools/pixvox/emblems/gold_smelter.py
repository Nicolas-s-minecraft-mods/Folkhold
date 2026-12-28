"""Sign emblem "gold_smelter". See _emblem.py."""
from _emblem import emblem, ingot


def draw(p):
    """A gold ingot over a fire."""
    ingot(p, "gold")


def build():
    return emblem("gold_smelter", draw)
