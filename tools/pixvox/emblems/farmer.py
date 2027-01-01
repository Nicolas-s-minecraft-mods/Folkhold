"""Sign emblem "farmer". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """A sheaf of wheat."""
    for x0, x1 in ((8, 3.5), (9.5, 7), (11, 11), (12.5, 15), (14, 18.5)):
        p.line([(22 - x0, 15), (22 - x1, 20.5)], 1.6, "straw", tone=-1)
        p.line([(x0, 14), (x1, 6)], 1.3, "straw")
    for x, y, lean in ((3.5, 5.5, -0.8), (7, 4, -0.4), (11, 3.5, 0), (15, 4, 0.4), (18.5, 5.5, 0.8)):
        p.poly([(x - 1.7, y + 3.5), (x - 1.7, y), (x + lean, y - 2.4), (x + 1.7, y), (x + 1.7, y + 3.5)], "yellow")
        p.dots([(int(x), int(y) + 1), (int(x), int(y) + 3)], "straw", tone=-1)
    p.poly([(7, 12), (15, 12), (15.5, 15), (6.5, 15)], "red")


def build():
    return emblem("farmer", draw)
