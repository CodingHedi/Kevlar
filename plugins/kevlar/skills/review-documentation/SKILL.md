---
name: review-documentation
description: Review documentation of a project for errors and unclear writing, for a pull request, a branch, uncommitted changes or a path. Checks that READMEs, guides, API descriptions and other pages match the code, and that they are easy to understand. With the `fix` argument, also corrects them and keeps the meaning. Use when the user asks to review, proofread or update documentation, to check whether it is still right, or to write it in plainer language. For code comments and Javadoc, use review-standard.
argument-hint: "[fix] [target]"
license: Apache-2.0
---

# Review documentation

This skill checks that documentation is correct and easy to understand. The rules on writing are in the project's own guide if it has one, and otherwise in `${CLAUDE_PLUGIN_ROOT}/standards/writing.md`. Keep the language of the page.

## Arguments

- `fix`: also correct the pages, in several passes. Without it, change nothing.
- `target`: nothing for the current branch with its uncommitted and new files, a pull request number or URL, a branch, a range such as `main..feature`, or a path for all of its pages.

## 1. Collect the pages

```sh
java "${CLAUDE_PLUGIN_ROOT}/scripts/Scope.java" [target]
```

If it cannot run, use git or your search tools. Keep the pages of documentation. Leave out licenses and generated files.

When you review changes, also search all documentation for the commands, settings, endpoints and names that the change touches. A change of the code can make an old page wrong.

## 2. Check that the pages are correct

Compare each statement with the code:

- commands and options: they exist and do what the page says. Run one if it is safe and quick;
- versions, ports, settings, default values and environment variables;
- endpoints: path, method, fields, status codes, access rights;
- paths, links and headings;
- steps: they are complete, in the right order, and work on a new machine;
- two pages that say different things.

If the page and the code disagree, find out which one is right from the tests, the decision records and the commit messages. If you cannot tell, it needs a decision. A design document can describe something that is not built yet. An accepted decision record is history: do not change it to match the code.

## 3. Check the writing

Go through the rules one at a time. Report a sentence only if you can name the rule that it breaks and write a better one. When you review changes, judge only the changed sentences.

## 4. Report

One entry for each finding, grouped by file, with the errors first:

```
docs/setup.md:14  wrong
  The page says that the server listens on port 8080. application.yml sets 8090.
  Fix: "The server listens on port 8090."

docs/setup.md:31  writing.md, "Sentences"
  "Not needed on Linux, nor in a container."
  Fix: "You can skip this step on Linux and in a container."
```

If a problem occurs many times, write one entry with two examples and the number. At the end, list the findings that need a decision, and what you checked and how.

## Fix mode

With `fix`, repeat:

1. Review the current state. Stop if there is nothing to fix.
2. Correct each finding that needs no decision. Leave the sentences that already follow the rules.
3. Compare the new text with the old one, sentence by sentence. Each requirement, condition, exception and number is still there, and "must", "should" and "may" keep their strength. Commands and links still work, also the links from other pages.

Stop after three passes, or if a finding comes back. Do not commit, unless the user asked for it.

Ask instead of fixing if it is not clear which side is right, or if a page should be deleted, split or merged.
