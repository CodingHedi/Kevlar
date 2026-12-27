# Dependencies

## Ask before you add a dependency

Ask the user before you add a library, a build plugin, an annotation processor or a CI action. This also applies to a library that the project already receives through another one: if the code uses it directly, declare it directly.

Check in this order before you ask:

1. **Need.** The JDK, the framework or a current dependency cannot do it, and writing it takes more than about 100 lines of simple code. Never write cryptography, or a parser for a complex format that exists.
2. **Trust.** Look it up on Maven Central, not from memory. Check the exact `groupId` and `artifactId`, because a similar name can be a malicious copy. Check the date of the last release, the owner, and the known vulnerabilities at [osv.dev](https://osv.dev).
3. **Fit.** It supports the Java version of the module, and its license suits the project. Its own dependencies do not conflict with the current ones.

In the question, give the need, your choice, the best alternative, and what writing it yourself would take.

| Need | Look here first |
| --- | --- |
| HTTP client | `java.net.http.HttpClient`, or Spring's `RestClient` |
| Dates | `java.time` |
| Collections, joining, reading files | `List`, `Map`, `String`, `Files`. Do not add Guava or Commons Lang for one method. |
| Null annotations | JSpecify |
| JSON | the library that the project has, usually Jackson |
| Logs | SLF4J, with the implementation that the project has |
| Mapping between two types | a method that you write. MapStruct if there are many mappings, and the project agrees. |

## Declare versions in one place

- If a BOM manages the version, such as the one of Spring Boot, do not write a version. Your own version can break the tested combination.
- Otherwise, write the version once: in the parent's `dependencyManagement`, or in `gradle/libs.versions.toml`.
- No version ranges, no `LATEST`, no `+`, and no `SNAPSHOT` in a release. The same commit must build the same program tomorrow.
- Use the narrowest scope: `test`, `runtime`, `provided`, or `implementation` instead of `api`.

## Update a dependency

- Update in a change of its own, one library or one family at a time.
- Read the release notes between both versions. In the pull request, name what affects the project.
- If you must override the version of a transitive dependency because of a vulnerability, say in a comment which one, and when the override can go.
- Do not add an exclusion to make a conflict disappear before you know which version each side needs. `./mvnw dependency:tree` and `./gradlew dependencyInsight --dependency <name>` show it.

## Check for vulnerabilities

Run a scan in a scheduled CI job, such as Dependabot, OSV-Scanner or OWASP Dependency-Check. In a job of its own, a new advisory does not block an unrelated pull request.

For each alert, check whether the project uses the affected code, and say what you found. Update if a fixed version exists.
