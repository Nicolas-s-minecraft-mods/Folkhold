<div align="center">

# Folkhold

**A single-player Minecraft world that changes without the player.**

NPC factions trade, defend their villages and hold territory. Caravans travel between the villages.<br>
The reputation of the player decides how each village receives them.

[![Build on develop](https://img.shields.io/github/actions/workflow/status/Nicolas-s-minecraft-mods/Folkhold/build.yml?branch=develop&label=build%20%C2%B7%20develop&logo=github)](https://github.com/Nicolas-s-minecraft-mods/Folkhold/actions/workflows/build.yml?query=branch%3Adevelop)
[![Release workflow](https://img.shields.io/github/actions/workflow/status/Nicolas-s-minecraft-mods/Folkhold/release.yml?label=release&logo=github)](https://github.com/Nicolas-s-minecraft-mods/Folkhold/actions/workflows/release.yml)
[![Latest version](https://img.shields.io/endpoint?url=https%3A%2F%2Fnicolas-s-minecraft-mods.github.io%2FFolkhold%2Fversion.json)](https://github.com/Nicolas-s-minecraft-mods/Folkhold/releases)

[![Minecraft 26.1.2](https://img.shields.io/badge/Minecraft-26.1.2-62B47A)](https://www.minecraft.net)
[![NeoForge 21.1](https://img.shields.io/badge/NeoForge-21.1-D7742F)](https://neoforged.net)
[![Java 25](https://img.shields.io/badge/Java-25-ED8B00)](https://adoptium.net)
[![Languages: English, French](https://img.shields.io/badge/languages-English%20%7C%20French-4C7EBF)](CONTRIBUTING.md#translations)
[![Code license: MIT](https://img.shields.io/badge/code-MIT-2EA44F)](LICENSE)
[![Assets license: CC BY 4.0](https://img.shields.io/badge/assets-CC%20BY%204.0-8A8A8A)](docs/ASSETS_LICENSES.md)

[Website](https://nicolas-s-minecraft-mods.github.io/Folkhold/) ·
[Download](https://github.com/Nicolas-s-minecraft-mods/Folkhold/releases) ·
[Release notes](https://nicolas-s-minecraft-mods.github.io/Folkhold/#release-notes) ·
[Design](docs/design.md) ·
[Getting started](docs/getting-started.md) ·
[Contributing](CONTRIBUTING.md) ·
[Roadmap](https://github.com/Nicolas-s-minecraft-mods/Folkhold/milestones)

</div>

---

## Features

- **A world that lives on its own.** An abstract simulation runs the factions, the stocks and the caravans. It also runs in the chunks that the game does not load. The world around the player changes with no visit.
- **Factions and territories.** Each village claims the territory around it. The claim grows with the level of the village, from a hamlet to a city.
- **Fortified villages.** A walled compound with towers and a village heart. Guards patrol, archers hold the towers and a captain leads the garrison. Healers treat the wounded units, riders patrol outside the walls, and faction golems guard the gates of the large villages. The garrison grows with the level of the village. Kill the captain and destroy the heart: the village becomes ruins.
- **Simulated economy.** Each village produces and consumes goods with the jobs of its inhabitants. Its prices follow its stock and its needs, and its merchants sell its stock.
- **Caravans and traveling merchants.** Trade between two villages sends a caravan on the road, by land or by boat.
- **Reputation and quests.** Each faction and each village remembers the actions of the player. The quest board of a village gives deliveries and escorts from the state of the world.
- **Two languages.** All text in the game exists in English and in French.

## Installation

The modpack is the simple way to play. It contains the Folkhold mods and a selection of mods for performance, nature, terrain, maps and inventory comfort.

1. In [Prism Launcher](https://prismlauncher.org), select **Add Instance**, then **Import**.
2. Paste this URL: <https://nicolas-s-minecraft-mods.github.io/Folkhold/pack/folkhold-instance.zip>. The instance installs the latest release at each start, so you import it one time only.
3. Start the instance and create a new world. Make a backup of your worlds: an update can change them.
4. Optional: pre-generate the area around the spawn with Chunky. The game then generates fewer chunks during the play, for example with an elytra or a boat on ice. Use the commands `/chunky spawn`, `/chunky radius 2000` and `/chunky start` (cheats must be on). A radius of 2000 blocks is about 62,500 chunks: the generation takes time, and the world uses more disk space. Chunky continues after a restart of the game.

When a new version of Minecraft arrives, the instance asks you to update its versions. Accept the update, then change LWJGL also: packwiz-installer does not change LWJGL, and a game with the wrong LWJGL does not start. In Prism Launcher, select **Edit**, **Version**, **LWJGL 3**, then **Change version**, and select the recommended version.

For another launcher that reads Modrinth packs, for example the [Modrinth App](https://modrinth.com/app), use [folkhold.mrpack](https://nicolas-s-minecraft-mods.github.io/Folkhold/pack/folkhold.mrpack). This link always gives the latest release, but the installed modpack does not update itself.

For the schematics with no modpack, download `folkhold-schematics-<version>.zip` from the release and extract it into the folder `schematics` of the instance. Litematica shows the folder `Folkhold` in its menu "Load Schematics".

To use the mods without the modpack, put `folkhold_core`, `folkhold_blocks` and `folkhold_world` from the release in the `mods` folder of a Minecraft 26.1.2 instance. The instance needs NeoForge 26.1.2.130 or later, [GeckoLib](https://modrinth.com/mod/geckolib) 5.5.3 or later and [Cartofold](https://github.com/Nicolas-s-minecraft-mods/Cartofold/releases) 1.0.0 or later. The client also needs [Confee](https://www.curseforge.com/minecraft/mc-mods/confee) 0.3.0 or later. `folkhold_events` and `folkhold_balance` are optional.

## Modules

The project has two libraries and three mods. All mods share one version.

| Module | Mod ID | Content |
| --- | --- | --- |
| `core` | `folkhold_core` | Shared library: abstract simulation, regions, scheduler, UI framework |
| `blocks` | `folkhold_blocks` | Library of the Folkhold blocks. The blocks act as similar vanilla blocks. The other mods add the game logic. |
| `world` | `folkhold_world` | Factions, villages, economy, caravans, quests |
| `balance` | `folkhold_balance` | No rule in this version. Planned: farm limits, villager budgets, chunk loading. |
| `events` | `folkhold_events` | Natural events: earthquakes and storms. A stabilizer block protects the buildings near it. |

The packwiz modpack (`modpack/`) adds existing mods for performance, nature and terrain. It also has the mods Clean Market (trades), Runesmith (enchantments and anvil), Coupled Carts (trains) and SafeHaven (beacon). It also has a pack of Litematica schematics for survival play, in the folder `schematics/Folkhold/` of the instance (see [the design](docs/research/schematics-pack.md)).

## Documentation

| Document | Content |
| --- | --- |
| [Design document](docs/design.md) | Vision, rules of the simulation, the features that the mods have and the features of the plan |
| [Getting started](docs/getting-started.md) | Prerequisites, first build, daily workflow, CI and releases |
| [UI framework](docs/ui-framework.md) | The shared widgets and the look of the screens |
| [Quest definitions](docs/quest-definitions.md) | The JSON format of the quests, for the makers of data packs |
| [Schematics pack](docs/research/schematics-pack.md) | The Litematica schematics of the modpack for survival play: catalogue, generators, survival rules, distribution |
| [Village generation study](docs/research/village-generation.md) | The village plan, a state of the art of procedural villages on terrain, and proposals |
| [Greedy 2D prototype](docs/research/greedy-2d-prototype.md) | A 2D program that tests the rules of the greedy village plan on 6 kinds of sites, with measures and images |
| [Archers on towers](docs/research/archers-on-towers.md) | How a ranged NPC on a tower selects its targets and its firing positions, and the option for Folkhold |
| [Contributing](CONTRIBUTING.md) | Branches, commit titles and versions, pull requests, translations |

## Status

Early development. The [milestones](https://github.com/Nicolas-s-minecraft-mods/Folkhold/milestones) give the roadmap, and the [issues](https://github.com/Nicolas-s-minecraft-mods/Folkhold/issues) give the work in progress. Each merge of `develop` into `main` makes a [release](https://github.com/Nicolas-s-minecraft-mods/Folkhold/releases).

## License

The code is under the [MIT License](LICENSE). The assets (textures, models, animations, structures) are under [CC BY 4.0](docs/ASSETS_LICENSES.md).
