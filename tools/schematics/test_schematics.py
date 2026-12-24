"""Tests of the tools of the schematics pack. Run: python3 -m unittest discover -s tools/schematics -p "test_*.py" """
import os
import sys
import tempfile
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "structures"))
import json  # noqa: E402

import catalogue  # noqa: E402
import checks  # noqa: E402
import fixture  # noqa: E402
import litematic  # noqa: E402
import nbt  # noqa: E402
import tiers  # noqa: E402

TORCH = "minecraft:torch"


def hut(light=True):
    """A closed hut of cobblestone, 5 x 5 x 5, with a door on the front row and an optional torch inside."""
    t = nbt.Template(5, 5, 5)
    t.fill(0, 0, 0, 4, 0, 4, "minecraft:cobblestone")
    for y in (1, 2, 3):
        for x in range(5):
            for z in range(5):
                if x in (0, 4) or z in (0, 4):
                    t.set(x, y, z, "minecraft:cobblestone")
    t.fill(0, 4, 0, 4, 4, 4, "minecraft:oak_planks")
    t.set(2, 1, 0, "minecraft:oak_door", {"facing": "north", "half": "lower", "hinge": "left", "open": "false",
                                           "powered": "false"})
    t.set(2, 2, 0, "minecraft:oak_door", {"facing": "north", "half": "upper", "hinge": "left", "open": "false",
                                           "powered": "false"})
    if light:
        t.set(1, 1, 3, TORCH)
    return t


class PackTest(unittest.TestCase):
    def test_values_that_span_two_longs(self):
        values = [(i * 7) % 32 for i in range(40)]
        data = litematic.pack(values, 5)
        self.assertEqual(len(data), 4)
        self.assertEqual(litematic.unpack(data, 40, 5), values)

    def test_longs_are_signed(self):
        data = litematic.pack([3] * 32, 2)
        self.assertEqual(data, [-1])

    def test_bits(self):
        self.assertEqual([litematic.bits_for(n) for n in (1, 2, 4, 5, 16, 17)], [2, 2, 2, 3, 4, 5])


class WriterTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.path = os.path.join(self.folder.name, "test.litematic")

    def tearDown(self):
        self.folder.cleanup()

    def test_read_gives_the_blocks_and_the_metadata(self):
        t = fixture.template()
        self.assertTrue(litematic.write(self.path, t, "Test", "Folkhold", "A test.", 1234))
        metadata, back = litematic.read(self.path)
        self.assertEqual(back.size, t.size)
        self.assertEqual(back.blocks, t.blocks)
        self.assertEqual(metadata["Name"], "Test")
        self.assertEqual(metadata["TotalBlocks"], len(t.blocks))
        self.assertEqual(metadata["TotalVolume"], 5 * 3 * 4)
        self.assertEqual(metadata["TimeCreated"], 1234)
        self.assertEqual(metadata["EnclosingSize"], {"x": 5, "y": 3, "z": 4})

    def test_root_has_the_fields_of_litematica(self):
        data = litematic.root(fixture.template(), "Test", "Folkhold", "A test.")
        self.assertEqual((data["Version"], data["SubVersion"]), (6, 1))
        self.assertEqual(data["MinecraftDataVersion"], nbt.DATA_VERSION)
        region = data["Regions"]["Test"]
        self.assertEqual(region["BlockStatePalette"][0], {"Name": "minecraft:air"})
        self.assertEqual(region["TileEntities"], [{"x": 1, "y": 0, "z": 1, "id": "minecraft:chest"}])

    def test_second_write_does_not_change_the_file(self):
        litematic.write(self.path, fixture.template(), "Test", "Folkhold", "A test.")
        self.assertFalse(litematic.write(self.path, fixture.template(), "Test", "Folkhold", "A test."))


