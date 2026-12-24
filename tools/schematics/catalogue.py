"""The catalogue of the schematics pack: the schematics, their names in each language and the paths of their files.

Each module of tools/schematics/families/ has a list SCHEMATICS of Schematic values. The names and the descriptions
are in tools/schematics/lang/<language>.json.
"""
import dataclasses
import importlib
import json
import os
import re
from typing import Callable

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.normpath(os.path.join(HERE, "..", ".."))
# The folder of the pack in the modpack. The launcher installs it into the folder schematics/Folkhold/ of the instance.
OUT = os.path.join(ROOT, "modpack", "schematics", "Folkhold")
INDEX = os.path.join(OUT, "index.json")

# The categories, in the order of their numbers.
CATEGORIES = ("starter", "houses", "pens", "farm", "mines")
# The languages and the name of the folder of each language.
LANGUAGES = {"en_us": "English", "fr_fr": "Français"}
AUTHOR = "Folkhold"
# The value of TimeCreated and TimeModified in each file (milliseconds since 1970-01-01, UTC): 2026-12-24.
TIME = 1798070400000
# The characters of a file name: letters (also with accents), digits, spaces, hyphens and brackets.
FILE_NAME = re.compile(r"[^\W_]([^\W_]|[ ()\-])*")


@dataclasses.dataclass(frozen=True)
class Schematic:
    """A schematic of the pack.

    - id: `<category>/<name>`, for example `starter/cottage_oak`. The index uses it.
    - tier: `early`, `mid` or `late` (see tiers.py).
    - build: a function that returns the nbt.Template of the schematic.
    - key: the language key of the family, for example `starter.cottage`. The language files have
      `schematic.<key>.name` and `schematic.<key>.description`.
    - args: the values of the fields of the name and the description, as language keys. For example
      {"wood": "wood.oak"} fills the field {wood}.
    """
    id: str
    tier: str
    build: Callable
    key: str
    args: tuple = ()

    @property
    def category(self):
        return self.id.split("/", 1)[0]


def load_language(code):
    with open(os.path.join(HERE, "lang", f"{code}.json"), encoding="utf-8") as f:
        return json.load(f)


def languages():
    """The texts of each language. Stops the script when a key is missing in one language."""
    texts = {code: load_language(code) for code in LANGUAGES}
    keys = {code: set(t) for code, t in texts.items()}
    every = set().union(*keys.values())
    missing = sorted(f"{code}: {key}" for code in LANGUAGES for key in every - keys[code])
    if missing:
        raise SystemExit(f"Language keys missing: {missing}")
    return texts


def text(texts, key, args=()):
    """The text of a key, with the fields filled from args (pairs of a field and a language key)."""
    return texts[key].format(**{field: texts[value] for field, value in args})


def name(texts, s):
    return text(texts, f"schematic.{s.key}.name", s.args)


def description(texts, s, size):
    """The description of the file: the use, then the size and the material tier."""
    sx, sy, sz = size
    return " ".join((text(texts, f"schematic.{s.key}.description", s.args),
                     texts["size"].format(x=sx, y=sy, z=sz), texts[f"tier.{s.tier}"]))


def folder(texts, code, category):
    """The folder of a category in a language, relative to OUT, for example `English/1 - Starter bases`."""
    number = CATEGORIES.index(category) + 1
    return f"{LANGUAGES[code]}/{number} - {texts[f'category.{category}']}"


def schematics():
    """All the schematics of the modules of tools/schematics/families/, sorted by id. Stops the script on an id that
    is not valid or that is used two times."""
    found = []
    for file in sorted(os.listdir(os.path.join(HERE, "families"))):
        if file.endswith(".py") and not file.startswith("_"):
            module = importlib.import_module(f"families.{file[:-3]}")
            found.extend(module.SCHEMATICS)
    ids = [s.id for s in found]
    for s in found:
        if s.category not in CATEGORIES or not re.fullmatch(r"[a-z]+/[a-z0-9_]+", s.id):
            raise SystemExit(f"Schematic id not valid: {s.id}")
    doubles = sorted({i for i in ids if ids.count(i) > 1})
    if doubles:
        raise SystemExit(f"Schematic ids used two times: {doubles}")
    return sorted(found, key=lambda s: s.id)
