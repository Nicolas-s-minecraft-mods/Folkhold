"""Sign emblems "lumberjack" (oak) and "lumberjack_<wood>". See _emblem.py."""
from _emblem import WOODS, emblem


def draw(p):
    """The end of a log with its rings, and an axe in it. The materials end, rings and bark are the wood."""
    p.disc(9.5, 13.5, 8, 7.3, "bark")
    p.disc(9.5, 13.5, 6.5, 5.8, "end", bevel=False)
    p.ring(9.5, 13.5, 4.8, 4.2, 1, "rings")
    p.ring(9.5, 13.5, 2.3, 2, 1, "rings")
    p.line([(10.5, 9.5), (19.5, 1.8)], 1.9, "wood")
    p.poly([(5, 8.5), (8.5, 3.5), (12, 5), (14, 7.7), (12, 10), (9.5, 12.5)], "steel")
    p.line([(5.6, 8.8), (9.6, 12.3)], 1.2, "white", bevel=False, tone=1)


def build():
    return [emblem("lumberjack" if wood == "oak" else f"lumberjack_{wood}", draw,
                   {"end": end, "rings": rings, "bark": bark}) for wood, (end, rings, bark) in WOODS.items()]
