"""Tests of the site model of the 2D greedy prototype.

Run: python3 -m unittest discover -s tools/greedy2d -p "test_*.py"
"""
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import terrain  # noqa: E402


class TerrainTest(unittest.TestCase):
    def test_same_seed_gives_the_same_site(self):
        for preset in terrain.PRESETS:
            a = terrain.generate(preset, 4, 96)
            b = terrain.generate(preset, 4, 96)
            self.assertEqual(a.heights, b.heights, preset)
            self.assertEqual(a.water, b.water, preset)
            self.assertEqual(a.barrier, b.barrier, preset)

    def test_other_seed_gives_another_site(self):
        self.assertNotEqual(terrain.generate("slope", 1, 96).heights, terrain.generate("slope", 2, 96).heights)

    def test_presets_have_their_features(self):
        self.assertGreater(terrain.generate("river", 1, 160).summary()["water_cells"], 0)
        self.assertGreater(terrain.generate("coast", 1, 160).summary()["water_cells"], 0)
        self.assertGreater(terrain.generate("crevasse", 1, 160).summary()["crevasse_cells"], 0)
        self.assertGreater(terrain.generate("mountain", 1, 160).summary()["cliff_cells"], 0)
        self.assertEqual(terrain.generate("flat", 1, 160).summary()["cliff_cells"], 0)

    def test_top_of_a_drop_is_a_cliff(self):
        site = terrain.from_rows(["9900", "9900", "9900", "9900"])
        self.assertEqual(site.barrier[1], terrain.CLIFF)
        self.assertEqual(site.barrier[0], terrain.NONE)
        self.assertEqual(site.barrier[2], terrain.NONE)

    def test_unknown_preset_is_an_error(self):
        with self.assertRaises(ValueError):
            terrain.generate("moon", 1)


if __name__ == "__main__":
    unittest.main()
