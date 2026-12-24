# Folkhold: rules for Claude sessions

Folkhold is a set of NeoForge mods: `core`, `blocks`, `world`, `balance` and `events`. The main repository is
`Nicolas-s-minecraft-mods/Folkhold`. The work branch is `develop`.

Read these files before you change the repository:

- [`CONTRIBUTING.md`](CONTRIBUTING.md): branches, commits, pull requests, versions, changelog and translations.
- [`docs/agent-workflow.md`](docs/agent-workflow.md): how the project chat, the coordinator and the threads work
  together on GitHub.

## Rules

- One issue, one branch `<type>/<issue>-<short-name>`, one pull request to `develop`. Use "Squash and merge".
- The title of a pull request ends with `[patch]`, `[minor]` or `[major]`.
- Write code, comments, documentation, commits, issues and pull requests in English, in ASD-STE100 style.
- The player sees English and French. Put each text in `en_us.json` and in `fr_fr.json`.
- Comments and documentation describe the current state only. Do not refer to earlier versions or to the origin of
  a text.
- Do not write "Generated with Claude", a session link or a thread link in a commit, an issue, a pull request or a
  comment. A commit ends with `Co-Authored-By: Claude <noreply@anthropic.com>` only.
- Do not weaken, skip or remove a test to make the CI pass.
- Tell what you did not check. A claim about the game needs a test, a measurement or a screenshot.
- Merge a pull request when the checks **Title and version**, **Build** and **GameTests** pass. No other approval
  is necessary.

## Token use

Apply the section [Token use](docs/agent-workflow.md#token-use) of the guide. The most important rules:

- For a failed check, read its annotations, not its full log. Use the skill `folkhold-ci-triage`.
- Add `--jq` to each `gh api` call to get only the fields that you need.
- Read `docs/design.md` and the other large files by sections, not from start to end.
- Follow the events of a pull request in place of timed checks.
