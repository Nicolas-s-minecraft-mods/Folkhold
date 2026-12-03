"""Tests of the greedy planner of the 2D prototype.

Run: python3 -m unittest discover -s tools/greedy2d -p "test_*.py"
"""
import copy
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import planner  # noqa: E402
import terrain  # noqa: E402

RULES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "rules")


def snapshot(plan):
    """The parts of a plan that a change of the code can change."""
    return (plan.plaza, plan.targets, plan.gates, sorted(plan.streets), plan.buildings, plan.log)


class PlannerTest(unittest.TestCase):
    def test_same_seed_gives_the_same_plan(self):
        def make():
            rules = planner.load_rules(os.path.join(RULES, "baseline.json"))
            return planner.plan_village(terrain.generate("crevasse", 2, 150), rules, planner.load_buildings(), "hamlet")
        a, b = make(), make()
        self.assertEqual(snapshot(a), snapshot(b))
        self.assertGreater(len(a.buildings), 0)

    def test_a_new_type_needs_no_code(self):
        data = copy.deepcopy(planner.load_buildings())
        data["types"]["chapel"] = {"footprint": [7, 11], "entrance": "front", "priority": 0, "max_slope": 2,
                                   "prefer": "plaza", "rules": {"street_access": True, "max_plaza_distance": 60}}
        data["levels"]["hamlet"]["counts"]["chapel"] = 1
        rules = planner.load_rules(os.path.join(RULES, "baseline.json"))
        plan = planner.plan_village(terrain.generate("flat", 1, 150), rules, data, "hamlet")
        chapels = [b for b in plan.buildings if b["type"] == "chapel"]
        self.assertEqual(len(chapels), 1)
        self.assertIn((chapels[0]["w"], chapels[0]["h"]), ((7, 11), (11, 7)))

    def test_rules_can_go_off(self):
        rules = planner.load_rules(os.path.join(RULES, "baseline.json"))
        planner.set_rule(rules, "street_access", False)
        self.assertFalse(rules["rules"]["street_access"]["enabled"])
        with self.assertRaises(KeyError):
            planner.set_rule(rules, "no_such_rule", False)

    def test_rules_file_extends_another_file(self):
        rules = planner.load_rules(os.path.join(RULES, "classic.json"))
        self.assertTrue(rules["rules"]["gates_on_axis"]["enabled"])
        self.assertTrue(rules["rules"]["street_slope"]["enabled"])

    def test_buildings_do_not_overlap_streets_or_each_other(self):
        rules = planner.load_rules(os.path.join(RULES, "baseline.json"))
        plan = planner.plan_village(terrain.generate("slope", 5, 150), rules, planner.load_buildings(), "hamlet")
        n = plan.site.size
        seen = set()
        for b in plan.buildings:
            for y in range(b["y"], b["y"] + b["h"]):
                for x in range(b["x"], b["x"] + b["w"]):
                    i = y * n + x
                    self.assertNotIn(i, seen)
                    self.assertNotIn(i, plan.streets)
                    self.assertTrue(plan.inside[i])
                    seen.add(i)

    def test_streets_obey_the_slope_limit(self):
        rules = planner.load_rules(os.path.join(RULES, "baseline.json"))
        plan = planner.plan_village(terrain.generate("mountain", 3, 160), rules, planner.load_buildings(), "hamlet")
        limit = rules["rules"]["street_slope"]["max_step"]
        hs = plan.site.heights
        for _, path in plan.street_paths:
            for a, b in zip(path, path[1:]):
                self.assertLessEqual(abs(hs[a] - hs[b]), limit)


if __name__ == "__main__":
    unittest.main()
