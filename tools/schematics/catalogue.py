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
# The schematics of other authors: <category>/<name>.litematic with <category>/<name>.json (see external_schematics).
EXTERNAL = os.path.join(HERE, "external")
ASSETS_LICENSES = os.path.join(ROOT, "docs", "ASSETS_LICENSES.md")
# The folder of the pack in the modpack. The launcher installs it into the folder schematics/Folkhold/ of the instance.
OUT = os.path.join(ROOT, "modpack", "schematics", "Folkhold")
INDEX = os.path.join(OUT, "index.json")

# The categories, in the order of their numbers.
CATEGORIES = ("starter", "houses", "pens", "farm", "mines")
# The languages and the name of the folder of each language.
LANGUAGES = {"en_us": "English", "fr_fr": "Français"}
AUTHOR = "Folkhold"
# The source and the license of the schematics of the project (see docs/ASSETS_LICENSES.md).
SOURCE = "https://github.com/Nicolas-s-minecraft-mods/Folkhold"
LICENSE = "CC-BY-4.0"
# The licenses of a schematic of another author: they allow the distribution in the modpack and the changes.
LICENSES = ("CC0-1.0", "CC-BY-4.0")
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
    - external: for a schematic of another author, its JSON file (see external_schematics), else None.
    - data_version: the data version of the file. None: nbt.DATA_VERSION.
    """
    id: str
    tier: str
    build: Callable
    key: str = ""
    args: tuple = ()
    external: dict = None
    data_version: int = None

    @property
    def author(self):
        return self.external["author"] if self.external else AUTHOR

    @property
    def source(self):
        return self.external["source"] if self.external else SOURCE

    @property
    def license(self):
        return self.external["license"] if self.external else LICENSE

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


def name(texts, s, code):
    if s.external:
        return s.external[code]["name"]
    return text(texts, f"schematic.{s.key}.name", s.args)


def description(texts, s, size, code):
    """The description of the file: the use, then the size and the material tier. A schematic of another author
    also gives its license and its source."""
    sx, sy, sz = size
    use = s.external[code]["description"] if s.external else text(texts, f"schematic.{s.key}.description", s.args)
    parts = [use, texts["size"].format(x=sx, y=sy, z=sz), texts[f"tier.{s.tier}"]]
    if s.external:
        parts.append(texts["license"].format(license=s.license, source=s.source))
    return " ".join(parts)


def folder(texts, code, category):
    """The folder of a category in a language, relative to OUT, for example `English/1 - Starter bases`."""
    number = CATEGORIES.index(category) + 1
    return f"{LANGUAGES[code]}/{number} - {texts[f'category.{category}']}"


def external_rows():
    """The text of the table "External work" of docs/ASSETS_LICENSES.md."""
    with open(ASSETS_LICENSES, encoding="utf-8") as f:
        content = f.read()
    start = content.find("## External work")
    end = content.find("\n## ", start + 1)
    return content[start:end if end >= 0 else len(content)]


def external_schematics(folder=EXTERNAL, rows=None):
    """The schematics of other authors in folder: each file <category>/<name>.json with the file
    <category>/<name>.litematic. The JSON file has:

    - "id" (`<category>/<name>`), "tier", "author", "source" (the URL of the page with the license) and "license"
      (an SPDX id of LICENSES).
    - "en_us" and "fr_fr": each with "name" and "description".

    Stops the script on a file that does not follow these rules, or on a schematic with no row in the table
    "External work" of docs/ASSETS_LICENSES.md (rows: the text of the table, default: external_rows()).
    """
    import litematic  # tools/structures, on the path of generate.py and of the tests
    found = []
    if not os.path.isdir(folder):
        return found
    if rows is None:
        rows = external_rows()
    for current, _dirs, files in os.walk(folder):
        for file in sorted(files):
            if not file.endswith(".json"):
                continue
            path = os.path.join(current, file)
            with open(path, encoding="utf-8") as f:
                data = json.load(f)
            schematic_file = path[:-len(".json")] + ".litematic"
            errors = []
            for key in ("id", "tier", "author", "source", "license"):
                if not isinstance(data.get(key), str) or not data[key].strip():
                    errors.append(f"no {key}")
            for code in LANGUAGES:
                texts = data.get(code) or {}
                if not texts.get("name") or not texts.get("description"):
                    errors.append(f"no name or description in {code}")
            if data.get("license") not in LICENSES:
                errors.append(f"license {data.get('license')!r} is not one of {LICENSES}")
            if not os.path.isfile(schematic_file):
                errors.append(f"no file {os.path.basename(schematic_file)}")
            if data.get("id") and f"`{data['id']}`" not in rows:
                errors.append(f"no row with `{data['id']}` in the table External work of docs/ASSETS_LICENSES.md")
            if errors:
                raise SystemExit(f"{os.path.relpath(path, ROOT)}: " + ", ".join(errors))
            _meta, template, data_version = litematic.read_any(schematic_file)
            found.append(Schematic(data["id"], data["tier"], lambda t=template: t, external=data,
                                   data_version=data_version))
    return found


def schematics():
    """All the schematics of the modules of tools/schematics/families/ and of tools/schematics/external/, sorted by
    id. Stops the script on an id that is not valid or that is used two times."""
    found = external_schematics()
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
