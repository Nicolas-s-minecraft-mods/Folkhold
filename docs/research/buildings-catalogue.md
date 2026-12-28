# Design: building catalogue, job signs and building files

This note gives the target catalogue of the village buildings, the design of the job signs and the design of the
building files. Epic: #1323. Related issues: #1258 (building types with footprints), #1149 (homes of different sizes)
and #968 (greedy village plan). The note changes no code.

## Summary

- The village buildings of the catalogue are 32 types: 19 forms of job buildings for the 34 jobs, 8 village buildings
  and 5 families of homes.
- Each type has one signature element. No other type has this element. The signature is on the street side or on the
  roof line, thus a player names the type from 16 blocks.
- A plot has a size class from XS (7 x 7) to XXL (21 x 29). The classes up to the wide plots of today fit the current
  plan. The larger classes need #1258.
- A job sign shows an emblem of its job: a cut-out shape on an iron or wood bracket. One block serves all the jobs.
  The emblem comes from the job file.
- A building is a structure file with a metadata file. The files come from the mod, from data packs, or from a
  folder of the player. The mod reads `.nbt`, `.schem` (Sponge) and `.litematic` files.
- A file of another person ships in the mod only under CC0 or CC BY with the attribution. The folder of the player is
  for private files with other licenses.
- The plan of the epic has 38 tasks and about 201 hours. About 154 hours fit the plots of today.

## Current state

- The structure script `tools/structures/village.py` writes all the pieces. Each style has 3 shells for the 34 jobs:
  a house, a shed with a yard, and a full house. Only the props of the job change, and most props are inside.
- The homes of a style have one footprint: 9 x 9 (base and maritime), 9 x 13 (Sunreach) or 9 x 17 (Valeholm). The
  wide pieces are the market (15 x 9 or 9 x 15), the Sunreach courtyard houses (13 x 13) and the Valeholm side long
  houses (17 x 10).
- The village buildings are the bank, the storehouse, the barracks, the forge, the market and the windmill (9 x 8).
  The villages have no church, no tavern, no stables, no town hall and no watermill.
- The job sign (`folkhold_blocks:job_sign`) is a stand with a square plaque. The block entity keeps the job and an icon
  item. The renderer shows the icon item on a field of 8 x 8 pixels. All the jobs have the same outline.
- The images of the playtests show rows of houses with the same gable, the same roof and the same width.

## Inspiration and sources

The sources below give ideas, proportions and materials. No build of another person goes into the repository.

