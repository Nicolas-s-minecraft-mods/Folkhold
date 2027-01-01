"""Tests of the draft rule set of the 2D greedy prototype.

Run: python3 -m unittest discover -s tools/greedy2d -p "test_*.py"
"""
import os
import sys
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import banks  # noqa: E402
import measures  # noqa: E402
import placement  # noqa: E402
import planner  # noqa: E402
import terrain  # noqa: E402

CATALOGUE = os.path.join(HERE, "catalogue.json")


def make(site, seed, level="town", footprints=(), size=240, off=()):
    rules = planner.load_rules(os.path.join(HERE, "rules", "draft.json"))
    for name in off:
        planner.set_rule(rules, name, False)
    data = planner.load_buildings(CATALOGUE)
    for name, footprint in footprints:
        data["types"][name]["footprint"] = footprint
    return planner.plan_village(terrain.generate(site, seed, size), rules, data, level)


def count(plan, name):
    return sum(1 for b in plan.buildings if b["type"] == name and not b["spare"])


class DraftTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.river = make("river", 1)

    def test_each_large_building_has_a_plot(self):
        for name in ("church", "town_hall", "market_hall", "inn", "stables", "barracks", "warehouse"):
            self.assertEqual(count(self.river, name), self.river.targets_by_type[name], name)

    def test_streets_are_one_network_and_each_building_is_on_it(self):
        self.assertEqual(measures.street_parts(self.river), 1)
        for b in self.river.buildings:
            self.assertTrue(measures.has_street_access(self.river, b), b)

    def test_plots_do_not_overlap_plots_or_streets(self):
        n = self.river.site.size
        seen = set(self.river.streets) | set(self.river.plaza_cells)
        for b in self.river.buildings:
            cells = {y * n + x for y in range(b["y"], b["y"] + b["h"]) for x in range(b["x"], b["x"] + b["w"])}
            self.assertFalse(cells & seen, b)
            seen |= cells

    def test_a_band_street_connects_main_streets(self):
        kinds = [kind for kind, _ in self.river.street_paths]
        self.assertIn("band", kinds)
        hs = self.river.site.heights
        for _, path in self.river.street_paths:
            self.assertTrue(all(abs(hs[a] - hs[b]) <= 1 for a, b in zip(path, path[1:])))

    def test_a_river_side_has_a_bridge_to_the_other_bank(self):
        site = self.river.site
        bridges = [(g, i["span"]) for g, i in self.river.gate_info.items() if i["kind"] == "bridge"]
        self.assertTrue(bridges)
        for g, span in bridges:
            self.assertIn(g, self.river.walls[-1]["natural"])
            self.assertTrue(any(site.water[i] for i in span))
            bank = span[-1] + (span[0] - g)
            self.assertFalse(site.blocked(bank))
            self.assertFalse(self.river.inside[bank])

    def test_a_site_with_no_water_gets_a_windmill_and_no_fishing_hut(self):
        plan = make("flat", 1, "village", size=160)
        self.assertEqual(plan.targets_by_type["watermill"], 0)
        self.assertEqual(plan.targets_by_type["fishing_hut"], 0)
        self.assertEqual(count(plan, "windmill"), 1)
        self.assertGreater(count(self.river, "watermill"), 0)
        self.assertGreater(count(self.river, "fishing_hut"), 0)

    def test_another_footprint_needs_no_code(self):
        plan = make("flat", 1, "village", [("detached_home", [12, 20])])
        homes = [b for b in plan.buildings if b["type"] == "detached_home" and not b["spare"]]
        self.assertEqual(len(homes), plan.targets_by_type["detached_home"])
        self.assertTrue(all(sorted((b["w"], b["h"])) == [12, 20] for b in homes))
        self.assertEqual(measures.street_parts(plan), 1)


class TwoBanksTest(unittest.TestCase):
    def test_a_city_has_ground_and_a_land_gate_on_the_other_bank(self):
        plan = make("river", 5, "city")
        far = plan.bridge.far
        self.assertTrue(plan.inside[far])
        for name, target in plan.targets_by_type.items():
            self.assertGreaterEqual(count(plan, name), target, name)
        self.assertEqual(measures.street_parts(plan), 1)
        bank = banks.far_bank(plan)
        self.assertTrue(any(bank[g] and i["kind"] == "land" for g, i in plan.gate_info.items()))

    def test_a_town_with_a_small_other_bank_stays_on_one_bank(self):
        self.assertIsNone(make("river", 1).bridge)


