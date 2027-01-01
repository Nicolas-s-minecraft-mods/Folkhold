# Study: a 2D prototype of the greedy village plan

This study tests the rules of the greedy village plan in a 2D program with no Minecraft code. Issue: #1257. Epic:
#968. The program is in `tools/greedy2d/` (see its `README.md`). The study changes no code of the mods.

All the numbers in this study come from the prototype. One cell of the prototype is one block. The prototype does not
use the pieces, the noise or the terrain of the game. Thus the numbers show the behavior of each rule, not the values
of the game.

## Summary

- The greedy plan works on the 6 site presets with the baseline rules. A town gets 37 of its 40 buildings on average.
  Each building has a street access, and each home has a walk to a gate.
- 5 rules give a clear gain:
  - The natural barrier (#1176): 25 % less palisade and 32 % less climb of the palisade.
  - The count of usable ground in the area of the level: 3.7 more buildings, mostly on the mountain side.
  - The slope limit of the streets: with no limit, the streets have steps of up to 26 blocks.
  - The free gates with walkable ground out of the gate (#1177, #1239): on the mountain side, the walk to a gate is 43
    cells, and 79 cells with the axis gates.
  - The prune of the lane ends: 29 % fewer street cells, with the same buildings.
- 4 rules of the baseline set fail. The [draft rule set](#the-draft-rule-set) replaces them:
  - The ring street at a fixed distance from the inner wall breaks on a slope. With no ring street, the towns get more
    buildings and a shorter walk to the plaza.
  - The large types near the gates (barracks) do not find a place: 24 of 36 barracks are missing.
  - Lanes that are near each other cut the ground into strips that are too thin for a home.
  - A side of water or of a crevasse gets no gate, and its homes walk far to a gate.
- 3 rules give no clear gain on these sites: the summed cost from the plaza, the entrance path and the turn cost of the
  streets.
- The band fill of #1146 is a question of street frontage, not of area.
- With the draft rule set, all the large buildings find a place on all the sites. The streets are one network, and a
  river side or a crevasse side can have a bridge. The buildings have the footprints of the game, and another
  footprint needs no change in the code.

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

Each step is one function. Each rule is data in a rules file, and a person can turn it on or off (`--on RULE`,
`--off RULE`). The rules with the mark (draft) are on only in the draft rule set.

1. **Plaza.** The plaza goes on flat ground. It has 13 x 13 cells, and 15 x 15 cells with the draft rules: the size of the plaza template of the game. A search tests positions on a grid of 8 cells, 48 cells or less
   from the middle. It keeps the position with the most ground 12 blocks or less above or below it.
2. **Region.** A flood from the plaza crosses steps of 1 block or less, and cells 12 blocks or less above or below the
   plaza. The cost of a cell is the length of the path plus 2 for each block of climb. The cells with the lowest cost
   go into the area of the level.
3. **Walls.** A closing and an opening of 3 cells make the line smooth. A wall cell next to water, a cliff or a
   crevasse is a natural barrier and gets no palisade.
4. **Gates.** A gate is on the palisade of the outer wall. A street from the plaza must reach it. The ground out of the
   gate must be walkable for 8 cells. The gates are 60 degrees apart or more, as seen from the plaza. (draft) Each new
   gate goes where it makes the walk from the ground to a gate the shortest. A gate can also be a bridge.
5. **Second bank.** (draft) A village next to a river gets one bridge and ground on the other bank. The region, the walls
   and the gates start again on the ground with the deck.
6. **Main streets.** A path search goes from the plaza to each gate, with steps of 1 block or less and a cost for each
   turn.
7. **Large plots.** (draft) The large buildings take their plots before the lanes cut the ground.
8. **Streets.** A ring street goes in the band between 2 walls, or (draft) a band street connects the main streets. Then
   lanes go from the ground that is far from all streets.
9. **Buildings.** The types go in the order of priority. The entrance is on a street, or a path of 3 cells or less goes
   to a street. A candidate with more blocked cells around it comes first, so the buildings pack against the streets
   and the walls.
10. **Prune.** The lane ends that serve no building go away.
11. **Tiers.** (draft) The buildings go up in tier until the village has the beds and the jobs of its level.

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

This comparison uses 4 rule sets on 6 sites, with 3 seeds (1, 2, 3) and the town level. Command:
`python3 tools/greedy2d/compare.py --rules classic baseline dense loose --seeds 3 1 2 --level town`.

| Rule set | Rules |
|---|---|
| `classic` | near the rules of the game. Local cost, gates on the 4 axes of the plaza, a palisade on all the line, no lanes, no count of usable ground |
| `baseline` | the proposed rules (all the steps above) |
| `dense` | the baseline rules, with lanes for 2 rows of homes, then homes until the buildings cover 30 % of the walled area |
| `loose` | the baseline rules with no slope rules. No rise limit, no street slope limit, no slope limit of the buildings, no ground check at the gates |

Mean values of 3 seeds. "Walk" is in cells. "Cover" is the share of the walled area under buildings. "Climb" is the sum
of the height steps along the palisade.

| Site | Rules | Built | Missing | Spare plots | Walk to plaza | Walk to gate | Cover | Outer band cover | Palisade | Natural | Climb |
|---|---|---|---|---|---|---|---|---|---|---|---|
| flat | classic | 37 | 3 | 0 | 43.4 | 30.7 | 0.27 | 0.21 | 380 | 0 | 9 |
| flat | baseline | 36 | 4 | 0 | 39.7 | 38.4 | 0.25 | 0.18 | 397 | 0 | 8 |
| flat | dense | 36.7 | 3.3 | 5 | 41.9 | 37.7 | 0.29 | 0.26 | 397 | 0 | 8 |
| flat | loose | 36 | 4 | 0 | 39.7 | 38.4 | 0.25 | 0.18 | 397 | 0 | 8 |
| slope | classic | 37 | 3 | 0 | 43.9 | 31.4 | 0.27 | 0.21 | 392 | 0 | 18 |
| slope | baseline | 35.7 | 4.3 | 0 | 40.5 | 38.1 | 0.25 | 0.18 | 405 | 0 | 22 |
| slope | dense | 36.3 | 3.7 | 5.7 | 43.1 | 38.7 | 0.29 | 0.25 | 405 | 0 | 22 |
| slope | loose | 35.7 | 4.3 | 0 | 40.6 | 38.4 | 0.25 | 0.18 | 404 | 0 | 22 |
| mountain | classic | 16 | 24 | 0 | 32.7 | 37.5 | 0.14 | 0.05 | 518 | 0 | 149 |
| mountain | baseline | 37.3 | 2.7 | 0 | 55.1 | 43 | 0.19 | 0.09 | 495 | 202 | 147 |
| mountain | dense | 38.7 | 1.3 | 8 | 54 | 47.2 | 0.23 | 0.18 | 495 | 202 | 147 |
| mountain | loose | 29.3 | 10.7 | 0 | 58 | 44.1 | 0.22 | 0.16 | 406 | 92 | 54 |
| river | classic | 40 | 0 | 0 | 51.1 | 40.4 | 0.30 | 0.27 | 398 | 0 | 15 |
| river | baseline | 39 | 1 | 0 | 49.2 | 56.7 | 0.28 | 0.23 | 238 | 174 | 11 |
| river | dense | 39.3 | 0.7 | 2.7 | 48.5 | 57.3 | 0.29 | 0.26 | 238 | 174 | 11 |
| river | loose | 39.7 | 0.3 | 0 | 49.2 | 48.9 | 0.29 | 0.24 | 240 | 166 | 10 |
| coast | classic | 37.7 | 2.3 | 0 | 47.3 | 33.6 | 0.27 | 0.22 | 409 | 0 | 30 |
| coast | baseline | 37 | 3 | 0 | 47.6 | 43.7 | 0.25 | 0.18 | 399 | 32 | 30 |
| coast | dense | 37.3 | 2.7 | 7 | 46.2 | 45 | 0.29 | 0.25 | 399 | 32 | 30 |
| coast | loose | 36.3 | 3.7 | 0 | 45.1 | 37.5 | 0.26 | 0.21 | 383 | 27 | 30 |
| crevasse | classic | 38.7 | 1.3 | 0 | 53.3 | 35.1 | 0.29 | 0.25 | 394 | 0 | 15 |
| crevasse | baseline | 37 | 3 | 0 | 41.7 | 51.2 | 0.26 | 0.19 | 306 | 109 | 10 |
| crevasse | dense | 37.3 | 2.7 | 2.3 | 40.8 | 50.4 | 0.27 | 0.22 | 306 | 109 | 10 |
| crevasse | loose | 33.7 | 6.3 | 0 | 41.7 | 46 | 0.24 | 0.19 | 300 | 106 | 12 |

- All the runs give a street access to all the buildings, and a walk to a gate from all the homes.
- The fill of the `dense` set adds spare plots after the targets. A spare plot is a plot for a later home.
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
| none (baseline) | 37.3 | 2.7 | 1.00 | 46.4 | 47.3 | 1.57 | 0.244 | 359 | 121 | 44.1 | 2186 |
| `pack` | 36.5 | 3.5 | 1.00 | 47.6 | 48.2 | 1.53 | 0.236 | 359 | 121 | 44.1 | 2206 |
| `prune_lanes` | 37.3 | 2.7 | 1.00 | 44.2 | 46.5 | 1.42 | 0.244 | 359 | 121 | 44.1 | 3062 |
| `usable_ground` | 33.7 | 6.3 | 1.00 | 47.2 | 45.6 | 1.52 | 0.241 | 336 | 98 | 33.2 | 2084 |
| `straight_streets` | 36.8 | 3.2 | 1.00 | 49.6 | 48.6 | 1.54 | 0.240 | 359 | 121 | 44.1 | 2190 |
| `summed_cost` | 37.8 | 2.2 | 1.00 | 47.5 | 47.0 | 1.49 | 0.249 | 348 | 122 | 44.3 | 2216 |
| `natural_barriers` | 37.3 | 2.7 | 1.00 | 46.4 | 47.3 | 1.57 | 0.244 | 480 | 0 | 64.9 | 2186 |
| `gate_ground` | 37.7 | 2.3 | 1.00 | 49.9 | 51.4 | 1.52 | 0.248 | 359 | 121 | 44.1 | 2253 |
| `street_access` | 37.1 | 2.9 | 0.38 | 51.0 | 48.6 | 1.68 | 0.243 | 359 | 121 | 44.1 | 1796 |
| `ring_street` | 38.2 | 1.8 | 1.00 | 42.2 | 49.5 | 1.42 | 0.258 | 359 | 121 | 44.1 | 1796 |

Other tests with the baseline rules and the seeds 1, 2 and 3:

| Test | Sites | Built | Walk to plaza | Walk to gate | Gates |
|---|---|---|---|---|---|
| baseline | mountain | 37.3 | 55.1 | 43.0 | 4 |
| gates on the 4 axes | mountain | 36.7 | 70.7 | 79.0 | 2.3 |
| gates on the 4 axes, no ground check | mountain | 37.7 | 79.3 | 56.5 | 4 |
| baseline | flat, slope | 35.8 | 40.1 | 38.3 | 4 |
| gates on the 4 axes | flat, slope | 35.5 | 41.6 | 37.9 | 4 |
| lanes at 7 cells | flat, mountain | 34.0 | 53.5 | 41.7 | 4 |
| lanes at 10 cells (baseline) | flat, mountain | 36.7 | 47.4 | 40.7 | 4 |
| lanes at 14 cells | flat, mountain | 38.0 | 42.9 | 40.8 | 4 |
| entrance on the street only (no path) | flat, mountain, river, crevasse | 37.4 | 44.4 | 49.3 | 3.75 |

![Rules off, seed 3: river with natural barriers, river with no natural barriers, mountain with no count of usable ground, mountain with no street access](greedy-2d-prototype/rules-off.png)

## The draft rule set

`rules/draft.json` is the base of the plan for the game. It keeps the rules that work and replaces the rules that fail.

| Rule | Effect |
|---|---|
| `large_plots` | A type is large when its footprint is 1.5 times the footprint of the home or more. It takes its plot before the lanes. When no street has a free plot, it takes free ground, and a lane goes to its entrance. |
| `band_street` | A path search connects each main street to the next one in the band. It obeys the slope limit and goes around the cliffs. |
| `water_gates` | A side along a river or a crevasse can have a bridge gate, when the other bank is 24 cells or less away. A village at the sea with no bridge gets a pier. |
| `two_banks` | A bridge goes from the bank of the plaza to the other bank, at the shortest way from the plaza. The deck is flat and 5 cells wide: 3 cells of street and 2 cells of rails. It has 24 cells or less. The other bank needs 1200 cells of ground or more, and it gets a land gate. A village with no such place stays on one bank. |
| `gate_spread` | Each new gate goes where it makes the mean walk to a gate the shortest. |
| `joined_lanes` | The prune keeps each junction between 2 lanes. |
| `side_slope` | A street gets no side cell with a step of 2 blocks or more. A lane can end on a side cell, thus this cell needs a walk to the center line. |
| `plaza_frontage` | A building can have its entrance on the plaza. |
| `lanes`, `access_depth: auto` | The space between 2 lanes comes from the depth of the home. |
| `fill_band` | The ground that stays free gets spare plots, until the plots cover 30 % of the walled area. |
| `small_footprints` | When no plot is free for the footprint of a type, its small footprint takes the place. |
| `any_ground` | When no plot is free in the limits of a type, the best plot out of these limits takes its place. Its height range is 5 blocks or less. A type of the water stays near the water. When no such plot is free along the streets, the building goes on free ground with a new lane of 40 cells or less. |
| `building_slope`, `long_side` | A long building has a higher slope limit. |
| `gate_rows` | No plot goes on the 3 rows of a gate. |
| `floor_gap` | The ground of a plot is 5 blocks or less above or below the street at its entrance. |
| `tiers` | The buildings go up in tier while the beds or the jobs of the level are short. |

### Result with the building types of the baseline

Mean values of a town, 3 seeds. "Large missing" is the number of the missing barracks, warehouses, apartment buildings
and pens. "Street parts" is the number of separate parts of the street network: 1 is a network with no break. A pier is
not a way out in the walk to a gate. Command: `python3 tools/greedy2d/compare.py --rules baseline draft --seeds 3 1 2`.

| Site | Rules | Built | Missing | Large missing | Spare plots | Walk to plaza | Walk to gate | Walk to gate (p90) | Street parts | Outer band cover |
|---|---|---|---|---|---|---|---|---|---|---|
| flat | baseline | 36 | 4 | 3 | 0 | 39.7 | 38.4 | 55.9 | 2.7 | 0.18 |
| flat | draft | 39 | 1 | 0 | 1.3 | 37.4 | 44.9 | 63.7 | 1 | 0.26 |
| slope | baseline | 35.7 | 4.3 | 3.3 | 0 | 40.5 | 38.1 | 56.5 | 3.3 | 0.18 |
| slope | draft | 39 | 1 | 0 | 1 | 42.9 | 42.2 | 61.1 | 1 | 0.26 |
| mountain | baseline | 37.3 | 2.7 | 1.7 | 0 | 55.1 | 43 | 74.1 | 4.3 | 0.09 |
| mountain | draft | 39 | 1 | 0 | 7.3 | 62.7 | 52.9 | 83.5 | 1 | 0.18 |
| river | baseline | 39 | 1 | 0.7 | 0 | 49.2 | 56.7 | 86.5 | 5.7 | 0.23 |
| river | draft | 40 | 0 | 0 | 3 | 38.3 | 42.6 | 64.7 | 1 | 0.25 |
| coast | baseline | 37 | 3 | 2.3 | 0 | 47.6 | 43.7 | 67.6 | 3 | 0.18 |
| coast | draft | 39.3 | 0.7 | 0 | 1.3 | 42.9 | 46.2 | 62.5 | 1 | 0.24 |
| crevasse | baseline | 37 | 3 | 2 | 0 | 41.7 | 51.2 | 82.7 | 3 | 0.19 |
| crevasse | draft | 39 | 1 | 0 | 3 | 38.5 | 42.9 | 58.5 | 1 | 0.26 |
| all | baseline | 37 | 3 | 2.2 | 0 | 45.6 | 45.2 | 70.6 | 3.7 | 0.18 |
| all | draft | 39.2 | 0.8 | 0 | 2.8 | 43.8 | 45.3 | 65.7 | 1 | 0.24 |

- No large building is missing in the 18 towns. With the baseline rules, 24 of 36 barracks and 12 of 36 pens are
  missing. The mill is the only type that is missing with the draft rules: the water is too far from the village, or the
  site has no water.
- The streets are one network in the 18 towns. With the baseline rules, the prune cuts the network into 3.7 parts on
  average.
- On the river sites, the walk to a gate goes from 56.7 to 42.6 cells. On the crevasse sites, it goes from 51.2 to 42.9
  cells.
- On the flat, slope, mountain and coast sites, the mean walk to a gate is 2.5 to 9.9 cells longer. The cause
  is not measured.
- On the mountain sites, the walk to the plaza is 7.6 cells longer.

### Result with the footprints of the game

`catalogue.json` has 16 building types from 9 x 9 to 17 x 21. The footprints are those of the base style of the
game. The town hall, the watermill and the barracks with a yard are not in the game: their footprints are values of the
draft. The image shows the baseline rules (top) and the draft rules (bottom) with these types.

![Towns with the footprints of the game: baseline rules on top, draft rules below. River seed 1, mountain seed 1, crevasse seed 3](greedy-2d-prototype/draft-before-after.png)

One rule off, with these types. Mean values of 8 towns: the flat, mountain, river and coast sites, with the seeds 1 and
3.

| Rules | Built | Missing | Large missing | Walk to plaza | Walk to gate | Street parts |
|---|---|---|---|---|---|---|
| baseline | 35.5 | 2.5 | 2.1 | 49.3 | 45.2 | 4.6 |
| draft, `large_plots` off | 36.4 | 1.6 | 1 | 50.2 | 41.7 | 1 |
| draft, `band_street` off | 37.5 | 0.5 | 0 | 56.8 | 47.4 | 1 |
| draft | 37.5 | 0.5 | 0 | 57.5 | 46.2 | 1 |

- The step of the large plots gives a place to each large building. The large buildings take the ground near the
  plaza, so the walk of the homes to the plaza is 7 cells longer.
- The band street changes the measures only a little. Its effect is on the shape: a street goes along the wall from one
  main street to the next one. On the mountain, the band has separate parts and can have no band street. The lanes
  serve these parts.

### Another footprint, and the building tiers

The footprint of a type is one line of data, or the option `--footprint detached_home=12x20`. The region, the walls and
the spaces between the lanes follow it. A tier of a building changes its floors, its beds and its jobs, not its
footprint (#970). The table gives the homes of 3 towns (15 homes for each town) and the mean beds of a town. A town
needs 64 beds:

| Site | Homes of 12 x 20 | Homes of 9 x 9 | Homes missing, `small_footprints` off | Beds, tier 1 for all, `small_footprints` off | Beds, with tiers, `small_footprints` off |
|---|---|---|---|---|---|
| flat | 45 | 0 | 0 | 64 | 64 |
| slope | 42 | 3 | 3 | 62 | 64 |
| mountain | 15 | 30 | 30 | 44 | 64 |
| river | 45 | 0 | 0 | 68 | 68 |
| coast | 42 | 3 | 3 | 63.3 | 65.3 |
| crevasse | 43 | 2 | 2 | 62.7 | 64 |

- Each town gets its 15 homes. When no plot of 12 x 20 is free, a home of 9 x 9 takes the place (`small_footprint` of
  the type, rule `small_footprints`).
- **Mountain:** the shelves between the cliffs are too narrow for 12 x 20. Of all the positions of this footprint, 47 to
  69 % touch a cliff or a wall, and 20 to 36 % have a slope above 3 blocks. The town also uses all the ground that it
  can reach. The higher slope limit gives only 3 more homes of 12 x 20 (15 in place of 12, for 3 towns).
- **Coast:** the slope is the cause. With a limit of 3 blocks and no small homes, the 3 towns get 25 of 45 homes. With 5
  blocks, they get 42.
- The slope limit of a long building goes up 1 block for each 4 cells above 12 (rule `building_slope`). Thus a building
  of 20 blocks in length has a limit of 5. The game needs a base or a terrace under it.
- With no small homes, the higher tiers give the beds that are missing (#1011).
- The beds and the jobs of each tier are values of the draft. The design of the tiers (#974) gives the real values.

![Homes of 12 x 20 on the river and on the mountain, then a town on the coast and a village on a river](greedy-2d-prototype/draft-footprints.png)

### Buildings near the water

A type with the field `without_water` needs water near the village. On a dry site, the watermill becomes a windmill and
the fishing hut goes away. Thus a village on a river gets fishing huts near the water with no special code (#1626).

## Rules that work

1. **Natural barrier as a wall (#1176).** A wall cell next to water, a cliff or a crevasse gets no palisade. The palisade
   is 25 % shorter (480 to 359 cells), and its climb is 32 % lower (64.9 to 44.1). On the river site, the palisade goes
   from 398 to 238 cells. The plan does not change: the rule acts only on the wall line.
2. **Count of usable ground.** The area of the level counts only the cells with flat ground around them (a window of
   9 x 9 cells with a height range of 3 blocks or less). On the mountain side, the region then grows along the shelf and
   does not take the steep faces. The towns get 3.7 more buildings on average.
3. **Slope limit of the streets.** Each step of a street is 1 block or less. With no limit, the steps go up to 26 blocks.
4. **Free gates with walkable ground out of the gate (#1177, #1239).** A gate goes on the palisade where a street from the
   plaza can reach it, and where the ground out of the gate is walkable for 8 cells. No gate stands at the foot of a
   cliff. On the mountain side, the free gates give 4 gates and a walk to a gate of 43 cells. The axis gates with the
   ground check give 2.3 gates and 79.0 cells. On the flat and slope sites, the 2 rules give the same walk.
5. **Prune of the lane ends.** The lanes go to all the ground first. After the buildings, the lane ends that serve no
   building go away. The plan keeps 2186 of 3062 street cells (29 % fewer), with the same buildings.
6. **Pack against the streets and the walls.** A candidate with more blocked cells around it comes first. With no pack
   rule, the towns get 0.8 fewer buildings. A large building in the middle of a block leaves strips that are too thin
   for a home.
7. **Building types as data (#1258).** 7 types with 6 footprints and different rules use the same code. A new type
   needs only a line of data.

## Rules of the baseline set that fail

1. **Ring street at a fixed distance from the inner wall (#1146).** On the mountain site, the slope limit cuts the ring
   into short parts, and the plan keeps 0 of 112 cells (seed 3). On flat ground, the ring street takes ground that the
   lanes use better. With no ring street, the towns get 0.9 more buildings and a walk to the plaza that is 4.2 cells
   shorter.
2. **Large types near the gates.** The barracks (15 x 11) must be 30 cells or less from a gate. Near a gate, the main
   street, the ring street and the wall cut the ground. 24 of 36 barracks and 12 of 36 pens are missing with the
   baseline rules. A large type needs a plot before the lanes cut the ground
   (rule `large_plots`).
3. **Lanes that are near each other.** A row of homes on each side of a lane needs about 21 cells. Lanes at 7 cells from
   all ground cut the blocks into thinner strips. The towns get 34.0 buildings with lanes at 7 cells, 36.7 at 10 cells
   and 38.0 at 14 cells.
4. **A side with no gate.** On the river and crevasse sites, the ground out of the wall on one side is water or a
   crevasse. The ground check gives that side no gate. The homes on that side walk up to 122 cells to a gate (river,
   seed 1). The mean walk to a gate on these sites is 51.2 to 56.7 cells. A bridge gate (#1176) gives that side a
   gate (rule `water_gates`).

These rules give no clear gain on these sites:

- **Summed cost from the plaza.** The cost along the path from the plaza gives almost the same plan as the local cost
  (37.3 and 37.8 buildings).
- **Entrance path of 1 to 3 cells.** The towns get 37.3 buildings with a path and 37.4 with no path.
- **Cost of a turn.** The streets with a turn cost give 0.6 more buildings and a walk to the plaza that is 3 cells
  shorter. The gain is small.

## Fit with the issues of the epic

- **#1258 (types and footprints).** The data model works with the 16 types of the catalogue and with other footprints.
- **#1239 (steep site).** No gate stands at the foot of a cliff. The band street has no break between 2 main streets
  that it connects.
- **#1176 (natural barrier).** The wall uses the barrier, and a bridge gate serves the side with no palisade.
- **#1177 (gate and street axis).** The free gates fit the steep terrain better than the axis gates.
- **#1186 and #1146 (town fill).** The cover of the outer band is 0.09 to 0.23 with the baseline rules, and 0.18 to 0.26
  with the draft rules. The limit is the street frontage, not the area.
- **#970 and #1011 (tiers).** The plan counts the beds and the jobs of each tier on a fixed footprint.
- **#1057 (bridges).** A bridge at a gate goes out of the village. The bridge of the rule `two_banks` is in the village,
  between its 2 banks. On the 8 river sites of the seeds 1 to 8, each city has ground on the 2 banks: 2,200 to 3,200
  cells on the other bank, a bridge of 7 to 15 cells and all its 52 buildings. The villages and the towns of these sites
  stay on one bank.
- **#1626 (fishing huts).** The distance to the water is a placement rule in the data.

## Decisions and questions

- **Look.** The owner accepts the shape of the mountain villages of the draft.
- **River.** A village can have ground on the 2 banks of a river. The owner made this decision (#1057).
- **Small ground.** A smaller home takes the place of a large home that does not fit.
- **Question: spare plots.** What stands on a spare plot: nothing, a garden or an outbuilding?

## Limits of the study

- The prototype uses its own sites, not the noise of the game. The mountain preset has shelves and cliffs, but no
  caves and no overhangs.
- The streets are free paths on the grid, 3 cells wide. The game uses fixed pieces of 5 blocks in width. A free path
  must become pieces in the game.
- The buildings are rectangles with the entrance in the middle of one side. The prototype does not check the inside of a
  building. The beds and the jobs of a tier are values of the draft.
- The walk measure does not count the stairs of the game. A step of 1 block costs the same as a flat cell.
- The prototype places the buildings on the terrain with no terraforming. The game shapes the ground under the pieces.
- The time of a town plan is about 4 s in Python. The time in Java is not measured.
- No agent can run the game client. The look of the plans in the game is not verified.
