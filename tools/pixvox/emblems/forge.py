"""Sign emblem "forge". See _emblem.py."""
from _emblem import anvil, emblem, fire


def draw(p):
    """An anvil on the fire of the hearth."""
    fire(p, 11, 12.5, 1.1)
    anvil(p, 11)


def build():
    return emblem("forge", draw)
