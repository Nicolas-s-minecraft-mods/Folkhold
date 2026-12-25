# Design: schematics pack for Litematica

This note gives the design of the schematics pack: a set of Litematica schematics for survival play. Epic: #1581. The
note changes no code.

## Summary

- The pack gives survival buildings to a player with no skill in building: starter bases, houses, animal pens,
  stables, farm buildings, a greenhouse, and mine and quarry entrances.
- The player opens a schematic in Litematica (Forgematica on NeoForge). Litematica shows the ghost blocks and the
  material list. The player builds the schematic block by block.
- The schematics are files of the modpack. There is no mod and no Java code.
- Python generators in `tools/schematics/` write the files. The files are in Git.
- Each schematic has one file for English and one file for French.
- The first version has 6 categories and about 30 schematics, with the variants.

## Files

### Folders

| Folder | Content |
| --- | --- |
| `tools/schematics/` | The generators and the checks |
| `tools/structures/litematic.py` | The writer of `.litematic` files |
| `modpack/schematics/Folkhold/English/<category>/` | The generated files in English |
| `modpack/schematics/Folkhold/Français/<category>/` | The generated files in French |
| `modpack/schematics/Folkhold/index.json` | The index of the schematics |

- packwiz adds the files of `modpack/schematics/` to `modpack/index.toml`. The launcher installs them into the folder
  `schematics/Folkhold/` of the instance. Litematica reads this folder.
- The category folders have a number and a name in the language of the folder, for example `1 - Starter bases` and
  `1 - Bases de départ`. The number keeps the same order in the two languages.

### File names

- A file name is the name of the schematic in the language of the folder, for example `Starter cottage (oak).litematic`
  and `Chaumière de départ (chêne).litematic`.
- A file name uses only letters, digits, spaces, hyphens and brackets. The French names keep the accents.

### Litematica format

- The writer writes the Litematica format version 6, with one region.
- `MinecraftDataVersion` comes from `DATA_VERSION` in `tools/structures/nbt.py`. A change of the Minecraft version
  changes this value. A new run of the generators then updates all the files.
- The metadata of each file:
  - `Name`: the name of the schematic in the language of the folder.
  - `Author`: `Folkhold`, or the author of an external schematic.
  - `Description`: one or two sentences in the language of the folder: the use, the size and the material tier.
  - `TimeCreated` and `TimeModified`: a fixed value, so that a second run of the generators gives the same bytes.
  - `RegionCount`, `TotalBlocks`, `TotalVolume` and `EnclosingSize`: from the blocks.
- The region is a box. Each position of the box with no block of the schematic is air. Litematica marks a block of
  the world at such a position as an extra block. For a schematic on a slope, the extra blocks show the blocks to
  dig.
- The layer 0 is the ground. The front of the schematic is the row z = 0. The walk check starts on this row at the
  layer 1.

### Index

`index.json` has one entry for each schematic:

```json
{
  "id": "starter/cottage_oak",
  "category": "starter",
  "size": [9, 7, 11],
  "tier": "early",
  "author": "Folkhold",
  "source": "https://github.com/Nicolas-s-minecraft-mods/Folkhold",
  "license": "CC-BY-4.0",
  "files": {
    "en_us": "English/1 - Starter bases/Starter cottage (oak).litematic",
    "fr_fr": "Français/1 - Bases de départ/Chaumière de départ (chêne).litematic"
  }
}
```

The site gallery and the release zip use the index.

## Generators

- One generator for each schematic family, in the style of `tools/structures/village.py`. A generator builds the
  blocks with Python code, with parameters for the variants: the wood type, the size and the culture palette (base,
  Valeholm, Sunreach, maritime).
- Each module of `tools/schematics/families/` has a list `SCHEMATICS` (see `tools/schematics/catalogue.py`).
- `python3 tools/schematics/generate.py` runs all the generators, runs the checks, writes the files and the index,
  and removes the other `.litematic` files of the pack folder. A second run leaves `git status` clean. The workflow
  "Generated files" runs it.
- `tools/schematics/tiers.py` gives the tier of each block. A block with no rule stops the script.
- `tools/schematics/fixture.py` writes the test file of the JUnit test `LitematicWriterTest`: the Litematica reader
  of the world mod reads the file of the writer.
