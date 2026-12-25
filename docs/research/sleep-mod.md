# Design: sleep mod (Nightwork)

This note gives the design of the sleep mod of the project. Issue: #1610. The note changes no code. `Nightwork` is a
working name.

## Summary

- When enough players sleep, the clock goes fast until the morning. A night takes about 40 seconds of real time, on a
  fast server and on a slow server.
- The mod does not run the full simulation of the night. The game runs only about 1,200 of the 11,350 ticks.
- The furnaces, the crops and similar processes get the missing ticks. In the morning, they are in the state that they
  have after a full night.
- While all the players sleep, the game runs a little faster and the villagers walk faster.
- Other mods connect with tags (no code), with a capability or with an event.

## Rules

1. The game time (`getGameTime`) advances only by the ticks that the game runs. The clock of the day advances faster.
   Thus the scheduled ticks, the redstone and the cooldowns of the mobs never see a jump.
2. A missing tick is a tick of the clock that the game does not run. Each accelerated process gets each missing tick one
   time.
3. The mod calls the code of the process itself (the ticker of the block entity, the random tick of the crop). It does
   not copy the rules of the game. Thus the recipes, the fuel, the light, the seasons and the events of the other mods
   apply.
4. Only a loaded chunk that ticks gets the missing ticks. This is the same limit as in a normal night.
5. When the sleep stops early, the processes have the ticks up to this moment. The night then continues at the normal
   speed.

## What goes faster

| Element | During the sleep |
| --- | --- |
| Clock, sky, moon | Fast: the full night in `nightSeconds` |
| Furnace, blast furnace, smoker, campfire, brewing stand | All the missing ticks |
| Crops, stems, saplings, sugar cane, cactus, bamboo, kelp, cocoa, nether wart, berries | All the missing random ticks |
| Growth of the baby animals, time between two births | All the missing ticks |
| Villagers and inhabitants of Folkhold | Movement speed × 1.5, only while all the players sleep |
| All the simulation, with the hoppers and the monsters | 30 ticks each second in place of 20, only while all the players sleep |
| Spawn of the monsters, redstone, fluids, fire, grass, leaves, raids | No missing ticks |

The hoppers need no missing ticks. A hopper moves 1 item in 8 ticks, and a furnace uses 1 item in 200 ticks. With small
steps (see "Missing ticks"), one hopper supplies its furnace at the speed of the night. One hopper that supplies many
furnaces can be too slow.

## Night

### Start

Minecraft ends the night when enough players are in bed for 100 ticks (game rule `playersSleepingPercentage`). At this
moment, the mod starts a fast night in place of the jump to the morning. A mixin on the check
`SleepStatus.areEnoughDeepSleeping` in `ServerLevel.tick` returns false while the fast night runs.

There is no fast night when the game rule `advance_time` is false, or when an administrator froze the ticks or changed
the tick rate with `/tick`.

### Clock

In Minecraft 26.1.2, the clock of the day is not the game time, and NeoForge gives the clock a rate
(`ServerClockManager.setRate`). The client gets the rate, so the sky moves smoothly.

- One time each second, the mod calculates the rate:
  `clock ticks to the morning / (real seconds that stay × measured ticks each second)`.
- Example: the sleep starts at 12,650. There are 11,350 ticks to the morning. In 40 s at 30 ticks each second, the game
  runs 1,200 ticks. The rate is about 9.5.
- A slow server runs fewer ticks and gets a higher rate. The real time of the night stays the same.

### End

- When the next tick would reach the morning, the mod lets the check of Minecraft pass. Minecraft then moves the clock
  to the marker `wake_up_from_sleep`, wakes the players and stops the rain. The mod gives the last missing ticks.
- The bed rule wakes a player when the sky is not dark, before the marker. During a fast night, the mod keeps the player
  asleep until the marker (`CanContinueSleepingEvent`).
- The fast night stops early when the number of players in bed is too low. Causes: a player leaves the bed, a player gets
  damage, a player joins. The clock stays at its position.
- At each end, the mod restores the rate of the clock, the tick rate and the movement speed.
- Minecraft saves the rate of the clock in the world. The mod saves the initial rate at the start of the fast night, and
  restores it at the next start of the server after a crash.

### Tick rate and movement

- While all the players that are not spectators sleep, the mod sets the tick rate to `sleepTickRate` (30). The value is
  lower when the server is slow: a tick must use 80 % of its time at most. The value is never less than 20.
- The entity types of the tag `nightwork:faster_movement` get a temporary modifier of the movement speed (× 1.5). The
  game does not save this modifier. A higher value makes the mobs miss the corners of their path.
- When some players are awake (a game rule of less than 100 %), only the clock and the missing ticks apply. The awake
  players play at the normal speed.

## Missing ticks

- In each server tick, the missing ticks are the advance of the clock less 1. The mod adds them to a counter.
- One time each 20 server ticks, the mod gives the counter (about 170 ticks) to the processes of the loaded chunks. A
  furnace cooks 1 item at most in one step, so the hoppers have the time to fill and to empty it.
- A budget (5 ms in one server tick) limits the work. The work that stays goes to the next server ticks. The stop of the
  server and the end of the night finish all the work.

