# Kevlar

Kevlar gives [Claude Code](https://code.claude.com/docs) the working rules of a professional Java
team: a coding standard, tests before code, a review before each pull request, and a check before
each git commit.

It consists of two plugins:

| Plugin | For | Contains |
| --- | --- | --- |
| **`kevlar`** | Java 17 or later, with Maven or Gradle, with or without Spring Boot | a Java and Spring standard, seven skills, two automatic checks |
| **`kevlar-gdx`** | games with [libGDX](https://libgdx.com) for desktop, Android and the web | a libGDX standard and four skills. It needs `kevlar`. |

A skill is a set of instructions that Claude follows for one kind of task, such as a review.

## Why use it

Without instructions, an agent decides again in each session how to name a branch, whether to
write a test, and when a task is finished. Kevlar answers these questions once, for all your Java
projects:

- **You make the decisions.** Claude asks before it adds a dependency, changes a public API, or
  does something outside your request. It opens the pull request, and you merge it.
- **Claude shows proof.** Each point of a plan ends with a test, a command and its result, or an
  answer of the program. What was not checked is in the report.
- **Claude looks for causes.** After two failed attempts to fix a problem, it stops and questions
  its assumptions.
- **Your project's rules come first.** If the `CLAUDE.md`, `AGENTS.md` or `CONTRIBUTING.md` of a
  project says something else, Claude follows that document.
- **Your projects stay as they are.** Kevlar adds no file to them, unless you ask for it with
  `/kevlar:setup-project` or `/kevlar-gdx:new-game`.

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

For a game, also run this command in the folder of the game. With `--scope local`, the plugin is
active only in this folder, and only for you:

```sh
claude plugin install kevlar-gdx@kevlar --scope local
```

Then start a new session in a Java project. To check the installation, ask Claude: "Which build
tool and Java version does this project use?" It can answer without opening a file.

## A first change, step by step

Describe what you want in your own words:

> Customers must be able to cancel an order that is not shipped yet.

1. **Agree on the change.** Claude asks about what is not clear, such as who may cancel an order.
2. **Start the work** with "go ahead" or `/kevlar:implement`. Claude writes the plan as points that
   can be checked, such as "`POST /orders/{id}/cancel` answers 409 if the order is shipped".
3. **Claude builds it** on a branch of its own. For each point, it writes a test, sees it fail, and
   writes the code.
4. **New agents review it.** They have not written the code, so they find more mistakes. Claude
   checks each finding, fixes the valid ones, and explains why it rejects the others.
5. **Claude opens the pull request** and waits for the result of CI for this exact commit.
6. **You get a report** with the proof for each point and a list of what was not checked. You
   review the pull request and merge it.

For a change of a few lines, Claude skips the plan and works directly.

## Skills

Claude starts the right skill when you describe a task. You can also type its name.

### For all Java projects

| Skill | What it does |
| --- | --- |
| `/kevlar:implement [plan]` | Builds an agreed feature, fix or refactoring, from the plan to the pull request. |
| `/kevlar:debug [problem]` | Finds the cause of an error, a failing test, a broken build or a slow program. It reproduces the problem, states a cause that can be proven wrong, tests it, and then fixes it. |
| `/kevlar:review [fix] [target]` | Looks for bugs and security holes: logic, exceptions, concurrency, transactions, SQL migrations, access rights, secrets, dependencies. Each finding describes the input that leads to the wrong result. |
| `/kevlar:review-standard [fix] [target]` | Compares the code with the standard, and names the rule for each finding. |
| `/kevlar:review-architecture [path]` | Checks the design of a module or an application, ranks the problems, and proposes a plan in small steps. It changes no code. |
| `/kevlar:review-documentation [fix] [target]` | Checks that the documentation matches the code and is easy to understand. |
| `/kevlar:setup-project` | Compares the build of a project with the standard, and adds the checks that you approve. |

### For libGDX games

| Skill | What it does |
| --- | --- |
| `/kevlar-gdx:new-game` | Creates a game project that builds and has tests from the start. It asks for the platforms and the kind of game. |
| `/kevlar-gdx:review-game [fix] [target]` | Looks for mistakes that only games have: textures that are never disposed, objects that are created in each frame, movement that depends on the frame rate, progress that Android loses. |
| `/kevlar-gdx:optimize-game` | Finds out why a game is slow. It measures, changes one thing, and measures again. |
| `/kevlar-gdx:game-assets` | Adds sprites, animations, maps, fonts and sounds. It exports Aseprite files and packs them into a texture atlas. |

Use `/kevlar:implement` to build the features of a game.

### Choose what to review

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

## What happens automatically

### Claude gets the rules and the project's facts

When a session starts in a folder with a Maven or Gradle build, Claude receives
[develop.md](plugins/kevlar/standards/develop.md), a page with the rules for each change, and the
facts of the project:

```
- The root: Gradle, Java 21, Spring Boot 4.2.1
  - Every check: `./gradlew check`, or `.\gradlew.bat check` in PowerShell
  - Modules: core, web
  - Check tools in the build: Spotless
```

In a git repository, Kevlar looks for builds in the root folder and up to two levels below it. If it
finds none, it adds nothing to the session. Claude reads the other pages of the standard only when a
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
guard checks the commands of Claude, not those that you type in your own terminal. It adds about
half a second to each of these commands.

If you always work on the default branch of a repository, turn off this question for it:

```sh
git config kevlar.commitOnDefault true
```

## What the standard says

These are some of its rules. Each page gives the reasons and examples.

| Topic | Examples of rules | Pages |
| --- | --- | --- |
| Design | Write a record for a value. Give an ID or an amount its own type. Never return null for a collection. | [api_design.md](plugins/kevlar/standards/java/api_design.md), [organization.md](plugins/kevlar/standards/java/organization.md) |
| Code | Never swallow an exception. Set a limit on each call to another system. Calculate money exactly. | [implementation.md](plugins/kevlar/standards/java/implementation.md) |
| Tests | See each test fail first. Test behavior, not the structure of the code. Test a query on the real database product. | [testing.md](plugins/kevlar/standards/java/testing.md) |
| Dependencies | Ask before you add one, with the need, the trust and the cost. | [dependencies.md](plugins/kevlar/standards/java/dependencies.md) |
| Spring Boot 3.5 and 4 | Check the owner of each object. Keep transactions short. Never change a released migration. | [spring/](plugins/kevlar/standards/spring/README.md) |
| libGDX | Separate the rules of the game from the drawing. Create no garbage in the game loop. Say who disposes each resource. | [kevlar-gdx](plugins/kevlar-gdx/standards/README.md) |
| Writing | Use the usual technical term. Express one idea per sentence. | [writing.md](plugins/kevlar/standards/writing.md) |

The [overview of the Java standard](plugins/kevlar/standards/java/README.md) lists all pages, its
goals, and which Java version allows which feature.

## Add checks to the build of a project

The skills guide Claude, but only the build can check the work of everybody. Run
`/kevlar:setup-project` to add the tools that you approve, for Maven or Gradle:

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

Write the rules that differ into the `CLAUDE.md` of the project. For example:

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

For `kevlar-gdx`, run the commands in the folder of the game, with `kevlar-gdx@kevlar` and
`--scope local`. Start a new session after each change.

## Limits

- **The guard prevents mistakes, not attacks.** It reads the command as text, so some forms of a
  command can escape it. It finds only known formats of secrets. Keep the protection of the default
  branch on your git server.
- **A review can miss a bug.** It does not replace the review of a person or the tests.
- **Skills use your quota.** `/kevlar:implement` uses the most, because it starts several agents.
- **Android builds were not tested.** The project that `new-game` starts from was built and tested
  for desktop and the web only.

## Work on Kevlar

Clone the repository, and install the plugins from the clone:

```sh
git clone https://github.com/CodingHedi/Kevlar.git
claude plugin marketplace add ./Kevlar
claude plugin install kevlar@kevlar
```

Claude Code then reads the plugins directly from this folder, so a new session uses your changes.

| Folder | Contains |
| --- | --- |
| `plugins/kevlar/standards/` | the rules, and the files that `setup-project` copies |
| `plugins/kevlar/skills/` | one folder for each skill |
| `plugins/kevlar/scripts/` | `Project.java` finds the facts, `Guard.java` checks commands, `Scope.java` collects the code to review |
| `plugins/kevlar/hooks/` | when Claude Code starts the first two scripts |
| `plugins/kevlar-gdx/` | the standard and the skills for games |
| `tests/` | the tests of the scripts, and of the links between the pages |
| `evals/` | sample projects with planted bugs, to compare Claude with and without the plugins |

The scripts need only the JDK and git. Run the tests with `java tests/Tests.java`.
[CLAUDE.md](CLAUDE.md) has the rules and all checks of this repository.

## License and credits

The code is under the [MIT license](LICENSE), and the Java standard is under
[CC BY 4.0](plugins/kevlar/standards/java/LICENSE.md). Kevlar adapts the workflow and the standard
of [dev-standards](https://github.com/Henauxg/dev-standards) by Henauxg to Java.
[NOTICE.md](NOTICE.md) has the complete credits.
