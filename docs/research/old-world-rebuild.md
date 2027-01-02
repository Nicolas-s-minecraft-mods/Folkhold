# Rebuild of the villages of an old world

The builders of a village replace its old homes and house-workshops with buildings of the catalogue, one at a time (issue #971). The rules are in `VillageRebuild` (`folkhold_world`) and `BuildingRebuild` (`folkhold_core`). The setting `construction.rebuild` is false by default.

## Summary

- A village keeps its streets, its plots and its walls. Each new building stands on the plot of the old one.
- A change to the plan with a free outline is not a replacement piece by piece: its streets, its plots and its walls are at other positions. The rebuild does not do it.
- The rebuild uses the record of the homes that grow in place (`GrownHomes`), so the repairs know each new building.

## Rules of a replacement

1. **Candidate**: a home or a house-workshop of the first set of buildings (folder `village/`), with an entrance on a street.
2. **Choice**: a building of the pools `houses` and `jobs` of a new village of the same style, biome and culture. It has the same use, tier, width, depth, entrance and floor level, and the same number of beds or more.
3. **Selection**: the weights of the pools select the building. The result comes from the position of the plot and from the settlement. Thus a restart of the server gives the same result.
4. **Order**: the homes come before the house-workshops, because a home has no trade that stops. Then the lowest tier comes first, then the nearest building to the heart.
5. **Start**: the village is calm, has a builder and has no other site. One repair that waits for materials does not stop the start: the builders do the rebuild before it. A large repair of an old village can wait for many days. The last rebuild started 3 game days ago or more (`construction.rebuildDelayDays`).

The plaza, the market, the bank, the storehouse, the streets, the walls, the gates, the fields and the ring districts do not change.

## Buildings that stay

| Case | Reason |
| --- | --- |
| A block in a repair that waits for materials | The plan of the repair has the blocks of the old building |
| A block of a player in the box of the building | The builders do not change the blocks of a player |
| A block, a painting or an item frame of a player at 1 block or less from the box | A torch falls when its wall goes, and a room of a player can use the wall |
| The respawn point of a connected player | The bed goes during the site |
| A block that the repairs keep in the place of the air of the template | It can belong to a player, for example the water of a bucket |
| An item in a container, a book on a lectern, food on a campfire | The site would lose the item |
| An item frame, a painting, an armor stand, a vehicle | They can belong to a player |
| A tamed, named, saddled, leashed or ridden animal | It belongs to a player. The builders move the other animals out of their way |
| A job sign with another job than the building | The post is not the post of the building file |
| A cliff house | Its back is the rock |
| A rancher or a shepherd | The animals of the pen live there |
| No building of the catalogue fits | See the next table |

## Number of the buildings with a choice

The old homes and house-workshops with one building of the catalogue or more (GameTest `oldBuildingsHaveANewBuilding` for the tier 1):

| Style | Tier 1 |
| --- | --- |
| Base | 33 |
| Valeholm | 31 |
| Sunreach | 33 |

These buildings have no choice: the cliff houses, the rancher, the shepherd, the forager of Valeholm and Sunreach, and the blacksmith and the side long house of Valeholm. In the base style, fewer buildings of the tiers 2 and 3 have a choice: 15 and 11 of 35. A maritime village has a choice for its fishing hut only.

## Materials

The site uses no materials, and the village does not keep the items of the old building. The start stock of a town was compared with the materials of each new building: 283 pairs of an old and a new building, 4 styles, 3 tiers. The stock is not sufficient for any pair. Lanterns, glass, wool and barrels are missing most often. Many buildings also have a block with no recipe, for example calcite or podzol. With a cost, a rebuild would never start or would leave an open house.

## Inhabitants

- **Beds**: the households of the building have no bed during the site. With a rule that waits for free beds, a village with all its beds in use would never start.
- **Job post**: the post closes during the site. The new job signs get the skill of the old posts.

## Trial in the game

A village of the level 8 of the base style, generated with the plan version 9, with a player in the village. The settings were: no delay, and a builder time of 1 tick for each step in place of 20.

- The builders replaced 2 cottages in 3 game days, one after the other. The other buildings, the streets and the wall did not change.
- A repair of a stone tower waited for stone bricks and charcoal all this time. The rebuild went before it.
- A village with no player near it does no rebuild, as for the other work of the builders.

## Trial in a city

A Valeholm city of the level 16 in a birch forest, with 43 old buildings, generated by the version 0.225.8.

- **Result**: with no delay and a builder time of 1 tick, the builders replaced 30 buildings: 14 homes and 16 house-workshops. Each new building has all the blocks of its template. The streets did not change. The stone wall continued to replace the palisade between 2 rebuilds.
- **Buildings that stay**: 7 forges, 2 storehouses and 1 barracks are not homes. 2 homes have their entrance on a long side, and no building of the catalogue has this entrance. The new building of the forager has another depth.
- **Time with the default settings** (2 builders, 20 ticks for each step) and a player in the city: a long house of 1589 steps was complete on the fourth game day. The builders did about 440 steps for each day.
- **Faster settings**: the steps of a plan apply in their order, thus more builders do not help. With 6 builders, the builders did 100 steps in 3000 ticks, as with 2 builders (80 to 138 steps). With 5 ticks for each step (`construction.builderTicksPerStep`), 2 builders did 173 and then 118 steps in 3000 ticks: the gain is small, because the walks take most of the time. These 2 settings have one and two measurements only.
- **Time of the city** (estimated): 30 buildings take about 120 game days with a player in the city. That is about 40 hours of play with no sleep.

## Tests

- JUnit `BuildingRebuildTest`: the fit, the selection and the delay.
- GameTests `VillageRebuildGameTests`: a bakery, a turned cottage and a Valeholm long house; each pair of tier 1 in the 3 land styles; the removal of the top of a higher building; a farm that the builders replace with an empty stock; a repair that waits for materials; the settings; the things of a player.