def two_regions():
    """A file root with 2 regions: A at 0 0 0 with the size 2 1 1 (stone, air), B at 4 2 3 with the size -2 1 -1
    (planks, planks)."""
    def region(position, size, names, values):
        palette = [{"Name": n} for n in names]
        return {"Position": dict(zip("xyz", position)), "Size": dict(zip("xyz", size)),
                "BlockStatePalette": palette, "TileEntities": [], "Entities": [],
                "BlockStates": nbt.LongArray(litematic.pack(values, litematic.bits_for(len(palette))))}
    return {"Version": 6, "MinecraftDataVersion": 3700, "Metadata": {"Name": "Two"}, "Regions": {
        "A": region((0, 0, 0), (2, 1, 1), ["minecraft:air", "minecraft:stone"], [1, 0]),
        "B": region((4, 2, 3), (-2, 1, -1), ["minecraft:air", "minecraft:oak_planks"], [1, 1])}}


class ReadAnyTest(unittest.TestCase):
    def test_regions_go_into_one_box(self):
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, "two.litematic")
            nbt.write_nbt(path, two_regions())
            metadata, t, data_version = litematic.read_any(path)
        self.assertEqual(data_version, 3700)
        self.assertEqual(metadata["Name"], "Two")
        # A: x 0..1, y 0, z 0. B: x 3..4, y 2, z 3. The box: 5 x 3 x 4.
        self.assertEqual(t.size, (5, 3, 4))
        self.assertEqual(sorted((pos, t.get(*pos)) for pos in t.blocks), [
            ((0, 0, 0), "minecraft:stone"), ((3, 2, 3), "minecraft:oak_planks"),
            ((4, 2, 3), "minecraft:oak_planks")])


class ExternalTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        os.makedirs(os.path.join(self.folder.name, "houses"))
        self.base = os.path.join(self.folder.name, "houses", "barn")
        nbt.write_nbt(self.base + ".litematic", two_regions())
        self.data = {"id": "houses/barn", "tier": "early", "author": "Someone", "source": "https://example.org/barn",
                     "license": "CC-BY-4.0", "en_us": {"name": "Red barn", "description": "A barn."},
                     "fr_fr": {"name": "Grange rouge", "description": "Une grange."}}

    def tearDown(self):
        self.folder.cleanup()

    def load(self, rows="| `houses/barn` | https://example.org/barn | Someone | CC-BY-4.0 | None |"):
        with open(self.base + ".json", "w", encoding="utf-8") as f:
            json.dump(self.data, f)
        return catalogue.external_schematics(self.folder.name, rows)

    def test_valid_file(self):
        (s,) = self.load()
        self.assertEqual((s.id, s.author, s.license, s.data_version), ("houses/barn", "Someone", "CC-BY-4.0", 3700))
        self.assertEqual(len(s.build().blocks), 3)
        texts = catalogue.languages()
        self.assertEqual(catalogue.name(texts["fr_fr"], s, "fr_fr"), "Grange rouge")
        self.assertTrue(catalogue.description(texts["en_us"], s, (5, 3, 4), "en_us").endswith(
            "License: CC-BY-4.0, source: https://example.org/barn."))

    def test_license_with_no_commercial_use_stops(self):
        self.data["license"] = "CC-BY-NC-4.0"
        with self.assertRaises(SystemExit):
            self.load()

    def test_no_source_stops(self):
        self.data["source"] = ""
        with self.assertRaises(SystemExit):
            self.load()

    def test_no_row_in_the_licenses_stops(self):
        with self.assertRaises(SystemExit):
            self.load(rows="| (none) | | | | |")

    def test_project_schematic_has_the_license_of_the_project(self):
        s = catalogue.Schematic("starter/test", "early", fixture.template, "starter.shelter")
        self.assertEqual((s.author, s.license), (catalogue.AUTHOR, catalogue.LICENSE))


class TiersTest(unittest.TestCase):
    def test_rules(self):
        self.assertEqual(tiers.tier_of("minecraft:spruce_stairs"), "early")
        self.assertEqual(tiers.tier_of("minecraft:cobblestone_wall"), "early")
        self.assertEqual(tiers.tier_of("minecraft:stone_bricks"), "mid")
        self.assertEqual(tiers.tier_of("minecraft:lantern"), "mid")
        self.assertEqual(tiers.tier_of("minecraft:glowstone"), "late")
        self.assertIsNone(tiers.tier_of("minecraft:diamond_block"))

    def test_too_high(self):
        t = hut()
        t.set(1, 1, 1, "minecraft:lantern", {"hanging": "false", "waterlogged": "false"})
        t.set(3, 1, 1, "minecraft:diamond_block")
        self.assertEqual(tiers.too_high(t, "early"), ["minecraft:diamond_block: no tier rule",
                                                       "minecraft:lantern: tier mid"])


