# Village houses

This page gives the rules to design a building of a village: the shape, the roof, the front, the materials and the
inside. It adds to [the buildings catalogue](../research/buildings-catalogue.md), which gives the types, the classes
and the signatures. The marks **[S]**, **[M]** and **[P]** are in the [README](README.md#how-to-read-a-rule).

## The 7 rules with the most effect

1. **Separate the roof from the wall.** Use a difference of 15 or more in lightness, or 2 different hues. **[P]**
2. **Break the plane of the front.** Put the door 1 block back, or the frame 1 block forward. Do not leave a flat
   front with windows. **[S]**
3. **Give each roof an eave.** A roof that stops at the wall looks unfinished. **[S]**
4. **Change the shape before the detail.** A different width, height or ridge direction shows from far away. A flower
   pot does not. **[P]**
5. **Use 3 families of materials and 1 accent.** Each family has a task: base, wall, roof. **[P]**
6. **Leave calm areas.** Put about 70 % of the detail in about 30 % of the front: the door, the shop and the gable.
   **[S]**
7. **Show who lives there.** One object of the job or of the family is better than 5 objects with no reason. **[P]**

## State of the catalogue

`python3 docs/knowledge/measure_buildings.py` reads the 71 buildings of the catalogue in their default palette.
**[M]**

| Observation | Number |
|---|---|
| Buildings with a roof and a front wall of almost the same lightness (difference below 15) | 45 of 71 |
| The same number for Valeholm | 11 of 13 |
| Median difference of lightness: Ashmark (`base`), Sunreach, Valeholm, maritime | 16.5, 12, 10, 5 |
| Buildings with one material on more than 85 % of the roof | 47 of 71 |
| Ashmark buildings with a deepslate tile roof | 14 of 36 |
| Valeholm buildings with a spruce or a dark oak roof | 10 of 13 |
| Buildings with more than 75 % of the front in one plane | 5 of 71 |

The number of buildings with a difference below 15 depends on the palette of the biome (`--palette=<biome>`): **[M]**

| Style | Buildings | Default | Plains | Birch forest | Savanna | Desert | Swamp |
|---|---|---|---|---|---|---|---|
| Ashmark (`base`) | 36 | 17 | 14 | 10 | 14 | 10 | 19 |
| Valeholm | 13 | 11 | 7 | 5 | 8 | 3 | 11 |
| Sunreach | 13 | 9 | 10 | 10 | 10 | 10 | 10 |
| Maritime | 9 | 7 | 6 | 4 | 7 | 4 | 7 |

What this means:

- **Contrast is the first problem, mostly in the default palette and in the swamp.** `longhouse_hall` has a spruce
  roof on a spruce front in the default palette. For Ashmark and Valeholm, the birch and desert palettes are better.
- **The slate roof is not a sign of wealth.** The catalogue gives slate to the manors and the churches. But the
  forges, the alehouse and the fish market also have it.
- **The front is a problem of a few homes only.** These are `villa_courtyard` (100 % in one plane), `courtyard_farm`
  (87 %) and `cottage_daub` (86 %). `chapel_wayside` and `stables_long` are also above 75 %.
- `cottage_daub` has a good contrast (light roof, dark frame). It needs depth, not other colors.

Limits of the measurement:

- It reads the 4 blocks above the floor of the front, not the upper storeys.
- It ignores hue. A moss roof on spruce and a green copper roof on brick are readable, but the script reports them.
- Flat roofs and open yards count as roof when a block is 3 blocks or more above the floor.
- An open bay of a workshop has no window. Thus the script checks the openings of homes and taverns only.

## Shape

- Start from the mass: 1 main box and 1 smaller part (a wing, a porch, a lean-to, a stair tower). Each part must have
  a use. **[S]** for the use, **[P]** for the number.
- Avoid the symmetrical square. An L, a T or an offset of 1 block looks better on the same plot. **[S]**
- On a plot of 9 x 9, use a body of 7 x 7 or 7 x 8. The other blocks hold the eave, the porch, the chimney and the
  yard. **[P]**
- Look at the building as a black shape on the sky. If 2 buildings have the same black shape, change the ridge, the
  height or the chimney of one of them. **[P]**

### Real sizes, with 1 block for 1 metre

| Building | Real size | In blocks |
|---|---|---|
| Plot of a town in England | Front of about 28 feet (8.5 m), with a long strip behind **[S]** | Front of 9, deeper than wide |
| Half a plot, after a division | Front of about 14 feet (4.3 m) **[P]** | Front of 5: a narrow infill home |
| Viking long house | 5 to 7 m wide, 15 to 75 m long, wider in the middle than at the ends **[S]** | 7 wide, 15 or more long |

- The class S (9 x 9) has the front of a real town plot. A town looks real when the gables touch or almost touch along
  the street, and the yards are behind. **[P]**
- The gap of 1 block between 2 houses looks like an error. Use 0 blocks, or 2 blocks and more with a purpose: a
  passage, a woodpile or a cart. **[P]**

### Height

- An inside height of 3 blocks is good for a room. A room of 2 blocks is too low. **[S]** for the room of 2 blocks.
- With a floor of 1 block, a storey is 4 blocks. A front with 1, 2 or 3 storeys has walls of about 4, 8 or 12 blocks.
  **[P]**
- Neighbours differ by 2 blocks or more in height. This rule is in the catalogue.

## Roof

The roof is the largest surface that a player sees from a hill, a wall or a tower.

### Pitch

| Pitch | How to build it | Real material with this pitch |
|---|---|---|
| About 27° (1 up, 2 along) | Slabs | Slate, from 25° to 30° **[S]** |
| 45° (1 up, 1 along) | Stairs | Clay tiles: about 45°. Pantiles: 35° to 45° **[S]** |
| About 56° (3 up, 2 along) | Steps of 1 block and of 2 blocks in turn: a stair, then a full block with a stair on it | Thatch, 50° and more **[S]** |
| About 63° (2 up, 1 along) | A full block and a stair for each step | Steep northern roofs, spires **[P]** |

- Thatch is steep: 45° or more. A flat thatch roof lets the rain in. **[S]**
- Stairs give 45° everywhere, thus all the streets look the same. Give at least 1 building of 4 another pitch. **[P]**
- A steep roof can become flatter in its last 1 or 2 blocks above the wall. This curve gives a wide eave with a small
  height. **[P]**

### Eave, ridge and gable

- The eave goes 1 block past the wall on the long sides. The verge goes 1 block past the gable. **[P]**
- Use stairs in the upside-down position below the eave to make it thick. **[P]**
- Make the edge of the roof visible: a verge of the frame wood, or of a material that is 15 darker or lighter. **[P]**
- Give the ridge its own row: slabs or another material. **[P]**
- A gable needs an event: a window, a hoist beam, a cross of the frame or a carved head. **[P]**
- From the inside, the player must not see the blocks of the outside roof. Close the ceiling or line it with planks.
  **[S]**

### Second material on the roof

- Use 2 materials on a wooden roof: a base color, and a second wood for the weather. **[S]**
- Keep the second material below about 15 % of the roof. Put it where the water runs or stays: the eave, the valley,
  and below the chimney. **[P]** for the number, **[S]** for the places.
- Do not mix 2 types of thatch. **[S]**
- Do not put random blocks on the roof. Random noise looks like splashes. **[S]**

## Front

- **3 planes.** The wall is plane 0. The frame, the sill and the shutters are 1 block forward. The door and the shop
  window are 1 block back. **[P]**
- **Base.** Make the lowest block of the wall in stone, and continue the stone down until no dirt shows on a slope.
  **[S]**
- **Openings.** Use panes, not full glass blocks. **[S]** Put 1 opening for each 3 or 4 blocks of front. **[P]**
- **Align the windows** of the storeys on the same axes. Change the axis only where the plan of the inside changes.
  **[P]**
- **Jetty.** On a town house, the upper storey goes 1 block past the lower storey. The jetty gave more floor space and
  protected the wall below. **[S]** Put a bracket (a stair in the upside-down position) below each post. **[P]**
- **Timber frame.** The posts stand at the corners and at the sides of the openings. A post that ends in the air looks
  wrong. Keep 2 or 3 blocks of infill between the posts, or the front becomes all wood. **[P]**
- **One color of daub for each building.** **[S]** Change the color between the neighbours. **[P]**
- **Large walls.** A wall of 5 x 5 blocks with no change needs a window, a post or a plant. **[P]**

## Materials

### How to select a palette

1. Select the roof first, because it is the largest surface.
2. Select a wall with a difference of 15 or more in lightness. The dark part can be the roof or the wall.
3. Select a base that is darker or rougher than the wall. Dark blocks near the ground look correct. **[S]**
4. Select 1 accent with a high chroma, for less than 5 % of the front: a door, an awning, a banner or flowers. **[P]**

Order the blocks by lightness first, then by hue, then by texture. **[S]**

### Lightness of the blocks

`block-colors.json` gives 160 materials. **[M]** The method: the mean color of the first frame of the texture of
Minecraft 26.1.2, in the CIE Lab space. The lightness goes from 0 (black) to 100 (white). The grain is the standard
deviation of the lightness of the pixels: a high value looks busy. The table gives the lightness, then the grain.

| Group | Dark (0 to 35) | Middle (36 to 65) | Light (66 to 100) |
|---|---|---|---|
| Wood | Spruce bark 18, 5. Dark oak 20, 5. Mangrove 32, 6 | Spruce 39, 6. Acacia 47, 6. Jungle 53, 10. Oak 58, 10 | Birch 72, 8. Cherry 77, 6. Pale oak 88, 9 |
| Stone | Blackstone 16, 7. Deepslate tiles 24, 7. Cobbled deepslate 34, 9 | Polished tuff 44, 5. Stone bricks 52, 7. Stone 53, 4. Cobblestone 55, 11 | Diorite 78, 13. Calcite 90, 7 |
| Earth and brick | Nether bricks 11, 4. Brown terracotta 24, 1 | Terracotta 46, 1. Mud bricks 47, 7. Bricks 48, 9. Packed mud 48, 4 | White terracotta 75, 1 |
| Sand | - | Red sandstone 52, 6 | Sandstone 82, 6. Smooth sandstone 86, 2 |
| Roof with a hue | - | Dark prismarine 37, 9. Moss 44, 6. Hay 59, 10. Oxidized cut copper 59, 10 | Bamboo mosaic 71, 9 |

- Do not put 2 grainy blocks side by side on a large surface (cobblestone, diorite, oak). Put a calm block next to a
  grainy block. **[P]**
- For a gradient, use blocks that are near in lightness and hue, in order. Do not jump over a step. **[S]**
- Darker, rougher blocks go to the corners, the edges, the eave, the base and below the windows. **[S]**
- Do not make horizontal layers of a gradient. They look like sediment. **[S]**

### Palettes to try

These palettes answer the contrast problem. No image shows them in the game. **[P]**

| Culture | Roof | Wall | Base | Accent | Difference |
|---|---|---|---|---|---|
| Valeholm, home | Dark oak 20 | Stripped spruce 40, spruce bark posts | Cobblestone 55 | Red door, carved head | 20 |
| Valeholm, rich | Deepslate tiles 24 | Oak 58 between spruce bark posts | Stone bricks 52 | Gold banner | 34 |
| Valeholm, poor | Moss 44 | Spruce bark 18 | Mossy cobblestone 50 | Hay, flowers in the turf | 26, and the hue |
| Ashmark, home | Spruce 39 | Calcite 90 or white terracotta 75, dark oak frame | Cobblestone 55 | Flower box | 36 or more |
| Ashmark, workshop | Dark oak 20 | Stone 53 and oak 58 | Cobblestone 55 | Tool of the job | 33 |
| Ashmark, rich | Deepslate tiles 24 | Bricks 48 or calcite 90 | Stone bricks 52 | Copper, slate ridge | 24 or more |
| Sunreach, home | Parapet of mud bricks 47 or terracotta 46 | Smooth sandstone 86 | Cut sandstone 83 | Blue door, striped awning | 39 |
| Sunreach, second home | Bamboo or wool shade on the terrace | Packed mud 48 or white terracotta 75 | Mud bricks 47 | Green shutters | By hue |

Keep the slate roof (deepslate tiles) for the rich buildings, the church and the town hall. Give the forges and the
workshops wood or brick. Then the roof shows the social level, as the catalogue asks. **[P]**

## Cultures

### Ashmark: timber town

- The gable faces the street and the plot goes deep behind it. **[P]**
- A yard at the back is usual for a house of a small town or a hamlet. **[S]** It holds the garden, the privy, the
  woodpile and the shed.
- The owner works at home: the workshop is on the ground floor and the rooms are above. **[S]**

### Valeholm: long halls

- The long walls curve out in the middle, as a ship. **[S]** In blocks: make the 5 middle blocks of a long wall 1
  block wider. **[P]**
- 2 rows of posts hold the roof and divide the hall into 3 aisles. The hearth is on the middle line. **[S]**
- The smoke leaves by a hole in the ridge, seldom by a chimney. **[S]** Thus a smoke louvre on the ridge is a better
  signature for a hall than a stone chimney.
- The hall has almost no windows. **[S]** Light comes from the door, the smoke hole and small shutters near the eave.
- Small outbuildings for the food, the iron and the cloth stand near the hall. **[S]** They fill the empty space of a
  Valeholm band with a reason.
- Roofs are of thatch, or of birch bark and turf. **[S]** Turf breaks the brown of the village.

### Sunreach: courtyards

- The outside is plain, with few windows. The decoration is inside, around the courtyard. **[S]** Thus a flat front is
  correct for this culture, and the door carries the detail.
- The entrance has a bend: from the street, the player does not see the courtyard. **[S]**
- The courtyard has shade from its 4 walls and keeps the cool air of the night. **[S]** Show it with water, a tree and
  an arcade.
- The streets are narrow and turn, with closed views. **[S]**
- The number of storeys changes with the town: tall and narrow in one town, only a ground floor in another. **[S]**
  Select one of the 2 for each village.
- To avoid boxes with the same battlement: change the parapet. Use a plain edge, slabs, a pattern of openings, or a
  shade on posts. Keep the battlement for the towers and the rich houses. **[P]**

## Variety in a village

A player learns the pattern of a generator fast. Many small random changes look like no change. Large choices look
different. **[S]**

- Make a few large decisions for each village: the main roof, 2 colors of daub, tall or low. Then the homes follow
  these decisions. 2 villages of the same culture become different places. **[P]**
- Link the choices. A rich home gets the large plot, the slate roof, the chimney and the garden together. **[P]**
- Keep rare elements for 1 building of 10: a turret, a green roof, a tree through a terrace. **[S]** for the
  frequency.
- A repeated object is more visible than a repeated wall. **[S]** Change the props of 2 copies of a building first:
  the cart, the flowers, the laundry.
- A mirrored copy is a new variant with little work. **[S]**

## Inside

- The path from the door to the work block and to the bed is free and 1 block wide or more.
- Put the largest object opposite the door: the hearth, the counter or the loom. The player reads the use of the room
  when the door opens. **[P]**
- Light a room with a hearth, candles or lanterns, not with torches. **[S]**
- Use a beam (stairs or slabs) across the short side of a wide ceiling. **[S]**
- A room with no use is too large. Make it smaller, or give it a store. **[P]**

## Limits of the game for a house

A villager builds each house block by block, and people live in it. The GameTests of the batches `building_catalogue`
and `building_catalogue_place` check these limits for each building and each biome variant.

| Limit | Reason | Solution |
|---|---|---|
| A builder reaches 2 blocks to each side, 1 layer below the feet and 2 layers above the feet | `Reach.DEFAULT` in the core | Keep a free column of 1 block, from the ground up, next to each high block |
| A scaffolding does not stand on a dirt path | The dirt path is not a full block | Put a path of stone below a roof |
| No scaffolding goes through a roof or through leaves | The column needs free positions | Put the chimney out of the roof. Put the leaves of a tree over the garden, in layers that become smaller |
| A steep roof is hollow below the ridge | The column in the middle carries the builder | Keep the middle column free of anvils, tables and long chains |
| A person that climbs to a roof must come down again | `TemplateExits` looks for a way out of each place | Do not put a ladder to a flat roof, or give the roof a stair |
| The door connector is in the middle of the street row | The plot is as wide as the house | Use `kit.entrance`: the path goes from the connector to the door |
| Hay on a roof looks like a pen | The village looks for the pen of the shepherd round the hay | Use bamboo mosaic for straw |
| A banner gets the color of the faction | The village heart changes each banner | Use strips of wool for cloths with a fixed color |

## Checklist

1. `python3 docs/knowledge/measure_buildings.py <building>` shows no problem, or the pull request tells why it is
   correct.
2. The black shape of the building differs from the shapes of the other buildings of its class.
3. The roof separates from the wall in an image from the air and in an image from the street.
4. The front has 3 planes, or it is a plain Sunreach front with a rich door.
5. The roof has an eave, a visible edge and a ridge.
6. No dirt shows below the walls on a slope of 3 blocks.
7. Each biome variant keeps the contrast. Check the swamp palette first: it is the palette with the weakest contrast.
8. At 16 blocks, a person names the type with no sign (see "Check of a new piece" in the catalogue).
9. The images show 4 buildings side by side in a street, not only 1 building alone.

## Sources

| Source | Used for |
|---|---|
| [WesterosCraft: exteriors](https://westeroscraft.com/docs/building/fundamentals/exteriors) | Eaves, thatch, 2 woods on a roof, 1 color of daub, depth with a purpose |
| [WesterosCraft: layout and foundation](https://westeroscraft.com/docs/building/fundamentals/layout-foundation) | Footprints, foundations, room height |
| [WesterosCraft: guide for applicants](https://github.com/WesterosCraft/website/blob/develop/src/content/docs/basic-building-guide-for-applicants/index.mdoc) | Work at home, yards, beams, lights |
| [WesterosCraft: gradients](https://westeroscraft.com/docs/building/fundamentals/gradients) | Order by lightness, weathering, patterns to avoid |
| [Conquest Reforged: gradients](https://conquestreforged.com/guides/gradients) | Steps of a gradient, noise, roofs |
| [Minecraft.net: make your houses better](https://www.minecraft.net/en-us/article/make-your-houses-better) | Depth, panes, a door behind the plane of the wall |
| [80 Level: modularity, color, composition](https://80.lv/articles/environment-design-modularity-color-composition/) | 70 % of the detail in 30 % of the space, mirrored pieces |
| [Game Developer: the modular levels of Skyrim](https://gamedeveloper.com/design/skyrim-s-modular-approach-to-level-design) | Repeated objects and "art fatigue" |
| [Boris the Brave: oatmeal](https://www.boristhebrave.com/2026/07/05/oatmeal-spice/) | Large choices, links between the choices, rare variants |
| [Alnwick Civic Society: rods, poles and perches](https://alnwickcivicsociety.org.uk/2020/09/11/rods-poles-and-perches/) | Width of a town plot |
| [Hurstwic: long houses](https://hurstwic.org/history/articles/daily_living/text/longhouse.htm) | Size and structure of a long house |
| [Wikipedia: vernacular architecture in Norway](https://en.wikipedia.org/wiki/Vernacular_architecture_in_Norway) | Turf and birch bark roofs |
| [Wikipedia: jettying](https://en.wikipedia.org/wiki/Jettying) | Purpose of a jetty |
| [Babergh and Mid Suffolk: historic roofs](https://midsuffolk.gov.uk/en/web/babergh/roof-coverings-on-historic-buildings) | Pitch of thatch, clay tiles and slate |
| [North Norfolk: roofs](https://designguide.north-norfolk.gov.uk/sections/materials/roofs) | Pitch of pantiles, thatch and slate |
| [United Nations University: natural cooling](https://archive.unu.edu/unupress/unupbooks/80a01e/80A01E09.htm) | Courtyards and narrow streets |
| [Wikipedia: historic houses in Morocco](https://en.wikipedia.org/wiki/Historic_house_architecture_in_Morocco) | Plain fronts, bent entrances, storeys |
