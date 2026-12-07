# Folkhold modpack

packwiz modpack for Minecraft 1.21.1 and NeoForge 21.1.259.

- `pack.toml`: pack definition (Minecraft and NeoForge versions).
- `index.toml`: list of files with their hashes. packwiz updates it (`packwiz refresh`).
- `mods/*.pw.toml`: one metafile for each mod (download URL, hash, update source).
- `add-base-mods.sh`: adds the base mods of the design document (run one time).

Use packwiz in the dev container. See [Getting started](../docs/getting-started.md#modpack).

## Rules

- Each update goes through a branch, a test start of the game and a test world before the merge.
- Pin the beta and unofficial mods (`packwiz pin <mod>`).
- Cartofold comes from the GitHub Release until it is public on Modrinth (`packwiz url add`). To change its version, remove `mods/cartofold.pw.toml` and add the URL of the new jar again.
- Clean Market, Runesmith, Coupled Carts and SafeHaven come from their GitHub Releases (`packwiz url add`). They are not on Modrinth. To change the version of one of them, remove its metafile and add the URL of the new jar again.
- Confee comes from its GitHub Release (`packwiz url add`), pinned to the version of `confee_version` in `gradle.properties`. It is not on Modrinth. It is client only (`side = "client"`). To change its version, remove `mods/confee.pw.toml`, add the URL of the new jar again, and change `confee_version` and `confee_release`.
- Slumber (`mods/slumbermod.pw.toml`) is pinned: the Folkhold simulation depends on the way it runs the extra ticks of the night. Its Modrinth page says "server only", but the pack installs it on both sides (`side = "both"`): a single player world runs an integrated server, and this server needs the mod. Before a new version, read its code of the extra ticks and its game rule `slumberTickMultiplier` (see `docs/design.md`, section "Base modpack", "Sleep"). The mixin `SlumberSimulatorMixin` of `folkhold_balance` limits these extra ticks. It targets `Simulator.simulateWorld` of Slumber 1.0.0. Before a new version, also check this target.
- The pack pins Forgematica (`mods/forgematica.pw.toml`). On Modrinth, the primary file of Forgematica 0.4.3 is the sources jar (`-sources.jar`). `packwiz modrinth add` and `packwiz update` select the primary file. The metafile has the URL and the sha512 of the mod jar. Before a new version, make sure that the metafile has the mod jar and not the sources jar. MaFgLib (`mods/mafglib.pw.toml`) is the library of Forgematica. The pack also pins it. The two mods are unofficial ports. They are client only (`side = "client"`).
- YUNG's Better Mineshafts (`mods/yungs-better-mineshafts.pw.toml`) requires YUNG's API (`mods/yungs-api.pw.toml`) 1.21.1-NeoForge-5.1.2 or later. The Modrinth dependency has no version. Before a new version of one of them, read the dependency range in `META-INF/neoforge.mods.toml`. The Modrinth page of YUNG's Better Mineshafts says that the client does not need it. The pack installs the two mods on both sides (`side = "both"`): a single player world runs an integrated server.
- The Folkhold mods are not in `mods/`. The export script (`scripts/export-modpack.sh`) adds the built jars to the `.mrpack` file, and to the dev pack of the site (see [Getting started](../docs/getting-started.md#dev-instance-that-updates-itself)).
