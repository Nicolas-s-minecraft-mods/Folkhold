"""Sign frames: the bracket that holds the emblem of a job sign or of a building sign (see sign_emblems.py).

A frame has a form and the style of a culture. The forms:
- post: a post on a foot with an arm at the top, for a sign on the ground in front of a building. The emblem hangs
  under the arm from a ring. The model is 24 pixels high, as the stand shape of BuildingSignBlock.
- wall: an arm that comes out of a wall, as the sign of a medieval shop. The wall is on the south side of the block
  (the facing of the block points away from the wall). The arm goes 3 pixels out of the block on the north side. The
  emblem hangs under the arm across the wall: a walk along the street sees its two faces.
- hanging: a short bar under the block above, with a ring. The emblem hangs under the bar.
- board: a flat board of 16 x 16 x 2 voxels on a wall (the wall is on the south side of the block), as the sign over
  the door of an inn. The emblem is on the front face of the board (the north face): a view from straight in front of
  the wall sees it. A dark wood edge goes around a light painted line and a dark painted field: the board reads on a
  light wall and on a dark wall, and the light outline of the emblem reads on the field.

A sign with the size standard or large (SignSize in the Java code) is the same model, scaled by the game. A large
sign also has the lantern of lantern(): the model sign_lantern.

The styles of the cultures:
- ashmark: a dark oak post and a black wrought iron arm with a scroll.
- valeholm: a spruce post and a spruce arm with a carved dragon head at the end.
- sunreach: a light birch post and a brass arm with a round end, under a small striped awning.

The models face north. build() makes the models sign_frame_<culture>_<form> for export.py. The ring of each form is at
the point where the game hangs the emblem (SignForm in the Java code): keep the two in agreement.
"""
from _palette import BIRCH, DARK_OAK, GOLD, IRON, PAINT_RED, PAINT_WHITE, SPRUCE
from building_signs import paint
from pixvox import Model, Volume, ramp

FORMS = ("post", "wall", "hanging", "board")
CULTURES = ("ashmark", "valeholm", "sunreach")
# Black wrought iron.
BLACK_IRON = ramp("#34323a", n=5, spread=0.40, hue_shift=10, tint=0.01)
LIGHT = (-0.5, 1.0, -0.35)
DARK_OAK_EDGE = DARK_OAK[2]
# The wall form goes 4 pixels out of the block on the north side: the voxel z = 0 is at the model z = -4.
WALL_OUT = 4


def metal(v, mask, colors):
    """Paints a part of metal: a shade from the light, with a light top."""
    v.set(mask, colors[2])
    v.shade(mask, colors, light=LIGHT, contrast=1.2, bias=0.1)


def ring(v, mask, colors):
    """Paints the ring that holds the emblem: a light metal."""
    v.set(mask, colors[3])