| Source | Use in this note |
|---|---|
| [minecraft.how: blacksmith shop](https://minecraft.how/blog/post/build-blacksmith-shop-minecraft) | Forge: dark roof, 2 anvils, zones for the smelt, the craft and the store. 9 x 12 or more. |
| [ExitLag: church](https://www.exitlag.com/blog/minecraft-church/) | Church: a tower that becomes narrow at the top, a nave, narrow windows, an altar at the far end. 7 x 9 and 9 x 13. |
| [ExitLag: horse stable](https://www.exitlag.com/blog/minecraft-horse-stable/) | Stables: one stall for each horse, 3 x 3 or more, 4 x 4 is better. |
| [GrabCraft: stable and barn](https://www.grabcraft.com/minecraft/medieval-stable-and-barn) | A large stable of 19 x 21 blocks with 2 levels. |
| [GrabCraft: windmill and water wheel](https://www.grabcraft.com/minecraft/medieval-colonial-windmill-and-water-wheel) | A mill group of 21 x 17 blocks. |
| [WesterosCraft: exteriors](https://westeroscraft.com/docs/building/fundamentals/exteriors) | Each roof has an eave. The roof material shows the class: sod or thatch for the poor, slate for the rich. 2 woods in a building. |
| [Planet Minecraft: medieval tips](https://www.planetminecraft.com/blog/tips-and-tricks-for-your-medieval-or-nordic-style-build/) | Pointed roofs, many beams, colour inside. |
| [Tavern guide](https://pigeon-coral-bw5p.squarespace.com/blog/tavern-in-minecraft) | Tavern: 3 levels, barrels, food. |
| [minecraft.how: medieval town](https://minecraft.how/blog/post/build-medieval-town-minecraft) | Zones by activity. Stone for the rich and wood for the workers. Different roof heights in a street. |
| [minecraft.how: Viking longhouse](https://minecraft.how/blog/post/viking-longhouse-minecraft-build) | Long house: long and low, raised base, eave of 2 to 3 blocks, hearth in the middle. |
| [GrabCraft: guildhall](https://www.grabcraft.com/minecraft/medieval-guildhall/medieval-houses) | A hall of 37 x 13 blocks with 2 towers. |
| [game.guide: watermill](https://www.game.guide/minecraft-watermill) | A water wheel of stairs, half in the water, next to a river. |
| [Switchblade Gaming: medieval houses](https://www.switchbladegaming.com/minecraft/medieval-house-ideas/) | The one element that makes each type clear: the glow of the forge, the hip roof of the manor, the sails of the mill. |
| [Sponge schematic version 3](https://github.com/SpongePowered/Schematic-Specification/blob/master/versions/schematic-3.md) | The fields of the `.schem` format. |
| [Litemapy: litematic format](https://litemapy.readthedocs.io/en/latest/litematics.html) | The regions and the metadata of the `.litematic` format. |
| [Minecraft EULA](https://minecraft.net/en-us/eula) | A build belongs to its author. |

## Catalogue

### Plot size classes

A plot class is a box: the width along the street (W) and the depth (D). The entrance is on the street side, except
when the type gives another rule.

| Class | W x D | Fits the plots of today | Use |
|---|---|---|---|
| XS | 7 x 7 | Yes, in a plot of 9 x 9 | Hut, fisher hut |
| S | 9 x 9 | Yes | Cottage, small workshop |
| M | 9 x 13 | Yes in Sunreach and Valeholm. The base style needs #1258. | Workshop, chapel, townhouse |
| W | 15 x 9, 17 x 10 or 13 x 13 | Yes, on the wide plots | Alehouse, market hall, small stables |
| L | 13 x 17 | No, needs #1258 | Large forge, church, watermill, town hall |
| L deep edge | 13 x 21, at the edge of the plan | Yes, plan version 13 (`plot_l_deep_edge`) | Large stables with a paddock (`stables_yard`): a job post on a class plot |
| XL | 17 x 21 | No, needs #1258 | Large church, stables with a paddock, manor |
| XXL | 21 x 29 | No, needs #1258 | Church of a capital, horse ranch |

### Rules of each piece

- The signature of the type is on the street side or on the roof line.
- No other type of the village has this signature.
- The roof of a piece and the roofs of the pieces next to it have a difference of 2 blocks or more. The plan selects
  the variants for this rule.
- Each roof has an eave. The materials show the social level: sod or thatch on a hut, shingles on a cottage, slate
  (deepslate tiles) on a manor and on a church.
- The checks of the script stay: a walk from the door to each work block and each bed, the bed heads, the beds against
  a wall and the states of the fences.
- A building with 1 home bed or more and a job sign is a job post. A building with no bed is a village building with a
  building sign.
- The tier of the village selects the size class of the job buildings and the village buildings. Hamlets and villages
  use the small classes. Towns use the next class, and cities and capitals use the largest class.

### Cultures

| Culture | Walls | Roof | Accents |
|---|---|---|---|
| Valeholm | Horizontal spruce logs, base of cobblestone and mossy cobblestone | Steep dark oak, sod on the huts, carved horns | Red and blue banners, carved posts |
| Ashmark | Timber frame of oak or spruce, white infill, base of cobblestone | Spruce or dark oak shingles, thatch (hay) on the poor homes, deepslate tiles on the rich buildings | Flower boxes, jetties |
| Sunreach | Sandstone and smooth sandstone, pillars of cut sandstone | Flat roof with a parapet, terracotta tiles on the sloped parts | Wool awnings, arches, palms |

The biome variants are block swaps (see "Palette rules"): taiga, plains, birch forest, savanna, desert, swamp, cherry
grove, snowy biomes and maritime sites.

### Job buildings

| Type | Jobs | Classes | Signature | Other elements | Variants |
|---|---|---|---|---|---|
| Forge | blacksmith, village forge | S 9 x 9, M 9 x 13, L 13 x 17 | A stone chimney 3 blocks above the ridge with smoke, an anvil outside, a hearth that glows through an open bay | Water trough, tool rack, coal heap | Lean-to, stand-alone, L shape around a yard, 2 hearths (L) |
| Smeltery | smelter, gold smelter | M, L | A low brick tower with 2 chimneys and a glow at its base | Ore carts, coal heaps | Iron, gold, brick yard |
| Bakery | baker, pastry cook | S, M | A dome oven outside the wall, with its own short chimney | Shop window with a counter, flour sacks | Oven at the side or at the back, open shop front, common oven |
| Butchery | butcher | S, M | Meat on hooks under an awning on the street | Smoker chimney, chopping block | Shop, back yard with a pen, smoke tower |
| Carpenter and sawmill | carpenter, sawyers, lumberjacks | S, M, L | An open lean-to with log stacks and a saw bench | Plank stacks, axes on the wall | Shop with goods, saw pit, log yard |
| Mason yard | mason, digger | M, L | A crane: 3 logs, a chain and a stone block that hangs | Stacks of cut blocks, a kiln | Stone yard, dig yard with heaps, brick kiln |
| Herbalist | forager | XS 7 x 7, S, M | A deep eave with herbs that dry under it, and a walled herb garden | Brewing stand, cauldron, pots in the window | Turf roof, round tower room, house at the back of a long garden, swamp hut on stilts |
| Stables | rancher, village stables | W, L, XL, XXL | A row of half doors on the long side, a hay hoist in the gable, a fenced paddock | Water trough, tack room, hay loft | Central aisle, U shape around a yard, barn stable, open shelter (Sunreach) |
| Mine head | miner | M | A timber headframe over a shaft, and an ore cart on rails | Ore piles | Adit in a hill, shaft, mouth in a cliff |
| Fisher hut | fisher | XS, S | Stilts, a jetty and nets on poles | Racks of fish, barrels | Stilt hut, quay house, river hut |
| Apiary | beekeeper | S, M | Rows of hives on stands in a meadow of flowers | Honey pots, smoker | Meadow, walled apiary, hives on a roof (Sunreach) |
| Tannery | tanner | M | Hides on frames and vats in a yard | Smell barrels | Yard, river tannery, shed |
| Dye works | dyer | M | Cloth of many colours on lines between poles | Vats | Lines, vats, dye garden |
| Weaver house | weaver | S, M | A loom in the window on the street, and cloth rolls outside | Wool stacks | Cottage, workshop, shop |
| Scriptorium | papermaker | M | Many small windows and a bay window with books | Paper on lines inside | Scriptorium, paper mill at water, shop |
| Bowyer house | fletcher | M | Archery targets in a long side yard | Bows on the wall | Range, shop, tower |
| Tinker shop | tinker | S | A shop window full of lanterns | A bell at the door | Shop, cart workshop, stall |
| Farmstead | farmer, gardeners, shepherd | M, L | A house with a field or a pen and a small barn | Trellis rows (gardener), long low fold (shepherd) | Farm, barn house, field hut |
| Mill | village mill (a job `miller` is an open question) | Windmill 9 x 9 base, watermill L, mill group XL | Sails, or a water wheel of stairs half in the water | Sacks at the door, a cart, a millstone inside | Tower mill, post mill, smock mill, watermill |

The job buildings of the catalogue in the mod (see "Building files" in `docs/design.md`):

- Bakery: `bakery_bakehouse` (base), `bakery_hall` (Valeholm), `bakery_court` (Sunreach).
- Butchery: `butcher_shambles` (base), `butcher_smokehouse` (Valeholm), `butcher_icehouse` (Sunreach).
- Carpenter shop: `carpenter_yard` (base), `carpenter_lumber_yard` (Valeholm), `carpenter_pergola` (Sunreach).
- Mason yard: `mason_yard` (base), `mason_quarry` (Valeholm), `mason_arcade` (Sunreach).
- Fisher hut: `fisher_stilts` (base), `fisher_boathouse` (Valeholm), `fisher_blue_house` (Sunreach).
- Apiary: `apiary_cottage` (base), `apiary_bee_wall` (Valeholm), `apiary_roof` (Sunreach).
- Woodcutter lodge: `lumberjack_lodge` (base), `lumberjack_cabin` (Valeholm), `lumberjack_pole_house` (Sunreach).
- Sawmill: `sawyer_saw_hall` (base), `sawyer_saw_pit` (Valeholm), `sawyer_saw_pergola` (Sunreach).
- Mine head: `miner_mine_head` (base), `miner_adit` (Valeholm), `miner_winch_tower` (Sunreach).
- Dig yard: `digger_bay_yard` (base), `digger_turf_hall` (Valeholm), `digger_pot_kiln` (Sunreach).
- Smeltery: `smelter_furnace_house` (base), `smelter_furnace_mound` (Valeholm), `smelter_twin_kilns` (Sunreach).
- Tannery: `tanner_drying_loft` (base), `tanner_hide_racks` (Valeholm), `tanner_vat_court` (Sunreach).
- Dye works: `dyer_cloth_gallery` (base), `dyer_red_house` (Valeholm), `dyer_color_court` (Sunreach).
- Weaver house: `weaver_loom_house` (base), `weaver_great_loom` (Valeholm), `weaver_shade_court` (Sunreach).
- Scriptorium: `papermaker_book_house` (base), `papermaker_birch_hall` (Valeholm), `papermaker_paper_terrace` (Sunreach).
- Bowyer house: `fletcher_arrow_lane` (base), `fletcher_archer_hall` (Valeholm), `fletcher_target_court` (Sunreach).
- Tinker shop: `tinker_lantern_shop` (base), `tinker_lantern_tree` (Valeholm), `tinker_copper_dome` (Sunreach).
- Pastry shop: `pastry_cook_gingerbread_house` (base), `pastry_cook_icing_cabin` (Valeholm), `pastry_cook_cake_dome` (Sunreach).
- Farmstead: `farmer_farmstead` (base), `farmer_turf_farm` (Valeholm), `farmer_terrace_farm` (Sunreach).
- Market garden: `gardener_trellis_house` (base), `gardener_glass_garden` (Valeholm), `gardener_water_garden` (Sunreach).
- Sheepfold: `shepherd_fold_house` (base), `shepherd_long_fold` (Valeholm), `shepherd_wool_tent` (Sunreach).
- Granary (type `storehouse`): `granary_staddle` and `granary_stepped_store` (base), `granary_stabbur` and `granary_quay_store` (Valeholm), `granary_warehouse` (Sunreach).
- Barracks: `barracks_yard` (base), `barracks_hall` (Valeholm), `barracks_citadel` (Sunreach).
- Forge: `blacksmith_hammer` (Valeholm), `blacksmith_fire_tower` (Sunreach).
- Herbalist: `herbalist_tree_house` (Valeholm), `herbalist_roof_garden` (Sunreach).

### Village buildings

| Type | Classes | Signature | Other elements | Variants by culture |
|---|---|---|---|---|
| Church | Chapel M 9 x 13 (village), church L 13 x 21 (town), large church XL 17 x 25 (city), XXL (capital, open question) | A tower with a bell and a spire. A chapel has a bell gable and no tower. | Narrow windows with 2 colours of glass at most, buttresses, a porch, a small graveyard, pews and an altar at the far end | Valeholm: stave church with stacked dark roofs. Ashmark: stone with a spire and a slate roof. Sunreach: white temple with a dome and a bell arch. |
| Tavern | W (alehouse), L (inn), XL (coaching inn) | The largest hanging sign of the street, barrels at the door, the tallest house of its street | Bar, fireplace, rooms, cellar | Corner inn, inn with a gate to a stable yard, mead hall (Valeholm), courtyard inn (Sunreach) |
| Market hall | W, L, XL | An arcade on the ground floor with the stalls under it | A room above | Post hall, stone arcade, souk with domes |
| Town hall | L, XL | A turret with a clock face or a large banner, and a stair to a raised door | Balcony, council table | Timber hall, stone hall, courtyard hall |
| Library | M, L | Many small windows and a bay window with books | Lecterns, bookshelves | Tall stone house, cloister, tower |
| Barracks | M, L | A drill yard with dummies and targets | Weapon racks, banners of the faction | Block house, long hall, fort yard |
| Granary and warehouse | S, M, L | A gable door with a hoist beam and a raised floor | Crates and barrels outside | Granary on stones, warehouse, barn |

The current market square stays for hamlets and villages. The market hall comes at the town tier on the wide plot of
the market.

### Homes

| Family | Classes | Beds | Silhouette | Tiers | Valeholm | Ashmark | Sunreach |
|---|---|---|---|---|---|---|---|
| Hut | XS 7 x 7, 7 x 9 | 1 or 2 | Low walls or a roof to the ground, no chimney | Hamlets, outer bands | Turf hut, A-frame | Hut with a thatch roof | Small dome hut of mud bricks |
| Cottage | S 9 x 9, 9 x 11 | 2 or 3 | 1.5 storeys, a chimney at the gable, a garden fence | All | Short long house | Timber frame on a stone base | Flat house with a stair to the roof |
| Townhouse | M 7 x 13, 9 x 13 | 4 to 6 | Narrow and tall, 3 storeys, gable to the street, a jetty on each storey, a shop on the ground floor | Town and more, core | Tall log house with a stair outside | Timber frame with jetties | Tall house with a roof terrace |
| Long house and farmhouse | M 9 x 17, W 17 x 10 | 3 or 4 | Long and low, eave near the ground | Valeholm everywhere, rural Ashmark and Sunreach | Long house | Farmhouse with a byre at one end | Courtyard farm |
| Manor | L 13 x 17, XL 17 x 21 | 6 to 8 | Wide, hip roof, a tower or a wing, a walled garden | City and capital, core | Hall of a chief with a carved gable | Stone and timber, many chimneys | Villa with arches around a courtyard |

- Each family has 3 variants or more for each culture: the place of the door, the place of the chimney, and the
  direction of the roof.
- From the street, the height and the width give the family. A hut is low and small, a cottage is medium, a townhouse
  is tall and narrow, a long house is long and low, and a manor is wide and tall.
- Each family can hold a job sign. Then the home is a job post. The job buildings above are the first choice for a job.
- The homes of the mod (folder `catalogue/<culture>/home/`, see "Building files" in `docs/design.md`):
  - Homes of Ashmark (#1793): `home_stepped_house`, `home_straw_cottage`, `home_turret_house` and `home_twin_house` (9 x 9).
  - Homes of Valeholm (#1744): `home_red_cabin`, `home_stave_house` (9 x 9), `home_loft_house` and `home_straw_farm`
    (9 x 17).
  - Homes of Sunreach (#1755): `home_tower_house` (9 x 9), `home_white_house`, `home_wind_house`, `home_tile_house`
    and `home_palm_house` (9 x 13).
  - Huts (#1344): `hut_turf` (Valeholm, A-frame with a turf roof, 7 x 9), `hut_wattle` (all the cultures, round
    wattle hut with a cone of hay, 9 x 9), `hut_dome` (Sunreach, sandstone dome, 7 x 8).
  - Cottages (#1345): `cottage_stone` (all the cultures, fieldstone with the gable to the street, 9 x 9),
    `cottage_daub` (all the cultures, white daub under a thatch hip roof, 9 x 9), `cottage_terrace` (Sunreach, flat
    roof with a terrace and an outside stair, 9 x 11).
  - Townhouses (#1346): `townhouse_jettied` (all the cultures, jettied ochre daub and a slate roof, 7 x 13),
    `townhouse_brick` (all the cultures, brick with a stepped gable, 9 x 13), `townhouse_loggia` (Sunreach, loggia and
    roof terrace, 9 x 13). The first 2 wait for the plots of #1258.
  - Long houses (#1348): `longhouse_hall` (Valeholm, log hall with a smoke louvre, 9 x 17), `farmhouse_byre` (all
    the cultures, house and byre under 2 roofs, 9 x 17, waits for #1258), `courtyard_farm` (Sunreach, 3 ranges around
    a yard, 13 x 13).
  - Manors (#1347, wait for #1258): `manor_hall` (all the cultures, stone and timber, slate hip roof, walled
    garden, 13 x 17), `manor_tower` (all the cultures, brick with a tower and a copper roof, 17 x 21),
    `villa_courtyard` (Sunreach, rooms around a courtyard with an arcade and a pool, 17 x 21).

### Check of a new piece

1. The signature of the type is on the street side or on the roof line.
2. No other type of the same village has this signature.
3. At 16 blocks, at 854 x 480 pixels, a reviewer names the type with no sign. The agent writes the name that it sees
   before it reads the name of the file (blind name test).

## Job signs

### Look

- The emblem of a job is a picture in relief with a dark outline and shades. It is on the two faces of a small wooden
  plaque. The signs have 32 pixels for each block, two times finer than a vanilla block.
- The sign has 4 forms. The post form is a stand on the ground. The wall form hangs under a bar out of a wall, as the
  sign of a medieval shop. The board form hangs under a bar flat on a wall. The hanging form hangs under a beam or an
  eave.
- The frame shows the culture. Valeholm has spruce, dragon heads and a blue field. Ashmark has dark oak, black iron
  scrolls and a green field. Sunreach has birch and oak, brass and a light field.

### Block and models

- The block `folkhold_blocks:job_sign` and its block entity stay. The saved job and the saved icon stay.
- New block state properties: `form` (`wall`, `post`, `hanging`) and `frame` (`valeholm`, `ashmark`, `sunreach`). A
  saved sign with no value gets `post` and `ashmark`: it keeps the look of a stand.
- The job file gets an optional field `emblem`, for example `"emblem": "folkhold_blocks:anvil"`. With no field, the
  emblem is `folkhold_blocks:<job path>` when this model exists. Else the sign shows a blank shield with the icon item.
- Each emblem is a model in `assets/<namespace>/models/emblem/<id>.json`. The client loads all the models of this
  folder. Thus a resource pack adds an emblem with no code.
- A baked model adds the quads of the emblem to the quads of the frame. The block entity gives the emblem id as model
  data. Thus the emblem is in the chunk mesh, and the sign has no cost on each frame.
- One block with an emblem from the job is better than one block for each job. A data pack job gets a sign, the saved
  signs do not change, and the item list stays short.

### Emblems

| Job | Emblem |
|---|---|
| farmer | Wheat sheaf |
| gardener | Pumpkin on a vine |
| gardener of the jungle | Cocoa pod on a leaf |
| forager | Red mushroom |
| beekeeper | Straw hive with a bee |
| baker | Round loaf with 3 cuts |
| pastry cook | Cake with a candle |
| rancher | Horseshoe |
| butcher | Cleaver over a ham |
| fisher | Fish |
| lumberjacks (8 woods) | Axe in a log. The end of the log has the colour of the wood of the job. |
| sawyers (2 woods) | Saw over a plank of the wood of the job |
| miner | 2 crossed pickaxes |
| digger | Shovel in a heap of sand |
| shepherd | Crook with wool |
| smelter | Iron ingot with a flame |
| gold smelter | Gold ingot with a flame |
| mason | Trowel and a brick |
| dyer | 3 drops: red, yellow and blue |
| papermaker | Open book with a quill |
| blacksmith | Anvil with a hammer |
| fletcher | Arrow over a bow |
| carpenter | Hammer and a square |
| tanner | Hide on a frame |
| weaver | Spindle with thread |
| tinker | Lantern |
| no job or unknown job | Blank shield with the icon item |

The church, the tavern, the stables and the town hall get building sign kinds with the same 3 forms: a bell, a mug, a
horseshoe on a door and a key.

### Textures and checks

- The script `tools/pixvox/job_emblems.py` paints each emblem as a voxel volume of 16 x 16 x 2 with the palette of
  `tools/pixvox/_palette.py`. The script `tools/pixvox/export.py` writes the models and the textures. The scripts make
  all the textures.
- A JUnit test checks that each job file has an emblem model, or the fallback on purpose.
- A debug command places each emblem in the 3 forms and the 3 frames, with labels. A HeadlessPlaytest scenario takes
  images at 4, 8 and 16 blocks, at noon and at night, at 854 x 480 and 1280 x 720 pixels.
- The agent looks at each image and names each emblem at 16 blocks before it reads the labels.

## Building files

### Sources of the files

| Source | Structure file | Metadata file | Load |
|---|---|---|---|
| Mod | `data/folkhold_world/structure/buildings/<culture>/<type>/<id>.nbt` | `data/folkhold_world/folkhold/buildings/<culture>/<type>/<id>.json` | Data pack load (server start and `/reload`) |
| Data pack | `data/<namespace>/structure/**.nbt`, or `data/<namespace>/folkhold/schematics/**` for `.schem` and `.litematic` | `data/<namespace>/folkhold/buildings/**.json` | Data pack load |
| Folder of the player | `config/folkhold/buildings/<name>.nbt`, `.schem` or `.litematic` | `config/folkhold/buildings/<name>.json` | Server start and `/folkhold buildings reload` |

- The ids are `<namespace>:<path>` for the mod and the data packs, and `folkhold_local:<name>` for the folder of the
  player.
- A data pack turns off a building of the mod with the weight 0.
- The files are on the server. A client needs no file, only the mods of the blocks.

### Formats

- `.nbt`: the vanilla structure format. A structure block saves it. The mod uses it for its own buildings.
- `.schem`: the Sponge schematic format, versions 2 and 3, of WorldEdit. The block data is a varint array in the order
  `x + z * Width + y * Width * Length`.
- `.litematic`: the Litematica format. A file has regions, a palette for each region and bit-packed states. A region
  can have a negative size.
- Each reader makes a vanilla structure tag. The vanilla data fixer then updates the blocks from the `DataVersion` of
  the file. Thus a file of an older game version gets the block renames.
- A file with several regions becomes one template with the box around all the regions.

### Metadata

```json
{
  "type": "folkhold_world:forge",
  "job": "folkhold_world:blacksmith",
  "kind": "workshop",
  "tier": 1,
  "steps": {"2": "forge_ashmark_a_step2", "3": "forge_ashmark_a_step3"},
  "cultures": ["ashmark"],
  "biomes": {"palette": "folkhold_world:timber", "allow": ["#folkhold_world:has_village"]},
  "plot": "M",
  "footprint": [9, 13],
  "entrance": {"pos": [4, 1, 0], "side": "north"},
  "ground_y": 0,
  "foundation": "fill",
  "markers": {"sign": {"pos": [3, 1, 0], "facing": "north", "form": "wall"}, "work_blocks": "auto", "beds": "auto"},
  "placement": {"near": "street", "water": "none", "slope_max": 3},
  "weight": 3,
  "author": "nicolas-goyon",
  "source": "tools/structures/village.py",
  "license": "CC-BY-4.0",
  "requires_mods": []
}
```

| Field | Rule |
|---|---|
| `type` | A building type of the registry of types (#1258) |
| `job` | The job of the post. The generation puts a job sign at the sign marker. |
| `kind` | `home`, `workshop`, `village_building` or `land` |
| `tier`, `steps` | The tier of the piece and the pieces of the next steps, with the same footprint and the same origin |
| `cultures` | The cultures that use the building. An empty list is all the cultures. |
| `biomes` | The palette rule set, and the biomes that the building accepts or refuses |
| `plot`, `footprint` | The plot class and the box. The box must fit the class. |
| `entrance` | The door, on the edge of the box, and its side. The plan turns the building so that this side faces the street. |
| `ground_y` | The layer of the floor at the door. The layers below are the foundation and the cellar. |
| `foundation` | `fill` fills the space under the building down to the terrain. `stilts` puts posts. `none` puts nothing. |
| `markers` | The sign anchor, the work blocks, the beds, the storage and the places of the villagers. `auto` finds the work blocks with a tag and the beds with their blocks. |
| `placement` | The rules for the plan: near the street, the plaza, a gate, the edge or the water, and the slope limit |
| `weight` | The weight in the random choice |
| `author`, `source`, `license` | Mandatory for the mod and the data packs |
| `requires_mods` | A building with a missing mod is not used. The log gives one line. |

- A structure block in the DATA mode can mark a position in the file: `folkhold:sign`, `folkhold:entrance` or
  `folkhold:npc`. The loader reads and removes these blocks. Thus a player marks a building in the game.
- The command `/folkhold buildings stub <file>` writes a metadata file with the values that it finds.

### Palette rules

- A palette rule set is a data file `data/<namespace>/folkhold/palettes/<id>.json`. For each biome variant, it gives
  block swaps by name, by wood family (planks, logs, stairs, slabs, fences, doors, trapdoors, fence gates) or by tag.
- These rules are the rules of the structure script, as data.
- The processor `folkhold_world:palette` applies the rule set of the biome of the village at the placement. The block
  states keep their properties. After the swaps, the processor calculates again the states of the fences, the walls and
  the panes.
- A building with the palette `none` keeps its blocks in all the biomes.
- The pieces of the mod keep their biome variant files while a GameTest finds a difference between the processor and
  these files.

### Validation

- An error stops the use of a file. The errors are: no metadata, an unknown type or job, bad JSON, and a file that is
  not GZIP NBT. A box larger than 64 x 64 x 64 and a file larger than 8 MiB are also errors. The last errors are an
  entrance that is not on the edge, a box larger than the plot class, and a sign anchor that is not free.
- A warning keeps the file: an unknown block (it becomes air), entities (removed), forbidden blocks (removed), a home
  with no bed, a work block with no free floor next to it, or a door that a walk does not reach.
- The forbidden blocks are the command blocks, the structure blocks that are not markers, the jigsaw blocks and the
  spawners.
- Each problem gives one log line: `[Folkhold] building <id> (<file>): <problem>`.
- `/folkhold buildings validate [id]` shows the same lines in the chat. `/folkhold buildings list [type]` gives the
  buildings, their source and their state. `/folkhold buildings place <id> [palette]` places a building at the player.
- The debug grid `/folkhold debug buildings <style> [variant]` also shows the buildings of the catalogue, one row for
  each type.

### Choice of a building for a plot

1. The plan gives each plot a class and a role: a job, a village building, a family of homes or a land use. Before
   #1258, the plots are the plots of today.
2. The candidates have the role, the culture of the village, a palette for the biome, a tier that the village allows,
   a box that fits the plot after the turn, and placement rules that the plot obeys.
3. The choice is random with the weights and the seed of the village. A building in one of the 3 nearest plots gets a
   quarter of its weight. Thus the same village gets the same buildings, and a street does not repeat a building.
4. With no candidate, the plot gets the piece of the pool of today. A plot does not stay empty because the catalogue
   has no building for it.
5. A new structure piece keeps the building id, the turn, the palette and the origin. It gets the template from the
   catalogue at the placement. When the file of a saved piece is missing, the piece places nothing and the log gives
   one line.

### Migration of the generated pieces

1. The structure script writes a metadata file next to each piece. It finds the entrance from the connector
   `house_front`, the sign anchor from the job sign, and the beds and the work blocks from its checks. The `.nbt`
   files and the pools stay at their paths.
2. A GameTest checks that each template of the pools has metadata, that each metadata file has a template, and that
   the counts of beds and work blocks are correct.
3. A new plan version uses the catalogue. A village that exists keeps its saved pieces and its plan version. A new
   village in an old world uses the new plan version.
4. New buildings come from new builders in the structure script, or from the game with a structure block. Both give
   files of the same format.
5. The pools of today stay for the cave villages and as the fallback.

### Tests

- JUnit: the Sponge reader, the Litematica reader (states across 2 longs, negative region sizes), the metadata
  parser, each error of the validator, the palette rules, and the choice of a building (same seed, no repeat, fallback).
  The test files come from a test writer of the project.
- GameTests: each building of the mod in each palette (walk, beds, sign anchor, fences), the same piece lists for the
  old plan versions, a bad file with no crash, and a building on each plot of a village of the new plan version.
- The screenshot loop with the debug grid for each batch of buildings.

### Schematic Browser

- Schematic Browser is a client mod of the same owner. It searches public sources, downloads a file into the folder
  `schematics/` and loads it in Forgematica. It checks the extension and the GZIP and NBT start of a file, and it makes
  safe file names. It shows the license of a schematic. It does not read the blocks of a file.
- Folkhold copies the format check and the safe file names, with no dependency. Both mods are MIT and have the same
  owner.
- The Sponge and Litematica readers of Folkhold can give a preview of a schematic in Schematic Browser later. When 2
  mods use the readers, the readers go into a small shared library.
- A player can download a file with Schematic Browser, copy it into `config/folkhold/buildings/` and run
  `/folkhold buildings stub <file>`.

## Licenses

- A build belongs to its author. Inspiration is free: proportions, materials and ideas. A copy of a build is not.
- A schematic of another person ships in the mod only when its license allows the distribution and the changes: CC0,
  or CC BY 4.0 with the attribution. CC BY-SA needs a decision of the owner. A license with NC or ND, "all rights
  reserved" and no license are never in the repository.
- The folder `config/folkhold/buildings/` is the way to use any other schematic in private.
- Each file of another person has 3 records:
  1. `author`, `source` (the address of the page) and `license` in its metadata file.
  2. A row in the table "External work" of [ASSETS_LICENSES.md](../ASSETS_LICENSES.md).
  3. A line in the file `buildings-attribution.txt` at the root of the mod file.
- A check of the CI (`scripts/buildings.py check`) fails when a building of the mod has no license, has a license
  that is not CC0-1.0 or CC-BY-4.0, or has no row in `ASSETS_LICENSES.md`.
- The pieces of the project have the author `nicolas-goyon` and the license CC BY 4.0 (the license of the assets of
  the project).

## Plan

The tasks are the sub-issues of #1323. The order is the order of one machine slot, one agent after the other.

| Step | Tasks | Hours | Fits the plots of today |
|---|---|---|---|
| Building files | #1324 metadata and catalogue, #1330 licenses, #1325 plan, #1331 debug grid, #1326 folder of the player, #1329 palettes, #1327 `.schem`, #1328 `.litematic` | 35 | Yes |
| Job signs | #1357 block and models, #1358 frames and 12 emblems, #1359 other emblems, #1360 forms in the buildings | 21 | Yes |
| Batch 1 | #1332 forge, #1333 windmill, #1334 herbalist, #1335 stables for the wide plots | 22 | Yes |
| Batch 2 | #1338 chapel, #1340 tavern, #1342 market hall | 17 | Yes |
| Batch 3 | #1344 huts, #1345 cottages, #1348 long houses | 16 | Yes |
| Batch 4 | #1349 to #1355: bakery and butchery, carpenter, mason, mine, fisher and apiary, tannery, scriptorium, farmstead | 39 | Yes |
| After #1258 | #1336 large stables, #1337 watermill, #1339 church, #1341 inn, #1343 town hall, #1346 townhouses, #1347 manors, #1356 barracks and granaries | 47 | No |
| Decision | #1361 jobs of the herbalist and the miller | 4 | Yes |

Each task of a batch uses a screenshot loop. The agent makes the pieces, runs the structure script, takes the images
of the debug grid with HeadlessPlaytest, looks at them and corrects the pieces. The agent does 2 or 3 loops at most.

## Questions for the owner

1. Herbalist and miller: new jobs, or the forager in the herbalist cottage and a mill with no job?
2. Church, tavern, town hall and stables: village buildings with no job, or jobs (priest, innkeeper, stablemaster)?
   Do the rooms of an inn give home beds?
3. One church in each village, or one in each band of a town?
4. Do you accept CC BY-SA files in the mod?
5. Do you want a button "Use in Folkhold villages" in Schematic Browser for the single player?
6. A large church for a capital (XXL): yes or no?

## Limits of the note

- The footprints of the sources are the sizes of example builds, not rules.
- The readability at 16 blocks is an estimate: about 21 pixels for one block at 854 x 480 pixels and a field of view
  of 70. The screenshot loop must check it.
- The hours are estimates.
