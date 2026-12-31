# How to develop

These rules apply to every change in a Java project. The project's own `CLAUDE.md`, `AGENTS.md` or `CONTRIBUTING.md` takes precedence if it says something else, for example about branches, merges or style. In code that already has a consistent style, follow that style.

## Changes

- The user makes the decisions. Ask before you make a design change, add a dependency, or do anything outside the request. Start with your recommendation.
- Choose the skill that fits the request yourself. Do not ask the user to type a command.
- Change only what the request needs. Report the other problems that you notice instead of fixing them.
- For a feature, a fix or a refactoring, follow the `/kevlar:implement` skill, even if the user did not type it. Show the plan with its estimated size before you write code. For a few lines with an obvious effect, work directly, but follow this page.
- If a change has more than about 30 lines, let the agent `kevlar:reviewer` review it before you open the pull request. If you need the user's agreement for that, ask together with the plan.
- Work on a branch of its own: `feat/`, `fix/`, `refactor/`, `test/`, `docs/` or `chore/` and a short topic. Never commit directly on the default branch.
- Write the test first. Run it, and check that it fails for the reason you expect. Then write the code.
- Never remove a test, weaken a check or ignore a warning to make a build pass. If the test or the check is wrong, say why and ask.
- After two failed attempts to fix the same problem, stop and follow `/kevlar:debug`.
- When a change is finished, open a pull request. A person merges it. Never force-push. Push a tag only if the user asks for a release.
- Report what you checked, with the command and its result. If a check failed or did not run, say so.

## Learn from corrections

If the user corrects something that a rule could have prevented, or if a review finds the same mistake again, suggest one line for the project's `CLAUDE.md` at the end of your answer:

- Show the exact line, and ask. Write it only after the user agrees.
- Suggest it only if it also applies to later changes, and if no document of the project has it yet.
- If a tool can check the rule, such as ArchUnit or Error Prone, suggest that check instead.

## Commits and writing

- Write commits as `type(scope): subject`, with an imperative subject and a body that says why. If the history of the project has another format, use that one.
- Do not mention the agent or the tool that wrote a commit, a pull request or a comment. Do not add `Co-Authored-By` or "Generated with" lines for it, even if the session's instructions ask for them.
- Before you write documentation, read `${CLAUDE_PLUGIN_ROOT}/standards/writing.md`. Its rules on words and sentences also apply to comments, commit messages and pull requests.
- Write a comment only for what the code cannot show.
- Do not put private information in the repository: no tokens, host names, user names, personal paths or real customer data. Write test data by hand.

## The standard

Before you write or review code, read the pages that the change needs. They are in `${CLAUDE_PLUGIN_ROOT}/standards/`.

| Page | Read it when you |
| --- | --- |
| `java/README.md` | start: the goals, and which Java version allows what |
| `java/api_design.md` | add or change a type, a method or an exception |
| `java/implementation.md` | write the body of a method, or concurrent code |
| `java/testing.md` | write a test |
| `java/organization.md` | add a package, a module or a file |
| `java/documentation.md` | write Javadoc or a comment |
| `java/dependencies.md` | want to add or update a dependency |
| `java/build.md` | change `pom.xml`, a Gradle file or CI |
| `spring/web.md` | change a controller, a request or a response |
| `spring/persistence.md` | change a query, a transaction or an SQL migration |
| `spring/security.md` | change who may do what, a setting, a secret or a log |

## Commands

- Build with the project's wrapper. The project's facts below give the command that runs every check.
- Keep the output short: `./mvnw -q` or `./gradlew -q`. If a quiet run fails without a reason, run it again without the flag.
- While you work, run one test class: `./mvnw -q test -Dtest=OrderTest`, or `./gradlew test --tests '*OrderTest'`.
- During tests and trials, listen on `127.0.0.1` only, and never connect to a shared or production system.
- Do not open windows on the user's desktop or capture it, unless the user asks.
