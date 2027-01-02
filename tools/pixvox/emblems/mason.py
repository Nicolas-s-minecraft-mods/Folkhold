"""Sign emblem "mason". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A trowel over a wall of bricks."""
    p.rect(1.5, 11, 20.5, 20.5, "cream", bevel=False, tone=-1)
    for y, xs in ((11, ((1.5, 7), (8, 14), (15, 20.5))), (14.3, ((1.5, 4), (5, 11), (12, 18), (19, 20.5))),
                  (17.6, ((1.5, 7), (8, 14), (15, 20.5)))):
        for x0, x1 in xs:
            p.rect(x0, y, x1, y + 2.6, "red", tone=-1 if x0 == 8 else 0)
    p.poly([(1.5, 9), (8.5, 2), (12.5, 7.5)], "steel")
    p.line([(11, 5), (14, 4)], 1.4, "iron")
    p.line([(14, 4), (20, 2.5)], 2.4, "wood")


def build():
    return emblem("mason", draw)
