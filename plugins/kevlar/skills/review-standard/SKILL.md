---
name: review-standard
description: Review Java and Spring code against the coding standard, for a pull request, a branch, uncommitted changes or a path. Covers design, naming, null, exceptions, organization, tests, Javadoc and build files, and cites the rule for each finding. With the `fix` argument, also corrects the code. Use when the user asks for a review of code quality, conventions, style or readability, or to make code follow the standard. For bugs and security holes, use review.
argument-hint: "[fix] [target]"
license: Apache-2.0
---

# Review code against the standard

This skill checks that Java code follows the standard. It does not check whether the code works: `/kevlar:review` does.

## Arguments

- `fix`: also correct the code, in several passes. Without it, change nothing.
- `target`: nothing for the current branch with its uncommitted and new files, a pull request number or URL, a branch, a range such as `main..feature`, or a path for all of its code.

## 1. Find the rules that apply

In this order of precedence:

1. The project's `CLAUDE.md`, `AGENTS.md`, `CONTRIBUTING.md`, its decision records, and the settings of its check tools and of its `.editorconfig`.
2. A style that the existing code follows consistently, even if no document names it.
3. The pages in `${CLAUDE_PLUGIN_ROOT}/standards/java/`, and in `${CLAUDE_PLUGIN_ROOT}/standards/spring/` if the module uses Spring.

Read `java/README.md` first. It says when the API rules are binding and which feature needs which Java version. Then read the pages for the kinds of files in the target. Leave out `dependencies.md` and `security.md`, because `/kevlar:review` checks them.

Do not report a rule of the standard that the project's own rules or its consistent style replace.

## 2. Collect the code

```sh
java "${CLAUDE_PLUGIN_ROOT}/scripts/Scope.java" [target]
```

If it cannot run, collect the files with git or with your search tools. Keep the `.java` files, the build files and the settings. Leave out generated code.

When you review changes, judge only the changed lines and the methods and types that contain them. When you review a path, judge all of its code.

## 3. Run the tools

Run the project's own checks, such as `./mvnw verify` or `./gradlew check`, unless they already passed on this code. Keep the messages about changed lines. Do not report by hand what a tool of the project reports or allows, for example the format.

If the project has no check tools, say so in one line, and mention `/kevlar:setup-project`.

## 4. Check the other rules

Go through the rules one at a time. Each `###` heading is one rule. Compare the code with each of them.

- Report a deviation only if following the rule makes this code better to read, to change or to use. Name that advantage.
- Accept a deviation that a comment explains, if the reason is valid.
- In application code, the rules of `api_design.md` are recommendations. Mark them so.
- Do not ask for a feature that the module's Java version does not have.
- If the same problem occurs many times, write one entry with two examples and the number.

## 5. Report

One entry for each finding, grouped by file:

```
order/OrderService.java:42  java/api_design.md, "Avoid boolean parameters"
  export(order, true, false) does not say what the two values mean.
  Fix: an enum ExportFormat, and a second method for the archive.
```

Put the findings that matter most for the next person who changes the code first. At the end, list the findings that need a decision, and say which tools ran, with their results. If there is nothing to report, say so.

## Fix mode

With `fix`, repeat:

1. Review the current state (steps 3 and 4). Stop if there is nothing to fix.
2. Correct each finding that needs no decision, with the smallest change that applies the rule. The behavior stays the same.
3. Run the formatter of the project, then the tests of the changed modules.

Stop after three passes, or if a finding comes back. Do not commit, unless the user asked for it.

Ask instead of fixing if the correction changes a public API, the JSON, the database or a setting, if the rule seems to be broken on purpose, or if two rules disagree. Give your recommendation.