class ChecksTest(unittest.TestCase):
    def test_lit_hut_has_no_problem(self):
        self.assertEqual(checks.problems(hut(), "early"), [])

    def test_dark_hut(self):
        self.assertIn((1, 1, 1), checks.dark_places(hut(light=False)))

    def test_open_ground_is_not_dark(self):
        t = nbt.Template(3, 3, 3)
        t.fill(0, 0, 0, 2, 0, 2, "minecraft:grass_block")
        self.assertEqual(checks.dark_places(t), [])

    def test_torch_in_the_air(self):
        t = hut()
        t.set(1, 3, 3, TORCH)
        t.set(1, 1, 3, TORCH)
        self.assertEqual(checks.unsupported(t), [f"{TORCH} 1 3 3"])

    def test_closed_chest(self):
        t = hut()
        # A chest in a closed cell of the back wall.
        t.set(2, 1, 4, "minecraft:chest", {"facing": "north", "type": "single", "waterlogged": "false"})
        t.set(2, 1, 3, "minecraft:cobblestone")
        t.set(2, 2, 3, "minecraft:cobblestone")
        self.assertEqual(checks.unreachable(t), ["minecraft:chest 2 1 4"])

    def test_farmland_needs_water(self):
        t = nbt.Template(11, 2, 1)
        t.fill(0, 0, 0, 10, 0, 0, "minecraft:farmland", {"moisture": "7"})
        t.set(0, 0, 0, "minecraft:water", {"level": "0"})
        self.assertEqual(checks.dry_farmland(t), [(5, 0, 0), (6, 0, 0), (7, 0, 0), (8, 0, 0), (9, 0, 0),
                                                  (10, 0, 0)])

    def test_crops_under_a_roof_need_light(self):
        t = nbt.Template(3, 6, 3)
        t.fill(0, 0, 0, 2, 0, 2, "minecraft:farmland", {"moisture": "7"})
        t.set(1, 0, 1, "minecraft:water", {"level": "0"})
        t.set(0, 1, 0, "minecraft:wheat", {"age": "0"})
        t.fill(0, 4, 0, 2, 4, 2, "minecraft:glass")
        self.assertEqual(checks.dark_crops(t), [(0, 1, 0)])
        t.set(2, 3, 2, "minecraft:lantern", {"hanging": "true", "waterlogged": "false"})
        self.assertEqual(checks.dark_crops(t), [])


class CatalogueTest(unittest.TestCase):
    def test_languages_have_the_same_keys(self):
        texts = catalogue.languages()
        self.assertEqual(set(texts["en_us"]), set(texts["fr_fr"]))

    def test_each_category_and_tier_has_a_text(self):
        texts = catalogue.languages()
        for code in catalogue.LANGUAGES:
            for category in catalogue.CATEGORIES:
                self.assertIn(f"category.{category}", texts[code])
            for tier in tiers.TIERS:
                self.assertIn(f"tier.{tier}", texts[code])

    def test_folder(self):
        texts = catalogue.languages()
        self.assertEqual(catalogue.folder(texts["fr_fr"], "fr_fr", "starter"), "Français/1 - Bases de départ")

    def test_file_names(self):
        self.assertTrue(catalogue.FILE_NAME.fullmatch("Chaumière de départ (chêne)"))
        self.assertFalse(catalogue.FILE_NAME.fullmatch("bad/name"))
        self.assertFalse(catalogue.FILE_NAME.fullmatch("under_score"))
        self.assertFalse(catalogue.FILE_NAME.fullmatch(" space first"))

    def test_schematics_load(self):
        for s in catalogue.schematics():
            self.assertIn(s.tier, tiers.TIERS)


if __name__ == "__main__":
    unittest.main()
