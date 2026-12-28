"""Small pictures for the sign emblems: shapes on a square of SIZE x SIZE pixels, with a bevel and a dark outline.

A picture is a list of shapes. The coordinates are in pixels from the top left corner, and they can be fractions. A
pixel is a part of a shape when the shape covers half of it or more. Each shape has a material: a ramp of 5 tones, from
dark to light. The light comes from the top left: the top and left edges of a shape get a lighter tone, and the bottom
and right edges get a darker tone.
"""
import numpy as np
from PIL import Image, ImageDraw

from pixvox import ramp

# The width and the height of a picture, with the outline. The emblem of 22 pixels is 11/16 of a block wide.
SIZE = 22
OUTLINE = "#1e1712"
# The number of samples on each axis of a pixel.
SAMPLES = 8


def ellipse(x, y, rx, ry):
    """The pixels of an ellipse around (x, y). An ellipse with a radius of 2 pixels or more has no single pixel at its
    ends."""
    centers = np.arange(SIZE) + 0.5
    mask = ((centers[None, :] - x) / rx) ** 2 + ((centers[:, None] - y) / ry) ** 2 <= 1
    if min(rx, ry) >= 2:
        mask[mask.sum(axis=1) == 1] = False
        mask[:, mask.sum(axis=0) == 1] = False
    return mask


class Picture:
    """The colors of an emblem. The methods add shapes: a new shape goes over the shapes before it."""

    def __init__(self, materials):
        self.ramps = {name: ramp(color, n=5, spread=0.36, hue_shift=14) for name, color in materials.items()}
        self.colors = np.full((SIZE, SIZE), None, dtype=object)

    def _mask(self, draw):
        image = Image.new("L", (SIZE * SAMPLES, SIZE * SAMPLES), 0)
        draw(ImageDraw.Draw(image))
        samples = np.asarray(image, dtype=float).reshape(SIZE, SAMPLES, SIZE, SAMPLES)
        return samples.mean(axis=(1, 3)) >= 127.5

    def _put(self, mask, material, bevel, tone):
        padded = np.pad(mask, 1)
        up, left = padded[:-2, 1:-1], padded[1:-1, :-2]
        down, right = padded[2:, 1:-1], padded[1:-1, 2:]
        tones = np.full(mask.shape, 2 + tone)
        if bevel:
            tones += (~(up & left)).astype(int) - (~(down & right)).astype(int)
        for y, x in zip(*np.nonzero(mask)):
            self.colors[y, x] = self.ramps[material][int(np.clip(tones[y, x], 0, 4))]

    def poly(self, points, material, bevel=True, tone=0):
        """A polygon. tone moves the shape to a lighter (+) or a darker (-) tone of its material."""
        scaled = [(x * SAMPLES, y * SAMPLES) for x, y in points]
        self._put(self._mask(lambda d: d.polygon(scaled, fill=255)), material, bevel, tone)

    def rect(self, x0, y0, x1, y1, material, bevel=True, tone=0):
        """A rectangle from (x0, y0) to (x1, y1)."""
        box = (x0 * SAMPLES, y0 * SAMPLES, x1 * SAMPLES - 1, y1 * SAMPLES - 1)
        self._put(self._mask(lambda d: d.rectangle(box, fill=255)), material, bevel, tone)

    def disc(self, x, y, rx, ry, material, bevel=True, tone=0):
        """An ellipse around (x, y)."""
        self._put(ellipse(x, y, rx, ry), material, bevel, tone)

    def ring(self, x, y, rx, ry, width, material, start=0, end=360, tone=0):
        """A part of an ellipse line, from the angle start to the angle end (degrees, clockwise from the right)."""
        box = ((x - rx) * SAMPLES, (y - ry) * SAMPLES, (x + rx) * SAMPLES - 1, (y + ry) * SAMPLES - 1)
        self._put(self._mask(lambda d: d.arc(box, start, end, fill=255, width=round(width * SAMPLES))), material,
                  True, tone)

    def line(self, points, width, material, bevel=True, tone=0):
        """A line through the points."""
        scaled = [(x * SAMPLES, y * SAMPLES) for x, y in points]
        self._put(self._mask(lambda d: d.line(scaled, fill=255, width=round(width * SAMPLES), joint="curve")),
                  material, bevel, tone)

    def dots(self, points, material, tone=0):
        """Single pixels, for the details: the pixel (x, y) is the column x of the row y."""
        for x, y in points:
            self.colors[y, x] = self.ramps[material][int(np.clip(2 + tone, 0, 4))]

    def cut(self, x, y, rx, ry):
        """Removes an ellipse: a hole through the picture."""
        self.colors[ellipse(x, y, rx, ry)] = None

    def pixels(self):
        """The rows of colors ("#rrggbb" or None) with the dark outline: each empty pixel next to a side of a shape."""
        # The pixels on the edge are for the outline only.
        inner = np.zeros((SIZE, SIZE), dtype=bool)
        inner[1:-1, 1:-1] = True
        self.colors[~inner] = None
        filled = self.colors != None  # noqa: E711 (an element by element test)
        padded = np.pad(filled, 1)
        near = padded[:-2, 1:-1] | padded[2:, 1:-1] | padded[1:-1, :-2] | padded[1:-1, 2:]
        out = self.colors.copy()
        out[near & ~filled] = OUTLINE
        return out.tolist()
