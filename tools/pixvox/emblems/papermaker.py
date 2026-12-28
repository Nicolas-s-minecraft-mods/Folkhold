"""Sign emblem "papermaker". See _emblem.py."""
from _emblem import emblem


def draw(p):
    """An open book with a quill."""
    p.poly([(1, 9), (11, 11), (21, 9), (21, 19), (11, 21), (1, 19)], "red", tone=-1)
    p.poly([(2, 7.5), (6, 7), (11, 9), (11, 19.5), (6, 17.5), (2, 18)], "cream")
    p.poly([(20, 7.5), (16, 7), (11, 9), (11, 19.5), (16, 17.5), (20, 18)], "cream")
    p.rect(10.5, 9, 11.5, 19.5, "tan", bevel=False)
    for y in (10, 12, 14):
        p.line([(3.5, y), (8.5, y + 1)], 0.9, "tan", bevel=False, tone=-1)
    p.poly([(13, 14.5), (14, 8), (17.5, 3), (20.8, 1.2), (20, 5.5), (17, 9.5), (14.3, 11.5)], "white")
    p.line([(13, 15.5), (19, 3.5)], 1, "blue", bevel=False)


def build():
    return emblem("papermaker", draw)
