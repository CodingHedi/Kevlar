---
name: implement
description: Use this skill when the user asks to implement, build, add, fix or refactor something in a Java or Spring project or a libGDX game, or says to go ahead with a plan. Writes the plan as points that can be checked, creates a branch, builds each point test first, has the reviewer agent check the result, runs every check, opens the pull request, watches CI and reports the proof for each point. Do not use while a plan is still being discussed, for a question, or for a few lines with an obvious effect.
argument-hint: "[plan]"
license: Apache-2.0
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
3. Show the list, and start without waiting for an answer. Ask first only if step 3 says so, or if:
   - the request can be understood in two ways that lead to different work;
   - it needs a decision that is expensive to reverse: a new dependency, a change of a public API, a migration that loses data, a new module, or a change of the access rights. Give your recommendation.

## 3. Judge the size, and decide who builds it

Use the plan and the code that you have read. Look for the parts of the change, such as a back end and a front end, the rules and the drawing of a game, or two modules with different tasks. Then answer four questions for each part:

1. **Own files:** can it be built without changing a file of another part? Shared files do not count if you can change them before the parts start.
2. **Clear contract:** can you write down now what it exchanges with the other parts, such as an API or an interface?
3. **Own tests:** can it be tested without the other parts?
4. **Enough work:** do you estimate about 1,500 changed lines or more, with its tests? Each agent first reads the rules and the code again. In trials with parts of about 900 to 1,600 lines, two agents needed almost the same time as one session, and 20 to 28% more quota. Larger parts were not measured, so do not tell the user that agents will be faster.

Use the first row that applies:

| Result | Who builds it |
| --- | --- |
| Two or three parts, and the answer is yes to all four questions for each of them | one agent for each part, as [split.md](split.md) describes, if the user agrees |
| More than about 2,000 lines | you, in several pull requests. Propose them and their order, and ask before you start |
| Everything else | you, point by point |

- The controller, the service and the repository of one feature are one part, and so are the steps of a refactoring. They change together.
- If the user asks for agents, use them also for smaller parts, and say what to expect. If the parts would change the same files, say so first. If the user wants no agents, use none.

Before you create the branch, show the user the plan and the result:

```
Size: about 3,900 lines. Back end 2,100, front end 1,800.
Both have their own files, a clear contract (the API) and their own tests.
I recommend two agents that build them at the same time. They use more of
your quota, about a quarter more in a smaller trial. Without them, I build
two pull requests, one after the other. May I start the agents?
```

The agents that build parts use more of the user's quota, so the user decides about them:

- If the user already agreed to agents, in this conversation or in a `CLAUDE.md`, start without a question.
- Otherwise, ask once whether you may start them, and wait. If the answer is no, use the next row of the table that applies.

The reviewer of step 6 is an agent too, and some sessions may start an agent only if the user agreed. A line in a `CLAUDE.md` counts as an agreement. If your session needs one, the user has not decided yet, and the change has more than about 30 lines, ask in the same message as the plan:

```
May I start the reviewer when the change is ready? It has not written the
code, so it can find mistakes that I miss. If you always want it, I add
this line to the CLAUDE.md of the project:
- You may always start the agent `kevlar:reviewer` without asking.
```

Do not wait for this answer, and build in the meantime. If you also ask for agents that build parts, ask for all of them in one question, and wait.

If you build the change yourself in one pull request, start without waiting for an answer. If you find out later that the estimate was wrong, say so and decide again.

For several pull requests, do the steps from "Create the branch" to "Report" for one of them at a time. Each one must be useful or at least harmless alone, and pass every check. If the next one needs code that is not merged yet, stop after the report, and say that it follows after the merge.

## 4. Create the branch

```sh
git status --short
git fetch origin
git switch -c feat/<topic> origin/<default branch>
```

- If there is no remote, start from the local default branch.
- If there are uncommitted changes that are not yours, do not stash, commit or discard them. Create a worktree beside the project, or ask: `git worktree add -b feat/<topic> ../<project>-<topic> origin/<default branch>`.
- If the branch of this plan exists already, continue on it.

Run the project's tests once before the first change, so that you know which failures existed before.

## 5. Build each point

If you split the change, follow [split.md](split.md) instead, and use this step for what you build yourself.

Read the pages of the standard that the point needs. The table in `develop.md` lists them. For each point:

1. Write a test for the behavior. Run it, and check that it fails for the reason that you expect.
2. Write the smallest code that makes it pass.
3. Improve the code while the test passes. Do not change unrelated code.
4. Run the tests of the module, and commit. Say in the body why the change is needed.

If a point has no behavior to test, such as a setting or a rename, say how you checked it.

If you find that a point is wrong, or that it needs a decision from the list in step 2, do not decide yourself. Finish the points that do not depend on it, then ask.

If the same problem remains after two attempts to fix it, stop and follow `${CLAUDE_PLUGIN_ROOT}/skills/debug/SKILL.md`.

When all points are built, try the change in the running program if possible: call the endpoint, or start the application and read its log. Use a local database and `127.0.0.1`. Never connect to a shared or production system. Stop the program afterwards.

## 6. Have the change reviewed

Run every check of the project first, and commit. Then start the agent `kevlar:reviewer`. It has not written the code, so it sees it without your assumptions. It chooses the checklists for the change itself.

Do the review yourself only in these cases, with the checklists that `${CLAUDE_PLUGIN_ROOT}/agents/reviewer.md` lists:

| Case | What the report says about it |
| --- | --- |
| The change has about 30 lines or less | nothing |
| The session cannot start an agent, or the user does not want the reviewer | nobody else has reviewed the change |
| The session needs the user's agreement, and the user has not answered yet | nobody else has reviewed the change. The report ends with the question whether you may start the reviewer now |

If the user agrees after the report, start the agent then. Fix what it finds on the same branch, or on a new one if the pull request is already merged.

With the agent, the review has these steps:

1. **Start the agent.** Give it the folder, the range of commits, and the plan as the intent. Say which choices the user made. Do not give your opinion of the code.
2. **Check each finding** against the code. Fix the valid ones, each bug with a test that fails first. Write down why you reject the others. If a finding needs a decision, ask the user.
3. **Commit, and send the fixes** to the same agent, with the reasons for the rejected findings. It checks the fixes and looks for new problems.
4. **Stop** after a pass without a valid finding, or after three passes. Then report what remains.

A bug that existed before this change goes into the report. Fix it only if the user agrees.

## 7. Check the final state

1. Update the branch with the default branch: `git fetch origin`, then merge `origin/<default branch>`, or rebase if the project does that and the branch is not pushed yet.
2. Run every check on the last commit, with the command from the project's facts. A result from before the last change is not valid.
3. Read the whole diff once more: `git diff origin/<default branch>...HEAD`. Remove debug output, commented code and unrelated changes. Look for secrets.

If a check fails that also fails on the default branch, say so. Do not hide it.

## 8. Open the pull request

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

## 9. Report

Start with what the user can do now, and the link of the pull request. Then:

1. A table with one line for each point of the plan: the point, its state, and the proof, such as the name of the test, the command with its result, or the answer of the endpoint. A point without proof is not done.
2. The important problems that the reviews found, and the findings that you rejected, with the reason.
3. What was not checked, and why. Say so if nobody else has reviewed the change, unless it has about 30 lines or less.
4. The problems that you noticed outside this change.
5. If a review found the same mistake several times, one line for the project's `CLAUDE.md` that could prevent it. Do not write it without the user's agreement.
6. If there is one, the question for the user, last, with your recommendation. If the user has not answered whether you may start the reviewer, ask it again here.
