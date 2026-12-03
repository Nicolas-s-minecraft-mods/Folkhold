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

## Commands

```sh
python3 tools/greedy2d/sites.py --seed 3 --out out/
```

The command writes `out/sites.png`, one image of each preset, and one line of numbers for each site.

## Tests

```sh
python3 -m unittest discover -s tools/greedy2d -p "test_*.py"
```
