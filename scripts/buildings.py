#!/usr/bin/env python3
"""Checks the licenses of the building files of the mod, and imports the buildings of a building workshop.

A building file is a metadata file data/<namespace>/folkhold/buildings/<path>.json in the resources of the world mod
(see "Building files" in docs/design.md). Each building file of the mod must have:

- the fields "author", "source" and "license", with a text that is not empty.
- a license of LICENSES: CC0 or CC BY 4.0. These licenses allow the distribution in the mod and the changes. CC BY-SA,
  NC and ND licenses, "all rights reserved" and no license fail the check.

A building of another author than the project also needs its attribution:

- a row in the table "External work" of docs/ASSETS_LICENSES.md with the id of the building.
- a line in world/src/main/resources/buildings-attribution.txt with the id of the building, the author, the source
  and the license. This file goes into the root of the jar of the mod, outside the data pack.

Usage:
    scripts/buildings.py check [--root DIR]
    scripts/buildings.py import FILE [--root DIR]

check prints one line for each problem and exits with 1 when it finds a problem. import copies the buildings of FILE, a
zip that the building workshop exports (see "Building workshop" in docs/design.md), into the resources of the world
mod. It writes the attribution of a building of another author too. It writes nothing when a building of FILE has a
problem. DIR is the root of the repository (default: the parent folder of this script).
"""
import argparse
import json
import os
import re
import sys
import zipfile

# The licenses that a building of the mod can have (SPDX ids).
LICENSES = ("CC0-1.0", "CC-BY-4.0")
# The author of the buildings of the project.
PROJECT_AUTHOR = "nicolas-goyon"
RESOURCES = os.path.join("world", "src", "main", "resources")
BUILDINGS = os.path.join("folkhold", "buildings")
ASSETS_LICENSES = os.path.join("docs", "ASSETS_LICENSES.md")
ATTRIBUTION = os.path.join(RESOURCES, "buildings-attribution.txt")
EXTERNAL_WORK = "## External work"
# The row of an empty table "External work".
NO_ROW = "| (none) | | | | |"
NAMESPACE = "folkhold_world"
# The files of an export that go into the resources: the building files and the templates.
IMPORTED = re.compile(rf"data/{NAMESPACE}/(?:folkhold/buildings/(?P<building>[a-z0-9_-]+(?:/[a-z0-9_-]+)*)\.json"
                      rf"|structure/(?P<template>[a-z0-9_-]+(?:/[a-z0-9_-]+)*)\.nbt)")
# The other files of an export.
IGNORED = ("pack.mcmeta", "workshop.json")
GZIP = b"\x1f\x8b"
# The largest file of an export, in bytes.
MAX_FILE = 16 * 1024 * 1024


def building_files(root):
    """The building files of the mod: (id, path) pairs in the order of the ids."""
    data = os.path.join(root, RESOURCES, "data")
    files = []
    if not os.path.isdir(data):
        return files
    for namespace in sorted(os.listdir(data)):
        folder = os.path.join(data, namespace, BUILDINGS)
        for current, _dirs, names in os.walk(folder):
            for name in names:
                if name.endswith(".json"):
                    path = os.path.join(current, name)
                    relative = os.path.relpath(path, folder)[:-len(".json")].replace(os.sep, "/")
                    files.append((f"{namespace}:{relative}", path))
    return sorted(files)


def external_rows(root):
    """The text of the table "External work" of docs/ASSETS_LICENSES.md."""
    path = os.path.join(root, ASSETS_LICENSES)
    if not os.path.isfile(path):
        return ""
    with open(path, encoding="utf-8") as file:
        text = file.read()
    start = text.find(EXTERNAL_WORK)
    if start < 0:
        return ""
    end = text.find("\n## ", start + len(EXTERNAL_WORK))
    return text[start:end if end >= 0 else len(text)]


def attribution_lines(root):
    path = os.path.join(root, ATTRIBUTION)
    if not os.path.isfile(path):
        return []
    with open(path, encoding="utf-8") as file:
        return [line.strip() for line in file if line.strip()]


def check(root):
    """The problems of the building files of the mod, as lines of text."""
    problems = []
    rows = external_rows(root)
    lines = attribution_lines(root)
    for building, path in building_files(root):
        try:
            with open(path, encoding="utf-8") as file:
                meta = json.load(file)
        except (OSError, ValueError) as error:
            problems.append(f"{building}: the file is not valid JSON: {error}")
            continue
        if not isinstance(meta, dict):
            problems.append(f"{building}: the file is not a JSON object")
            continue
        fields = {key: meta.get(key) for key in ("author", "source", "license")}
        for key, value in fields.items():
            if not isinstance(value, str) or not value.strip():
                problems.append(f"{building}: no {key}")
        license_id = fields["license"]
        if isinstance(license_id, str) and license_id.strip() and license_id not in LICENSES:
            problems.append(f"{building}: the license {license_id} is not one of {', '.join(LICENSES)}")
        if not isinstance(fields["author"], str) or fields["author"].strip() in ("", PROJECT_AUTHOR):
            continue
        if f"`{building}`" not in rows:
            problems.append(f"{building}: no row in the table \"External work\" of {ASSETS_LICENSES}")
        line = next((text for text in lines if text.startswith(building + " ")), None)
        if line is None:
            problems.append(f"{building}: no line in {ATTRIBUTION}")
        elif any(not isinstance(value, str) or value not in line for value in fields.values()):
            problems.append(f"{building}: the line in {ATTRIBUTION} does not give the author, the source and the"
                            " license")
    return problems


