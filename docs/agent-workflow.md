# Agent workflow

This document tells how the Claude sessions of the project work. It adds to [`CONTRIBUTING.md`](../CONTRIBUTING.md).
The rules of `CONTRIBUTING.md` apply to each session.

## Roles

| Role | Who | Work |
|---|---|---|
| Owner | The person who owns the project | Gives the goals and the decisions. Plays the game and gives feedback. |
| Coordinator | The Claude session of the project chat | Sorts the requests and the feedback. Opens one thread for each goal. Keeps the milestones and the plan. Gives short reports to the owner. |
| Thread | A Claude session in one thread of the project | Does the work of one goal: issues, branches, pull requests, merges and reports. |

The coordinator does not change the code. A thread does not start a new goal. When a thread finds work outside its
goal, it opens an issue and tells the coordinator.

## Life of a thread

1. Read the issue of the goal. If there is no issue, open one (see [GitHub records](#github-records)).
2. Show a checklist of the steps in the thread.
3. Divide the work into small pull requests. One pull request closes one issue. For a large goal, use an epic with
   sub-issues, and do the sub-issues in the order of their dependencies.
4. Push the branch soon and often. Open the pull request when the first commit is on the branch. The files of a
   session are lost when the session stops, but the commits on GitHub stay.
5. Follow the events of the pull request (checks, reviews and comments). Do not wait in a loop.
6. Merge when the checks pass (see [Merge](#merge)). Make sure that the issue is closed.
7. Write the report in the thread (see [Reports](#reports)).
8. Resolve the thread when no work stays for the thread or for the owner.

### Two threads at the same time

- Two threads do not change the same files at the same time. The coordinator gives each thread a different area,
  for example `world` generation in one thread and `events` in the other.
- When one thread needs the code of another thread, it sends a message to that thread. It can also use a
  [stack of pull requests](../CONTRIBUTING.md#stacked-pull-requests).
- A thread that gives code to another thread tells that thread when its pull request is merged.

### Notes that must stay

Put each note that another session needs in GitHub: in the issue, in the pull request or in a comment. Do not keep it
only in the files of a session. A file for the owner (a study, an image, a list) goes into the shared folder of the
project.

## GitHub records

### Milestones

| Milestone | Use |
|---|---|
| `J<n> · <name>` | A set of features, for example `J19 · Greedy village generation`. It has a due date. |
| `E<n> · <name>` | A stabilization step, for example `E1 · Beta stable`. Until its due date, add no new feature. Finish the started work, test and fix. A bug that comes from a future feature goes into the milestone of that feature. |
| `Backlog · Later ideas` | Ideas and work with no date. |

The description of each milestone gives its goal and its rule.

### Issues

- The title tells the problem or the feature in plain words. A test that fails at random gets the title
  `Unstable GameTest: <test name> (<symptom>)`.
- The description has the cause or the need, the change, and the acceptance criteria.
- Use the labels of [`CONTRIBUTING.md`](../CONTRIBUTING.md#labels). Add `needs discussion` when the issue waits for
  a decision of the owner.
- Put a size label on each issue that is not an epic:

  | Label | Work |
  |---|---|
  | `size: S` | about 1 hour |
  | `size: M` | about 2 hours |
  | `size: L` | about 4 hours |
  | `size: XL` | about 6 hours or more. Divide the issue if you can. |

- An epic is an issue with the title `Epic: <name>`. Its sub-issues are the parts of the work. Use the REST
  endpoint `POST /repos/{owner}/{repo}/issues/{number}/sub_issues`.
- The workflow **Project** of the repository
  [`organization`](https://github.com/Nicolas-s-minecraft-mods/organization) copies these lines of the description
  into the project of the organization: `Estimate: 4h`, `Start: 2026-12-21`, `Target: 2026-12-23`,
  `Blocked by: #12` and `Blocks: #34`. Write the lines in each planned issue.

## Decisions

- Ask the owner only for a decision that changes the goal, or for a step that you cannot undo.
- Ask one time, with a recommended option. Give the context, the options and the cost of each option.
- Continue with the work that does not need the decision.
- Write the decision in the issue. The issue, not the chat, is the record of the decision.

## Merge

- Merge with "Squash and merge" when the checks **Title and version**, **Build** and **GameTests** pass. The owner
  does not need to approve.
- A pull request that changes a screen, the map, a model or a texture needs screenshots before the merge: one at
  854 × 480 and one at a larger size. The session opens each image and checks that no element overlaps, is cut or
  is outside its panel. The repository
  [`HeadlessPlaytest`](https://github.com/Nicolas-s-minecraft-mods/HeadlessPlaytest) starts a development client
  and takes the screenshots.
- When `develop` is red, its fix has the first priority.

### Tests that fail at random

1. Do not weaken, skip or remove the test.
2. If an open `Unstable GameTest` issue names the test, run the failed job again one time.
3. If no issue names the test, open one. Measure the failure rate with repeated runs. Find the cause.
4. Find out if the cause is in the game or in the test scene. A cause in the game is a bug for the player.

## Releases

- The owner allows each release without a request.
- Make a release only from a green `develop`. Use the procedure of
  [`CONTRIBUTING.md`](../CONTRIBUTING.md#versions-and-releases).
- After the release, check the GitHub Release, the jars, the modpack and the upload to CurseForge.
- If a test fails on the pull request of the release, stop the release and apply
  [Tests that fail at random](#tests-that-fail-at-random).

## Feedback of the owner

When the owner plays the game and gives feedback, the coordinator:

1. Divides the feedback into points.
2. Gives each point an issue, a milestone and a time: now, after a decision, or later.
3. Asks all the questions in one message: the seed, the coordinates (F3+C), screenshots and the steps.
4. Starts the work that has no open question.

A playtest issue (for example #863) holds the list of the checks that the owner must do in the game.

## Reports

- Start with the result: what is merged, what is open, and what waits for the owner.
- Give the numbers of the issues and of the pull requests.
- Tell what changes for the player in plain words.
- Tell what you did not check. Write "not seen in the game" when no screenshot or test shows the behavior.
- Give measurements as numbers, with the conditions of the measurement.

## Limits of the sessions

- Only the GitHub REST API (`gh api`) works. GraphQL, `gh pr` and `gh issue` do not work. Merge with
  `gh api -X PUT repos/{owner}/{repo}/pulls/{number}/merge -f merge_method=squash`.
- A session cannot read or change the fields of the GitHub project. The workflow **Project** sets them from the
  lines of the issues.
- A session cannot read the secrets or change the settings of the repository. The owner does these steps.
- The usage of the account has a limit for each period of 5 hours and for each week. The week starts on Monday at
  09:00, Paris time. Near a limit, push the work, write a note in the issue and stop at a clean step.

## Token use

- Read only the part of a file or of a log that you need. For a failed job, read the annotations and the end of the
  log first.
- Use one `gh api` call with `--jq` to get only the fields that you need.
- Do not run a long test suite again when no file changed since it passed. After a failure, run again only the
  tests that failed.
- Keep the reports short. Do not repeat a report that has no new information.
