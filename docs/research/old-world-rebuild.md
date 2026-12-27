# Rebuild of the villages of an old world

Status: proposal for the issue #971. The owner decides the open questions at the end. No code of the mod uses it. The estimates come from a reading of the code, not from a measure.

## Summary

- A village keeps its streets, its plots and its walls. The builders replace one building at a time with a building of the current catalogue on the same plot.
- A complete change to the plan with a free outline is not a replacement piece by piece: its streets, its plots and its walls are at other positions. This proposal does not include it.
- The rebuild uses the system of the homes that grow in place (`VillageGrowth.enlarge`, `GrownHomes`). The new part is the selection of the replacement, and the move of the villagers and of the items.

## Limits of the current system

| Subject | Current rule | Result for a rebuild |
| --- | --- | --- |
| Plan version | One version for the world, from its creation (`PlanVersion`) | The version stays. A rebuild does not change the plan |
| Reference of the repairs | The pieces of the structure, with the pieces of `GrownHomes` in their place | A replaced building uses the same record |
| Homes that grow | The next tier keeps the blocks of the tier below | A replacement has other blocks: the site removes most of the old building |
| Blocks of a player | The builders do not change them | A building with blocks of a player stays as it is |
| Number of sites | One home at a time | The same limit applies to a rebuild |

## Rules of a replacement

1. **Candidate**: a home or a house-workshop of the village structure. The catalogue has a building with the same job, the style of the village, a width and a depth that fit in the box of the old building, and the same number of beds or more.
2. **Entrance**: the new building has its door on the same side, and the level of its ground is the same. The offset of the door stays in the width of the plot, thus the path of the plot reaches it.
3. **Same tier**: a building of tier 2 gets a replacement of tier 2. The number of the beds does not become smaller.
4. **Selection**: the weights of the pools and the rule of the neighbors of a new village select the building. The result comes from the position of the plot and from the seed. Thus a restart of the server gives the same result.

The plaza, the streets, the walls, the gates, the fields and the ring districts do not change.

## Order of the work

1. The repairs, the rescues and the growth come first. A rebuild starts only when they have no work.
2. The homes come before the house-workshops: a home has no trade that stops.
3. The building with the lowest tier comes first, then the nearest building to the heart. This is the order of the homes that grow.
4. One building at a time. After the end of a site, the village waits 3 game days before the next rebuild. A village of 25 buildings then needs about 100 game days (estimated: 3 days of delay and 1 day of work for each building).

A raid or a siege stops the start of a new rebuild. A site that is open continues after the raid.

## Villagers and items

- **Beds**: the site needs as many free beds in the village as the old building has households. The households take these beds for the time of the site. With too few free beds, the rebuild waits.
- **Job post**: the post closes during the site. The skill, the trades and the stock of the job stay in the data of the settlement. The villager takes the new post at the end of the site.
- **Chests and barrels**: the items go to the storehouse of the village. A container that a player placed or opened stops the rebuild of its building.
- **Animals in a pen**: a building with a pen gets a replacement only when the new building has a pen. The site removes the fence of the pen after it closes the new pen.
- **Entities on the wall** (item frames, paintings): a building with such an entity stays as it is.

## Walls and rings

The missing rings of an old town come from the growth. The rebuild does not touch the pieces of a broken ring of a held village. A building in a ring district follows the same rules as a building of the core.

## Tests

- JUnit: the selection of the replacement (size, job, beds, tier, order) in `folkhold_core`.
- GameTests: the replacement of a home with its 2 households and of a house-workshop with its trades, a building with a block of a player, a site that stops and continues after a load.
- A measure on a saved village of the plan version 1: the number of the buildings with a replacement in each style.

## Work

| Part | Estimate |
| --- | --- |
| Selection of the replacement and its measure | 4h |
| Free beds, households and job post during the site | 5h |
| Items, players' blocks, pens and entities on the walls | 4h |
| Start, delay, setting and text of the heart screen | 3h |

## Risks

- A replacement removes a building that a player knows. The setting must be false by default.
- The sites need many materials. A poor village makes no rebuild, because its repairs take the materials first.
- The houses have 1 to 3 tiers. A village with many houses of 1 tier needs more plots later.

## Questions for the owner

1. Start: a setting of the server (`construction.rebuild`, false by default), or an action of the lord of the village in the heart screen? Recommendation: the setting first. The action needs a price and a text in the 2 languages.
2. Scope: only the homes and the house-workshops, or also the market, the bank and the church? Recommendation: only the homes and the house-workshops. The other buildings have goods and trade places.
3. Speed: 1 building each 3 game days? The setting can give another delay.
