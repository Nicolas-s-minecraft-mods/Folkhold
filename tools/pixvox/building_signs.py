"""Building signs of the villages: the sign of each kind of building, and the job sign.

Each sign is a frame of a form and a culture (see sign_frames.py) with an emblem under the arm (see sign_emblems.py).
The game adds the emblem to the frame (SignEmblemModel in the Java code). The emblem of a kind is the emblem with the
name of the kind. The block states select the frame model by the properties facing, form and frame.

paint() paints the wood, the stone and the metal of the frames.

Run this file to write the other resources of the signs, in blocks/src/main/resources:
- assets/folkhold_blocks/blockstates/building_sign_<kind>.json and job_sign.json
- assets/folkhold_blocks/models/item/building_sign_<kind>.json and job_sign.json: the emblem
- data/folkhold_blocks/loot_table/blocks/building_sign_<kind>.json
- the block ids in data/minecraft/tags/block/mineable/axe.json
- the block names in assets/folkhold_blocks/lang/en_us.json and fr_fr.json

    python3 tools/pixvox/building_signs.py

To add a kind: add an entry to KINDS here, to BuildingSignKind in the Java code and to sign_emblems.py. Then run this
file and export.py.
"""
import json
import os

from _palette import (ANDESITE, BLACKSTONE, BRICK, DARK_OAK, GOLD, MORTAR, OAK, OAK_BARK, SPRUCE, SPRUCE_DARK,
                      STONE)
from sign_emblems import EMBLEMS

NS = "folkhold_blocks"
RESOURCES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "blocks", "src", "main", "resources")
LIGHT = (-0.5, 1.0, -0.35)


# The names of the block of each kind.
KINDS = {
    "house": {"en": "House Sign", "fr": "Panneau de maison"},
    "barracks": {"en": "Barracks Sign", "fr": "Panneau de caserne"},
    "forge": {"en": "Forge Sign", "fr": "Panneau de forge"},
    "storehouse": {"en": "Storehouse Sign", "fr": "Panneau d'entrepôt"},
    "bank": {"en": "Bank Sign", "fr": "Panneau de banque"},
    "hall": {"en": "Village Hall Sign", "fr": "Panneau de maison commune"},
    "farm": {"en": "Farm Sign", "fr": "Panneau de ferme"},
    "market": {"en": "Market Sign", "fr": "Panneau de marché"},
    "tavern": {"en": "Tavern Sign", "fr": "Panneau de taverne"},
    "mill": {"en": "Mill Sign", "fr": "Panneau de moulin"},
    "church": {"en": "Church Sign", "fr": "Panneau d'église"},
    "stables": {"en": "Stables Sign", "fr": "Panneau d'écurie"},
    "town_hall": {"en": "Town Hall Sign", "fr": "Panneau d'hôtel de ville"},
}

# The materials of the stands: the style of the surface and the colors.
MATERIALS = {
    "spruce_log": ("bark", SPRUCE_DARK),
    "stripped_spruce": ("grain", SPRUCE),
    "spruce_planks": ("grain", SPRUCE),
    "oak_log": ("bark", OAK_BARK),
    "stripped_oak": ("grain", OAK),
    "oak_planks": ("grain", OAK),
    "dark_oak_planks": ("grain", DARK_OAK),
    "stone_bricks": ("stone_bricks", STONE),
    "bricks": ("bricks", BRICK),
    "stone": ("rough", STONE),
    "polished_andesite": ("polished", ANDESITE),
    "polished_blackstone": ("polished", BLACKSTONE),
    "gold": ("metal", GOLD),
}


def paint(v, mask, material, *, seed, along="y"):
    """Paints a part of the stand with a material of MATERIALS. The wood grain goes along the axis "x" or "y"."""
    style, colors = MATERIALS[material]
    v.set(mask, colors[2])
    if style == "bark":
        v.noise(colors, cells=(8, 2, 8), octaves=2, seed=seed, mask=mask, weights=[2, 3, 3, 2, 0])
    elif style == "grain":
        cells = (1, 8, 8) if along == "x" else (8, 1, 8)
        v.noise(colors, cells=cells, octaves=2, seed=seed, mask=mask, weights=[0, 2, 4, 3, 1])
    elif style in ("stone_bricks", "bricks"):
        # Courses of 4 voxels: a joint under each course. The joints of the bricks are grey mortar.
        v.noise(colors, cells=4, octaves=2, seed=seed, mask=mask, weights=[0, 2, 4, 2, 0])
        v.set(mask & ((v.Y + 1) % 4 == 0), colors[0] if style == "stone_bricks" else MORTAR[0])
    elif style == "rough":
        v.noise(colors, cells=4, octaves=3, seed=seed, mask=mask)
    elif style == "polished":
        v.noise(colors, cells=(4, 6, 4), octaves=1, seed=seed, mask=mask, weights=[0, 1, 6, 1, 0])
    elif style == "metal":
        v.shade(mask, colors, light=LIGHT, contrast=1.2, bias=0.1)
    else:
        raise ValueError(f"Unknown style of material: {style}")
    if style != "metal":
        # The tops catch the light.
        v.shift_ramp(mask & v.m_exposed("up"), colors, 1)