- The generators also write each schematic as a structure file (`.nbt`) in `build/schematics/`, for the images.
  These files are not in Git.
- The names and the descriptions of the two languages are in `tools/schematics/lang/en_us.json` and
  `tools/schematics/lang/fr_fr.json`. The generator fails when a key is missing in one language.

## Survival rules

Each schematic follows these rules. The checks of the generators fail on a schematic that does not follow them.

- **Material tier.** Each schematic has a tier:
  - `early`: wood, cobblestone, dirt, sand, glass, wool, and the blocks made from them.
  - `mid`: also stone bricks, deepslate, terracotta, iron, copper and the blocks made from them.
  - `late`: also blocks from the Nether and the End.
  The check refuses a block above the tier of the schematic.
- **Light.** A spawn place for a monster of 2 blocks inside the building has a block light of 1 or more. A position
  is inside the building when a block is at most 4 layers above its head.
- **Walk.** A walk from the door reaches each bed, chest, furnace and work block.
- **Support.** An attached block (a torch, a lantern, a door, a carpet, a plant) has a block on the side of its
  support.
- **Animals.** A pen has a fence of 2 blocks or more above the ground on the inside. A gate opens to the outside of
  the pen.
- **Crops.** Each farmland block is at most 4 blocks from a water block. Each crop has a light of 9 or more from a
  block light, for the crops in a greenhouse at night.

The checks use the code of `tools/structures/village.py` where possible.

## Catalogue of the first version

The sizes are width x height x depth, in blocks. They are targets. A batch can change them.

### 1. Starter bases

The roofs of the starter bases have an overhang of 1 block. The layer 0 is a cobblestone floor under all the roof.

| Schematic | Size | Tier | Content |
| --- | --- | --- | --- |
| Day-one shelter | 9 x 9 x 9 | early | Walls of 7 x 7. A bed, a crafting table, a furnace, a chest. Wood and cobblestone only, and 3 glass panes. |
| Starter cottage | 11 x 11 x 13 | early | Walls of 9 x 11. 2 beds, a work corner, 2 furnaces, 2 double chests. In oak and in spruce. |
| Small fenced compound | 23 x 11 x 24 | early | The oak starter cottage, a field of 9 x 9 with water, a pen of 9 x 9 with a gate, a fence around all |

### 2. Houses

| Schematic | Size | Tier | Variants |
| --- | --- | --- | --- |
| Small cottage | 7 x 7 x 9 | early | 4 wood types |
| Medium house | 9 x 9 x 11 | early | 4 wood types |
| Large house with 2 floors | 11 x 12 x 13 | mid | 2 wood types |
| Timber house | 9 x 12 x 11 | mid | 2 culture palettes |

### 3. Animal pens and stables

| Schematic | Size | Tier | Content |
| --- | --- | --- | --- |
| Small pen | 9 x 4 x 9 | early | Fence, 2 gates, a roofed corner with a trough |
| Large pen | 15 x 5 x 15 | early | Fence, 2 gates, a shelter, a water trough |
| Chicken coop | 7 x 6 x 7 | early | Nests, a run with a fence |
| Sheepfold | 13 x 6 x 11 | early | A shelter, a pen, a shearing corner |
| Pig sty | 9 x 5 x 9 | early | A mud corner, a trough |
| Cow barn | 11 x 8 x 15 | mid | Stalls, hay, a milking corner |
| Horse stable | 11 x 8 x 13 | mid | 4 stalls, hay, saddles in chests |
| Large stable hall | 15 x 11 x 21 | mid | 8 stalls, a hay loft, a tack room |

### 4. Farm buildings

| Schematic | Size | Tier | Content |
| --- | --- | --- | --- |
| Field 9 x 9 | 9 x 2 x 9 | early | Farmland around one water block, a border of logs |
| Field 13 x 13 | 13 x 2 x 13 | early | 4 water channels, a border of logs |
| Windmill | 9 x 18 x 9 | mid | Sails, storage, a composter and a barrel corner |
| Granary barn | 11 x 10 x 15 | early | Hay bales, chests, a large door for the carts |
| Greenhouse | 15 x 9 x 21 | mid | A glass roof, 4 fields inside (wheat, carrots, potatoes, beetroot), water and lamps |

### 5. Mines and quarries

