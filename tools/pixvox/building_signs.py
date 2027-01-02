"""Building signs and job signs of the villages.

Each sign is a block of its own. Its models are a frame of a form and a culture (see sign_frames.py) and an emblem on
the plaque (see the folder emblems). The block states select the models by the properties facing, form and frame, as
the block states of a fence select its post and its sides.

Run this file to write the other resources of the signs, in blocks/src/main/resources, for each sign <id>:
- assets/folkhold_blocks/blockstates/<id>.json
- assets/folkhold_blocks/items/<id>.json
- assets/folkhold_blocks/models/item/<id>.json: the emblem, and its place in an inventory slot
- data/folkhold_blocks/loot_table/blocks/<id>.json
- the block ids in data/folkhold_blocks/tags/block/building_signs.json and job_signs.json
- the block names in assets/folkhold_blocks/lang/en_us.json and fr_fr.json

    python3 tools/pixvox/building_signs.py

To add a sign: add an entry to KINDS here and to BuildingSignKind in the Java code, or an entry to JOBS here and to
JobSignKind in the Java code. Add its emblem to the folder emblems. Then run this file and export.py.
"""
import importlib
import json
import os

from _emblem import WOODS, pixels

NS = "folkhold_blocks"
HERE = os.path.dirname(os.path.abspath(__file__))
RESOURCES = os.path.join(HERE, "..", "..", "blocks", "src", "main", "resources")


# The names of the block of each kind of building sign. The emblem has the name of the kind.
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


# The names of the block of each kind of job sign. The emblem has the name of the kind.
JOBS = {
    "baker": {"en": "Baker Sign", "fr": "Panneau de boulanger"},
    "beekeeper": {"en": "Beekeeper Sign", "fr": "Panneau d'apiculteur"},
    "blacksmith": {"en": "Blacksmith Sign", "fr": "Panneau de forgeron"},
    "butcher": {"en": "Butcher Sign", "fr": "Panneau de boucher"},
    "carpenter": {"en": "Carpenter Sign", "fr": "Panneau de charpentier"},
    "digger": {"en": "Digger Sign", "fr": "Panneau de terrassier"},
    "dyer": {"en": "Dyer Sign", "fr": "Panneau de teinturier"},
    "farmer": {"en": "Farmer Sign", "fr": "Panneau de fermier"},
    "fisher": {"en": "Fisher Sign", "fr": "Panneau de pêcheur"},
    "fletcher": {"en": "Fletcher Sign", "fr": "Panneau de flécheur"},
    "forager": {"en": "Forager Sign", "fr": "Panneau de cueilleur"},
    "gardener": {"en": "Gardener Sign", "fr": "Panneau de jardinier"},
    "gardener_jungle": {"en": "Gardener Sign (Jungle)", "fr": "Panneau de jardinier (jungle)"},
    "gold_smelter": {"en": "Gold Smelter Sign", "fr": "Panneau de fondeur d'or"},
    "herbalist": {"en": "Herbalist Sign", "fr": "Panneau d'herboriste"},
    "lumberjack": {"en": "Lumberjack Sign", "fr": "Panneau de bûcheron"},
    "lumberjack_acacia": {"en": "Lumberjack Sign (Acacia)", "fr": "Panneau de bûcheron (acacia)"},
    "lumberjack_birch": {"en": "Lumberjack Sign (Birch)", "fr": "Panneau de bûcheron (bouleau)"},
    "lumberjack_cherry": {"en": "Lumberjack Sign (Cherry)", "fr": "Panneau de bûcheron (cerisier)"},
    "lumberjack_dark_oak": {"en": "Lumberjack Sign (Dark Oak)", "fr": "Panneau de bûcheron (chêne noir)"},
    "lumberjack_jungle": {"en": "Lumberjack Sign (Jungle)", "fr": "Panneau de bûcheron (acajou)"},
    "lumberjack_mangrove": {"en": "Lumberjack Sign (Mangrove)", "fr": "Panneau de bûcheron (palétuvier)"},
    "lumberjack_spruce": {"en": "Lumberjack Sign (Spruce)", "fr": "Panneau de bûcheron (épicéa)"},
    "mason": {"en": "Mason Sign", "fr": "Panneau de maçon"},
    "miller": {"en": "Miller Sign", "fr": "Panneau de meunier"},
    "miner": {"en": "Miner Sign", "fr": "Panneau de mineur"},
    "papermaker": {"en": "Papermaker Sign", "fr": "Panneau de papetier"},
    "pastry_cook": {"en": "Pastry Cook Sign", "fr": "Panneau de pâtissier"},
    "rancher": {"en": "Rancher Sign", "fr": "Panneau d'éleveur"},
    "sawyer": {"en": "Sawyer Sign", "fr": "Panneau de scieur"},
    "sawyer_spruce": {"en": "Sawyer Sign (Spruce)", "fr": "Panneau de scieur (épicéa)"},
    "shepherd": {"en": "Shepherd Sign", "fr": "Panneau de berger"},
    "smelter": {"en": "Smelter Sign", "fr": "Panneau de fondeur"},
    "tanner": {"en": "Tanner Sign", "fr": "Panneau de tanneur"},
    "tinker": {"en": "Tinker Sign", "fr": "Panneau de ferblantier"},
    "weaver": {"en": "Weaver Sign", "fr": "Panneau de tisserand"},
    "stables": {"en": "Rancher Sign (Stables)", "fr": "Panneau d'éleveur (écurie)"},
}