| Process | Method |
| --- | --- |
| Block entity | The mod calls the ticker of the block entity one time for each missing tick |
| Crop | For each section of a chunk, the mod selects random positions, as Minecraft does: `randomTickSpeed` positions for each missing tick. It calls the random tick only when the block has the tag |
| Animal | The mod moves the age to 0 by the number of missing ticks |
| Other mod | The mod gives the number of missing ticks in one call (see "Connection with other mods") |

A repeated call and a calculation of the final state give the same result for a furnace. The repeated call is the
default, because it works for each block entity that counts its own ticks. The calculation is available for a mod with an
expensive ticker.

### Cost

Measure: temporary GameTest, not in the repository. NeoForge 26.1.2.130, 3 rounds, a container with 4 cores, no other
mod of the modpack. Each value is for 11,000 ticks.

| Work | Total time | Result |
| --- | --- | --- |
| 200 furnaces that cook | 210 to 340 ms | 55 items each |
| 200 empty furnaces | 17 to 66 ms | |
| One chunk with 256 wheat, random ticks of Minecraft | 27 to 118 ms | Mean age 1.1 to 1.3 |
| Same chunk, only the blocks with the tag | 3 to 7 ms | Mean age 1.2 to 1.4 |
| 100 sections with no crop, only the selection of the positions | 81 to 124 ms | |

Estimate for 441 chunks with 4 sections each, and 200 furnaces: about 2 s of work for a night of 40 s. This is about
2 ms in each server tick. A full simulation with a level tick of 29 ms takes 5.3 minutes.

## Connection with other mods

### With tags

A data pack or a mod adds its objects to a tag. The mod needs no code.

| Tag | Registry | Effect |
| --- | --- | --- |
| `nightwork:catch_up` | Block entity types | The ticker gets the missing ticks |
| `nightwork:grows` | Blocks | The random tick gets the missing ticks |
| `nightwork:ages` | Entity types | The age gets the missing ticks |
| `nightwork:faster_movement` | Entity types | The movement speed is higher |

A pack removes an object with the `remove` list of a NeoForge tag file.

### With code

- Block capability `nightwork:sleep_catch_up`: `void advance(int missingTicks)`. A block with this capability gets one
  call in each step, and calculates its new state. The capability has priority over the tags.
- Event `SleepTimeEvent` on the bus of NeoForge: `Start`, `Advance(missingTicks)` and `End(reason)`. It is for a system
  with no block, for example a simulation of a world.

### Mods of the modpack

| Mod | Behavior | Check |
| --- | --- | --- |
| Serene Seasons | It reads the advance of the clock for the season. It controls the growth in the random tick of the block. The two work with this design | Read in the code of 26.1.2.0.4 |
| Lithium | It stops the ticker of an idle furnace. The mod calls the ticker of the furnace directly | GameTest necessary with Lithium |
| Dynamic Trees | The blocks of its trees need the tag `nightwork:grows` | To study |
| C2ME | The missing ticks run on the server thread | Test necessary with the modpack |
| Folkhold | See below | |

### Folkhold

- The abstract simulation counts the game time: one abstract tick each 2,400 ticks. A night has about 4.7 abstract ticks.
  `folkhold_world` listens to `SleepTimeEvent.Advance` and adds the missing ticks to the time of its scheduler. Thus the
  economy and the caravans of the map get the full night.
- The storms and the earthquakes keep the game time: the sleep does not bring them closer.
- The inhabitants go to bed with the clock. The movement speed helps the late inhabitants to get to their beds.
- `folkhold_balance` keeps no code for Slumber when Nightwork is in the modpack.

## Options

Server options, with names in English and in French on the config screen.

| Option | Default | Effect |
| --- | --- | --- |
| `nightSeconds` | 40 | Real time of a full night |
| `sleepTickRate` | 30 | Highest tick rate while all the players sleep (20 = no change) |
| `movementFactor` | 1.5 | Movement speed of the entity types of the tag (1 = no change) |
| `catchUpFactor` | 1.0 | Part of the missing ticks that the processes get. 2.0 gives more than a normal night |
| `catchUpBudgetMs` | 5 | Highest time for the missing ticks in one server tick |

## Structure

- A separate mod with its own repository, as Clean Market and Coupled Carts. It has no dependency on Folkhold.
- `folkhold_world` has an optional dependency on the API of the mod.
- The calculation of the rate, the counter and the budget are pure Java with JUnit tests. The rest has GameTests.

## Tests

- A furnace, a campfire and a brewing stand give the same result in a fast night and in the same number of normal ticks.
- A chain hopper, furnace, hopper gives the same number of items.
- The mean growth of a field is in the statistical range of a normal night.
- The game time advances only by the ticks that run.
- Damage to a player stops the fast night, and all the rates get their initial values.
- A restart of the server during a fast night restores the rate of the clock.

## Work plan

| Step | Content | Size |
| --- | --- | --- |
| 1 | Repository, start and end of the fast night, clock rate, restore after a crash | M |
| 2 | Missing ticks of the block entities, tag, budget | M |
| 3 | Missing random ticks of the crops, tag | M |
| 4 | Tick rate, movement speed, animals | M |
| 5 | Capability, event, documentation of the API | S |
| 6 | Options, config screen, translations, first release | S |
| 7 | Folkhold: abstract simulation, removal of the Slumber code, modpack | M |

Steps 1, 2, 3 and 6 give a first playable version.

## Not checked

- The time of a night on a real server with the full modpack.
- The look of the sky on the client with a clock rate of about 9.
- The behavior of the villagers with the higher movement speed and tick rate.
