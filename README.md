# Kevlar

Kevlar contains two plugins for [Claude Code](https://code.claude.com/docs).

- **`kevlar`** is for professional Java projects: Java 17 or later, with Maven or Gradle, and
  with or without Spring Boot. It adds coding standards, a workflow from an agreed plan to a
  pull request, code reviews, and a guard on git commits.
- **`kevlar-gdx`** adds what is specific to games written with
  [libGDX](https://libgdx.com), for desktop, Android and the web.

They add no file to the projects that you work on, unless you ask for it with
`/kevlar:setup-project` or `/kevlar-gdx:new-game`. The rules of a project, such as its
`CLAUDE.md`, take precedence over those of Kevlar.

## Install

You need Claude Code, git, and a JDK 17 or later on the `PATH`.

```sh
claude plugin marketplace add CodingHedi/Kevlar
claude plugin install kevlar@kevlar
```

To work on Kevlar itself, clone it, and give the path of the clone instead of `CodingHedi/Kevlar`.
Claude Code then reads the plugins directly from this folder.

In the folder of a game, also add the second plugin. With `--scope local`, it is active only in
this folder, and only for you:

```sh
claude plugin install kevlar-gdx@kevlar --scope local
```

Then start a new session.

## Use

You can write what you want in your own words, or start a skill by its name.

| Skill | Use it to |
| --- | --- |
| `/kevlar:implement [plan]` | build an agreed feature, fix or refactoring: branch, tests first, review, pull request, CI. You merge. |
| `/kevlar:debug [problem]` | find the cause of a bug, a failing test or a broken build |
| `/kevlar:review [fix] [target]` | find bugs and security holes |
| `/kevlar:review-standard [fix] [target]` | compare the code with the standard |
| `/kevlar:review-architecture [path]` | get a review of a module's design, and a plan |
| `/kevlar:review-documentation [fix] [target]` | check that the documentation is true and clear |
| `/kevlar:setup-project` | add the formatter, static analysis and CI to a project |
| `/kevlar-gdx:new-game` | create a libGDX game with tests |
| `/kevlar-gdx:review-game [fix] [target]` | find mistakes that only games have |
| `/kevlar-gdx:optimize-game` | make a game faster, with measurements |
| `/kevlar-gdx:game-assets` | add sprites, maps, fonts and sounds |

Without `fix`, a review changes nothing. The target can be a pull request, a branch, a range of
commits or a path. By default, it is your current branch.

## What runs by itself

- **At the start of a session** in a Java project, Claude gets
  [develop.md](plugins/kevlar/standards/develop.md) and the facts of the project: build tool,
  Java version, modules and checks. In other projects, nothing happens.
- **Before a git commit or push**, a guard looks at the command:
  - It asks you before a commit on the default branch, a force push, and a commit that seems to
    contain a secret or a local settings file.
  - It refuses a commit or a pull request whose text says that an agent wrote it.

The guard adds about half a second to these commands. It is a safety net against mistakes, not
a protection against an attacker, because some forms of a command can escape it.

If a repository has no branches, allow commits on its default branch:

```sh
git config kevlar.commitOnDefault true
```

## Change it

The standards are in [plugins/kevlar/standards](plugins/kevlar/standards/) and
[plugins/kevlar-gdx/standards](plugins/kevlar-gdx/standards/). Change them when your team
decides otherwise. [CLAUDE.md](CLAUDE.md) has the rules and the checks of this repository.

## License

The code is under the [MIT license](LICENSE). The Java standard is under
[CC BY 4.0](plugins/kevlar/standards/java/LICENSE.md). [NOTICE.md](NOTICE.md) names the works
that Kevlar is based on.
