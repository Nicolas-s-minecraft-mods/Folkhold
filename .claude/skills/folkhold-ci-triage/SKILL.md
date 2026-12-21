---
name: folkhold-ci-triage
description: Use when a CI check of the Folkhold repository fails. Find the error in the annotations, not in the full log, and run the failed jobs again.
---

# Folkhold CI triage

The workflows Build and Release write the important lines of a failed build as annotations
(`scripts/ci-annotate-errors.sh`): the failed GameTests, the failed JUnit tests, the compile errors and the Gradle
summary. A full log has thousands of lines of startup output. Read the annotations first.

Set this variable before the commands:

```bash
R=repos/Nicolas-s-minecraft-mods/Folkhold
```

## 1. Find the failed checks

```bash
gh api "$R/commits/<sha>/check-runs?per_page=100" \
  --jq '.check_runs[] | select(.conclusion == "failure") | {id, name, url: .details_url}'
```

The GameTests run in the jobs `GameTest shard <n>/4`. The job **GameTests** only collects the results of the shards.
Read the annotations of the failed shards.

## 2. Read the annotations

```bash
gh api "$R/check-runs/<id>/annotations" --jq '.[] | {title, message}'
```

The annotations usually give the cause. Stop here when they do.

## 3. Read the end of the log, if necessary

For a GitHub Actions job, the id of the check run is the id of the job:

```bash
gh api "$R/actions/jobs/<id>/logs" | tail -n 150
gh api "$R/actions/jobs/<id>/logs" | grep -n -m 20 -E 'error:|FAILED|failed at|What went wrong'
```

The log is available only after the job completes. Do not read the full log.

## 4. Test that fails at random

Apply the section "Tests that fail at random" of [`docs/agent-workflow.md`](../../../docs/agent-workflow.md). To find
an open issue for the test:

```bash
gh api -X GET search/issues \
  -f q='repo:Nicolas-s-minecraft-mods/Folkhold is:issue is:open in:title "Unstable GameTest" <test name>' \
  --jq '.items[] | {number, title}'
```

## 5. Run the failed jobs again

Do this only when the rules of step 4 allow it. The run id (`<run-id>`) is the number after `/actions/runs/` in the `url` of
step 1.

```bash
gh api -X POST "$R/actions/runs/<run-id>/rerun-failed-jobs"
```

Then follow the events of the pull request. Do not wait in a loop.
