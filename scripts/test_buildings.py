"""Tests of scripts/buildings.py. Run: python3 -m unittest discover -s scripts -p "test_*.py" """
import contextlib
import io
import json
import os
import tempfile
import unittest
import zipfile

import buildings

OWN = {"type": "home", "author": "nicolas-goyon", "source": "tools/structures/village.py", "license": "CC-BY-4.0"}
OTHER = {"type": "home", "author": "Jane", "source": "https://example.org/hut", "license": "CC0-1.0"}
ROWS = """# Asset licenses

## External work

| File | Source | Author | License | Changes |
| --- | --- | --- | --- | --- |
| `folkhold_world:village/hut` | https://example.org/hut | Jane | CC0-1.0 | none |

## Dependencies
"""
LINE = "folkhold_world:village/hut by Jane, https://example.org/hut, CC0-1.0\n"


class CheckTest(unittest.TestCase):
    def setUp(self):
        self.root = tempfile.mkdtemp()

    def write(self, path, text):
        full = os.path.join(self.root, path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, "w", encoding="utf-8") as file:
            file.write(text)

    def building(self, name, meta):
        self.write(os.path.join(buildings.RESOURCES, "data", "folkhold_world", buildings.BUILDINGS, "village",
                                name + ".json"), json.dumps(meta))

    def test_own_building_with_its_license_passes(self):
        self.building("cottage", OWN)
        self.assertEqual([], buildings.check(self.root))

    def test_building_with_no_license_fails(self):
        self.building("cottage", {k: v for k, v in OWN.items() if k != "license"})
        self.assertEqual(["folkhold_world:village/cottage: no license"], buildings.check(self.root))

    def test_building_with_no_author_or_source_fails(self):
        self.building("cottage", dict(OWN, author="", source=None))
        self.assertEqual(["folkhold_world:village/cottage: no author", "folkhold_world:village/cottage: no source"],
                         buildings.check(self.root))

    def test_licenses_that_are_not_allowed_fail(self):
        for license_id in ("CC-BY-SA-4.0", "CC-BY-NC-4.0", "CC-BY-ND-4.0", "All rights reserved", "MIT"):
            self.building("cottage", dict(OWN, license=license_id))
            problems = buildings.check(self.root)
            self.assertEqual(1, len(problems), license_id)
            self.assertIn("is not one of CC0-1.0, CC-BY-4.0", problems[0])

    def test_external_building_needs_its_row_and_its_attribution_line(self):
        self.building("hut", OTHER)
        self.assertEqual([
            "folkhold_world:village/hut: no row in the table \"External work\" of docs/ASSETS_LICENSES.md",
            f"folkhold_world:village/hut: no line in {buildings.ATTRIBUTION}",
        ], buildings.check(self.root))
        self.write(buildings.ASSETS_LICENSES, ROWS)
        self.write(buildings.ATTRIBUTION, LINE)
        self.assertEqual([], buildings.check(self.root))

    def test_attribution_line_gives_the_author_the_source_and_the_license(self):
        self.building("hut", OTHER)
        self.write(buildings.ASSETS_LICENSES, ROWS)
        self.write(buildings.ATTRIBUTION, "folkhold_world:village/hut by Jane\n")
        self.assertEqual([f"folkhold_world:village/hut: the line in {buildings.ATTRIBUTION} does not give the author,"
                          " the source and the license"], buildings.check(self.root))

    def test_row_of_another_table_does_not_count(self):
        self.building("hut", OTHER)
        self.write(buildings.ASSETS_LICENSES, ROWS.replace("## External work", "## Other"))
        self.write(buildings.ATTRIBUTION, LINE)
        self.assertEqual(1, len(buildings.check(self.root)))

    def test_file_that_is_not_json_fails(self):
        self.write(os.path.join(buildings.RESOURCES, "data", "folkhold_world", buildings.BUILDINGS, "bad.json"), "{")
        problems = buildings.check(self.root)
        self.assertEqual(1, len(problems))
        self.assertIn("folkhold_world:bad: the file is not valid JSON", problems[0])

    def test_main_returns_1_on_a_problem(self):
        self.building("cottage", dict(OWN, license=""))
        with contextlib.redirect_stdout(io.StringIO()) as out:
            self.assertEqual(1, buildings.main(["check", "--root", self.root]))
        self.assertIn("FAIL: 1 problems in 1 building files.", out.getvalue())
        self.building("cottage", OWN)
        with contextlib.redirect_stdout(io.StringIO()):
            self.assertEqual(0, buildings.main(["check", "--root", self.root]))

    def test_files_of_the_repository_pass(self):
        self.assertEqual([], buildings.check(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")))


class ImportTest(unittest.TestCase):
    HUT = "data/folkhold_world/folkhold/buildings/village/hut.json"
    TEMPLATE = "data/folkhold_world/structure/village/hut.nbt"
    DESERT = "data/folkhold_world/structure/village/desert/hut.nbt"
    NBT = buildings.GZIP + b"blocks"

    def setUp(self):
        self.root = tempfile.mkdtemp()
        self.write(buildings.ASSETS_LICENSES, ROWS.replace(
            "| `folkhold_world:village/hut` | https://example.org/hut | Jane | CC0-1.0 | none |", buildings.NO_ROW))
        self.write(buildings.ATTRIBUTION, "Building files of other authors.\n")

    def write(self, path, text):
        full = os.path.join(self.root, path)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, "w", encoding="utf-8") as file:
            file.write(text)

    def read(self, path):
        with open(os.path.join(self.root, path), "rb") as file:
            return file.read()

    def export(self, meta, **changes):
        """An export with the building village/hut. A change with the value None removes the file."""
        meta = dict(meta, structure="folkhold_world:village/hut",
                    variants={"desert": "folkhold_world:village/desert/hut"})
        files = {"pack.mcmeta": b"{}", "workshop.json": b"{}", self.HUT: json.dumps(meta).encode(),
                 self.TEMPLATE: self.NBT, self.DESERT: self.NBT}
        files.update(changes.get("files", {}))
        path = os.path.join(self.root, "export.zip")
        with zipfile.ZipFile(path, "w") as archive:
            for name, data in files.items():
                if data is not None:
                    archive.writestr(name, data)
        return path

    def assert_refused(self, problem, meta=OWN, files=None):
        done, problems = buildings.import_buildings(self.root, self.export(meta, files=files or {}))
        self.assertEqual([], done)
        self.assertEqual([problem], problems)
        self.assertFalse(os.path.exists(os.path.join(self.root, buildings.RESOURCES, "data")))

    def test_building_of_the_project_is_copied(self):
        done, problems = buildings.import_buildings(self.root, self.export(OWN))
        self.assertEqual((["folkhold_world:village/hut"], []), (done, problems))
        for name in (self.TEMPLATE, self.DESERT):
            self.assertEqual(self.NBT, self.read(os.path.join(buildings.RESOURCES, name)))
        self.assertFalse(os.path.exists(os.path.join(self.root, buildings.RESOURCES, "workshop.json")))
        self.assertIn(buildings.NO_ROW, buildings.external_rows(self.root))
        self.assertEqual([], buildings.check(self.root))

    def test_building_of_another_author_gets_its_attribution_one_time(self):
        for _ in range(2):
            _done, problems = buildings.import_buildings(self.root, self.export(OTHER))
            self.assertEqual([], problems)
        self.assertEqual(1, buildings.external_rows(self.root).count("`folkhold_world:village/hut`"))
        self.assertNotIn(buildings.NO_ROW, buildings.external_rows(self.root))
        self.assertEqual(2, len(buildings.attribution_lines(self.root)))
        self.assertEqual([], buildings.check(self.root))
        self.assertIn(b"## Dependencies", self.read(buildings.ASSETS_LICENSES))

    def test_new_author_of_the_project_removes_the_attribution(self):
        buildings.import_buildings(self.root, self.export(OTHER))
        buildings.import_buildings(self.root, self.export(OWN))
        self.assertIn(buildings.NO_ROW, buildings.external_rows(self.root))
        self.assertEqual(["Building files of other authors."], buildings.attribution_lines(self.root))

    def test_building_with_no_author_is_refused(self):
        self.assert_refused("folkhold_world:village/hut: no author", dict(OWN, author=""))

    def test_license_that_is_not_allowed_is_refused(self):
        self.assert_refused("folkhold_world:village/hut: the license MIT is not one of CC0-1.0, CC-BY-4.0",
                            dict(OWN, license="MIT"))

    def test_file_out_of_the_building_folders_is_refused(self):
        for name in ("../secret.nbt", "data/folkhold_world/structure/../../x.nbt", "data/minecraft/structure/x.nbt",
                     "assets/folkhold_world/lang/en_us.json"):
            self.assert_refused(f"{name}: not a file of a building export", files={name: self.NBT})

    def test_template_that_is_missing_or_has_no_building_is_refused(self):
        self.assert_refused(f"folkhold_world:village/hut: the export has no file {self.DESERT}",
                            files={self.DESERT: None})
        other = "data/folkhold_world/structure/village/tower.nbt"
        self.assert_refused(f"{other}: no building of the export uses this file", files={other: self.NBT})

    def test_file_that_is_not_a_structure_is_refused(self):
        self.assert_refused(f"{self.DESERT}: not a structure file", files={self.DESERT: b"text"})


if __name__ == "__main__":
    unittest.main()