class SteepGroundTest(unittest.TestCase):
    def test_a_small_home_takes_the_place_of_a_large_home_that_does_not_fit(self):
        plan = make("mountain", 1, footprints=[("detached_home", [12, 20])])
        homes = [sorted((b["w"], b["h"])) for b in plan.buildings if b["type"] == "detached_home" and not b["spare"]]
        self.assertEqual(len(homes), plan.targets_by_type["detached_home"])
        self.assertIn([12, 20], homes)
        self.assertIn([9, 9], homes)

    def test_a_building_with_no_plot_along_the_streets_gets_a_new_lane(self):
        missing = {}
        for reach in (0, 40):
            rules = planner.load_rules(os.path.join(HERE, "rules", "draft.json"))
            rules["rules"]["any_ground"]["lane_reach"] = reach
            plan = planner.plan_village(terrain.generate("mountain", 1, 240), rules,
                                        planner.load_buildings(CATALOGUE), "city")
            missing[reach] = sum(max(0, target - count(plan, name)) for name, target in plan.targets_by_type.items())
            self.assertEqual(measures.street_parts(plan), 1)
        self.assertLess(missing[40], missing[0])

    def test_a_building_with_no_plot_in_its_limits_gets_another_plot(self):
        for limit in ({"max_slope": -1}, {"rules": {"max_gate_distance": -1}}):
            for off, missing in (((), 0), (("any_ground",), 1)):
                with self.subTest(limit=limit, off=off):
                    rules = planner.load_rules(os.path.join(HERE, "rules", "draft.json"))
                    for rule in off:
                        planner.set_rule(rules, rule, False)
                    data = planner.load_buildings(CATALOGUE)
                    data["types"]["barracks"].update(limit)
                    plan = planner.plan_village(terrain.generate("mountain", 1, 240), rules, data, "town")
                    placed = sum(1 for b in plan.buildings if b["type"] == "barracks")
                    self.assertEqual(plan.targets_by_type["barracks"] - placed, missing)

    def test_a_long_building_has_a_higher_slope_limit(self):
        plan = planner.Plan(terrain.generate("flat", 1, 96), planner.load_rules(
            os.path.join(HERE, "rules", "draft.json")), planner.load_buildings(CATALOGUE), "hamlet")
        plan.inside = [True] * (96 * 96)
        placer = placement.Placer(plan)
        self.assertEqual([placer._slope_limit({"max_slope": 3}, side) for side in (9, 12, 16, 20)], [3, 3, 4, 5])


class TierTest(unittest.TestCase):
    def test_a_village_with_few_plots_uses_higher_tiers_on_the_same_footprints(self):
        plan = make("mountain", 1, footprints=[("detached_home", [12, 20])], off=("small_footprints",))
        footprints = {name: sorted(t["footprint"]) for name, t in plan.buildings_data["types"].items()}
        self.assertTrue(all(sorted((b["w"], b["h"])) == footprints[b["type"]] for b in plan.buildings))
        self.assertGreater(max(b["tier"] for b in plan.buildings), 1)
        after = measures.tier_totals(plan, "beds")
        self.assertGreaterEqual(after["placed"], after["target"])
        for b in plan.buildings:
            b["tier"] = 1
        before = measures.tier_totals(plan, "beds")
        self.assertLess(before["placed"], before["target"])

    def test_a_spare_plot_gives_no_bed(self):
        plan = make("flat", 1, "village", size=160)
        self.assertTrue(any(b["spare"] for b in plan.buildings))
        for b in plan.buildings:
            if b["spare"]:
                self.assertEqual(planner.tier_values(plan, b), {"beds": 0, "jobs": 0})


class NeighborTest(unittest.TestCase):
    def test_the_avoid_rule_applies_in_the_2_directions(self):
        rules = planner.load_rules(os.path.join(HERE, "rules", "classic.json"))
        plan = planner.plan_village(terrain.generate("flat", 1, 240), rules, planner.load_buildings(), "town")
        pens = [b for b in plan.buildings if b["type"] == "pen"]
        homes = [b for b in plan.buildings if b["type"] in ("detached_home", "apartment")]
        self.assertTrue(pens)
        for p in pens:
            for h in homes:
                dx = max(h["x"] - p["x"] - p["w"], p["x"] - h["x"] - h["w"])
                dy = max(h["y"] - p["y"] - p["h"], p["y"] - h["y"] - h["h"])
                self.assertGreaterEqual(max(dx, dy) + 1, 4)


if __name__ == "__main__":
    unittest.main()
