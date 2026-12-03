# Study: a 2D prototype of the greedy village plan

This study tests the rules of the greedy village plan in a 2D program with no Minecraft code. Issue: #1257. Epic:
#968. The program is in `tools/greedy2d/` (see its `README.md`). The study changes no code of the mods.

All the numbers in this study come from the prototype. One cell of the prototype is one block. The prototype does not
use the pieces, the noise or the terrain of the game. Thus the numbers show the behavior of each rule, not the values
of the game.

## Summary

- The greedy plan works on the 6 site presets with the baseline rules. A town gets 37 of its 40 buildings on average,
  and all its homes. Each building has a street access, and each home has a walk to a gate.
- 5 rules give a clear gain:
  - The natural barrier (#1176): 25 % less palisade and 32 % less climb of the palisade.
  - The count of usable ground in the area of the level: 3.6 more buildings, mostly on the mountain side.
  - The slope limit of the streets: with no limit, the streets have steps of up to 26 blocks.
  - The free gates with walkable ground out of the gate (#1177, #1239): on the mountain side, the walk to a gate is 43
    cells, and 79 cells with the axis gates.
  - The prune of the lane ends: 29 % fewer street cells, with the same buildings.
- 4 rules fail:
  - The ring street at a fixed distance from the inner wall breaks on a slope. With no ring street, the towns get more
    buildings and a shorter walk to the plaza.
  - The large types near the gates (barracks) do not find a place: 24 of 36 barracks are missing.
  - Lanes that are near each other cut the ground into strips that are too thin for a home.
  - A side of water or of a crevasse gets no gate, and its homes walk far to a gate.
- 3 rules give no clear gain on these sites: the summed cost from the plaza, the entrance path and the turn cost of the
  streets.
- The band fill of #1146 is a question of street frontage, not of area.

## The prototype

### Site model

A site is a square grid of 240 x 240 cells. Each cell has a height in blocks, a water flag and a barrier code (none,
cliff or crevasse). A cell is a cliff when it is 3 blocks or more above a neighbor. A seeded generator makes 6 presets:
`flat`, `slope`, `mountain`, `river`, `coast` and `crevasse`.

![The 6 site presets, seed 3](greedy-2d-prototype/sites.png)

### Building types

The building types are data in `tools/greedy2d/buildings.json` (#1258). A test adds a new type in the data, and the
planner places it with no change in the code.

| Type | Footprint | Slope limit | Preference | Placement rules |
|---|---|---|---|---|
| detached home | 9 x 9 | 3 | plaza | street access |
| apartment building | 15 x 11 | 3 | plaza | 45 cells or less from the plaza |
| mill | 9 x 8 | 3 | water | 12 cells or less from water |
| warehouse | 15 x 9 | 2 | gate | 45 cells or less from a gate |
| workshop | 9 x 11 | 3 | plaza | 3 cells or more from an apartment building |
| pen | 13 x 13 | 4 | edge | 30 cells or more from the plaza, 4 cells or more from a home |
| barracks | 15 x 11 | 2 | gate | 30 cells or less from a gate |

All the types need a street access. The town level asks for 24 homes, 3 apartment buildings, 6 workshops, 2 pens,
1 mill, 2 warehouses and 2 barracks. The area of the level is the sum of the footprints divided by a target cover of
30 %. The town has 2 walls. The inner wall holds 45 % of the area.

### Steps of the plan

Each step is one function in `tools/greedy2d/planner.py`. Each rule is data in a rules file, and a person can turn it
on or off (`--on RULE`, `--off RULE`).

1. **Plaza.** The plaza (13 x 13) goes on flat ground. A search tests positions on a grid of 8 cells, 48 cells or less
   from the middle. It keeps the position with the most ground 12 blocks or less above or below it.
2. **Region.** A flood from the plaza crosses steps of 1 block or less, and cells 12 blocks or less above or below the
   plaza. The cost of a cell is the length of the path plus 2 for each block of climb. The cells with the lowest cost
   go into the area of the level.
3. **Walls.** A closing and an opening of 3 cells make the line smooth. A wall cell next to water, a cliff or a
   crevasse is a natural barrier and gets no palisade.
4. **Gates.** A gate is on the palisade of the outer wall. A street from the plaza must reach it. The ground out of the
   gate must be walkable for 8 cells. The gates are 60 degrees apart or more, as seen from the plaza.
5. **Streets.** A path search goes from the plaza to each gate, with steps of 1 block or less and a cost for each turn.
   A ring street goes in the band between 2 walls. Then lanes go from the ground that is far from all streets.
6. **Buildings.** The types go in the order of priority. The entrance is on a street, or a path of 3 cells or less goes
   to a street. A candidate with more blocked cells around it comes first, so the buildings pack against the streets
   and the walls.
7. **Prune.** The lane ends that serve no building go away.

![The 8 images of a town on the mountain site, seed 3](greedy-2d-prototype/steps-mountain.png)

![The town on the mountain site, seed 3, baseline rules](greedy-2d-prototype/result-mountain.png)

### Measures

`tools/greedy2d/measures.py` gives the measures of a plan:

- the buildings placed and missing by type,
- the share of the buildings with a street access,
- the walk from each home to the plaza and to the nearest gate. A path search on the grid gives the walk. It uses steps
  of 1 block or less and goes around the buildings and the walls.
- the detour: the walk to the plaza divided by the straight distance,
- the share of the walled area that the buildings cover, for each band,
- the palisade cells, the natural barrier cells and the climb of the palisade.

## Comparison of the rule sets

The comparison uses 4 rule sets on 6 sites, with 3 seeds (1, 2, 3) and the town level. Command:
`python3 tools/greedy2d/compare.py --rules classic baseline dense loose --seeds 3 1 2 --level town`.

| Rule set | Rules |
|---|---|
| `classic` | near the rules of the game. Local cost, gates on the 4 axes of the plaza, a palisade on all the line, no lanes, no count of usable ground |
| `baseline` | the proposed rules (all the steps above) |
| `dense` | the baseline rules, with lanes for 2 rows of homes, then homes until the buildings cover 30 % of the walled area |
| `loose` | the baseline rules with no slope rules. No rise limit, no street slope limit, no slope limit of the buildings, no ground check at the gates |

Mean values of 3 seeds. "Walk" is in cells. "Cover" is the share of the walled area under buildings. "Climb" is the sum
of the height steps along the palisade.

| Site | Rules | Built | Missing | Walk to plaza | Walk to gate | Cover | Outer band cover | Palisade | Natural | Climb |
|---|---|---|---|---|---|---|---|---|---|---|
| flat | classic | 37 | 3 | 43.4 | 30.7 | 0.27 | 0.21 | 380 | 0 | 9 |
| flat | baseline | 36 | 4 | 39.7 | 38.4 | 0.25 | 0.18 | 397 | 0 | 8 |
| flat | dense | 41.7 | 3.3 | 46.7 | 38.0 | 0.29 | 0.26 | 397 | 0 | 8 |
| flat | loose | 36 | 4 | 39.7 | 38.4 | 0.25 | 0.18 | 397 | 0 | 8 |
| slope | classic | 37 | 3 | 43.9 | 31.4 | 0.27 | 0.21 | 392 | 0 | 18 |
| slope | baseline | 35.7 | 4.3 | 40.5 | 38.1 | 0.25 | 0.18 | 405 | 0 | 22 |
| slope | dense | 42.3 | 3.7 | 47.5 | 38.4 | 0.29 | 0.25 | 405 | 0 | 22 |
| slope | loose | 35.7 | 4.3 | 40.6 | 38.4 | 0.25 | 0.18 | 404 | 0 | 22 |
| mountain | classic | 16.3 | 23.7 | 34.1 | 36.8 | 0.14 | 0.05 | 518 | 0 | 149 |
| mountain | baseline | 37.3 | 2.7 | 55.1 | 43.0 | 0.19 | 0.09 | 495 | 202 | 147 |
| mountain | dense | 47.3 | 1.3 | 73.4 | 50.7 | 0.24 | 0.18 | 495 | 202 | 147 |
| mountain | loose | 29.7 | 10.3 | 58.6 | 44.4 | 0.22 | 0.16 | 406 | 92 | 54 |
| river | classic | 40 | 0 | 51.1 | 40.4 | 0.30 | 0.27 | 398 | 0 | 15 |
| river | baseline | 39.3 | 0.7 | 50.1 | 56.6 | 0.28 | 0.23 | 238 | 174 | 11 |
| river | dense | 42.3 | 0.7 | 51.3 | 55.5 | 0.30 | 0.26 | 238 | 174 | 11 |
| river | loose | 39.7 | 0.3 | 49.2 | 48.9 | 0.29 | 0.24 | 240 | 166 | 10 |
| coast | classic | 37.7 | 2.3 | 47.3 | 33.6 | 0.27 | 0.22 | 409 | 0 | 30 |
| coast | baseline | 37 | 3 | 47.5 | 43.7 | 0.25 | 0.18 | 399 | 32 | 30 |
| coast | dense | 44.7 | 2.7 | 51.5 | 41.7 | 0.29 | 0.25 | 399 | 32 | 30 |
| coast | loose | 36.3 | 3.7 | 45.1 | 37.5 | 0.26 | 0.21 | 383 | 27 | 30 |
| crevasse | classic | 38.7 | 1.3 | 53.3 | 35.1 | 0.29 | 0.25 | 394 | 0 | 15 |
| crevasse | baseline | 37 | 3 | 41.7 | 50.8 | 0.26 | 0.19 | 306 | 109 | 10 |
| crevasse | dense | 40 | 2.7 | 42.5 | 48.6 | 0.28 | 0.22 | 306 | 109 | 10 |
| crevasse | loose | 34 | 6 | 41.5 | 46.3 | 0.24 | 0.19 | 300 | 106 | 12 |

- All the runs give a street access to all the buildings, and a walk to a gate from all the homes.
- The `dense` set places more than 40 buildings: the fill adds homes after the targets.
- The mill needs water. The flat, slope, mountain and crevasse sites have no water. Thus each town there misses 1 mill.
- With the `loose` set, the longest step of a street is 2 to 26 blocks (coast: 17 to 26). The walk measure keeps the
  step limit of 1 block, so the walkers go around these steps.
- The `classic` set changes 7 rules. The table "One rule off" gives the effect of each rule alone.

![Mountain site, seed 3: classic, baseline, dense, loose](greedy-2d-prototype/compare-mountain.png)

![River site, seed 3: classic, baseline, dense, loose](greedy-2d-prototype/compare-river.png)

![Crevasse site, seed 3: classic, baseline, dense, loose](greedy-2d-prototype/compare-crevasse.png)

![Coast site, seed 3: classic, baseline, dense, loose](greedy-2d-prototype/compare-coast.png)

![Flat site, seed 3: classic, baseline, dense, loose](greedy-2d-prototype/compare-flat.png)

### One rule off

Each line turns one rule of the baseline set off. Mean values of 12 towns: the flat, mountain, river and crevasse sites
with the seeds 1, 2 and 3.

| Rule off | Built | Missing | Access | Walk to plaza | Walk to gate | Detour (p90) | Cover | Palisade | Natural | Climb | Street cells |
|---|---|---|---|---|---|---|---|---|---|---|---|
| none (baseline) | 37.4 | 2.6 | 1.00 | 46.6 | 47.2 | 1.60 | 0.245 | 359 | 121 | 44.1 | 2186 |
| `pack` | 36.6 | 3.4 | 1.00 | 48.0 | 48.2 | 1.56 | 0.237 | 359 | 121 | 44.1 | 2206 |
| `prune_lanes` | 37.4 | 2.6 | 1.00 | 44.4 | 46.4 | 1.42 | 0.245 | 359 | 121 | 44.1 | 3062 |
| `usable_ground` | 33.8 | 6.2 | 1.00 | 47.1 | 45.7 | 1.52 | 0.242 | 336 | 98 | 33.2 | 2086 |
| `straight_streets` | 36.8 | 3.2 | 1.00 | 49.6 | 48.9 | 1.57 | 0.240 | 359 | 121 | 44.1 | 2195 |
| `summed_cost` | 37.8 | 2.2 | 1.00 | 47.0 | 47.1 | 1.49 | 0.249 | 348 | 122 | 44.3 | 2219 |
| `natural_barriers` | 37.4 | 2.6 | 1.00 | 46.6 | 47.2 | 1.60 | 0.245 | 480 | 0 | 64.9 | 2186 |
| `gate_ground` | 37.7 | 2.3 | 1.00 | 49.7 | 51.2 | 1.52 | 0.248 | 359 | 121 | 44.1 | 2244 |
| `street_access` | 37.1 | 2.9 | 0.38 | 50.9 | 48.7 | 1.68 | 0.243 | 359 | 121 | 44.1 | 1796 |
| `ring_street` | 38.3 | 1.7 | 1.00 | 42.3 | 49.4 | 1.42 | 0.258 | 359 | 121 | 44.1 | 1800 |

Other tests with the baseline rules and the seeds 1, 2 and 3:

| Test | Sites | Built | Walk to plaza | Walk to gate | Gates |
|---|---|---|---|---|---|
| baseline | mountain | 37.3 | 55.1 | 43.0 | 4 |
| gates on the 4 axes | mountain | 36.7 | 70.2 | 78.6 | 2.3 |
| gates on the 4 axes, no ground check | mountain | 38.3 | 79.4 | 56.9 | 4 |
| baseline | flat, slope | 35.8 | 40.1 | 38.3 | 4 |
| gates on the 4 axes | flat, slope | 35.5 | 41.6 | 37.9 | 4 |
| lanes at 7 cells | flat, mountain | 34.0 | 53.7 | 41.9 | 4 |
| lanes at 10 cells (baseline) | flat, mountain | 36.7 | 47.4 | 40.7 | 4 |
| lanes at 14 cells | flat, mountain | 38.0 | 42.9 | 40.8 | 4 |
| entrance on the street only (no path) | flat, mountain, river, crevasse | 37.4 | 44.3 | 49.3 | 3.75 |

![Rules off, seed 3: river with natural barriers, river with no natural barriers, mountain with no count of usable ground, mountain with no street access](greedy-2d-prototype/rules-off.png)

## Rules that work

1. **Natural barrier as a wall (#1176).** A wall cell next to water, a cliff or a crevasse gets no palisade. The palisade
   is 25 % shorter (480 to 359 cells), and its climb is 32 % lower (64.9 to 44.1). On the river site, the palisade goes
   from 398 to 238 cells. The plan does not change: the rule acts only on the wall line.
2. **Count of usable ground.** The area of the level counts only the cells with flat ground around them (a window of
   9 x 9 cells with a height range of 3 blocks or less). On the mountain side, the region then grows along the shelf and
   does not take the steep faces. The towns get 3.6 more buildings on average.
3. **Slope limit of the streets.** Each step of a street is 1 block or less. With no limit, the steps go up to 26 blocks.
4. **Free gates with walkable ground out of the gate (#1177, #1239).** A gate goes on the palisade where a street from the
   plaza can reach it, and where the ground out of the gate is walkable for 8 cells. No gate stands at the foot of a
   cliff. On the mountain side, the free gates give 4 gates and a walk to a gate of 43 cells. The axis gates with the
   ground check give 2.3 gates and 78.6 cells. On the flat and slope sites, the 2 rules give the same walk.
5. **Prune of the lane ends.** The lanes go to all the ground first. After the buildings, the lane ends that serve no
   building go away. The plan keeps 2186 of 3062 street cells (29 % fewer), with the same buildings.
6. **Pack against the streets and the walls.** A candidate with more blocked cells around it comes first. With no pack
   rule, the towns get 0.8 fewer buildings. A large building in the middle of a block leaves strips that are too thin
   for a home.
7. **Building types as data (#1258).** 7 types with 6 footprints and different rules use the same code. A new type
   needs only a line of data.

## Rules that fail

1. **Ring street at a fixed distance from the inner wall (#1146).** On the mountain site, the slope limit cuts the ring
   into short parts, and the plan keeps 0 of 112 cells (seed 3). On flat ground, the ring street takes ground that the
   lanes use better. With no ring street, the towns get 0.9 more buildings and a walk to the plaza that is 4.3 cells
   shorter.
2. **Large types near the gates.** The barracks (15 x 11) must be 30 cells or less from a gate. Near a gate, the main
   street, the ring street and the wall cut the ground. 24 of 36 barracks and 12 of 36 pens are missing with the
   baseline rules. A large type needs a plot before the streets cut the ground.
3. **Lanes that are near each other.** A row of homes on each side of a lane needs about 21 cells. Lanes at 7 cells from
   all ground cut the blocks into thinner strips. The towns get 34.0 buildings with lanes at 7 cells, 36.7 at 10 cells
   and 38.0 at 14 cells.
4. **A side with no gate.** On the river and crevasse sites, the ground out of the wall on one side is water or a
   crevasse. The ground check gives that side no gate. The homes on that side walk up to 122 cells to a gate (river,
   seed 1). The mean walk to a gate on these sites is 50.8 to 56.6 cells. A bridge gate (#1176) can give that side a
   gate.

These rules give no clear gain on these sites:

- **Summed cost from the plaza.** The cost along the path from the plaza gives almost the same plan as the local cost
  (37.4 and 37.8 buildings).
- **Entrance path of 1 to 3 cells.** The towns get 37.4 buildings with and with no path.
- **Cost of a turn.** The streets with a turn cost give 0.6 more buildings and a walk to the plaza that is 3 cells
  shorter. The gain is small.

## Fit with the issues of the epic

- **#1258 (types and footprints).** The data model works. The open point is the order: the large types (barracks, pen)
  must get a plot before the lanes, or the plan must keep free blocks for them.
- **#1239 (steep site).** The gate rule removes the gates at the foot of a cliff. On the mountain site, the 90th
  percentile of the walk to a gate is 57 to 92 cells. The detour to the plaza is 1.27 on average for the 90th
  percentile.
- **#1176 (natural barrier).** The rule works for the wall. The side with no palisade needs a bridge or a second gate.
- **#1177 (gate and street axis).** The free gates fit the steep terrain better than the axis gates. On gentle sites,
  the 2 rules give the same walk.
- **#1186 and #1146 (town fill).** The cover of the outer band is 0.09 to 0.23 with the baseline rules, and 0.18 to 0.26
  with the `dense` set. The limit is the street frontage, not the area: the fill adds homes only where a street passes.

## Questions for the owner

1. **Gates.** Do you agree with the free gates on all sites, with the ground check out of the gate?
2. **Natural barrier.** On a river or a crevasse, do you want a bridge gate on the side with no palisade, or a longer
   walk for the homes of that side?
3. **Ring street.** Can the bands have lanes from the main streets in place of a ring street?
4. **Large buildings.** Can the barracks and the warehouses stand in the core, or must they stay near a gate?
5. **Mill.** Can a village with no water have no mill, or does it need a windmill type?
6. **Cover.** Which cover of the walled area do you want? The baseline gives 0.25, and the `dense` set gives 0.29.
7. **Next step.** Do you want the in-game plan to take these rules in this order: natural barrier, usable ground, free
   gates, then the street rules?

## Limits of the study

- The prototype uses its own sites, not the noise of the game. The mountain preset has shelves and cliffs, but no
  caves and no overhangs.
- The streets are free paths on the grid, 3 cells wide. The game uses fixed pieces of 5 blocks in width. A free path
  must become pieces in the game.
- The buildings are rectangles. The prototype does not check the inside of a building, the beds or the job blocks.
- The walk measure does not count the stairs of the game. A step of 1 block costs the same as a flat cell.
- The prototype places the buildings on the terrain with no terraforming. The game shapes the ground under the pieces.
- The time of a town plan is about 4 s in Python. The time in Java is not measured.
- No agent can run the game client. The look of the plans in the game is not verified.
