---
name: review-architecture
description: Evaluate the design of a Java module, package or whole application, after many changes or before a large one. Checks boundaries, dependencies, responsibilities, duplication, the data model, transactions, errors, testability and size, ranks what matters, and proposes a plan. Changes no code. Use when the user asks for an architecture or design review, whether the structure is still right, how to split or restructure something, or where to put a large new feature. For bugs use review, for conventions use review-standard.
argument-hint: "[path] [focus]"
license: Apache-2.0
---

# Review the architecture

This skill checks whether the structure of the code still fits its purpose. Each change can be reasonable, and together they can still leave a poor structure. The result is a ranked report and a plan that the user agrees to. It changes no code.

- `path`: the module or package. If it is missing, take the whole application if it is small. Otherwise, ask.
- `focus`: any other text says what concerns the user most. Start with that.

## 1. Read the purpose

Before you read the code, read what it must do and what is planned: the README, the decision records, the design documents, the open issues if they are available, and the project's `CLAUDE.md`.

Write a few lines: what comes in, what goes out, who uses it, how large the data is, and the next large step. Judge the structure against this description, not against an ideal architecture.

## 2. Make an overview

- The modules and packages, and what each one is for.
- The dependencies between them. `import` lines show them. Note each cycle, and each dependency from the domain to a technology.
- The path of one typical request, from the entry to the database and back.
- The largest classes and methods, and the files that change most often together:

  ```sh
  git log --since="12 months ago" --name-only --format= -- <path> | sort | uniq -c | sort -rn | head -30
  ```

If the session can start an agent and the code is large, let one agent do steps 2 to 4 and return only its report.

## 3. Check each topic

Look for specific places, with file and line. Leave out a topic that does not apply.

1. **Boundaries.** Do dependencies point in one direction? Does a type of one layer appear in another, such as an entity in a response or an HTTP type in the domain? Is more `public` than necessary?
2. **Responsibilities.** Is it clear where a new rule belongs? Look for rules in controllers, in SQL and in the client at the same time, and for a service that does everything.
3. **Duplication.** Is a rule, a conversion or a query written more than once? Compare the copies, because they often differ already.
4. **The data model.** Does it allow states that the domain forbids? Do the tables and the types say the same? Are there flags that turn one type into several?
5. **Transactions and consistency.** Which data must change together, and is that one transaction? What happens if the program stops between two steps?
6. **Failures.** Is each kind of failure handled in one place and in the same way? What happens if another system is slow or away?
7. **State.** Where is state that changes: caches, static fields, sessions, scheduled jobs? Does it still work with two instances?
8. **Performance.** Does the structure limit the work for each request, or does it grow with the data?
9. **Testability.** Can a rule be tested without a server and a database? Which important rule has no test?
10. **The next step.** Take the next planned feature. Which files must change? What must it work around or copy?
11. **Unnecessary parts.** Interfaces with one implementation, layers that only pass calls on, abstractions for a future that did not come, dependencies for one method. A simpler structure is an improvement.

Also note what works well, so that the plan does not change it.

## 4. Confirm each finding

A finding needs a specific consequence: a bug that it caused or allows, work that is repeated, or a change that touches too many files. "This is not clean" is not a finding. Try to disprove each one. If you can show it with a test, a query count or the git history, do so. Do the experiments outside the project's folder.

## 5. Report and discuss

For each finding, starting with the one that is most valuable to fix:

- the problem with file and line, and its consequence;
- the proof;
- the fix, its size (small, medium, large), and its risk;
- when to do it: now, before a named step, when somebody next changes that part, or not at all.

Then write what is fine as it is, and a plan with small steps in a sensible order. After each step, the program works and can be released. Do not propose to write it again from the start, unless you can show that the steps cost more.

Discuss the decisions with the user, one at a time, with your recommendation first. If the user agrees, record the plan where the project keeps such things, for example as a decision record. Each step is then a task of its own for `/kevlar:implement`.
