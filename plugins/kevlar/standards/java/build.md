# Build and checks

`/kevlar:setup-project` compares a project with this page and proposes what is missing. The files to copy are in [config/](config/).

## The build

### Use the wrapper, and commit it

Commit `mvnw` or `gradlew` with its files, so that everybody builds with the same version. In `gradle-wrapper.properties`, set `distributionSha256Sum`. On Linux and macOS, the script must be executable in git: `git update-index --chmod=+x mvnw`.

### Let one command run every check

`./mvnw verify` or `./gradlew check` compiles, checks the format, and runs all tests. CI runs the same command, so a build that passes on a developer's machine also passes in CI. If the project has another command, use that one.

### Set the Java version once

- Maven: `maven.compiler.release`, or `java.version` with the parent of Spring Boot.
- Gradle: `options.release` on the `JavaCompile` tasks, or a toolchain.

`release` also checks that the code uses only the API of that version. `source` and `target` do not.

The JDK that runs the build can be newer than that version. The current Error Prone and google-java-format need JDK 21 to run. If the build must run on JDK 17, use Error Prone 2.42.0 and google-java-format 1.28.0, which are the last versions that support it.

### Keep the build reproducible

Fix the version of each plugin and of each CI action. Read no value from the developer's machine. If a build needs a secret, it comes from an environment variable, and the build works without it for everything except the release.

## The checks

If the project uses Checkstyle, PMD, SpotBugs, Sonar or another formatter, keep it, and do not add a second tool for the same purpose. Do not relax a rule to make a change pass.

For a project without check tools, these four are enough:

| Tool | Finds |
| --- | --- |
| Spotless with google-java-format | wrong formatting, only in changed files |
| Error Prone | common bugs, while the code compiles |
| NullAway | null values where none is allowed |
| ArchUnit | forbidden dependencies between packages |

For Maven, merge [config/maven/checks.xml](config/maven/checks.xml) into the parent `pom.xml`, and copy [config/maven/jvm.config](config/maven/jvm.config) to `.mvn/jvm.config`. For Gradle, copy both files of [config/gradle/](config/gradle/) to `buildSrc`, and add `id("java-checks")` to the plugins of each Java module.

### Spotless formats the changed files

`ratchetFrom` compares with `origin/main`, so old files do not fail the build. Change the name if the default branch has another one. The branch must exist in the clone, so CI needs `fetch-depth: 0`.

Spotless checks whole files. After a change of one line in an old file, the whole file must be formatted. In an existing project, let the user choose:

- format all files once, in a commit of its own, and add that commit to `.git-blame-ignore-revs`;
- or accept that each old file is formatted when somebody first changes it.

`./mvnw spotless:apply` and `./gradlew spotlessApply` correct the format.

### Error Prone and NullAway find bugs

- On Maven, `.mvn/jvm.config` gives Error Prone the access to the compiler that it needs. Without it, the build stops with `IllegalAccessError`.
- `annotationProcessorPaths` replaces the search for processors on the classpath. If the project uses Lombok, MapStruct or `spring-boot-configuration-processor`, add each one to this list. Otherwise, it stops running without a message.
- NullAway checks only packages with `@NullMarked`. In an existing project, add it to one package at a time.
- An Error Prone error stops the build, and a warning does not. `./mvnw -q` hides the warnings, so read them in a run without `-q` before you finish a change.
- To turn off a check, add `-Xep:NameOfTheCheck:OFF` and say why. For one place, use `@SuppressWarnings("NameOfTheCheck")`.

### ArchUnit checks the dependencies between packages

[config/ArchitectureTest.java](config/ArchitectureTest.java) is an example. Keep only the rules that the project agrees with, and write its own rules in the same way.

If an existing project breaks a rule that it wants, wrap the rule in `FreezingArchRule.freeze(...)`. ArchUnit then records the current violations, and fails only for new ones. Add `src/test/resources/archunit.properties`:

```properties
freeze.store.default.path=src/test/archunit
freeze.store.default.allowStoreCreation=true
```

Run the test once, set `allowStoreCreation` to `false`, and commit the folder of the store.

## Continuous integration

[config/ci/](config/ci/) has a workflow for GitHub Actions, for Maven and for Gradle. Adapt the Java version and the name of the default branch. For another CI server, keep the same properties:

- It runs for each pull request and for each commit on the default branch.
- It runs the one command that runs every check.
- It has read access only. A job that publishes gets more rights, and is a separate job.
- The version of each action is a commit hash, because a tag can be moved.
- It has a time limit.

If the tests use Testcontainers, the runner needs Docker. `ubuntu-latest` has it.

## Other files

Copy [config/editorconfig](config/editorconfig) to `.editorconfig` and [config/gitattributes](config/gitattributes) to `.gitattributes`, if the project has none. Without `.gitattributes`, `mvnw` can get Windows line ends, and then fails on Linux.

`.gitignore` must contain `target/` or `build/` and `.gradle/`, and the local settings files, such as `.env` and `application-local.yml`.
