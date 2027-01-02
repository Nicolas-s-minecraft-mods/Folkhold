# Contributing

## Language

- Write all code, comments, documentation, commit messages, issues and pull requests in English.
- Use the style of ASD-STE100 (Simplified Technical English): short sentences, active voice, one instruction for each sentence, no semicolons.
- Documentation and comments describe the current state of the code and of the project. Do not refer to earlier versions, to the origin of a document or to the reason for a change. Put this information in commit messages and pull requests.
- The mods and the site of the project support English (`en_us`) and French (`fr_fr`). See [Translations](#translations).

## Workflow

1. Open an issue, or select an existing issue.
2. Create a branch from `develop`. Use the format `<type>/<issue>-<short-name>`:
   - `feat/12-faction-codec`
   - `fix/31-region-negative-coords`
   - `docs/1-design-document`
   - Types: `feat`, `fix`, `docs`, `build`, `ci`, `refactor`, `test`, `chore`.
3. Make small commits. Use [Conventional Commits](https://www.conventionalcommits.org/):
   - `feat(world): add faction codec`
   - `fix(core): use floor division for negative region coordinates`
   - Scopes: `core`, `blocks`, `world`, `balance`, `events`, `modpack`, `dev`, `ci`, `docs`.
4. Open a pull request to `develop`, or to the branch below it in a stack (see
   [Stacked pull requests](#stacked-pull-requests)). Write `Closes #<issue>` in the description. The title follows
   Conventional Commits and ends with a bump marker (see [Versions and releases](#versions-and-releases)):
   - `fix(world): close the gates at night [patch]`
5. The CI must pass before the merge. The check **Title and version** refuses a title with no bump marker, and its
   summary gives the version after the merge. The checks **Build** and **GameTests** of the workflow Build compile
   and test the mods (see [Continuous integration](docs/getting-started.md#continuous-integration-and-releases)).
6. Use "Squash and merge": the title of the pull request becomes the title of the commit on `develop`. Remove the
   branch after the merge.

Do not push directly to `develop` or to `main`.

Claude sessions also follow [docs/agent-workflow.md](docs/agent-workflow.md).

### Stacked pull requests

Use a [stack of pull requests](https://docs.github.com/en/pull-requests/reference/stacked-pull-requests) when a
change needs the code of a pull request that is not merged. For an independent change, open a pull request to
`develop`.

- Each pull request of the stack is for one issue, and follows the workflow above.
- The bottom pull request targets `develop`. Each other pull request targets the branch of the pull request below it.
  Create each branch from the branch below it.
- Make the stack on GitHub, from the bottom pull request to the top pull request: on the website, with the GitHub CLI
  extension [`gh stack`](https://github.com/github/gh-stack), or with the REST API
  (`POST /repos/{owner}/{repo}/stacks`). A pull request to a feature branch outside a stack merges into this branch,
  not into `develop`. The check **Title and version** shows a warning for such a pull request.
- The rules and the checks of `develop` apply to each pull request of the stack. The summary of the check
  **Title and version** gives the version after the merge of the stack up to the pull request.
- The branches of a stack have a linear history. Do not merge `develop` into them. When `develop` or a branch of the
  stack changes, rebase the stack ("Rebase stack" on GitHub, or `gh stack rebase`), then push with
  `--force-with-lease`.
- To merge, use "Squash and merge" on a pull request of the stack. This pull request and all the pull requests below
  it go into `develop` in one operation, with one commit for each pull request.

## Labels

- Type: `type: feature`, `type: build`, `type: ci`, `type: docs`, `type: design`, `type: chore`, `bug`.
- Area: `mod: core`, `mod: blocks`, `mod: world`, `mod: balance`, `mod: events`, `modpack`, `i18n`, `dev-env`.
- Status: `needs discussion`.

## Translations

- Do not hard-code text that the player sees. Use `Component.translatable("<key>")`.
- Each mod has `assets/<mod_id>/lang/en_us.json` and `assets/<mod_id>/lang/fr_fr.json`.
- When you add a key, add it to the two files in the same commit.
- `./gradlew checkTranslations` fails when a key is missing in one language. The CI runs this check.
- The site of the project has its texts in `site/lang/en_us.json` and `site/lang/fr_fr.json`. The tests of
  `scripts/pages.py` fail when a key is missing in one language. The CI runs these tests.

## Changelog

The changelog tells the players what changes in each version. The GitHub Release of a version starts with these
changes, in English and in French. The CI and the release use `scripts/changelog.py`.

- Add an entry when the player sees the change: a new feature, a gameplay change or a visible fix.
- An entry compares with the last release, not with `develop`. A feature that is not in a release yet gets one
  entry of the category `new`. A later change or fix of this feature changes this entry, or adds no entry. A
  feature that a later pull request removes before the release gets no entry. The pull request that removes a
  feature before the release also removes the entry of this feature.
- A pull request with the marker `[minor]` adds an entry. If it has no player-facing change, its description tells
  why it has no entry. The check gives a warning, not an error, for a `[minor]` pull request with no new entry.
- Do not add an entry for a change to the CI, the build, the tests, the documentation or the structure of the code. A
  pull request with no player-facing change has no entry.
- An entry is one file in `changelog/`. Give the file the issue number and the short name of the branch:
  `changelog/412-night-gates.json`. Use lowercase letters, digits and hyphens. For two changes, add two files.

```json
{
  "category": "fixed",
  "en_us": "The gates of the village close at night.",
  "fr_fr": "Les portes du village ferment la nuit."
}
```

- `category`: `new` (a new feature), `changed` (a change to a feature) or `fixed` (a fix of a problem that the
  player sees).
- `en_us` and `fr_fr`: one sentence for the player, of 300 characters or less. Write what the player sees in the
  game. Use simple words. Do not use the names of classes, files or settings. Do not refer to the issue or to the
  pull request.
- Do not use `<`, `>`, `@`, backticks or line breaks in the texts. Save the file in UTF-8.
- Do not rename or remove an entry file. To change a text, change the file. The check refuses a rename. The revert
  of a pull request removes its entry files, and the check accepts this removal.
- Do not put the version in the entry. The release gets the version from Git: the squash commit that adds the file
  gives the pull request number, and the first release tag that contains this commit gives the version.
- The check **Title and version** fails on an entry that is not valid or on a renamed entry, and gives the file and
  the field.
- `python3 scripts/changelog.py check` checks the entries. With `--base <rev> --title <title>`, it also gives the
  warning for `[minor]`. `python3 scripts/changelog.py build --json <file>` writes the entries of all the versions
  to a JSON file.

### The "What's new" screen

- The job **Build** of the workflow Build writes `build/changelog.json` before the Gradle build. The jar of core
  contains this file as `assets/folkhold_core/changelog.json`. A local build has no such file, so its jar has no
  changelog and the screen does not open. To test the screen locally, run `mkdir -p build && python3
  scripts/changelog.py build --json build/changelog.json` before the build. The script uses only the committed
  entries.
- The screen opens one time in place of the title screen, when the newest version of the changelog is not the
  version in `config/folkhold_core-whats-new.txt`. The client first writes the newest version to this file. When the
  write fails, the screen does not open. The version of the mod has no effect, so a development build of the same
  release does not open the screen again.
- The button "Config" of Folkhold Core in the list of mods opens the screen again. Core has no config. When core
  gets a config, its config screen gets a button that opens this screen.
- A file that is not valid gives a warning in the log and no screen. The game does not stop.

## Building files of other people

A village building is a structure file and a metadata file (see "Building files" in `docs/design.md`). A building
of another person enters the repository only with a license that allows the distribution and the changes:

- Allowed licenses: `CC0-1.0` and `CC-BY-4.0`. Other licenses are not allowed: CC BY-SA, NC and ND licenses, "all
  rights reserved", and no license.
- The metadata file gives `author`, `source` (the URL of the work) and `license`.
- The table "External work" of `docs/ASSETS_LICENSES.md` has a row with the id of the building, in backticks.
- `world/src/main/resources/buildings-attribution.txt` has one line for the building: the id, then the author, the
  source and the license. This file goes into the root of the jar, outside the data pack.
- A build of another person is inspiration only. Do not copy a build with no license.

`python3 scripts/buildings.py check` checks these rules. `python3 scripts/buildings.py import <zip>` imports an export of
the building workshop, and writes the row and the line of a building of another person (see "Building workshop" in
`docs/getting-started.md`).

A schematic of another person in the schematics pack of the modpack follows the same license rules. See "Schematics
of other authors" in `docs/research/schematics-pack.md`. The CI runs it on each pull request (workflow "Generated
files"). A player can use any building in the folder `config/folkhold/buildings/` of his own game. The mod does not
send these files to other players.

## Code checks

`./gradlew build` runs these checks. The CI runs them on each pull request.

- `javac` lints: all the lints are errors (`-Xlint:all -Werror`), except `this-escape`.
- [Error Prone](https://errorprone.info): the bug patterns of the mods are errors. `ReferenceEquality` is off, because the game compares the registry objects and the entities by identity. To silence one finding, use `@SuppressWarnings("<pattern>")` on the smallest element with a comment that gives the reason.
- [Spotless](https://github.com/diffplug/spotless): import order (one group in ASCII order, static imports first), unused imports, trailing spaces, tabs and the final newline. `./gradlew spotlessApply` fixes the files.
- Line length: a line of Java code has 120 characters or less. The imports have no limit. `./gradlew checkLineLength` gives the lines that are too long.

## Versions and releases

- `develop` gets the pull requests. `main` gets only the merges of `develop`, and each merge makes a release.
- Each commit of `develop` has a bump marker at the end of its title:
  - `[patch]`: a fix or a small change. 1.2.3 becomes 1.2.4.
  - `[minor]`: a new feature. 1.2.3 becomes 1.3.0.
  - `[major]`: a change that breaks the worlds or the compatibility. 1.2.3 becomes 2.0.0.
- The version starts from the last release tag (`vX.Y.Z`). The commits after the tag apply their bump in order, the
  oldest first. Example from 1.2.3: `[patch]`, `[minor]`, `[patch]` give 1.2.4, 1.3.0, 1.3.1. The release gets the
  version of the last commit, and the release notes give the version of each commit.
- A commit with no marker keeps the version. A commit of Dependabot counts as `[patch]`.
- `python3 scripts/version.py version --rev <commit>` gives the version of a commit.
- To make a release, open a pull request from `develop` to `main`, then use "Create a merge commit". The check
  **Release preview** gives the version and the release notes. The workflow **Release** builds and tests the mods
  with the workflow **Build**. Then it tags the commit of `develop`, creates a GitHub Release with the jars and the
  modpack (`.mrpack`) of this build, then publishes the same jars to GitHub Packages. The release notes start with
  the player-facing changes of the version (see [Changelog](#changelog)).
- The workflow **Release** also uploads the jars to CurseForge. When CurseForge refuses some modules, use "Run
  workflow" on the workflow **CurseForge** with the version and the refused modules (see
  [docs/curseforge/README.md](docs/curseforge/README.md#upload-of-some-modules-of-an-existing-release)).
- To test a release build with no publication, use "Run workflow" on the workflow **Build** with the input
  `release`. The run makes the jars, the `.mrpack` file and the Maven files (artifact `folkhold-maven`) with the
  version of the release.
- `release_type` in `gradle.properties` gives the release type: `alpha`, `beta` or `release`. An alpha or a beta is
  a pre-release on GitHub, and CurseForge gets the same release type. The value is `beta`. It stays for each release
  until a pull request to `develop` changes it. The check **Release preview** gives the release type. The downloads
  of the site and the version badge show the newest published release, also when it is a pre-release. The site shows
  the label "Beta" or "Alpha" of a pre-release, a link to its notes and the newest stable release beside it.
- All mods share one version. `mod_version` in `gradle.properties` is the version of a local build.
- The workflow **Build** gives each build a version: the version of the commit with `-dev.<commit>` for `develop`,
  and the version after the merge with `-pr.<number>.<commit>` for a pull request.
