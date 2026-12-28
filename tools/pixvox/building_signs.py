"""Building signs of the villages: the sign of each kind of building, and the job sign.

Each sign is a frame of a form and a culture (see sign_frames.py) with an emblem on the plaque (see sign_emblems.py).
The game adds the emblem to the frame (SignEmblemModel in the Java code). The emblem of a kind is the emblem with the
name of the kind. The block states select the frame model by the properties facing, form and frame.

Run this file to write the other resources of the signs, in blocks/src/main/resources:
- assets/folkhold_blocks/blockstates/building_sign_<kind>.json and job_sign.json
- assets/folkhold_blocks/models/item/building_sign_<kind>.json and job_sign.json: the emblem, and its place in an
  inventory slot
- data/folkhold_blocks/loot_table/blocks/building_sign_<kind>.json
- the block ids in data/minecraft/tags/block/mineable/axe.json
- the block names in assets/folkhold_blocks/lang/en_us.json and fr_fr.json

    python3 tools/pixvox/building_signs.py

To add a kind: add an entry to KINDS here, to BuildingSignKind in the Java code and to sign_emblems.py. Then run this
file and export.py.
"""
import json
import os

from sign_emblems import EMBLEMS, pixels

NS = "folkhold_blocks"
RESOURCES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "blocks", "src", "main", "resources")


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


# The width or the height of the emblem in an inventory slot, in pixels of the slot (16 x 16).
ICON = 15


def item_model(emblem):
    """The item model of a sign: the emblem from its front, in the middle of the slot. The emblem has 2 voxels for each
    pixel of a block model (see emblem_volume in sign_emblems.py)."""
    rows = pixels(emblem)
    cells = [(u, row) for row, line in enumerate(rows) for u, color in enumerate(line) if color]
    (left, right), (top, bottom) = ((min(c), max(c) + 1) for c in zip(*cells))
    scale = ICON / (max(right - left, bottom - top) / 2)
    x = (left + right - len(rows[0])) / 4
    y = (len(rows) - (top + bottom) / 2) / 2 - 8
    return {"parent": f"{NS}:emblem/{emblem}", "gui_light": "front",
            "display": {"gui": {"rotation": [0, 180, 0],
                                "translation": [round(-x * scale, 3) + 0.0, round(-y * scale, 3) + 0.0, 0],
                                "scale": [round(scale, 3)] * 3}}}


def write_resources():
    """Writes the resources of the signs that do not come from PixVox."""
    assets = os.path.join(RESOURCES, "assets", NS)
    data = os.path.join(RESOURCES, "data")
    for kind in KINDS:
        name = block_id(kind)
        if kind not in EMBLEMS:
            raise SystemExit(f"The kind {kind} has no emblem in sign_emblems.py")
        write_json(os.path.join(assets, "models", "item", name + ".json"), item_model(kind))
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
    write_json(os.path.join(assets, "models", "item", "job_sign.json"), item_model("generic"))
    write_json(os.path.join(assets, "blockstates", "job_sign.json"), frame_states())
    print(f"wrote the resources of {len(KINDS)} building signs and of the job sign")


if __name__ == "__main__":
    write_resources()
