"""Test that the files of the Java tests are the sites and the plans of the prototype.

Run: python3 -m unittest discover -s tools/greedy2d -p "test_*.py"
"""
import json
import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import fixture  # noqa: E402
import terrain  # noqa: E402

FOLDER = os.path.join(HERE, "..", "..", "core", "src", "test", "resources", "freeplan")


class FixtureTest(unittest.TestCase):
    def test_sites(self):
        from PIL import Image
        for preset, seed, _ in fixture.SITES:
            with self.subTest(preset), Image.open(os.path.join(FOLDER, "%s-%d.png" % (preset, seed))) as image:
                raw = image.convert("LA").tobytes()
                site = terrain.generate(preset, seed, fixture.SIZE)
                self.assertEqual(fixture.pixels(site), list(zip(raw[::2], raw[1::2])))

    def test_catalogue(self):
        self.assertEqual(fixture.planner.load_buildings(fixture.CATALOGUE),
                         fixture.planner.load_buildings(os.path.join(FOLDER, "catalogue.json")))

    def test_plans(self):
        with open(os.path.join(FOLDER, "plans.json"), encoding="utf-8") as f:
            self.assertEqual(json.load(f), fixture.plans())


if __name__ == "__main__":
    unittest.main()
