#!/usr/bin/env python3
"""Writes the files of the schematics pack: one .litematic file for each schematic and each language, and the index.

Usage: python3 tools/schematics/generate.py

- The files go to modpack/schematics/Folkhold/<language folder>/<number> - <category>/<name>.litematic.
- The index (modpack/schematics/Folkhold/index.json) has the id, the category, the size, the tier and the files of
  each schematic.
- The script removes the .litematic files of the folder that it does not write.
- The checks of checks.py stop the script on a schematic that does not follow the survival rules.
- A second run gives the same files.
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "structures"))
import catalogue  # noqa: E402
import checks  # noqa: E402
import litematic  # noqa: E402
import tiers  # noqa: E402


def build_all(found):
    """The template of each schematic. Stops the script on a schematic with problems."""
    built = {}
    errors = []
    for s in found:
        if s.tier not in tiers.TIERS:
            errors.append(f"{s.id}: tier not valid: {s.tier}")
            continue
        t = s.build()
        if s.external:
            # A build of another author: the tier is a rule, the other checks give a warning.
            errors.extend(f"{s.id}: material: {p}" for p in tiers.too_high(t, s.tier))
            for p in checks.problems(t, s.tier):
                if not p.startswith("material:"):
                    print(f"warning: {s.id}: {p}")
        else:
            errors.extend(f"{s.id}: {p}" for p in checks.problems(t, s.tier))
        built[s.id] = t
    if errors:
        raise SystemExit("The schematics do not follow the survival rules:\n" + "\n".join(errors))
    return built


def write_all(found, built, texts):
    """Writes the files of each schematic. Returns the index and the paths of the files, relative to catalogue.OUT."""
    index = []
    written = set()
    for s in found:
        t = built[s.id]
        files = {}
        for code in catalogue.LANGUAGES:
            name = catalogue.name(texts[code], s, code)
            if not catalogue.FILE_NAME.fullmatch(name):
                raise SystemExit(f"{s.id}: the {code} name {name!r} is not a valid file name")
            relative = f"{catalogue.folder(texts[code], code, s.category)}/{name}.litematic"
            if relative in written:
                raise SystemExit(f"{s.id}: the file {relative} is used two times")
            path = os.path.join(catalogue.OUT, *relative.split("/"))
            os.makedirs(os.path.dirname(path), exist_ok=True)
            if litematic.write(path, t, name, s.author, catalogue.description(texts[code], s, t.size, code),
                               catalogue.TIME, s.data_version):
                print("wrote", os.path.relpath(path, catalogue.ROOT))
            written.add(relative)
            files[code] = relative
        index.append({"id": s.id, "category": s.category, "size": list(t.size), "tier": s.tier, "author": s.author,
                      "source": s.source, "license": s.license, "files": files})
    return index, written


def remove_others(written):
    """Removes the .litematic files of catalogue.OUT that are not in written, and the empty folders."""
    if not os.path.isdir(catalogue.OUT):
        return
    for folder, dirs, files in os.walk(catalogue.OUT, topdown=False):
        for file in files:
            path = os.path.join(folder, file)
            relative = os.path.relpath(path, catalogue.OUT).replace(os.sep, "/")
            if file.endswith(".litematic") and relative not in written:
                os.remove(path)
                print("removed", os.path.relpath(path, catalogue.ROOT))
        if folder != catalogue.OUT and not os.listdir(folder):
            os.rmdir(folder)


def write_index(index):
    """Writes the index. With no schematic, the pack has no folder: the script removes the index."""
    if not index:
        if os.path.exists(catalogue.INDEX):
            os.remove(catalogue.INDEX)
        if os.path.isdir(catalogue.OUT) and not os.listdir(catalogue.OUT):
            os.rmdir(catalogue.OUT)
        return
    content = json.dumps(index, indent=2, ensure_ascii=False) + "\n"
    if os.path.exists(catalogue.INDEX):
        with open(catalogue.INDEX, encoding="utf-8") as f:
            if f.read() == content:
                return
    with open(catalogue.INDEX, "w", encoding="utf-8", newline="\n") as f:
        f.write(content)
    print("wrote", os.path.relpath(catalogue.INDEX, catalogue.ROOT))


def main():
    texts = catalogue.languages()
    found = catalogue.schematics()
    built = build_all(found)
    index, written = write_all(found, built, texts)
    remove_others(written)
    write_index(index)
    print(f"{len(found)} schematics, {len(written)} files")


if __name__ == "__main__":
    main()
