# greedy2d: a 2D prototype of the greedy village plan

This folder holds a 2D program that studies the greedy village plan with no Minecraft code (issue #1257). It uses
Python 3 and Pillow.

## Site model

`terrain.py` makes a site. A site is a square grid of cells, and one cell is one block. Each cell has:

- a height in blocks,
- a water flag,
- a barrier code: none, cliff or crevasse.

A cell is a cliff when it is 3 blocks or more above one of its 4 neighbors (`cliff_drop`). The generator marks the
crevasse cells. The same preset and the same seed give the same site.

| Preset | Site |
|---|---|
| `flat` | flat ground with a height range of about 4 blocks |
| `slope` | a gentle slope (about 12 %) |
| `mountain` | a mountain side with flat shelves and cliffs between them |
| `river` | gentle ground with a river that a walker cannot cross |
| `coast` | a slope that goes down to the sea |
| `crevasse` | gentle ground with a deep crevasse through the site |

## Building types

`buildings.json` gives the building types and the targets of each level. A new type needs no change in the code.

| Field | Meaning |
|---|---|
| `footprint` | width along the entrance side x depth, in blocks |
| `entrance` | the side with the entrance (`front`: the middle of the side that faces the street) |
| `priority` | the planner places the types in this order, low first |
| `max_slope` | the largest height difference in blocks inside the footprint |
| `prefer` | the order of the candidates: `plaza`, `gate`, `water`, `edge` (far from the plaza first) |
| `rules` | `street_access`, `max_plaza_distance`, `min_plaza_distance`, `max_gate_distance`, `max_water_distance`, `avoid` (types and a distance in cells) |

The types are: detached home, apartment building, mill, warehouse, workshop, pen and barracks. A level gives the number
of walls, the target cover of the walled area and the count of each type. The levels are `hamlet`, `village`, `town`
and `city`.

## Rules

A rules file in `rules/` gives the constraints of the plan. Each rule has `enabled` and its values. A file with
`extends` starts from the rules of another file.

| File | Rules |
|---|---|
| `baseline.json` | the proposed rules |
| `classic.json` | near the rules of the game: local cost, gates on the 4 axes of the plaza, a palisade on all the line, no lanes |
| `dense.json` | the baseline rules, then homes until the buildings cover 30 % of the walled area |
| `loose.json` | the baseline rules with no slope rules |

`planner.py` gives the meaning of each rule in the function that reads it.

## Planner

`planner.py` makes the plan in 7 steps. Each step is one function, so you can change one rule alone.

1. `place_plaza`: the plaza on flat ground, at the position with the most good ground around it.
2. `grow_region`: a flood from the plaza with a step limit. The cells with the lowest cost come first, until the
   level has its area. The cost is a sum along the path from the plaza, with a cost for each block of climb.
3. `plan_walls`: one wall for each level of the area. A wall cell next to water, a cliff or a crevasse is a natural
   barrier and gets no palisade.
4. `place_gates`: the gates on the palisade of the outer wall, with walkable ground out of the gate.
5. `lay_streets`: a path search from the plaza to each gate with a slope limit, a ring street in each band, then
   lanes to the ground that is far from the streets.
6. `place_buildings`: the buildings type by type. The entrance is on a street, or a short path of 3 cells or less
   goes to a street.
7. `prune_streets`: the lane ends that serve no building go away.

## Commands

```sh
python3 tools/greedy2d/sites.py --seed 3 --out out/
python3 tools/greedy2d/run.py --site mountain --seed 3 --level town --out out/
python3 tools/greedy2d/run.py --site river --seed 1 --level village --off natural_barriers --out out/river
```

- `sites.py` writes `out/sites.png`, one image of each preset, and one line of numbers for each site.
- `run.py` writes one PNG file for each step (`00_site.png` to `07_prune.png`), `result.png`, `plan.json` and
  `measures.json`. The options `--on RULE` and `--off RULE` turn one rule on or off. The option `--rules` selects a
  rules file.
- The same arguments give the same files.

```sh
python3 tools/greedy2d/compare.py --rules classic baseline dense loose --seeds 3 1 2 --level town --out out/compare
```

`compare.py` runs each rule set on each site and seed. It writes `compare.json` (the measures of each run),
`compare.md` (the mean values for each site and rule set) and one sheet of result images for each site. The 72 runs
of this example take about 5 minutes.

## Measures

`measures.py` gives the measures of a plan in `measures.json`:

| Measure | Meaning |
|---|---|
| `buildings_by_type`, `missing` | the buildings placed and the target of each type |
| `street_access_share` | the share of the buildings with the entrance on a street, or with a short path to a street |
| `walk_to_plaza`, `walk_to_gate` | the walk in cells from each home to the plaza and to the nearest gate: count, mean, 90th percentile and maximum |
| `detour_to_plaza` | the walk to the plaza divided by the straight distance |
| `homes_with_no_walk_to_plaza`, `homes_with_no_walk_to_gate` | the homes with no path |
| `walled_share_built`, `walled_share_used` | the share of the walled area under buildings, and under buildings, streets and plaza |
| `bands` | the cells and the cover of each band, inner wall first |
| `walls` | for each wall: palisade cells, natural barrier cells and the climb of the palisade |
| `max_street_step` | the largest step in blocks along a street |

The walk is a path search on the grid. A walker moves to the 8 neighbor cells, with steps of 1 block or less. A walker
does not cross water, a barrier, a building or a wall cell. A street cell on a wall is a gate.

The study of the results is in `docs/research/greedy-2d-prototype.md`.

## Tests

```sh
python3 -m unittest discover -s tools/greedy2d -p "test_*.py"
```
