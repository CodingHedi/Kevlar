# Kevlar

Kevlar gives [Claude Code](https://code.claude.com/docs) the working rules of a professional Java
team: a coding standard, tests before code, a review before each pull request, and a check before
each git commit.

It is one plugin for Java 17 or later, with Maven or Gradle. It recognizes
[Spring Boot](https://spring.io/projects/spring-boot) and [libGDX](https://libgdx.com) in a project,
and then applies the rules for them too.

You do not need to learn commands. Say what you want, and Claude chooses how to work:

| You write | What Claude does |
| --- | --- |
| "Add an endpoint to cancel an order that is not shipped yet." | plans the change, writes tests first, has it reviewed, and opens a pull request |
| "Is this code safe to release?" | looks for bugs and security holes |
| "GET /orders is very slow for customers with many orders." | measures, proves the cause, and then fixes it |
| "Our build never checks formatting or nulls." | proposes check tools, and adds those that you approve |
| "I want to make a small platformer game in Java." | asks for the platforms, and creates a libGDX project with tests |
| "The game stutters after a few minutes." | measures the game, and changes one thing at a time |
| "I drew a new hero in hero.aseprite, use it for the player." | exports the sprite, packs it, and loads it in the game |

## Install

You need:

- Claude Code
- git
- a JDK 17 or later, with `java` on the `PATH`. Your projects can use another version.
- the [GitHub CLI](https://cli.github.com) (`gh`), if Claude opens your pull requests on GitHub

Run these commands in a terminal:

```sh
claude plugin marketplace add CodingHedi/Kevlar
claude plugin install kevlar@kevlar
```

If git cannot access the repository, sign in to GitHub first, for example with `gh auth login`.

Then start a new session in a Java project. To check the installation, ask Claude: "Which build
tool and Java version does this project use?" It can answer without opening a file.

Claude reads the pages of Kevlar while it works. A hook allows it to read them without asking you. It
allows nothing else.

## Why use it

- **You make the decisions.** Claude asks before it adds a dependency, changes a public API, or
  does something outside your request. It opens the pull request, and you merge it.
- **Claude shows proof.** Each point of a plan ends with a test, a command and its result, or an
  answer of the program. What was not checked is in the report.
- **Your project's rules come first.** If the `CLAUDE.md`, `AGENTS.md` or `CONTRIBUTING.md` of a
  project says something else, Claude follows that document.
- **Your projects stay as they are.** Kevlar adds no file to a project, unless you ask for a new
  game or for check tools, or agree to a rule that Claude suggests.

## A change, step by step

> Customers must be able to cancel an order that is not shipped yet.

1. **Claude asks** about what is not clear, such as who may cancel an order.
2. **Claude writes a plan** of points that can be checked, such as "`POST /orders/{id}/cancel` answers
   409 if the order is shipped". It estimates the size of each part, and says how it builds the change.
3. **Claude builds it** on a branch of its own. For each point, it writes a test, sees it fail, and
   writes the code. It can [split a large change between agents](#a-large-change-is-split-between-agents).
4. **A second agent reviews it.** This reviewer has not written the code and cannot edit files. It
   chooses the checklists that fit the change: bugs and security, the standard, games, documentation.
5. **Claude opens the pull request** and waits for the result of CI for this exact commit.
6. **You get a report** with the proof for each point. You review the pull request and merge it.

For a change of a few lines, Claude skips the plan and the second agent.

### A large change is split between agents

Most changes are built by one session. Claude recommends splitting a change only if each part has its own
files, can be tested alone, and needs about 1,500 lines or more. Good examples are a back end and a front
end, or the rules and the drawing of a game.

| The change | How Claude builds it |
| --- | --- |
| has two or three such parts | with one agent for each part, at the same time, if you agree |
| has more than about 2,000 lines, but no such parts | in several pull requests. Claude proposes them, and you decide |
| is anything else | in one session, point by point |

In a trial, smaller parts saved almost no time. The same feature with a back end and a front end was built
once by one session and twice by two agents, with 2,000 to 2,700 lines including tests. One session needed
13 minutes. Two agents needed 12 to 13 minutes and 20 to 28% more quota, and the result was not better.
Larger parts were not measured yet.

Before the agents start, Claude writes down what the parts exchange, such as the paths and the fields of an
API, and shows it to you. Each agent then works in a git worktree of its own. It writes the tests first and
follows the rules of Kevlar. At the end, Claude merges the parts and tests them together, and the reviewer
gets the whole change.

Agents use more of your quota, so Claude asks before it starts them. If you always want them for such a
change, write this into the `CLAUDE.md` of the project, or into `~/.claude/CLAUDE.md` for all projects:

```markdown
- If Kevlar recommends splitting a large change between builder agents, start them without asking.
```

Some sessions of Claude Code also start the reviewer only if you agreed. Claude then asks together with the
plan, and builds in the meantime. If you do not answer, it reviews the change itself, says so in the report,
and asks again there. This line in the same file answers the question for all later changes:

```markdown
- You may always start the agent `kevlar:reviewer` without asking.
```

You can also say "build this with one agent for the back end and one for the front end", or "build this
without other agents".

## How Claude repeats its work until it is good

| Repetition | When it stops |
| --- | --- |
| **Test.** If Claude finishes and no test ran after its last change of Java code, a hook sends it back to run the tests and to fix what fails. The same applies to each agent that Claude starts. While an agent works in the background, the hook waits for its report. | after the tests ran, or after two times |
| **Review.** Claude fixes the findings of the reviewer, and the reviewer checks the fixes. | after a review without a valid finding, or after three |
| **Search for a cause.** If a fix did not help, Claude states another cause and tests it. | after two failed fixes. Then it questions its assumptions, or asks you. |
| **Learn.** If you correct Claude, or if a review finds the same mistake again, Claude suggests one line for the `CLAUDE.md` of the project. | when you say yes or no. Claude adds the line only if you agree. |

A line in `CLAUDE.md` applies to all later sessions. If you commit it, it also applies to the sessions of
your colleagues. This is how Kevlar adapts to a project.

## What happens automatically

### Claude gets the rules and the project's facts

When a session starts in a folder with a Maven or Gradle build, Claude receives
[develop.md](plugins/kevlar/standards/develop.md), a page with the rules for each change, and the
facts of the project:

```
- The root: Gradle, Java 17, libGDX 1.14.2
  - Every check: `./gradlew check`, or `.\gradlew.bat check` in PowerShell
  - Modules: core, lwjgl3, teavm
  - Check tools in the build: Spotless, Error Prone
  - This is a libGDX game. Before you change or review its code, also read ...
```

In a git repository, Kevlar looks for builds in the root folder and up to two levels below it. If it
finds none, it adds no rules to the session. Claude reads the other pages of the standard only when a
change needs them.

### A guard checks commits, pushes and pull requests

Before Claude runs `git commit`, `git push` or `gh pr`, the guard reads the command:

| Situation | What the guard does |
| --- | --- |
| A commit on the default branch, such as `main` | asks you |
| A force push | asks you |
| A commit that seems to contain a secret, such as a private key, an access token or a password in a settings file | asks you, and names the file |
| A commit of a local file, such as `.env`, `application-local.yml` or a keystore | asks you |
| A commit message or a pull request that names an agent as its author | refuses, so that Claude removes the line |

A merge into the default branch and the first commit of a repository need no confirmation. The
guard checks the commands of Claude, not those that you type in your own terminal.

If you always work on the default branch of a repository, turn off this question for it:

```sh
git config kevlar.commitOnDefault true
```

## Start a skill by its name

A skill is a set of instructions for one kind of task. Claude chooses the skill, but you can also
type its name, for example to say exactly what to review.

| Skill | What it does |
| --- | --- |
| `/kevlar:implement [plan]` | Builds an agreed feature, fix or refactoring, from the plan to the pull request. |
| `/kevlar:debug [problem]` | Finds the cause of an error, a failing test, a broken build or a slow program, and then fixes it. |
| `/kevlar:review [fix] [target]` | Looks for bugs and security holes: logic, exceptions, concurrency, transactions, SQL migrations, access rights, secrets, dependencies. |
| `/kevlar:review-standard [fix] [target]` | Compares the code with the standard, and names the rule for each finding. |
| `/kevlar:review-architecture [path]` | Checks the design of a module or an application, and proposes a plan in small steps. It changes no code. |
| `/kevlar:review-documentation [fix] [target]` | Checks that the documentation matches the code and is easy to understand. |
| `/kevlar:setup-project` | Compares the build of a project with the standard, and adds the checks that you approve. |
| `/kevlar:new-game` | Creates a libGDX game for desktop, Android and the web that builds and has tests from the start. |
| `/kevlar:review-game [fix] [target]` | Looks for mistakes that only games have: textures that are never disposed, objects that are created in each frame, movement that depends on the frame rate, progress that Android loses. |
| `/kevlar:optimize-game` | Finds out why a game is slow. It measures, changes one thing, and measures again. |
| `/kevlar:game-assets` | Adds sprites, animations, maps, fonts and sounds. It exports Aseprite files and packs them into a texture atlas. |

A review changes nothing, unless you add `fix`. The target says what to review:

| Command | Reviews |
| --- | --- |
| `/kevlar:review` | the current branch, with its uncommitted and new files |
| `/kevlar:review 42` | pull request 42 |
| `/kevlar:review main..feat/cancel-order` | a range of commits |
| `/kevlar:review src/main/java/com/example/order` | all code in a folder |
| `/kevlar:review fix` | the current branch, and fixes the bugs that it finds, each with a test |

A finding looks like this:

```
high  order/OrderController.java:41  likely  security
  A logged-in user can read each order: GET /orders/{id} loads it by ID and never
  compares the customer.
  Expected: 404 for the order of another customer.
  Fix: findByIdAndCustomerId, with the customer from the security context.
```

"Confirmed" means that Claude reproduced the problem. "Likely" means that it found the problem by
reading the code.

## What the standard says

These are some of its rules. Each page gives the reasons and examples.

| Topic | Examples of rules | Pages |
| --- | --- | --- |
| Design | Write a record for a value. Give an ID or an amount its own type. Never return null for a collection. | [api_design.md](plugins/kevlar/standards/java/api_design.md), [organization.md](plugins/kevlar/standards/java/organization.md) |
| Code | Never swallow an exception. Set a limit on each call to another system. Calculate money exactly. | [implementation.md](plugins/kevlar/standards/java/implementation.md) |
| Tests | See each test fail first. Test behavior, not the structure of the code. Test a query on the real database product. | [testing.md](plugins/kevlar/standards/java/testing.md) |
| Dependencies | Ask before you add one, with the need, the trust and the cost. | [dependencies.md](plugins/kevlar/standards/java/dependencies.md) |
| Spring Boot 3.5 and 4 | Check the owner of each object. Keep transactions short. Never change a released migration. | [spring/](plugins/kevlar/standards/spring/README.md) |
| libGDX | Separate the rules of the game from the drawing. Create no garbage in the game loop. Say who disposes each resource. | [gdx/](plugins/kevlar/standards/gdx/README.md) |
| Writing | Use the usual technical term. Express one idea per sentence. | [writing.md](plugins/kevlar/standards/writing.md) |

The [overview of the Java standard](plugins/kevlar/standards/java/README.md) lists all pages, its
goals, and which Java version allows which feature.

## Add checks to the build of a project

The skills guide Claude, but only the build can check the work of everybody. Ask Claude to set up the
checks of a project. It adds the tools that you approve, for Maven or Gradle:

| Tool | Finds |
| --- | --- |
| Spotless with google-java-format | wrong formatting, only in changed files |
| Error Prone | common bugs, while the code compiles |
| NullAway | null values where none is allowed |
| ArchUnit | forbidden dependencies between packages |
| A GitHub Actions workflow | all of these, for each pull request |

If the project already has a tool for one of these purposes, such as Checkstyle or SpotBugs,
Claude keeps it and adds no second one. These tools become a part of the project, so they also work
for people who do not use Claude Code.

## Adapt it to a project

Agree to the rules that Claude suggests, or write your own into the `CLAUDE.md` of the project. For
example:

```markdown
- Merge finished branches into `main` with `--no-ff`. Do not open a pull request.
- Use AssertJ for assertions.
```

To change the standard for all your projects, edit its pages in this repository, as described in
[Work on Kevlar](#work-on-kevlar).

## Update, turn off or remove

```sh
# Get the newest version
claude plugin marketplace update kevlar
claude plugin update kevlar@kevlar

# Turn it off and on again
claude plugin disable kevlar@kevlar
claude plugin enable kevlar@kevlar

# Remove it
claude plugin uninstall kevlar@kevlar
```

Start a new session after each change.

## Limits

- **The guard prevents mistakes, not attacks.** It reads the command as text, so some forms of a
  command can escape it. It finds only known formats of secrets. Keep the protection of the default
  branch on your git server.
- **The check for missing tests does not see everything.** It covers projects with Maven or Gradle, and
  stays silent for deleted files. It counts a workflow as a test, because it does not see what the
  agents of a workflow do. It does not check whether the tests cover the change. It recognizes commands
  such as `./mvnw test`, `make test` and `./run-tests.sh`. If you test in another way, Claude says so
  and finishes.
- **A review can miss a bug.** It does not replace the review of a person or the tests.
- **Kevlar uses some time and quota.** The descriptions of its skills and its agents use about 1,900
  tokens in each session. In a Java project, the rules and facts add about 1,200. The hooks take half
  a second to a second at the end of each answer, at the end of each agent, and before each commit. A
  large change uses the most, because of its reviews.
- **Android builds were not tested.** The project that a new game starts from was built and tested
  for desktop and the web only.

## Work on Kevlar

Clone the repository, and install the plugin from the clone:

```sh
git clone https://github.com/CodingHedi/Kevlar.git
claude plugin marketplace add ./Kevlar
claude plugin install kevlar@kevlar
```

Claude Code then reads the plugin directly from this folder, so a new session uses your changes.

| Folder | Contains |
| --- | --- |
| `plugins/kevlar/standards/` | the rules, and the files that Claude copies into a project |
| `plugins/kevlar/skills/` | one folder for each skill |
| `plugins/kevlar/agents/` | the reviewer, and the builder of one part of a large change |
| `plugins/kevlar/hooks/` | when Claude Code starts the scripts |
| `plugins/kevlar/scripts/` | `Project.java` finds the facts, `Guard.java` checks commands, `Finish.java` looks for missing tests, `Scope.java` collects the code to review |
| `tests/` | the tests of the scripts, and of the links between the pages |
| `evals/` | sample projects and requests, some with planted bugs, to check what Claude does with Kevlar and without it |

The scripts need only the JDK and git. Run the tests with `java tests/Tests.java`.
[CLAUDE.md](CLAUDE.md) has the rules and all checks of this repository.

## License and credits

Kevlar is under the [Apache License 2.0](LICENSE). Only the pages of the Java standard are under
[CC BY 4.0](plugins/kevlar/standards/java/LICENSE.md), like the work that they adapt.

Kevlar adapts the workflow and the standard of
[dev-standards](https://github.com/Henauxg/dev-standards) by Henauxg to Java. [NOTICE.md](NOTICE.md)
has the complete credits.
