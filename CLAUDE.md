Before anything else, read @plugins/kevlar/standards/develop.md and follow it.

# Kevlar

[README.md](README.md) describes what this repository contains.

## Rules

- Everything in `plugins/` is copied to the machines of the people who install it, so each
  change must work in any Java project, on Windows, Linux and macOS.
- The scripts are single-file Java programs that run with `java <file>` on JDK 17 or later.
  They use only the JDK and git. Two scripts cannot share a file, so a short helper may be
  written twice.
- `standards/develop.md` is printed at the start of every session in a Java project. Claude
  Code cuts the output of a hook at 10,000 characters. `tests/Tests.java` fails if the page
  and the project's facts can exceed 8,000.
- Skills and agents refer to the files of the plugin with `${CLAUDE_PLUGIN_ROOT}`.
- The description of each skill is a part of every session. Keep it short, and say when to use the
  skill, because Claude chooses the skill from it.
- `scripts/Finish.java` reads the transcripts of the session and of its agents, whose format can change
  with a new version of Claude Code. If it cannot read them, it must do nothing.
- Increase `version` in `plugin.json` when you change the plugin. Otherwise, the people who
  installed it from a git host do not get the change.

## Checks

```sh
java tests/Tests.java
claude plugin validate . --strict
claude plugin validate plugins/kevlar --strict
```

The evals in `evals/` call a model, so they use your quota. Run them only after a change to a
skill, and only the cases of that skill, with `--case`. `--scaffold` runs the script that copies
the sample project of a case:

```sh
claude plugin eval . --runs 1 --scaffold --ablation with-without --no-publish --trust-plugin
```