def build():
    """No model: the frames come from sign_frames.py, and the emblems come from the folder emblems."""
    return []


FACINGS = {"north": 0, "east": 90, "south": 180, "west": 270}


def signs():
    """The block id, the emblem and the names of each sign. The last one is the blank job sign: the sign of a job with
    no kind."""
    return [*((f"building_sign_{kind}", kind, names) for kind, names in KINDS.items()),
            *((f"job_sign_{kind}", kind, names) for kind, names in JOBS.items()),
            ("job_sign", "generic", {"en": "Job Sign", "fr": "Panneau de métier"})]


def write_json(path, value, compact=False):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as file:
        json.dump(value, file, indent=None if compact else 2, separators=(",", ":") if compact else None,
                  ensure_ascii=False)
        file.write("\n")


def update_lang(path, names):
    """Puts the sign names in the lang file. A key that is in the file keeps its place. The other keys go at the end."""
    with open(path, encoding="utf-8") as file:
        lang = json.load(file)
    prefixes = tuple(f"block.{NS}.{prefix}" for prefix in ("building_sign_", "job_sign"))
    lang = {key: names.get(key, value) for key, value in lang.items()
            if not key.startswith(prefixes) or key in names}
    for key, value in names.items():
        lang.setdefault(key, value)
    write_json(path, lang)


def variant(model, rotation):
    return {"model": model, "y": rotation} if rotation else {"model": model}


# The place of the emblem of each form (PLAQUES in sign_frames.py) and its turn. A wall sign is a hanging sign across
# the wall.
PLACES = {"post": ("post", 0), "wall": ("hanging", 270), "hanging": ("hanging", 0), "board": ("board", 0)}


def sign_states(emblem):
    """The block states of a sign: the model of the frame, and the model of the emblem at its place."""
    from sign_frames import CULTURES, FORMS, frame_name

    frames = [{"when": {"facing": facing, "form": form, "frame": culture},
               "apply": variant(f"{NS}:block/{frame_name(culture, form)}", rotation)}
              for facing, rotation in FACINGS.items() for form in FORMS for culture in CULTURES]
    emblems = [{"when": {"facing": facing, "form": form},
                "apply": variant(f"{NS}:emblem/{emblem}/{place}", (rotation + turn) % 360)}
               for facing, rotation in FACINGS.items() for form, (place, turn) in PLACES.items()]
    return {"multipart": frames + emblems}


# The width or the height of the emblem in an inventory slot, in pixels of the slot (16 x 16).
ICON = 15


def item_model(emblem):
    """The item model of a sign: the emblem from its front, in the middle of the slot. An emblem has 2 pixels for each
    pixel of a block model."""
    from sign_frames import PLAQUES

    # The wood of an emblem changes its colors, not its shape.
    script = emblem if os.path.exists(os.path.join(HERE, "emblems", emblem + ".py")) else emblem.split("_")[0]
    wood = dict(zip(("end", "rings", "bark"), WOODS["oak"]))
    cells = [(u, row) for row, line in enumerate(pixels(importlib.import_module(f"emblems.{script}").draw, wood))
             for u, color in enumerate(line) if color]
    width, height = (max(c) - min(c) + 1 for c in zip(*cells))
    scale = ICON / (max(width, height) / 2)
    return {"parent": f"{NS}:emblem/{emblem}/post", "gui_light": "front",
            "display": {"gui": {"rotation": [0, 180, 0],
                                "translation": [0, round((8 - PLAQUES["post"][1]) * scale, 3), 0],
                                "scale": [round(scale, 3)] * 3}}}


def loot_table(name):
    """The loot table of a sign: the sign. The item of the blank job sign keeps the job of its block entity."""
    entry = {"type": "minecraft:item", "name": f"{NS}:{name}"}
    if name == "job_sign":
        entry["functions"] = [{"function": "minecraft:copy_components", "source": "block_entity",
                               "include": ["minecraft:block_entity_data"]}]
    return {
        "type": "minecraft:block",
        "pools": [{"rolls": 1, "entries": [entry], "conditions": [{"condition": "minecraft:survives_explosion"}]}],
        "random_sequence": f"{NS}:blocks/{name}",
    }


def write_resources():
    """Writes the resources of the signs that do not come from PixVox."""
    assets = os.path.join(RESOURCES, "assets", NS)
    data = os.path.join(RESOURCES, "data", NS)
    all_signs = signs()
    for name, emblem, _names in all_signs:
        write_json(os.path.join(assets, "blockstates", name + ".json"), sign_states(emblem), compact=True)
        write_json(os.path.join(assets, "items", name + ".json"),
                   {"model": {"type": "minecraft:model", "model": f"{NS}:item/{name}"}})
        write_json(os.path.join(assets, "models", "item", name + ".json"), item_model(emblem), compact=True)
        write_json(os.path.join(data, "loot_table", "blocks", name + ".json"), loot_table(name))
    for tag in ("building_sign", "job_sign"):
        write_json(os.path.join(data, "tags", "block", tag + "s.json"),
                   {"values": [f"{NS}:{name}" for name, _emblem, _names in all_signs if name.startswith(tag)]})
    for language, file_name in (("en", "en_us.json"), ("fr", "fr_fr.json")):
        update_lang(os.path.join(assets, "lang", file_name),
                    {f"block.{NS}.{name}": names[language] for name, _emblem, names in all_signs})
    print(f"wrote the resources of {len(all_signs)} signs")


if __name__ == "__main__":
    write_resources()
