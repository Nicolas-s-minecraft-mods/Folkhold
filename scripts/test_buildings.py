"""Tests of scripts/buildings.py. Run: python3 -m unittest discover -s scripts -p "test_*.py" """
import contextlib
import io
import json
import os
import tempfile
import unittest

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


if __name__ == "__main__":
    unittest.main()