| Schematic | Size | Tier | Content |
| --- | --- | --- | --- |
| Mine entrance with stairs | 7 x 8 x 15 | early | A portal with timber supports, stairs into the hill |
| Mine entrance with a minecart station | 9 x 8 x 17 | mid | A portal, a platform, rails, a powered rail with a button, a chest for the unload |
| Mine shaft head | 7 x 12 x 7 | early | A headframe, a ladder shaft of 16 blocks |
| Quarry rim | 13 x 10 x 9 | early | A platform at the edge, stairs, a crane as a decoration |
| Quarry ramp with a minecart track | 5 x 10 x 21 | mid | A ramp, rails, powered rails |

- The mine and quarry schematics are for a slope or a cliff. They contain the air blocks of the tunnel or of the
  ramp. Litematica then marks the blocks to dig.

### Later ideas

These schematics are not in the first version: a storage hall, a smithy, an enchanting room, wall segments and
gates, bridges and docks.

## Distribution

- The modpack (`.mrpack`) contains the files. A new install and an update of the pack install the files.
- An update of the pack replaces the files of the pack. A player who changes a schematic saves it with a different
  name, or in a different folder.
- Each GitHub Release has the asset `folkhold-schematics-<version>.zip` with the folders `English/` and
  `Français/`, for the players with no modpack. The player extracts the zip into the folder `schematics/` of the
  instance.
- The site has a gallery of the schematics in English and in French: an image, the size and the tier of each
  schematic.

## Images

- A scenario of the tool HeadlessPlaytest (repository Nicolas-s-minecraft-mods/HeadlessPlaytest) places each
  structure file on a flat test world. It takes 2 images: from above, and at eye level from 16 blocks.
- The agent opens each image with the Read tool and names the building before it reads the label (blind name test).
- The site gallery uses the images.

## Licenses

- The generated schematics have the license of the assets of the project (`CC-BY-4.0`, see
  `docs/ASSETS_LICENSES.md`).
- A schematic of another person enters the pack only under `CC0-1.0` or `CC-BY-4.0`. A license with NC, ND or SA,
  "all rights reserved" and no license are not allowed.
- A build of another person is inspiration only. Do not copy a build with no license.

### Schematics of other authors

- The file goes to `tools/schematics/external/<category>/<name>.litematic`. A file `<name>.json` in the same folder
  gives:
  - `id` (`<category>/<name>`), `tier`, `author`, `source` (the URL of the page that gives the license) and
    `license` (`CC0-1.0` or `CC-BY-4.0`).
  - `en_us` and `fr_fr`, each with `name` and `description`. The name is also the file name in the pack.
- The table "External work" of `docs/ASSETS_LICENSES.md` has a row with the id in backticks, the source, the author
  and the license.
- The generator reads files with several regions and with negative sizes. It writes one region with the names of
  each language. The file keeps the `MinecraftDataVersion` of the source, thus Litematica updates the old blocks.
- The metadata `Author` of the file is the author of the build. The description ends with the license and the
  source. The index also gives them.
- The tier of the blocks is a rule. The other survival checks give a warning, not an error.
- A member gives a schematic with its file, the URL of its source page and its license, for example as an
  attachment in the project thread. A member who cannot attach a file opens an issue with the link to the source
  page.

## Tasks

| Issue | Task | Estimate |
| --- | --- | --- |
| #1582 | This design | 3h |
| #1583 | Litematica writer, generators and checks | 6h |
| #1584 | The modpack installs the schematics | 2h |
| #1585 | Release zip and site gallery | 3h |
| #1586 | Images of each schematic | 4h |
| #1587 | Batch 1: starter bases | 6h |
| #1588 | Batch 2: houses | 8h |
| #1589 | Batch 3: animal pens and stables | 8h |
| #1590 | Batch 4: farm buildings and the greenhouse | 8h |
| #1591 | Batch 5: mine and quarry entrances | 8h |

## Sources

| Source | Use |
| --- | --- |
| [Litemapy: litematic format](https://litemapy.readthedocs.io/en/latest/litematics.html) | The regions, the palette, the bit-packed states and the metadata of the `.litematic` format |
| [Forgematica](https://modrinth.com/mod/forgematica) | The port of Litematica for NeoForge in the modpack |
| [packwiz](https://packwiz.infra.link/reference/pack-format/index-toml/) | The files of the index that are not mods |
