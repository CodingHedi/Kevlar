# Java coding standard

This is the standard for Java code: how to organize, design, write, test and document it. It is for Java 17 and later, with or without a framework. The pages in [../spring/](../spring/README.md) add the rules for Spring Boot.

| Page | Covers |
| --- | --- |
| [organization.md](organization.md) | modules, packages, files, visibility, imports, formatting |
| [api_design.md](api_design.md) | types, null, methods, exceptions, interfaces, names |
| [implementation.md](implementation.md) | error handling, resources, numbers, text, time, streams, concurrency, SQL, logs |
| [testing.md](testing.md) | what to test, deterministic tests, mocks, databases |
| [documentation.md](documentation.md) | Javadoc and comments |
| [dependencies.md](dependencies.md) | when to ask before you add a dependency, and what to check |
| [build.md](build.md) | the build, the check tools, continuous integration |

## Goals

Most rules come from one or more of these goals.

- **Code that is easy to read comes before code that is quick to write.** Code is read more often than it is written.
- **The compiler finds mistakes before the tests, and the tests before the users.** Prefer a design in which a mistake does not compile.
- **Code looks like other Java code.** Do what most Java developers expect, unless a rule gives a reason to do something else.
- **Every rule is worth its cost.** A person must remember each rule, so a tool checks what a tool can check.

## Which rules come first

1. The project's own documents, and the settings of its check tools.
2. The style that the existing code follows consistently. Do not convert old code to this standard in a change that has another purpose.
3. This standard.
4. The [Google Java Style Guide](https://google.github.io/styleguide/javaguide.html) and *Effective Java* (third edition), for what this standard does not say.

## Library code and application code

- **Library code** has callers outside its repository. They cannot be fixed in the same change, so the rules in [api_design.md](api_design.md) are binding, and each public type and method is a commitment.
- **Application code** is everything else, even if many modules use it. For this code, the rules in [api_design.md](api_design.md) are a strong recommendation. Build what the immediate need requires, and do not generalize early.

## Which Java version allows what

Check the Java version that the module compiles for, not the version of the installed JDK. The session's project facts name it. Do not use a preview feature in production code.

| Since | Feature | Use it for |
| --- | --- | --- |
| 17 | records, sealed types, text blocks, switch expressions, `instanceof` patterns, `Stream.toList()` | values, closed sets of cases, SQL and JSON in code |
| 21 | patterns in `switch`, record patterns, virtual threads, `getFirst()` and `reversed()` on lists | handling each case of a sealed type, blocking calls in parallel |
| 22 | `_` for an unused variable | a `catch` or a lambda that ignores its parameter |
| 23 | `///` comments in Markdown | Javadoc, if the whole project uses them |
| 24 | `synchronized` no longer blocks the carrier of a virtual thread | see [implementation.md](implementation.md#choose-the-thread-pool-for-the-work) |
| 25 | scoped values, statements before `super(...)` | passing a context to called code, checking arguments in a constructor |

Java 17, 21 and 25 have long-term support. Some modules must stay on an older version, for example the shared code of a libGDX game that uses GWT.

## License

These pages are under CC BY 4.0. [LICENSE.md](LICENSE.md) names the works that they are adapted from.
