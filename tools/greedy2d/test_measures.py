"""Tests of the measures of the 2D greedy prototype. Needs Pillow (run.py).

Run: python3 -m unittest discover -s tools/greedy2d -p "test_*.py"
"""
import math
import os
import sys
import unittest

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

import measures  # noqa: E402
import planner  # noqa: E402
import run  # noqa: E402
import terrain  # noqa: E402

RULES = os.path.join(os.path.dirname(os.path.abspath(__file__)), "rules")


def flat_rows(size, height="5"):
    return [height * size for _ in range(size)]


def small_plan(rows):
    """A plan on a small site, with all the cells inside one wall on the border of the grid."""
    site = terrain.from_rows(rows)
    rules = planner.load_rules(os.path.join(RULES, "baseline.json"))
    plan = planner.Plan(site, rules, planner.load_buildings(), "hamlet")
    n = site.size
    plan.plaza = (0, 0, 3)
    plan.plaza_cells = [y * n + x for y in range(3) for x in range(3)]
    plan.inside = [True] * (n * n)
    border = {i for i in range(n * n) if i % n in (0, n - 1) or i // n in (0, n - 1)}
    plan.walls = [{"mask": plan.inside, "cells": border, "palisade": border, "natural": set()}]
    return plan


class WalkTest(unittest.TestCase):
    def test_straight_and_diagonal_walk(self):
        site = terrain.from_rows(flat_rows(8))
        dist = measures.walk_distance(site, [True] * 64, [0])
        self.assertEqual(dist[5], 5.0)
        self.assertAlmostEqual(dist[3 * 8 + 3], 3 * math.sqrt(2.0))

    def test_step_above_the_limit_stops_the_walk(self):
        site = terrain.from_rows(["1199", "1199", "1199", "1199"], cliff_drop=20)
        dist = measures.walk_distance(site, [True] * 16, [0], walk_step=1)
        self.assertEqual(dist[1], 1.0)
        self.assertEqual(dist[2], measures.INF)
        dist = measures.walk_distance(site, [True] * 16, [0], walk_step=8)
        self.assertEqual(dist[2], 2.0)

    def test_walk_goes_around_a_blocked_cell(self):
        site = terrain.from_rows(flat_rows(3))
        passable = [True] * 9
        passable[1] = passable[4] = False
        dist = measures.walk_distance(site, passable, [0])
        # 0 -> 3 -> 6 -> 7 -> 8 -> 5 -> 2: a diagonal move next to a blocked cell is not allowed.
        self.assertEqual(dist[2], 6.0)


class MeasureTest(unittest.TestCase):
    def setUp(self):
        self.plan = small_plan(flat_rows(12))
        n = 12
        # A street on the row 4, from x = 1 to x = 10.
        self.plan.streets = {4 * n + x for x in range(1, 11)}
        self.plan.street_paths = [("main", sorted(self.plan.streets))]
        # A home under the street with its entrance on the street, and a home with no street access.
        self.plan.buildings = [
            {"type": "detached_home", "x": 4, "y": 5, "w": 3, "h": 3, "facing": "N", "entrance": 4 * n + 5,
             "setback": 0, "spare": False, "tier": 1},
            {"type": "detached_home", "x": 2, "y": 8, "w": 2, "h": 2, "facing": "S", "entrance": 10 * n + 2,
             "setback": 0, "spare": False, "tier": 1},
        ]
        self.plan.gates = [4 * n + 11]
        self.plan.streets.add(4 * n + 11)
        self.plan.targets_by_type = {"detached_home": 3}

    def test_street_access_share(self):
        result = measures.measure(self.plan)
        self.assertEqual(result["street_access_share"], 0.5)

    def test_counts_by_type(self):
        result = measures.measure(self.plan)
        self.assertEqual(result["buildings_by_type"]["detached_home"], {"target": 3, "placed": 2})
        self.assertEqual(result["missing"], 1)

    def test_share_of_the_walled_area(self):
        result = measures.measure(self.plan)
        self.assertEqual(result["walled_cells"], 144)
        self.assertEqual(result["walled_share_built"], round(13 / 144, 3))

    def test_walk_lengths(self):
        result = measures.measure(self.plan)
        n = 12
        passable = measures.walk_grid(self.plan)
        passable[4 * n + 5] = passable[10 * n + 2] = True
        to_plaza = measures.walk_distance(self.plan.site, passable, self.plan.plaza_cells)
        to_gate = measures.walk_distance(self.plan.site, passable, self.plan.gates)
        self.assertEqual(result["walk_to_plaza"]["count"], 2)
        self.assertAlmostEqual(result["walk_to_plaza"]["max"],
                               round(max(to_plaza[4 * n + 5], to_plaza[10 * n + 2]), 1))
        # The entrance on the street is 6 cells from the gate, along the street.
        self.assertAlmostEqual(to_gate[4 * n + 5], 6.0)
        self.assertEqual(result["homes_with_no_walk_to_gate"], 0)

    def test_closed_wall_with_no_gate_stops_the_walk(self):
        self.plan.gates = []
        result = measures.measure(self.plan)
        self.assertEqual(result["walk_to_gate"]["count"], 0)
        self.assertEqual(result["homes_with_no_walk_to_gate"], 2)


class RunTest(unittest.TestCase):
    def test_same_seed_gives_the_same_measures(self):
        path = os.path.join(RULES, "baseline.json")
        _, a = run.run("crevasse", 2, "hamlet", path, None, size=150, images=False)
        _, b = run.run("crevasse", 2, "hamlet", path, None, size=150, images=False)
        self.assertEqual(a, b)
        self.assertGreater(a["buildings"], 0)
        self.assertLessEqual(a["max_street_step"], 1)


if __name__ == "__main__":
    unittest.main()