def post_frame(culture):
    """The post form. The post is at x 0 and 1, the arm at y 20 and 21, the ring at x 9 and 10, y 18 and 19."""
    v = Volume(16, 24, 16)
    seed = 1357 + len(culture)
    foot = v.m_box(0, 0, 5, 3, 0, 10)
    post = v.m_box(0, 1, 7, 1, 21, 8)
    arm = v.m_box(2, 20, 7, 15, 21, 8)
    link = v.m_box(9, 18, 7, 10, 19, 8)
    if culture == "ashmark":
        cap = v.m_box(0, 22, 6, 1, 23, 9)
        # The scroll under the arm, next to the post, and a curl down at the end of the arm.
        scroll = v.m_box(2, 17, 7, 2, 19, 8) | v.m_box(3, 17, 7, 4, 17, 8) | v.m_box(4, 18, 7, 4, 18, 8)
        curl = v.m_box(15, 18, 7, 15, 19, 8) | v.m_box(14, 18, 7, 14, 18, 8)
        v.set(foot | post | cap | arm | scroll | curl | link, BLACK_IRON[2])
        paint(v, foot | post, "dark_oak_planks", seed=seed)
        paint(v, cap, "dark_oak_planks", seed=seed + 1)
        metal(v, arm | scroll | curl, BLACK_IRON)
        ring(v, link, IRON)
    elif culture == "valeholm":
        cap = v.m_box(0, 22, 7, 1, 23, 8) | v.m_box(0, 23, 6, 1, 23, 9)
        brace = v.m_box(2, 18, 7, 2, 19, 8) | v.m_box(3, 19, 7, 3, 19, 8)
        # The dragon head at the end of the arm: a head up, a jaw and a red eye on each face.
        head = v.m_box(14, 22, 7, 15, 23, 8) | v.m_box(15, 19, 7, 15, 19, 8)
        eye = v.m_box(14, 22, 6, 14, 22, 6) | v.m_box(14, 22, 9, 14, 22, 9)
        v.set(foot | post | cap | arm | brace | head | link, SPRUCE[2])
        paint(v, foot | post, "spruce_log", seed=seed)
        paint(v, cap | head, "stripped_spruce", seed=seed + 1)
        paint(v, arm | brace, "spruce_planks", seed=seed + 2, along="x")
        v.set(eye, PAINT_RED[1])
        ring(v, link, IRON)
    elif culture == "sunreach":
        cap = v.m_box(0, 22, 7, 1, 22, 8)
        ball = v.m_box(14, 19, 7, 15, 22, 8) | v.m_box(15, 20, 6, 15, 21, 9)
        brace = v.m_box(2, 18, 7, 2, 19, 8)
        # The awning over the arm: red and white stripes, a little lower at the front.
        awning = v.m_box(1, 23, 6, 15, 23, 9) | v.m_box(1, 22, 5, 15, 22, 5) | v.m_box(1, 22, 10, 15, 22, 10)
        v.set(foot | post | cap | arm | ball | brace | link | awning, GOLD[2])
        paint(v, foot | post | cap, "stripped_oak", seed=seed)
        v.noise(BIRCH, cells=(8, 1, 8), octaves=2, seed=seed, mask=foot | post | cap, weights=[0, 2, 4, 3, 1])
        metal(v, arm | ball | brace, GOLD)
        stripes = awning & ((v.X // 2) % 2 == 0)
        v.set(awning, PAINT_WHITE[2])
        v.set(stripes, PAINT_RED[2])
        ring(v, link, GOLD)
    return v


def wall_frame(culture):
    """The wall form. The voxel z = k is at the model z = k - WALL_OUT. The wall plate is at the model z 15, the arm at
    x 7 and 8 and y 14 and 15, the ring at the model z 4 and 5 and y 12 and 13."""
    v = Volume(16, 16, 16 + WALL_OUT)
    seed = 1360 + len(culture)
    back = 15 + WALL_OUT
    plate = v.m_box(6, 8, back, 9, 15, back)
    arm = v.m_box(7, 14, 1, 8, 15, back - 1)
    gusset = v.m_box(7, 12, back - 1, 8, 13, back - 1) | v.m_box(7, 13, back - 2, 8, 13, back - 2)
    link = v.m_box(7, 12, 4 + WALL_OUT, 8, 13, 5 + WALL_OUT)
    if culture == "ashmark":
        curl = v.m_box(7, 12, 0, 8, 15, 0) | v.m_box(7, 12, 1, 8, 12, 1)
        v.set(plate | arm | gusset | curl | link, BLACK_IRON[2])
        metal(v, plate | arm | gusset | curl, BLACK_IRON)
        ring(v, link, IRON)
    elif culture == "valeholm":
        head = v.m_box(7, 14, 0, 8, 15, 0) | v.m_box(7, 15, 0, 8, 15, 1) | v.m_box(7, 12, 1, 8, 12, 1)
        eye = v.m_box(6, 15, 1, 6, 15, 1) | v.m_box(9, 15, 1, 9, 15, 1)
        v.set(plate | arm | gusset | head | link, SPRUCE[2])
        paint(v, plate, "spruce_log", seed=seed)
        paint(v, arm | gusset, "spruce_planks", seed=seed + 1, along="x")
        paint(v, head, "stripped_spruce", seed=seed + 2)
        v.set(eye, PAINT_RED[1])
        ring(v, link, IRON)
    elif culture == "sunreach":
        ball = v.m_box(6, 13, 0, 9, 15, 1)
        awning = v.m_box(5, 15, 2, 10, 15, back) & ~arm
        v.set(plate | arm | gusset | ball | link | awning, GOLD[2])
        metal(v, plate | arm | gusset | ball, GOLD)
        stripes = awning & ((v.Z // 2) % 2 == 0)
        v.set(awning, PAINT_WHITE[2])
        v.set(stripes, PAINT_RED[2])
        ring(v, link, GOLD)
    return v


def hanging_frame(culture):
    """The hanging form. The bar is at y 15, under the block above. The ring is at x 7 and 8 and y 13 and 14."""
    v = Volume(16, 16, 16)
    seed = 1361 + len(culture)
    link = v.m_box(7, 13, 7, 8, 14, 8)
    if culture == "ashmark":
        bar = v.m_box(3, 15, 7, 12, 15, 8) | v.m_box(3, 14, 7, 3, 14, 8) | v.m_box(12, 14, 7, 12, 14, 8)
        v.set(bar | link, BLACK_IRON[2])
        metal(v, bar, BLACK_IRON)
        ring(v, link, IRON)
    elif culture == "valeholm":
        bar = v.m_box(2, 15, 6, 13, 15, 9)
        heads = v.m_box(1, 14, 7, 1, 15, 8) | v.m_box(14, 14, 7, 14, 15, 8)
        v.set(bar | heads | link, SPRUCE[2])
        paint(v, bar, "spruce_planks", seed=seed, along="x")
        paint(v, heads, "stripped_spruce", seed=seed + 1)
        ring(v, link, IRON)
    elif culture == "sunreach":
        bar = v.m_box(3, 15, 7, 12, 15, 8)
        balls = v.m_box(2, 14, 7, 2, 15, 8) | v.m_box(13, 14, 7, 13, 15, 8)
        v.set(bar | balls | link, GOLD[2])
        metal(v, bar | balls, GOLD)
        ring(v, link, GOLD)
    return v


def lantern():
    """The lantern of a large sign: a black iron cage with a warm light, 6 x 10 x 6 voxels, with a hook at the top. The
    model has the lantern at x 5 to 10, y 6 to 15 and z 5 to 10: the top of the hook is at the middle of the top of the
    block. The game hangs the lantern next to the emblem (SignEmblems.lantern in the Java code). The light voxels glow:
    the lantern shows at night."""
    v = Volume(6, 10, 6)
    hook = v.m_box(2, 8, 2, 3, 9, 3)
    cap = v.m_box(1, 7, 1, 4, 7, 4) | v.m_box(2, 6, 2, 3, 6, 3)
    base = v.m_box(0, 0, 0, 5, 0, 5)
    bars = v.m_box(0, 1, 0, 5, 5, 5) & (((v.X == 0) | (v.X == 5)) & ((v.Z == 0) | (v.Z == 5)))
    light = v.m_box(1, 1, 1, 4, 5, 4)
    v.set(hook | cap | base | bars, BLACK_IRON[2])
    metal(v, hook | cap | base | bars, BLACK_IRON)
    v.set(light, "#ffd27a")
    v.set(light & (v.Y >= 4), "#fff0b8")
    v.set(light & (v.Y <= 1), "#f2a640")
    return v, light


# The painted field of the board of each culture: a deep color under the emblem.
BOARD_FIELDS = {"ashmark": "#2f4536", "valeholm": "#2b3d5c", "sunreach": "#8c3a24"}


def board_frame(culture):
    """The board form: the voxel z = 0 is at the model z 14, the back of the board is on the wall at the model z 16.
    An edge of 1 voxel goes around a light line of 1 voxel and the painted field. Ashmark has black iron corners,
    Valeholm a spruce edge with a carved crest at the top, and Sunreach a birch edge with brass corners."""
    v = Volume(16, 16, 2)
    seed = 1455 + len(culture)
    whole = v.m_box(0, 0, 0, 15, 15, 1)
    inner = v.m_box(1, 1, 0, 14, 14, 1)
    field = v.m_box(2, 2, 0, 13, 13, 1)
    edge = whole & ~inner
    line = inner & ~field
    corners = (((v.X <= 1) | (v.X >= 14)) & ((v.Y <= 1) | (v.Y >= 14))) & (v.Z == 0)
    v.set(whole, PAINT_WHITE[2])
    v.set(field, BOARD_FIELDS[culture])
    v.noise(ramp(BOARD_FIELDS[culture], n=3, spread=0.18, hue_shift=6), cells=(4, 4, 1), octaves=2, seed=seed,
            mask=field, weights=[1, 4, 1])
    v.set(line, PAINT_WHITE[3])
    if culture == "ashmark":
        v.set(edge, DARK_OAK_EDGE)
        paint(v, edge, "dark_oak_planks", seed=seed, along="x")
        metal(v, corners, BLACK_IRON)
    elif culture == "valeholm":
        paint(v, edge, "spruce_planks", seed=seed, along="x")
        crest = v.m_box(6, 15, 0, 9, 15, 1)
        paint(v, crest, "stripped_spruce", seed=seed + 1)
    elif culture == "sunreach":
        paint(v, edge, "stripped_oak", seed=seed)
        v.noise(BIRCH, cells=(8, 8, 1), octaves=2, seed=seed, mask=edge, weights=[0, 2, 4, 3, 1])
        metal(v, corners, GOLD)
    return v


FRAMES = {"post": post_frame, "wall": wall_frame, "hanging": hanging_frame, "board": board_frame}


def frame_name(culture, form):
    return f"sign_frame_{culture}_{form}"


def build():
    models = []
    for culture in CULTURES:
        for form in FORMS:
            volume = FRAMES[form](culture)
            origin = {"wall": (0.0, 0.0, -WALL_OUT), "board": (0.0, 0.0, 14.0)}.get(form, (0.0, 0.0, 0.0))
            models.append(Model(frame_name(culture, form), volume, origin=origin, inventory_scale=0.8,
                                inventory_center=True))
    volume, light = lantern()
    models.append(Model("sign_lantern", volume, origin=(5.0, 6.0, 5.0), emissive=light, emission=15,
                        inventory_scale=1.0, inventory_center=True))
    return models

