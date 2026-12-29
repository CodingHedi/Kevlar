---
name: setup-project
description: Compare the build of a Java project with the standard, and add the checks that the user wants - formatter, Error Prone, NullAway, ArchUnit, wrapper, CI, .editorconfig and .gitattributes, for Maven or Gradle. Proposes first, and changes only what the user approves. Use when the user asks to set up a new Java project, to add quality checks, a formatter, static analysis or CI, or to bring a project up to standard.
argument-hint: "[path]"
license: Apache-2.0
---

# Set up the checks of a project

This skill compares a project with `${CLAUDE_PLUGIN_ROOT}/standards/java/build.md`, proposes what is missing, and adds what the user approves. It works for a new project and for an old one.

## 1. Read the project

```sh
java "${CLAUDE_PLUGIN_ROOT}/scripts/Project.java"
```

Read the build files, the CI files, `.editorconfig`, `.gitattributes`, `.gitignore`, and the project's `CLAUDE.md` and `CONTRIBUTING.md`. Read `build.md`. Run every check once, and note the result and the time. If the build fails before you change anything, say so, and correct that first with `/kevlar:debug` if the user agrees.

## 2. Propose

Show a table: the topic, what the project has, what you recommend, and what it costs. Cover:

| Topic | Question |
| --- | --- |
| Wrapper | Is it committed, executable, and with a checksum? |
| Java version | Is it set once, with `release`? Does it still get updates? |
| Frameworks | Does the version of Spring Boot still get free updates? Look it up at endoflife.date. |
| Formatter | Is there one? Which style does the existing code follow? |
| Bugs and null | Error Prone and NullAway, or tools that the project already has |
| Packages | ArchUnit, with rules that this project agrees with |
| CI | Does it run every check, for each pull request, with a time limit and read access only? |
| Files | `.editorconfig`, `.gitattributes`, `.gitignore` |

- If the project has a tool for a purpose, keep it. Do not propose a second one.
- Propose only what helps this project. A small one may need only a formatter and CI.
- Say what each choice means for the existing code. For the formatter, count the files that would change. For Error Prone, say how many errors and warnings it finds.
- Say which files stay as they are.

Then ask which points the user wants. Put your recommendation first. Without an answer, change nothing.

## 3. Add what the user approved

Work on a branch, one commit for each tool. Look up the current versions on Maven Central or in the Gradle Plugin Portal. The versions in `config/` were current when the page was written. Copy from `${CLAUDE_PLUGIN_ROOT}/standards/java/config/`, and adapt the names.

After each tool:

1. Run the check, and see it pass.
2. **See it fail:** add a small mistake that the tool must find, such as a badly formatted file, or a `@Nullable` value that is used without a check. Run the check, see the failure, and remove the mistake. A check that never failed may not run at all.

For an existing project:

- **Formatter:** the user chose between one commit that formats everything and file by file. For one commit, add nothing else to it, and write its hash to `.git-blame-ignore-revs`.
- **Error Prone:** correct real bugs in commits of their own, each with a test. If a check does not suit the project, turn it off with a reason. Do not suppress all findings to finish.
- **NullAway:** start with one package.
- **ArchUnit:** run each rule. Keep those that hold. For the others, ask whether to drop the rule or to freeze the current violations.
- **Annotation processors:** if the project uses Lombok, MapStruct or another processor, check that it still runs.

## 4. Finish

Run every check on the last commit, and open a pull request as described in the step "Open the pull request" of `${CLAUDE_PLUGIN_ROOT}/skills/implement/SKILL.md`, or as the project's rules say.

Report what was added, the proof that each check fails for a mistake, the time of the build before and after, the real bugs that the tools found, and what the user decided to leave out.

If the project has no `CLAUDE.md`, propose a short one: the purpose of the project, the command that runs every check, how to start the program, and rules that differ from the standard. Do not copy the standard into it.
