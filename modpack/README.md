# Folkhold modpack

packwiz modpack for Minecraft 26.1.2 and NeoForge 26.1.2.130.

- `pack.toml`: pack definition (Minecraft and NeoForge versions).
- `index.toml`: list of files with their hashes. packwiz updates it (`packwiz refresh`).
- `mods/*.pw.toml`: one metafile for each mod (download URL, hash, update source).
- `schematics/Folkhold/`: the Litematica schematics pack. `tools/schematics/generate.py` writes it. The launcher installs it into the folder `schematics/Folkhold/` of the instance, and the Litematica menu (Alt+M, "Load Schematics") shows it. See [the design](../docs/research/schematics-pack.md).
- `add-base-mods.sh`: adds the base mods of the design document (run one time).

Use packwiz in the dev container. See [Getting started](../docs/getting-started.md#modpack).

## Rules

- After a change to the files of the pack, run `packwiz refresh`. The workflow "Generated files" fails when `index.toml` does not match the files.

- Each update goes through a branch, a test start of the game and a test world before the merge.
- Pin the beta and unofficial mods (`packwiz pin <mod>`).
- Cartofold comes from the GitHub Release until it is public on Modrinth (`packwiz url add`). To change its version, remove `mods/cartofold.pw.toml` and add the URL of the new jar again.
- Immersive Weathering comes from the GitHub Release of `Nicolas-s-minecraft-mods/Immersive-Weathering-Port-1.21.1` (`packwiz url add`). It requires Moonlight Lib (`mods/moonlight.pw.toml`, from Modrinth). To change the version of Immersive Weathering, remove `mods/immersive-weathering.pw.toml` and add the URL of the new jar again. Before a new version of one of the two mods, read the Moonlight Lib range in `META-INF/neoforge.mods.toml` of Immersive Weathering.
- Clean Market, Nightwork, Runesmith, Coupled Carts and SafeHaven come from their GitHub Releases (`packwiz url add`). They are not on Modrinth. To change the version of one of them, remove its metafile and add the URL of the new jar again.
- Confee comes from its GitHub Release (`packwiz url add`), pinned to the version of `confee_version` in `gradle.properties`. It is not on Modrinth. It is client only (`side = "client"`). To change its version, remove `mods/confee.pw.toml`, add the URL of the new jar again, and change `confee_version` and `confee_release`.
- The pack pins Forgematica (`mods/forgematica.pw.toml`). On Modrinth, the primary file of some versions of Forgematica is the sources jar (`-sources.jar`). `packwiz modrinth add` and `packwiz update` select the primary file. The metafile has the URL and the sha512 of the mod jar. Before a new version, make sure that the metafile has the mod jar and not the sources jar. MaFgLib (`mods/mafglib.pw.toml`) is the library of Forgematica. The pack also pins it. MaFgLib requires FoxifiedClassTweaker (`mods/foxifiedclasstweaker.pw.toml`). The two mods are unofficial ports. They are client only (`side = "client"`).
- Schematic Browser (`mods/schematicbrowser.pw.toml`) comes from the GitHub Release of `Nicolas-s-minecraft-mods/SchematicBrowser` (`packwiz url add`). It is client only (`side = "client"`). It calls the API of Forgematica by reflection. Before a new version of Forgematica, make sure that the button "Load in Forgematica" makes a placement. To change the version of Schematic Browser, remove its metafile and add the URL of the new jar again.
- The pack pins Serene Seasons (`mods/serene-seasons.pw.toml`) at 26.1.2.0.4. In the versions 26.1.2.0.6 to 26.1.2.0.8, `Biome.hasPrecipitation` calls itself with no end on the client (`StackOverflowError`). Before a new version, enter a world with a client.
- The structure mods of YUNG (`mods/yungs-*.pw.toml`) require YUNG's API (`mods/yungs-api.pw.toml`) 26.1.2-NeoForge-6.1.3 or later. The Modrinth dependency has no version. Before a new version of one of them, read the dependency range in `META-INF/neoforge.mods.toml`. The pack installs these mods on both sides (`side = "both"`): a single player world runs an integrated server.
- A new version of YUNG's Bridges, Better Desert Temples or Better Witch Huts can change the names of its features or of its structure sets. The world mod uses these names (see "Structures of YUNG" in [the design document](../docs/design.md)).
- The Folkhold mods are not in `mods/`. The export script (`scripts/export-modpack.sh`) adds the built jars to the `.mrpack` file, and to the dev pack of the site (see [Getting started](../docs/getting-started.md#dev-instance-that-updates-itself)).
