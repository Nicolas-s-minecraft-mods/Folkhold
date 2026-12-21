---
name: folkhold-pr
description: Use to open an issue, a branch, commits, a pull request and a squash merge in the Folkhold repository with short command output.
---

# Folkhold pull request cycle

This skill gives the commands of the workflow of [`CONTRIBUTING.md`](../../../CONTRIBUTING.md) with short output.
The rules of `CONTRIBUTING.md` and of [`docs/agent-workflow.md`](../../../docs/agent-workflow.md) apply. Read only
the sections of these files that you need.

Set this variable before the commands:

```bash
R=repos/Nicolas-s-minecraft-mods/Folkhold
```

## 1. Issue

Write the description in a file, then create the issue:

```bash
gh api "$R/issues" -f title="<title>" -F body=@/tmp/issue.md \
  -f 'labels[]=type: feature' -f 'labels[]=size: M' --jq '{number, html_url}'
```

## 2. Branch

```bash
git fetch -q --depth=50 origin develop
git checkout -q -b <type>/<issue>-<short-name> origin/develop
```

## 3. Commits

- Use Conventional Commits, for example `fix(world): close the gates at night`.
- End the message with `Co-Authored-By: Claude <noreply@anthropic.com>` only.
- Before the commit, run only the checks that the change needs:
  - Java code: `./gradlew build` (the hook keeps the end of the output).
  - One test class: `./gradlew :<module>:test --tests '<class>'`.
  - Translations: `./gradlew checkTranslations`.
  - Changelog entries: `python3 scripts/changelog.py check`.
  - Building files: `python3 scripts/buildings.py check`.

```bash
git add <files>
git commit -q -F /tmp/commit.txt
git -c push.negotiate=true push -q -u origin <branch>
```

## 4. Pull request

- Use the template `.github/pull_request_template.md`. Write `Closes #<issue>`.
- The title follows Conventional Commits and ends with `[patch]`, `[minor]` or `[major]`.

```bash
gh api "$R/pulls" -f title="<title> [patch]" -f head=<branch> -f base=develop \
  -F body=@/tmp/pr.md --jq '{number, html_url}'
```

## 5. Checks

Follow the events of the pull request. When you must read the state of the checks, get only the names and the
results:

```bash
sha=$(gh api "$R/pulls/<number>" --jq .head.sha)
gh api "$R/commits/$sha/check-runs?per_page=100" \
  --jq '.check_runs[] | select(.conclusion != "success" and .conclusion != "skipped") | {id, name, status, conclusion}'
```

An empty result after all the checks complete means that all the checks pass. For a failed check, use the skill
`folkhold-ci-triage`.

## 6. Merge

Merge when **Title and version**, **Build** and **GameTests** pass:

```bash
gh api -X PUT "$R/pulls/<number>/merge" -f merge_method=squash --jq '{merged, sha}'
gh api -X DELETE "$R/git/refs/heads/<branch>"
gh api "$R/issues/<issue>" --jq '{state}'
```

If the issue is still open after the merge, close it:
`gh api -X PATCH "$R/issues/<issue>" -f state=closed --jq .state`.