def read_export(path):
    """The files of an export: (building files by id, all the files by name, problems)."""
    metas, files, problems = {}, {}, []
    with zipfile.ZipFile(path) as archive:
        for info in archive.infolist():
            if info.is_dir() or info.filename in IGNORED:
                continue
            match = IMPORTED.fullmatch(info.filename)
            if not match:
                problems.append(f"{info.filename}: not a file of a building export")
            elif info.file_size > MAX_FILE:
                problems.append(f"{info.filename}: more than {MAX_FILE} bytes")
            else:
                data = archive.read(info)
                files[info.filename] = data
                if match["building"]:
                    building = f"{NAMESPACE}:{match['building']}"
                    try:
                        meta = json.loads(data)
                    except ValueError as error:
                        problems.append(f"{building}: the file is not valid JSON: {error}")
                        continue
                    if isinstance(meta, dict):
                        metas[building] = meta
                    else:
                        problems.append(f"{building}: the file is not a JSON object")
                elif not data.startswith(GZIP):
                    problems.append(f"{info.filename}: not a structure file")
    return metas, files, problems


def field_problems(building, meta):
    """The problems of the author, the source and the license of a building of an export."""
    problems = []
    for key in ("author", "source", "license"):
        value = meta.get(key)
        if not isinstance(value, str) or not value.strip():
            problems.append(f"{building}: no {key}")
        elif "\n" in value or "|" in value:
            problems.append(f"{building}: the {key} has a line break or the character |")
    license_id = meta.get("license")
    if isinstance(license_id, str) and license_id.strip() and license_id not in LICENSES:
        problems.append(f"{building}: the license {license_id} is not one of {', '.join(LICENSES)}")
    return problems


def template_files(meta):
    """The names of the template files of a building."""
    ids = [meta.get("structure")]
    if isinstance(meta.get("variants"), dict):
        ids += meta["variants"].values()
    return [f"data/{NAMESPACE}/structure/{str(template).removeprefix(NAMESPACE + ':')}.nbt" for template in ids]


def import_buildings(root, path):
    """Copies the buildings of an export into the resources: (ids of the buildings, problems)."""
    metas, files, problems = read_export(path)
    if not metas and not problems:
        problems.append(f"{path}: no building")
    used = set()
    for building, meta in metas.items():
        problems += field_problems(building, meta)
        for name in template_files(meta):
            used.add(name)
            if name not in files:
                problems.append(f"{building}: the export has no file {name}")
    problems += [f"{name}: no building of the export uses this file" for name in files
                 if name.endswith(".nbt") and name not in used]
    if problems:
        return [], problems
    for name, data in files.items():
        target = os.path.join(root, RESOURCES, *name.split("/"))
        os.makedirs(os.path.dirname(target), exist_ok=True)
        with open(target, "wb") as file:
            file.write(data)
    for building, meta in sorted(metas.items()):
        write_attribution(root, building, meta)
    return sorted(metas), []


def write_attribution(root, building, meta):
    """Writes the row and the line of a building of another author, and removes them for a building of the project."""
    external = meta["author"].strip() != PROJECT_AUTHOR
    row = f"| `{building}` | {meta['source']} | {meta['author']} | {meta['license']} | Changed in the building workshop |"
    line = f"{building} by {meta['author']}, {meta['source']}, {meta['license']}"
    path = os.path.join(root, ASSETS_LICENSES)
    with open(path, encoding="utf-8") as file:
        lines = file.read().split("\n")
    start = lines.index(EXTERNAL_WORK)
    end = next((i for i in range(start + 1, len(lines)) if lines[i].startswith("## ")), len(lines))
    table = [i for i in range(start, end) if lines[i].startswith("|")]
    # The first 2 rows are the title and the line below it.
    rows = [text for text in lines[table[0] + 2:table[-1] + 1]
            if text != NO_ROW and not text.startswith(f"| `{building}` |")]
    if external:
        rows.append(row)
    lines[table[0] + 2:table[-1] + 1] = rows or [NO_ROW]
    with open(path, "w", encoding="utf-8") as file:
        file.write("\n".join(lines))
    path = os.path.join(root, ATTRIBUTION)
    kept = [text for text in attribution_lines(root) if not text.startswith(building + " ")]
    with open(path, "w", encoding="utf-8") as file:
        file.write("\n".join(kept + ([line] if external else [])) + "\n")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=["check", "import"])
    parser.add_argument("file", nargs="?", help="the zip of the building workshop, for import")
    parser.add_argument("--root", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
    args = parser.parse_args(argv)
    if (args.command == "import") != (args.file is not None):
        parser.error("import needs a file, check has no file")
    if args.command == "import":
        buildings, problems = import_buildings(args.root, args.file)
        for problem in problems:
            print(problem)
        if problems:
            print(f"FAIL: {len(problems)} problems, no file written.")
            return 1
        for building in buildings:
            print(f"imported {building}")
    problems = check(args.root)
    for problem in problems:
        print(f"::error::{problem}" if os.environ.get("GITHUB_ACTIONS") else problem)
    count = len(building_files(args.root))
    if problems:
        print(f"FAIL: {len(problems)} problems in {count} building files.")
        return 1
    print(f"OK: {count} building files.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