def build():
    """The signs have no model of their own: the frames and the emblems come from sign_frames.py and sign_emblems.py."""
    return []


FACINGS = {"north": 0, "east": 90, "south": 180, "west": 270}


def block_id(kind):
    return f"building_sign_{kind}"


def write_json(path, value):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as file:
        json.dump(value, file, indent=2, ensure_ascii=False)
        file.write("\n")


def update_tag(path, ids):
    """Puts the sign ids in the tag. An id that is in the tag keeps its place. The other ids go at the end."""
    with open(path, encoding="utf-8") as file:
        tag = json.load(file)
    values = [value for value in tag["values"] if not value.startswith(f"{NS}:building_sign_") or value in ids]
    tag["values"] = values + [value for value in ids if value not in values]
    write_json(path, tag)


def update_lang(path, names):
    """Puts the sign names in the lang file. A key that is in the file keeps its place. The other keys go at the end."""
    with open(path, encoding="utf-8") as file:
        lang = json.load(file)
    lang = {key: (names[key] if key in names else value) for key, value in lang.items()
            if not key.startswith(f"block.{NS}.building_sign_") or key in names}
    for key, value in names.items():
        lang.setdefault(key, value)
    write_json(path, lang)


def variant(model, rotation):
    return {"model": model, "y": rotation} if rotation else {"model": model}


def frame_states():
    """The block states of a sign with an emblem: the frame model of the form and the culture, turned to the facing."""
    # sign_frames imports this file: import it here.
    from sign_frames import CULTURES, FORMS, frame_name

    return {
        "variants": {
            f"facing={facing},form={form},frame={culture}": variant(f"{NS}:block/{frame_name(culture, form)}",
                                                                    rotation)
            for facing, rotation in FACINGS.items() for form in FORMS for culture in CULTURES
        },
    }


def write_resources():
    """Writes the resources of the signs that do not come from PixVox."""
    assets = os.path.join(RESOURCES, "assets", NS)
    data = os.path.join(RESOURCES, "data")
    for kind in KINDS:
        name = block_id(kind)
        if kind not in EMBLEMS:
            raise SystemExit(f"The kind {kind} has no emblem in sign_emblems.py")
        write_json(os.path.join(assets, "models", "item", name + ".json"), {"parent": f"{NS}:emblem/{kind}"})
        write_json(os.path.join(assets, "blockstates", name + ".json"), frame_states())
        write_json(os.path.join(data, NS, "loot_table", "blocks", name + ".json"), {
            "type": "minecraft:block",
            "pools": [{
                "rolls": 1,
                "entries": [{"type": "minecraft:item", "name": f"{NS}:{name}"}],
                "conditions": [{"condition": "minecraft:survives_explosion"}],
            }],
            "random_sequence": f"{NS}:blocks/{name}",
        })
    ids = [f"{NS}:{block_id(kind)}" for kind in KINDS]
    update_tag(os.path.join(data, "minecraft", "tags", "block", "mineable", "axe.json"), ids)
    for language, file_name in (("en", "en_us.json"), ("fr", "fr_fr.json")):
        update_lang(os.path.join(assets, "lang", file_name),
                    {f"block.{NS}.{block_id(kind)}": spec[language] for kind, spec in KINDS.items()})
    # The job sign: the emblem comes from the job (JobSignBlockEntity). The item shows the generic emblem.
    write_json(os.path.join(assets, "models", "item", "job_sign.json"), {"parent": f"{NS}:emblem/generic"})
    write_json(os.path.join(assets, "blockstates", "job_sign.json"), frame_states())
    print(f"wrote the resources of {len(KINDS)} building signs and of the job sign")


if __name__ == "__main__":
    write_resources()
