#!/usr/bin/env python3
"""Generate the item textures of the world mod.

Output:
- world/src/main/resources/assets/folkhold_world/textures/item/flour.png

    python3 tools/textures/items.py

An item texture is 16 x 16 pixels. The flour is an open linen sack with a heap of white flour and a rope.

Requires Pillow and PixVox (tools/pixvox/requirements.txt). The PNG file is not written when its pixels do not
change (png_file.write_png).
"""
import os

from PIL import Image

from png_file import write_png

OUT = os.path.join(os.path.dirname(__file__), "..", "..", "world", "src", "main", "resources", "assets",
                   "folkhold_world", "textures", "item")

COLORS = {
    "o": (88, 62, 36, 255),
    "d": (152, 116, 74, 255),
    "s": (190, 152, 102, 255),
    "l": (216, 182, 132, 255),
    "r": (122, 84, 44, 255),
    "w": (250, 248, 240, 255),
    "g": (222, 216, 202, 255),
}
FLOUR = """
................
......gwww......
....gwwwwwwg....
...gwwwwwwwwg...
..osslwwwwlssdo.
..osllssssllsdo.
...orrrrrrrrro..
...osslllsssdo..
..osllllssssddo.
..osllsssssssdo.
.osllsssssssssdo
.oslssssssssssdo
.ossssssssssdddo
.osssssssssddddo
..oddddddddddoo.
...oooooooooo...
"""


def picture(rows):
    """The image of a picture with one letter of COLORS for each pixel. A point is a transparent pixel."""
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows.split()):
        assert len(row) == 16, row
        for x, letter in enumerate(row):
            if letter != ".":
                image.putpixel((x, y), COLORS[letter])
    return image


if __name__ == "__main__":
    write_png(os.path.join(OUT, "flour.png"), picture(FLOUR))
