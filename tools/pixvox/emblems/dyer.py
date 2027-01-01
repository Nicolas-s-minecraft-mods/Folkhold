"""Sign emblem "dyer". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """3 drops: red, yellow and blue."""
    for x, y, material in ((11, 1.5, "red"), (6, 10, "yellow"), (16, 10, "blue")):
        p.poly([(x, y), (x + 2.6, y + 4.3), (x + 3.6, y + 6.6), (x + 2.6, y + 9.3), (x, y + 10.3), (x - 2.6, y + 9.3),
                (x - 3.6, y + 6.6), (x - 2.6, y + 4.3)], material)
        p.line([(x - 1.5, y + 5.5), (x - 1.8, y + 7.5)], 1, "white", bevel=False, tone=1)


def build():
    return emblem("dyer", draw)
