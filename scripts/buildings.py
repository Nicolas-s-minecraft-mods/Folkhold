#!/usr/bin/env python3
"""Checks the licenses of the building files of the mod.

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

check prints one line for each problem and exits with 1 when it finds a problem. DIR is the root of the repository
(default: the parent folder of this script).
"""
import argparse
import json
import os
import sys

# The licenses that a building of the mod can have (SPDX ids).
LICENSES = ("CC0-1.0", "CC-BY-4.0")
# The author of the buildings of the project.
PROJECT_AUTHOR = "nicolas-goyon"
RESOURCES = os.path.join("world", "src", "main", "resources")
BUILDINGS = os.path.join("folkhold", "buildings")
ASSETS_LICENSES = os.path.join("docs", "ASSETS_LICENSES.md")
ATTRIBUTION = os.path.join(RESOURCES, "buildings-attribution.txt")
EXTERNAL_WORK = "## External work"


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


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=["check"])
    parser.add_argument("--root", default=os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
    args = parser.parse_args(argv)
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
