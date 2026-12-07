"""Checks the paths of the resource files of the mods. Run: python3 -m unittest discover -s scripts -p "test_*.py"

Minecraft ignores a file of a resource pack or a data pack when its path is not valid, and it writes an error to the
log at each start. A valid path is assets/<namespace>/<path> or data/<namespace>/<path>. The namespace has only the
characters a-z 0-9 _ - . and the path has only the characters a-z 0-9 _ - . /
"""
import os
import re
import unittest

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MODULES = ("core", "blocks", "world", "balance", "events")
PACK_FOLDERS = ("assets", "data")
VALID = re.compile(r"[a-z0-9_.-]+/[a-z0-9_./-]+")


def invalid_paths(root):
    """The files under assets/ and data/ of the resources of each module that Minecraft does not accept."""
    problems = []
    for module in MODULES:
        source = os.path.join(root, module, "src")
        if not os.path.isdir(source):
            continue
        for source_set in sorted(os.listdir(source)):
            for pack_folder in PACK_FOLDERS:
                folder = os.path.join(source, source_set, "resources", pack_folder)
                for current, _dirs, names in os.walk(folder):
                    for name in names:
                        relative = os.path.relpath(os.path.join(current, name), folder).replace(os.sep, "/")
                        if not VALID.fullmatch(relative):
                            problems.append(os.path.relpath(os.path.join(current, name), root).replace(os.sep, "/"))
    return sorted(problems)


class ResourcePathsTest(unittest.TestCase):
    def test_each_resource_file_has_a_valid_path(self):
        self.assertEqual([], invalid_paths(ROOT))

    def test_upper_case_letters_are_not_valid(self):
        self.assertIsNone(VALID.fullmatch("folkhold_world/folkhold/buildings/ATTRIBUTION.txt"))
        self.assertIsNotNone(VALID.fullmatch("folkhold_world/folkhold/buildings/village/house_1.json"))


if __name__ == "__main__":
    unittest.main()
