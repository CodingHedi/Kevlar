---
name: implement
description: Build a change that the user agreed to in a Java project, from the plan to a pull request. Writes the plan as points that can be checked, creates a branch, builds each point test first, has new agents review the result, runs every check, opens the pull request, watches CI and reports the proof for each point. Use when the user asks to implement, build, add, fix or refactor something in a Java or Spring project, or says to go ahead with a plan. Do not use while a plan is still being discussed, for a question, or for a few lines with an obvious effect.
argument-hint: "[plan]"
license: MIT
---

# Implement an agreed change

This skill builds what the user asked for, has it reviewed, and opens a pull request. A person merges it. It stops when the user has a decision to make.

`plan` is the path of a document, or a description of the change. Without it, use the last request or plan that the user agreed to in the conversation.

## 1. Read how the project works

Read the project's `CLAUDE.md`, `AGENTS.md` and `CONTRIBUTING.md`, and `${CLAUDE_PLUGIN_ROOT}/standards/develop.md`. If the project's documents say something else about branches, commits, checks, merges or CI, follow them instead of this skill.

Then read the code that the change touches, its tests, and one similar feature. New code must look like the code around it.

## 2. Write the plan

1. Write a short numbered list. Each point is a behavior that can be checked at the end, such as "`POST /orders` answers 409 if the stock is too low". Name the points that change the database, the API or the settings.
2. Include only what the user agreed to. If you see something else that is worth doing, list it separately and leave it out.
3. Show the list, and start without waiting for an answer. Ask first only if:
   - the request can be understood in two ways that lead to different work;
   - it needs a decision that is expensive to reverse: a new dependency, a change of a public API, a migration that loses data, a new module, or a change of the access rights. Give your recommendation.

## 3. Create the branch

```sh
git status --short
git fetch origin
git switch -c feat/<topic> origin/<default branch>
```

- If there is no remote, start from the local default branch.
- If there are uncommitted changes that are not yours, do not stash, commit or discard them. Create a worktree beside the project, or ask: `git worktree add -b feat/<topic> ../<project>-<topic> origin/<default branch>`.
- If the branch of this plan exists already, continue on it.

Run the project's tests once before the first change, so that you know which failures existed before.

## 4. Build each point

Read the pages of the standard that the point needs. The table in `develop.md` lists them. For each point:

1. Write a test for the behavior. Run it, and check that it fails for the reason that you expect.
2. Write the smallest code that makes it pass.
3. Improve the code while the test passes. Do not change unrelated code.
4. Run the tests of the module, and commit. Say in the body why the change is needed.

If a point has no behavior to test, such as a setting or a rename, say how you checked it.

If you find that a point is wrong, or that it needs a decision from the list in step 2, do not decide yourself. Finish the points that do not depend on it, then ask.

If the same problem remains after two attempts to fix it, stop and follow `${CLAUDE_PLUGIN_ROOT}/skills/debug/SKILL.md`.

When all points are built, try the change in the running program if possible: call the endpoint, or start the application and read its log. Use a local database and `127.0.0.1`. Never connect to a shared or production system. Stop the program afterwards.

## 5. Have the change reviewed

Run every check of the project first, and commit. Then run these reviews, one after the other:

| Review | Run it if |
| --- | --- |
| `${CLAUDE_PLUGIN_ROOT}/skills/review/SKILL.md` | the change has code |
| `${CLAUDE_PLUGIN_ROOT}/skills/review-standard/SKILL.md` | the change has Java code |
| `${CLAUDE_PLUGIN_ROOT}/skills/review-documentation/SKILL.md` | the change edits documentation, or changes something that the documentation describes |

Start a new agent for each review, because an agent that has not written the code finds more mistakes. If the change is about 30 lines or less, or if the session cannot start an agent, do the review yourself.

1. **Start the agent.** Give it the path of the skill, the folder, and the plan as the intent. Tell it to change nothing in the folder and to report its findings, its questions, and what it could not check. Say which choices the user made. Do not give your opinion of the code.
2. **Check each finding** against the code. Fix the valid ones, each bug with a test that fails first. Write down why you reject the others. If a finding needs a decision, ask the user.
3. **Commit, and send the fixes** to the same agent, with the reasons for the rejected findings. It checks the fixes and looks for new problems.
4. **Stop** after a pass without a valid finding, or after three passes. Then report what remains.

A bug that existed before this change goes into the report. Fix it only if the user agrees.

## 6. Check the final state

1. Update the branch with the default branch: `git fetch origin`, then merge `origin/<default branch>`, or rebase if the project does that and the branch is not pushed yet.
2. Run every check on the last commit, with the command from the project's facts. A result from before the last change is not valid.
3. Read the whole diff once more: `git diff origin/<default branch>...HEAD`. Remove debug output, commented code and unrelated changes. Look for secrets.

If a check fails that also fails on the default branch, say so. Do not hide it.

## 7. Open the pull request

```sh
git push -u origin <branch>
gh pr create --title "<type(scope): subject>" --body-file <file>
```

Follow the template of the project if there is one. Otherwise, write:

- what changes for the user or the caller, and why;
- what the reviewer should look at first: a decision, a migration, a risk;
- how it was checked;
- what the person who deploys must do, such as a new setting.

Follow `${CLAUDE_PLUGIN_ROOT}/standards/writing.md`. Do not mention the agent. For GitLab, use `glab mr create`. If no tool is available, push and give the user the text. If there is no remote, or if the project's rules describe another way to deliver, follow them and do not create a repository.

Then watch CI for the commit that you pushed:

```sh
git rev-parse HEAD
gh run list --commit <full hash> --json databaseId,workflowName,status,conclusion
gh run watch <databaseId> --exit-status
```

- Check that the run belongs to this commit. The last run of the branch can belong to an older one.
- Only `success` counts. A cancelled or skipped run proves nothing.
- If it fails because of this change, read the log (`gh run view <databaseId> --log-failed`), fix the cause, push, and watch again. If it has another cause, report it.

Do not merge, do not approve, and do not turn on automatic merging, unless the user or the project's rules say so.

## 8. Report

Start with what the user can do now, and the link of the pull request. Then:

1. A table with one line for each point of the plan: the point, its state, and the proof, such as the name of the test, the command with its result, or the answer of the endpoint. A point without proof is not done.
2. The important problems that the reviews found, and the findings that you rejected, with the reason.
3. What was not checked, and why.
4. The problems that you noticed outside this change.
5. If there is one, the question for the user, last, with your recommendation.
