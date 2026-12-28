"""Sign emblems "sawyer" (oak) and "sawyer_spruce". See _emblem.py."""
from _emblem import WOODS, emblem


def draw(p):
    """A saw over a plank. The materials end and rings are the wood."""
    p.poly([(1, 5), (14.5, 2.5), (14.5, 9), (1, 9)], "steel")
    p.dots([(x, 9) for x in range(1, 14, 2)], "steel", tone=-1)
    p.ring(17, 6, 4, 4, 2.1, "wood")
    p.rect(1, 13, 21, 20, "end")
    p.rect(1, 16, 21, 17, "rings", bevel=False)
    p.line([(3, 14.6), (9, 14.6)], 1, "rings", bevel=False)
    p.line([(12, 18.5), (18, 18.5)], 1, "rings", bevel=False)
    p.disc(15, 14.7, 1.2, 0.8, "rings", bevel=False, tone=-1)


def build():
    return [emblem(name, draw, {"end": WOODS[wood][0], "rings": WOODS[wood][1]})
            for name, wood in (("sawyer", "oak"), ("sawyer_spruce", "spruce"))]
