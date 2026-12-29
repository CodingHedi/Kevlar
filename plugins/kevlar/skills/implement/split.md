# Build a large change with several agents

Follow this page instead of [Build each point](SKILL.md#5-build-each-point) if the change is split between agents. Each part gets an agent `kevlar:builder`, which works in a git worktree of its own. You write the contract, merge the parts and check the result.

## 1. Write the contract

The contract is everything that one part must know about another one. Write it as files in the repository, on the branch of the change:

| Parts | Contract |
| --- | --- |
| Back end and front end | the paths, the fields, the status codes and the errors, in the project's OpenAPI file if it has one. Also a sample of each request and response as a JSON file, which the tests of both parts read |
| Rules and drawing of a game | the types that the drawing reads, and the commands that the rules accept |
| Two modules or packages | the interface and the types between them, with Javadoc |

1. Say what happens at the limits: an empty list, a missing value, an invalid value, the order of a list, the format of a date or an amount.
2. In the same step, change each file that more than one part needs, such as `pom.xml`, `package.json`, a file with messages, or the file that registers the routes. Add the SQL migration if several parts read the new tables.
3. Run every check, and commit. The parts start from this commit.
4. Show the contract to the user, and continue. Wait for an answer only if it contains a decision from the list in [Write the plan](SKILL.md#2-write-the-plan).

## 2. Start the builders

Start all builders in one message, so that they work at the same time. Use at most three. A builder does not see this conversation. Give each one:

- the full hash of the commit with the contract, and the name of its branch: `<branch of the change>-<part>`;
- its points, word for word from the plan, and the decisions of the user that concern them;
- the files or folders of its part, and the files of the contract;
- what the other builders build, in one sentence for each.

Then wait for the reports. Do not build a part yourself in the meantime, and do not change the files of a part.

## 3. Merge the parts

For each report:

1. **Check it against git.** `git log --oneline <commit>..<branch>` shows the commits, and `git diff --stat <commit>..<branch>` shows the files. A file outside the part needs a reason.
2. **Solve what stopped the builder.** If the contract must change, change and commit it yourself. Then send the hash and the reason to each builder that it concerns, and let it merge the commit. If a decision is open, ask the user, and send the answer to the same builder. Do not start a new builder for the part, because the branch is still in use by the first one. If a builder fails twice, build the rest of its part yourself.
3. **Merge the branch** into the branch of the change: `git merge --no-ff <branch>`. If the project wants a linear history, run `git -C <worktree> rebase <branch of the change>` and then `git merge --ff-only <branch>`. The parts have different files, so a conflict means that a builder left its part. Read both sides before you solve it.

When all branches are merged, remove the worktrees. They are inside the project, so some tools would also check the files in them. Do not remove one earlier, because its builder may have to merge a change of the contract. `git worktree list` shows the paths and the branches:

```sh
git worktree remove <worktree>
git branch -d <branch>
```

- If a worktree is locked, run `git worktree unlock <worktree>` first.
- If git cannot delete all files, for example because a path is too long on Windows, check that the branch is merged, and delete the folder.
- If git refuses for another reason, look at what is not merged or not committed. Do not use `--force` or `-D`.
- Claude Code created each worktree on a branch `worktree-agent-<id>`. Delete these branches too. If git says that one is not fully merged, run `git log origin/<default branch>..worktree-agent-<id>`. If that prints nothing, the branch has no work of its own, and you can delete it with `-D`.

While the worktrees exist, git shows `.claude/worktrees/` as a new folder if the project does not ignore it. Add files to a commit by their names, not with `git add -A`.

## 4. Check the parts together

Each builder tested its part with a replacement for the others. So nothing has tested the parts together yet:

1. Run every check of the project.
2. Write a test that uses both sides, if the project has a place for it. For a back end and a front end, the test of the controller compares its real response with the sample that the front end uses.
3. Start the program, and try each point of the plan from the outside, as the end of [Build each point](SKILL.md#5-build-each-point) describes. Load a web page in a headless browser, with the real back end. The tests of the builders replace the calls between the parts, so they do not notice if the real call fails.
4. Look for code that two builders wrote twice, and for two names of the same thing.

Fix the problems yourself. Then continue with [Have the change reviewed](SKILL.md#6-have-the-change-reviewed). The reviewer gets the whole change, not one part.
