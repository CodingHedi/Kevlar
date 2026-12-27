# Maven and Gradle build failures

Read the first error, not the last one. The later ones often follow from it. For more details, run `./mvnw -e <goal>` or `./gradlew <task> --stacktrace`.

| Message | Usual cause | Check | Fix |
| --- | --- | --- | --- |
| `Could not find artifact`, `Could not resolve` | wrong coordinates or version, a repository that is missing, no network, no login for a private repository | Does the artifact exist on Maven Central under this exact name? Which repository does the message name? | Correct the coordinates. For a private repository, ask the user about the login. Do not add an unknown repository. |
| `Could not find artifact` for a module of the project | the module is not built yet | Was only one module built? | `./mvnw -pl <module> -am verify` |
| `package ... does not exist`, `cannot find symbol` | a dependency is missing or has the wrong scope, generated code is missing, a library changed | Is the dependency on this module's classpath? `dependency:tree` or `dependencies` | Declare the dependency where it is used, with the right scope. |
| `cannot find symbol` for a getter, a builder or a mapper | the annotation processor did not run | Is it in `annotationProcessorPaths`, or in `annotationProcessor` with Gradle? | Add it. If that list exists, the classpath is not searched. |
| `NoSuchMethodError`, `NoClassDefFoundError`, `AbstractMethodError` while running | two versions of one library | `./mvnw dependency:tree -Dincludes=<group>` or `./gradlew dependencyInsight --dependency <name>` | Let the BOM decide the version. Remove your own version before you add one. |
| `Unsupported class file major version`, `has been compiled by a more recent version` | a tool or a JDK is older than the class files | `./mvnw -v` or `./gradlew -v` shows the JDK. 61 is Java 17, 65 is 21, 69 is 25. | Use the JDK that the project names, or update the tool. |
| `release version ... not supported`, `invalid target release` | the JDK is older than the project's Java version | the same | Set `JAVA_HOME` to a newer JDK. Do not lower the version of the project. |
| `IllegalAccessError ... jdk.compiler` | Error Prone or a formatter needs access to the compiler | Is there an `.mvn/jvm.config`? | Copy `${CLAUDE_PLUGIN_ROOT}/standards/java/config/maven/jvm.config`. |
| `unmappable character`, broken accents | the encoding is not set | `project.build.sourceEncoding`, or `options.encoding` | Set it to UTF-8. |
| `The following files had format violations` | Spotless | the files in the message | `./mvnw spotless:apply` or `./gradlew spotlessApply` |
| `No such reference 'origin/main'` | Spotless compares with a branch that the clone does not have | `git branch -r` | Fetch the branch. In CI, set `fetch-depth: 0`. |
| `Permission denied` for `mvnw` or `gradlew` | the file is not executable in git | `git ls-files -s mvnw` shows `100644` | `git update-index --chmod=+x mvnw` |
| `/bin/sh^M`, `not found` for a wrapper that exists | Windows line ends | `git ls-files --eol mvnw` | Add `* text=auto eol=lf` to `.gitattributes`, and commit the file again. |
| Tests pass alone and fail together | shared state, a port, or the order | Run the class with the one before it | See "Deterministic tests" in `${CLAUDE_PLUGIN_ROOT}/standards/java/testing.md`. |
| `Could not find a valid Docker environment` | Testcontainers without Docker | `docker info` | Start Docker, or say that these tests did not run. Do not disable them. |
| `Failed to load ApplicationContext` | a bean, a setting or a migration fails | the last `Caused by` in `target/surefire-reports` or `build/reports/tests` | Correct that cause. |
| `Migration checksum mismatch` | a released migration was changed | `git log -- <file>` | Restore the file, and write a new migration. Never run `flyway repair` on a shared database without asking. |
| `OutOfMemoryError`, `Metaspace` in the build | too many test contexts, or a small heap | How often does Spring start in the log? | Share the test configuration first. Then raise the memory of the test process. |

If the build works in another folder or on another machine, compare `JAVA_HOME`, the version of the wrapper, `~/.m2/settings.xml` and `~/.gradle/gradle.properties`. The last two can contain passwords, so do not print them.

Do not delete `~/.m2` or `~/.gradle`. To rule out a broken download, delete only the folder of the artifact that the message names, or run `./gradlew --refresh-dependencies`.
