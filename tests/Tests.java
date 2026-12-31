import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/**
 * Runs the scripts of the plugins in temporary folders and git repositories.
 *
 * <pre>
 * java tests/Tests.java          runs every test
 * java tests/Tests.java guard    runs the tests with "guard" in their name
 * </pre>
 *
 * It first compiles the scripts for Java 17, where a warning is an error. It needs only a JDK and
 * git. Run it from the root of the repository.
 */
public final class Tests {

    private static final Path ROOT = Path.of("").toAbsolutePath();
    private static final Path PLUGIN = ROOT.resolve("plugins/kevlar");
    private static final List<String> SCRIPTS = List.of("Project", "Guard", "Scope", "Finish", "Allow");
    private static final long PROCESS_SECONDS = 60;

    private final Path work;
    private final Path classes;
    private final Map<String, Callable<Void>> tests = new LinkedHashMap<>();

    private Tests(Path work) {
        this.work = work;
        this.classes = work.resolve("classes");
    }

    public static void main(String[] args) throws Exception {
        if (!Files.isDirectory(PLUGIN)) {
            System.err.println("tests: run this from the root of the repository");
            System.exit(2);
        }
        Path work = Files.createTempDirectory("kevlar tests ");
        boolean passed;
        try {
            Tests tests = new Tests(work);
            tests.compile();
            tests.guardTests();
            tests.projectTests();
            tests.scopeTests();
            tests.finishTests();
            tests.allowTests();
            tests.pluginTests();
            passed = tests.run(args.length == 0 ? "" : args[0]);
        } finally {
            delete(work);
        }
        System.exit(passed ? 0 : 1);
    }

    // The guard

    private void guardTests() {
        test("guard: a commit on a feature branch passes", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.write("a.txt", "two").git("add", "-A");
            passes(repo.guard("git commit -m 'feat: x'"));
        });
        test("guard: a commit on the default branch asks", () -> {
            Repo repo = repo().commit("a.txt", "one").write("a.txt", "two").git("add", "-A");
            asks(repo.guard("git commit -m 'feat: x'"), "main", "kevlar.commitOnDefault");
        });
        test("guard: the first commit of a repository passes", () -> {
            Repo repo = repo().write("a.txt", "one").git("add", "-A");
            passes(repo.guard("git commit -m 'chore: start'"));
        });
        test("guard: the default branch is the one of origin", () -> {
            Repo repo = repo().commit("a.txt", "one").git("branch", "-m", "trunk");
            repo.withOrigin("trunk").write("a.txt", "two").git("add", "-A");
            asks(repo.guard("git commit -m x"), "trunk");
        });
        test("guard: a git setting allows commits on the default branch", () -> {
            Repo repo = repo().commit("a.txt", "one").write("a.txt", "two").git("add", "-A");
            repo.git("config", "kevlar.commitOnDefault", "true");
            passes(repo.guard("git commit -m x"));
        });
        test("guard: a merge into the default branch passes", () -> {
            Repo repo = repo().commit("a.txt", "one");
            passes(repo.guard("git merge --no-ff feat/x"));
        });
        test("guard: the commit that ends a conflicting merge passes", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.commit("a.txt", "two").git("switch", "-q", "main").commit("a.txt", "three");
            repo.tryGit("merge", "--no-ff", "feat/x");
            repo.write("a.txt", "four").git("add", "-A");
            passes(repo.guard("git commit --no-edit"));
        });
        test("guard: a branch created in the same command counts", () -> {
            Repo repo = repo().commit("a.txt", "one").write("a.txt", "two");
            passes(repo.guard("git switch -c feat/x && git add -A && git commit -m x"));
            passes(repo.guard("git checkout -b feat/y; git commit -am x"));
        });
        test("guard: going back to the default branch in the same command counts", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.write("a.txt", "two");
            asks(repo.guard("git checkout main && git commit -am x"), "main");
        });
        test("guard: it follows cd and git -C", () -> {
            Repo repo = repo().commit("a.txt", "one").write("a.txt", "two").git("add", "-A");
            String folder = repo.folder.toString().replace('\\', '/');
            asks(guardIn(work, "cd \"" + folder + "\" && git commit -m x", "Bash"), "main");
            asks(guardIn(work, "git -C \"" + folder + "\" commit -m x", "Bash"), "main");
            asks(guardIn(work, "cd '" + folder + "'; git commit -m x", "PowerShell"), "main");
        });
        test("guard: it understands the /c/ paths of Git Bash", () -> {
            Repo repo = repo().commit("a.txt", "one").write("a.txt", "two").git("add", "-A");
            String folder = repo.folder.toString().replace('\\', '/');
            if (folder.length() > 1 && folder.charAt(1) == ':') {
                String unix = "/" + Character.toLowerCase(folder.charAt(0)) + folder.substring(2);
                asks(guardIn(work, "cd \"" + unix + "\" && git commit -m x", "Bash"), "main");
            }
        });
        test("guard: a folder outside git passes", () -> {
            Path folder = Files.createDirectories(work.resolve("no repository"));
            passes(guardIn(folder, "git commit -m x", "Bash"));
        });
        test("guard: a force push asks", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            for (String push : List.of("--force", "-f", "-uf origin feat/x", "--force-with-lease",
                    "--force-with-lease=feat/x origin", "origin +feat/x", "--mirror origin")) {
                asks(repo.guard("git push " + push), "force");
            }
        });
        test("guard: a normal push passes", () -> {
            Repo repo = repo().commit("a.txt", "one");
            passes(repo.guard("git push"));
            passes(repo.guard("git push -u origin feat/force-field"));
        });
        test("guard: a mention of a command inside a message is not a command", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "docs/x");
            repo.write("a.txt", "two").git("add", "-A");
            passes(repo.guard("git commit -m \"docs: explain git push --force && why\""));
            passes(repo.guard("echo 'git push --force'"));
        });
        test("guard: here-documents and here-strings are messages, not commands", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "docs/x");
            repo.write("a.txt", "two").git("add", "-A");
            passes(repo.guard("git commit -F - <<'EOF'\ndocs: it's \"x\"\n\ngit push --force\nEOF\n"));
            passes(repo.guard("git commit -m \"$(cat <<'EOF'\nit's (a \"b\"\ngit push -f\nEOF\n)\""));
            passes(guardIn(repo.folder, "git commit -m @'\nit's x\ngit push -f\n'@", "PowerShell"));
            asks(repo.guard("git commit -F - <<EOF && git push -f\ntext\nEOF"), "force");
            asks(repo.guard("cat <<EOF\ntext\nEOF\ngit push -f"), "force");
            asks(guardIn(repo.folder, "git commit -m @'\nx\n'@; git push -f", "PowerShell"), "force");
        });
        test("guard: redirections, pipes and variables do not hide a command", () -> {
            Repo repo = repo().commit("a.txt", "one");
            asks(repo.guard("ls 2>&1 | cat; GIT_TRACE=1 git push -f 2>&1 | tail -5"), "force");
            asks(repo.guard("(git push -f)"), "force");
            asks(repo.guard("git \\\n  push \\\n  --force"), "force");
            asks(repo.guard("git -c user.name=x push -f # why"), "force");
            passes(repo.guard("git push # not --force"));
        });
        test("guard: an agent attribution is refused", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.write("a.txt", "two").git("add", "-A");
            for (String line : List.of("Co-Authored-By: Claude <noreply@anthropic.com>",
                    "Co-authored-by: Claude Opus 5 <someone@example.com>",
                    "Generated with [Claude Code](https://claude.com/claude-code)")) {
                denies(repo.guard("git commit -m \"$(cat <<'EOF'\nfeat: x\n\n" + line
                        + "\nEOF\n)\""), "attribution");
                denies(repo.guard("gh pr create --title x --body \"text\n\n" + line + "\""),
                        "attribution");
            }
        });
        test("guard: an attribution in a message file is refused", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.write("a.txt", "two").git("add", "-A");
            repo.write("message.txt", "feat: x\n\nCo-Authored-By: Claude <noreply@anthropic.com>\n");
            denies(repo.guard("git commit -F message.txt"), "attribution");
            denies(repo.guard("git commit --file=message.txt"), "attribution");
            denies(repo.guard("gh pr create --title x --body-file message.txt"), "attribution");
        });
        test("guard: a person named Claude may be a co-author", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.write("a.txt", "two").git("add", "-A");
            passes(repo.guard("git commit -m \"feat: x\n\n"
                    + "Co-Authored-By: Claude Dupont <claude.dupont@example.com>\""));
        });
        test("guard: a refusal wins over a question", () -> {
            Repo repo = repo().commit("a.txt", "one").write("a.txt", "two").git("add", "-A");
            denies(repo.guard("git commit -m \"x\n\nCo-Authored-By: Claude <noreply@anthropic.com>\""),
                    "attribution");
        });
        test("guard: a staged secret asks, without printing it", () -> {
            Map<String, String> secrets = Map.of(
                    "key.txt", "-----BEGIN " + "RSA PRIVATE KEY-----",
                    "aws.txt", "id = AKIA" + "ABCDEFGHIJKLMNOP",
                    "Client.java", "String t = \"ghp_" + "a1B2".repeat(9) + "\";",
                    "google.txt", "GOCSPX-" + "abcdefghij0123456789",
                    "src/main/resources/application.yml", "  password: hunter2hunter2",
                    "app.properties", "app.client-secret=kJ8s7dHq2");
            for (Map.Entry<String, String> secret : secrets.entrySet()) {
                Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
                repo.write(secret.getKey(), "first line\n" + secret.getValue() + "\n").git("add", "-A");
                Result result = repo.guard("git commit -m x");
                asks(result, "secret", secret.getKey() + ":2");
                lacks(result.out, "hunter2", "kJ8s7dHq2", "ABCDEFGH", "a1B2");
            }
        });
        test("guard: a setting that names no secret passes", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.write("src/main/resources/application.yml", """
                    spring:
                      datasource:
                        password: ${DB_PASSWORD}
                    app:
                      token-validity: 3600
                      secret:
                      client-secret: "${CLIENT_SECRET:}"
                      api-key: changeme
                      password: # set by the environment
                    """);
            repo.write("src/test/resources/application-test.yml", "password: testtesttest\n");
            repo.write("application-local.yml.example", "password: your-password-here\n");
            repo.git("add", "-A");
            passes(repo.guard("git commit -m x"));
        });
        test("guard: a local settings file asks", () -> {
            for (String name : List.of(".env", "src/main/resources/application-local.yml",
                    "release.jks", "local.properties", ".env.production")) {
                Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
                repo.write(name, "x\n").git("add", "-A");
                asks(repo.guard("git commit -m x"), name);
            }
        });
        test("guard: examples of settings files pass", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.write(".env.example", "x\n").write("application-local.yml.example", "x\n");
            repo.write("debug.keystore", "x\n").git("add", "-A");
            passes(repo.guard("git commit -m x"));
        });
        test("guard: removing a secret passes", () -> {
            Repo repo = repo().commit(".env", "TOKEN=AKIA" + "ABCDEFGHIJKLMNOP");
            repo.git("switch", "-q", "-c", "fix/x").git("rm", "-q", ".env");
            passes(repo.guard("git commit -m x"));
        });
        test("guard: files added in the same command are checked", () -> {
            String secret = "AKIA" + "ABCDEFGHIJKLMNOP\n";
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.write("a.txt", secret).write("new.txt", secret);
            asks(repo.guard("git add -A && git commit -m x"), "a.txt:1", "new.txt:1");
            asks(repo.guard("git commit -am x"), "a.txt:1");
            asks(repo.guard("git add new.txt && git commit -m x"), "new.txt:1");
            lacks(repo.guard("git add new.txt && git commit -m x").out, "a.txt:1");
        });
        test("guard: other secrets of the working tree do not matter", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.write("new.txt", "AKIA" + "ABCDEFGHIJKLMNOP\n").write("a.txt", "two");
            repo.git("add", "a.txt");
            passes(repo.guard("git commit -m x"));
        });
        test("guard: input that is not JSON is an error that blocks nothing", () -> {
            Result result = script("Guard", work, "nonsense");
            equal(1, result.exit);
            contains(result.err, "guard:");
        });
        test("guard: another tool or command passes", () -> {
            Repo repo = repo().commit("a.txt", "one");
            passes(repo.guard("ls -la"));
            passes(script("Guard", repo.folder, "{\"tool_name\":\"Read\",\"tool_input\":{}}"));
        });
    }

    // The facts of a project

    private void projectTests() {
        test("project: a folder without a build prints nothing", () -> {
            Repo repo = repo().commit("a.txt", "one");
            equal("", repo.session().out);
        });
        test("project: the session starts with the rules and the facts", () -> {
            Repo repo = repo().commit("pom.xml", SPRING_POM).commit("mvnw", "").commit("mvnw.cmd", "");
            Result result = repo.session();
            contains(result.out, "# How to develop", "Maven", "Java 21", "Spring Boot 4.1.4",
                    "./mvnw verify");
            lacks(result.out, "${CLAUDE_PLUGIN_ROOT}");
            contains(result.out, PLUGIN.toString().replace('\\', '/') + "/standards/");
        });
        test("project: it finds a build two folders below, from any folder of the repository", () -> {
            Repo repo = repo().commit("services/api/pom.xml", SPRING_POM);
            repo.write("web/src/app/a.ts", "x");
            contains(repo.project().out, "services/api", "Maven");
            contains(script("Project", repo.folder.resolve("web/src/app"), "").out, "services/api");
        });
        test("project: it skips generated and hidden folders", () -> {
            Repo repo = repo().commit("a.txt", "one");
            repo.write("node_modules/x/pom.xml", SPRING_POM).write("target/x/pom.xml", SPRING_POM);
            repo.write(".cache/pom.xml", SPRING_POM);
            equal("", repo.project().out);
        });
        test("project: Maven modules, properties and checks", () -> {
            Repo repo = repo().commit("pom.xml", """
                    <project xmlns="http://maven.apache.org/POM/4.0.0">
                      <groupId>g</groupId><artifactId>parent</artifactId><version>1</version>
                      <packaging>pom</packaging>
                      <properties>
                        <jdk>17</jdk>
                        <maven.compiler.release>${jdk}</maven.compiler.release>
                      </properties>
                      <modules><module>core</module><module>app</module></modules>
                      <build><plugins>
                        <plugin><artifactId>spotless-maven-plugin</artifactId></plugin>
                        <!-- <plugin><artifactId>spotbugs-maven-plugin</artifactId></plugin> -->
                      </plugins></build>
                    </project>
                    """);
            repo.commit("core/pom.xml", modulePom("core")).commit("app/pom.xml", modulePom("app"));
            String out = repo.project().out;
            contains(out, "Java 17", "core, app", "Spotless", "no wrapper");
            lacks(out, "SpotBugs", "Spring Boot");
        });
        test("project: a Spring Boot version from the imported BOM", () -> {
            Repo repo = repo().commit("pom.xml", """
                    <project>
                      <artifactId>a</artifactId>
                      <properties><java.version>25</java.version><boot>3.5.16</boot></properties>
                      <dependencyManagement><dependencies><dependency>
                        <groupId>org.springframework.boot</groupId>
                        <artifactId>spring-boot-dependencies</artifactId>
                        <version>${boot}</version><type>pom</type><scope>import</scope>
                      </dependency></dependencies></dependencyManagement>
                    </project>
                    """);
            contains(repo.project().out, "Java 25", "Spring Boot 3.5.16");
        });
        test("project: Gradle with Kotlin scripts and a version catalog", () -> {
            Repo repo = repo().commit("settings.gradle.kts", """
                    rootProject.name = "shop"
                    include(":api", ":domain")
                    include(":libs:money")
                    """);
            repo.commit("build.gradle.kts", """
                    plugins { alias(libs.plugins.spring.boot) apply false }
                    java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
                    """);
            repo.commit("gradle/libs.versions.toml", """
                    [versions]
                    spring-boot = "4.2.1"
                    errorprone = "2.54.0"
                    [libraries]
                    archunit = "com.tngtech.archunit:archunit-junit5:1.5.1"
                    [plugins]
                    spring-boot = { id = "org.springframework.boot", version.ref = "spring-boot" }
                    """);
            repo.commit("gradlew", "");
            contains(repo.project().out, "Gradle", "Java 21", "Spring Boot 4.2.1",
                    "api, domain, libs/money", "Error Prone", "ArchUnit", "./gradlew check");
        });
        test("project: a libGDX game with a Java version per module", () -> {
            Repo repo = game();
            contains(repo.project().out, "Gradle", "libGDX 1.14.2", "Java 8 in core",
                    "Java 17 in lwjgl3", "core, lwjgl3", "`standards/gdx/README.md`");
        });
        test("project: only the session of a game names the rules and the review for games", () -> {
            String game = game().session().out;
            contains(game, PLUGIN.toString().replace('\\', '/') + "/standards/gdx/README.md",
                    "/kevlar:review-game");
            lacks(game, "${CLAUDE_PLUGIN_ROOT}");
            String shop = repo().commit("pom.xml", SPRING_POM).session().out;
            lacks(shop, "gdx");
            lacks(shop, "review-game");
        });
        test("project: a comment in a Gradle script hides only itself", () -> {
            Repo repo = repo().write("settings.gradle", """
                    plugins {
                      // Finds the JDK, see https://example.com
                      id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
                    }
                    // include 'old'
                    include 'core', 'lwjgl3'
                    """);
            repo.write("core/build.gradle", """
                    /* Tests are
                       in src/test. */
                    // options.release = 8
                    tasks.withType(JavaCompile) { options.release = 17 }
                    dependencies { api "com.badlogicgames.gdx:gdx:$gdxVersion" } // the game
                    """);
            repo.commit("gradle.properties", "# versions\ngdxVersion=1.14.2\n");
            Result result = repo.project();
            contains(result.out, "Gradle, Java 17, libGDX 1.14.2", "core, lwjgl3");
            lacks(result.out, "old");
            lacks(result.out, "Java 8");
        });
        test("project: a file pattern in a Gradle script is not a comment", () -> {
            Repo repo = repo().commit("build.gradle", """
                    sourceSets { main { java { exclude '**/*.txt' } } }
                    java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
                    test { include '**/*Test.class' }
                    jar { exclude '**/' }
                    """);
            contains(repo.project().out, "Java 21");
        });
        test("project: several builds in one repository", () -> {
            Repo repo = repo().commit("api/pom.xml", SPRING_POM);
            repo.commit("batch/settings.gradle", "").commit("batch/build.gradle", "");
            contains(repo.project().out, "api: Maven", "batch: Gradle");
        });
        test("project: a build that cannot be read is named, and does not hide the rules", () -> {
            Repo repo = repo().commit("pom.xml", "<project><broken>");
            Result result = repo.session();
            contains(result.out, "# How to develop", "cannot be read");
        });
        test("project: a pom cannot make it read another file", () -> {
            Repo repo = repo().commit("secret.txt", "TOPSECRET").commit("pom.xml", """
                    <!DOCTYPE project [<!ENTITY x SYSTEM "secret.txt">]>
                    <project><artifactId>a</artifactId>
                    <properties><java.version>&x;</java.version></properties></project>
                    """);
            lacks(repo.project().out, "TOPSECRET");
        });
        test("project: the start of a session stays under 8,000 characters", () -> {
            StringBuilder modules = new StringBuilder("<project><artifactId>p</artifactId><modules>");
            Repo repo = repo();
            for (int i = 0; i < 200; i++) {
                modules.append("<module>a-module-with-a-long-name-").append(i).append("</module>");
            }
            repo.commit("pom.xml", modules.append("</modules></project>").toString());
            Result result = repo.session();
            contains(result.out, "and 188 more");
            isTrue(result.out.length() < 8_000, "it has " + result.out.length() + " characters");
        });
    }

    // The scope of a review

    private void scopeTests() {
        test("scope: the current branch, with new and uncommitted files", () -> {
            Repo repo = maven().git("switch", "-q", "-c", "feat/x");
            repo.commit("core/src/main/java/A.java", "class A {}\nclass C {}\n");
            repo.write("app/src/main/java/New.java", "class New {}\n");
            String out = repo.scope().out;
            contains(out, "since main", "2 files", "git diff ",
                    "core/src/main/java/A.java (changed", "app/src/main/java/New.java (untracked",
                    "Modules: app, core");
        });
        test("scope: the modules that depend on a change, also through others", () -> {
            Repo repo = maven().git("switch", "-q", "-c", "feat/x");
            repo.commit("core/src/main/java/A.java", "class A { int x; }\n");
            contains(repo.scope().out, "Modules: core", "Depend on them: app, web");
        });
        test("scope: the parent pom reaches every module", () -> {
            Repo repo = maven().git("switch", "-q", "-c", "chore/x");
            repo.write("pom.xml", repo.read("pom.xml").replace("<version>1<", "<version>2<"));
            contains(repo.scope().out, "Every module below it builds with pom.xml");
        });
        test("scope: Gradle modules, with three ways to name a dependency", () -> {
            Repo repo = repo().commit("settings.gradle.kts",
                    "include(\":core\", \":my-lib\", \":a\", \":b\", \":c\")\n");
            repo.commit("core/build.gradle.kts", "").commit("my-lib/build.gradle.kts", "");
            repo.commit("a/build.gradle.kts", "dependencies { implementation(project(\":core\")) }");
            repo.commit("b/build.gradle", "dependencies { api project(path: ':core') }");
            repo.commit("c/build.gradle.kts", "dependencies { implementation(projects.myLib) }");
            repo.git("switch", "-q", "-c", "feat/x").commit("core/A.java", "class A {}\n");
            contains(repo.scope().out, "Modules: core", "Depend on them: a, b");
            repo.commit("my-lib/B.java", "class B {}\n");
            contains(repo.scope().out, "Depend on them: a, b, c");
        });
        test("scope: a comment in a Gradle script hides only itself", () -> {
            Repo repo = game();
            repo.commit("lwjgl3/build.gradle", """
                    // The desktop version
                    sourceSets { main { resources { exclude '**/*.txt' } } }
                    // implementation project(':old')
                    dependencies { implementation project(':core') }
                    test { include '**/*Test.class' }
                    """);
            Result result = repo.git("checkout", "-q", "-b", "feat/x")
                    .commit("core/src/main/java/A.java", "class A {}\n").scope();
            contains(result.out, "lwjgl3");
        });
        test("scope: a path covers all of its files", () -> {
            Repo repo = maven();
            String out = repo.scope("core").out;
            contains(out, "All of core", "core/pom.xml (whole)", "Modules: core");
            lacks(out, "git diff", "app/pom.xml");
        });
        test("scope: a branch and a range", () -> {
            Repo repo = maven().git("switch", "-q", "-c", "feat/x");
            repo.commit("app/src/main/java/D.java", "class D {}\n").git("switch", "-q", "main");
            contains(repo.scope("feat/x").out, "feat/x since main", "D.java (added", "check out");
            contains(repo.scope("main..feat/x").out, "D.java (added, 1 new or changed line)");
            contains(repo.scope("main...feat/x").out, "D.java (added");
        });
        test("scope: renamed, copied and deleted files", () -> {
            Repo repo = maven().git("switch", "-q", "-c", "refactor/x");
            repo.git("mv", "core/src/main/java/A.java", "core/src/main/java/Renamed.java");
            repo.git("rm", "-q", "app/src/main/java/B.java");
            contains(repo.scope().out, "Renamed.java (renamed from core/src/main/java/A.java",
                    "app/src/main/java/B.java (deleted");
        });
        test("scope: a released migration that changed is named", () -> {
            Repo repo = maven();
            String folder = "app/src/main/resources/db/migration/";
            repo.commit(folder + "V1__a.sql", "create table a (id int);\n");
            repo.git("switch", "-q", "-c", "feat/x");
            repo.commit(folder + "V1__a.sql", "create table a (id bigint);\n");
            repo.commit(folder + "V2__b.sql", "create table b (id int);\n");
            String out = repo.scope().out;
            contains(out, "SQL migrations: V1__a.sql, V2__b.sql",
                    "already on main, and changed here: V1__a.sql");
        });
        test("scope: names with spaces and accents", () -> {
            Repo repo = maven().git("switch", "-q", "-c", "docs/x");
            repo.commit("docs/été à la mer.md", "x\n");
            contains(repo.scope().out, "docs/été à la mer.md (added");
        });
        test("scope: a target that does not exist is an error", () -> {
            Result result = maven().scope("nothing-like-this");
            equal(1, result.exit);
            contains(result.err, "nothing-like-this");
        });
        test("scope: a repository without a build", () -> {
            Repo repo = repo().commit("a.txt", "one").git("switch", "-q", "-c", "feat/x");
            repo.commit("a.txt", "two");
            String out = repo.scope().out;
            contains(out, "a.txt (changed");
            lacks(out, "Modules:");
        });
        test("scope: the default branch of origin is the base", () -> {
            Repo repo = maven().withOrigin("main").commit("core/src/main/java/A.java", "class A2 {}\n");
            contains(repo.scope().out, "since origin/main", "A.java (changed");
        });
    }

    // The permission to read the pages of the plugin

    private void allowTests() {
        test("allow: a page of the plugin", () -> {
            for (String page : List.of("standards/develop.md", "standards/java/testing.md", "skills/review/SKILL.md",
                    "standards/../skills/debug/SKILL.md")) {
                contains(allow("Read", PLUGIN.resolve(page).toString()),
                        "\"hookEventName\":\"PermissionRequest\"", "\"behavior\":\"allow\"");
            }
        });
        test("allow: everything else is left to the user", () -> {
            Path outside = Files.writeString(Files.createTempFile(work, "secret", ".md"), "x");
            for (Path file : List.of(outside, ROOT.resolve("README.md"), PLUGIN.resolve("scripts/Guard.java"),
                    PLUGIN.resolve("standards/../../../README.md"), PLUGIN.resolve("standards/missing.md"),
                    PLUGIN.resolve("standards"), Path.of("standards/develop.md"))) {
                equal(file + ": ", file + ": " + allow("Read", file.toString()));
            }
            String page = PLUGIN.resolve("standards/develop.md").toString();
            for (String tool : List.of("Edit", "Write", "mcp__files__Read")) {
                equal(tool + ": ", tool + ": " + allow(tool, page));
            }
        });
        test("allow: a link does not lead out of the plugin, or into it", () -> {
            Path root = Files.createDirectories(work.resolve("linked/standards")).getParent();
            Path outside = Files.createDirectories(work.resolve("outside"));
            Files.writeString(outside.resolve("page.md"), "x");
            Files.writeString(root.resolve("standards/page.md"), "x");
            contains(script("Allow", work, permission("Read", root.resolve("standards/page.md").toString()),
                    root.toString()).out, "allow");
            Path out = root.resolve("standards/out");
            Path in = outside.resolve("in");
            link(out, outside);
            link(in, root.resolve("standards"));
            // The second one shows that the name must be in the plugin too, not only the real path.
            try {
                for (Path file : List.of(out.resolve("page.md"), in.resolve("page.md"))) {
                    equal(true, Files.isRegularFile(file));
                    equal("", script("Allow", work, permission("Read", file.toString()), root.toString()).out);
                }
            } finally {
                // The links form a circle, which the end of the tests cannot delete.
                Files.delete(out);
                Files.delete(in);
            }
        });
        test("allow: an input that it cannot read prints nothing", () -> {
            for (String input : List.of("", "{}", "[1]", "{\"tool_name\":\"Read\",\"tool_input\":{}}",
                    "{\"tool_name\":\"Read\",\"tool_input\":{\"file_path\":\"a\\u0000b\"}}")) {
                Result result = script("Allow", work, input, PLUGIN.toString());
                equal(input + "0", input + result.out + result.exit);
            }
        });
    }

    /** Links to a folder. Windows allows everyone to create a junction, but not a symbolic link. */
    private void link(Path link, Path folder) throws IOException {
        if (System.getProperty("os.name").startsWith("Windows")) {
            equal(0, execute(work, "", "cmd", "/c", "mklink", "/J", link.toString(), folder.toString()).exit);
        } else {
            Files.createSymbolicLink(link, folder);
        }
    }

    private String allow(String tool, String file) {
        return script("Allow", work, permission(tool, file), PLUGIN.toString().replace('\\', '/')).out;
    }

    private static String permission(String tool, String file) {
        return "{\"session_id\":\"s\",\"cwd\":\"/x\",\"hook_event_name\":\"PermissionRequest\",\"tool_name\":"
                + json(tool) + ",\"tool_input\":{\"file_path\":" + json(file) + ",\"limit\":20}}";
    }

    // The check when Claude stops

    private void finishTests() {
        test("finish: a Java change that nothing tested sends Claude back", () -> {
            Result result = new Turn(maven()).edits(1, "core/src/main/java/A.java").stop();
            contains(result.out, "\"decision\":\"block\"", "core/src/main/java/A.java", "tests");
        });
        test("finish: a change that was tested afterwards is fine", () -> {
            for (String command : List.of("./mvnw -q test -Dtest=ATest", "mvn verify", ".\\mvnw.cmd verify",
                    "cd core && ../gradlew :core:check", "./gradlew test --tests '*ATest'",
                    "JAVA_HOME=/jdk ./mvnw -q -pl core -am test", "gradle integrationTest",
                    "JAVA_HOME=\"/c/Program Files/JetBrains/IntelliJ IDEA/jbr\" ./gradlew test",
                    "MAVEN_OPTS=\"-Xmx2g -Xss4m\" ./mvnw verify", "\"/c/Program Files/maven/bin/mvn\" test",
                    "bash -lc \"./mvnw test\"", "xvfb-run -a ./gradlew test", "mvn integration-test",
                    "for i in 1 2 3; do ./gradlew test; done", "if ! ./mvnw -q test; then echo no; fi",
                    "timeout -k 5 300 ./gradlew test", "./mvnw \\\n  -q test", "mvn verify -DskipTests=false",
                    "cat > a.txt <<'EOF'\nit's here\nEOF\n./mvnw test", "make test", "just check",
                    "docker compose run app ./gradlew test", "./scripts/run-tests.sh", "make test-unit",
                    "# Let's run the tests\n./mvnw test", "echo don\\'t; ./mvnw test",
                    "docker compose run --rm app sh -c \"mvn test\"", "timeout 300 bash -c './mvnw test'",
                    "python3 - <<'EOF' && ./mvnw -q test\np = 'A.java'\nEOF",
                    "MVN=\"/c/Program Files/maven/bin/mvn\"; \"$MVN\" -q test", "\"${GRADLE}\" check",
                    "MAVEN=/opt/maven/bin/mvn; \"$MAVEN\" -q test", "${MVN:-mvn} verify", "& $mvnCmd test",
                    "powershell -ExecutionPolicy Bypass -File ./run-tests.ps1", "timeout 300 ./run-tests.sh")) {
                Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java").runs(2, 3, command);
                equal(command + ": ", command + ": " + turn.stop().out);
            }
        });
        test("finish: a command that runs no test does not count", () -> {
            for (String command : List.of("git commit -m 'fix: run ./mvnw verify in CI'", "./mvnw compile",
                    "./gradlew spotlessCheck", "./mvnw verify -DskipTests", "./gradlew build -x test",
                    "git commit -m 'fix: x\n\n./mvnw verify passes\n'", "git log --grep test", "ls build",
                    "# ./mvnw test", "make checkout",
                    "git commit -F - <<'EOF'\nfix: x\n\n./mvnw verify passes\nEOF")) {
                Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java").runs(2, 3, command);
                contains(command + ": " + turn.stop().out, "block");
            }
        });
        test("finish: a change after the last test counts", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java").runs(2, 3, "./mvnw test");
            contains(turn.edits(4, "web/src/main/java/C.java").stop().out, "block", "C.java");
        });
        test("finish: a file that the build itself formats was tested", () -> {
            Turn turn = new Turn(maven()).runs(1, 5, "./gradlew spotlessApply check");
            equal("", turn.changes(3, "core/src/main/java/A.java").stop().out);
        });
        test("finish: a change by a command counts, also after a commit", () -> {
            Turn turn = new Turn(maven()).runs(1, 3, "sed -i s/a/b/ core/src/main/java/A.java && git diff");
            turn.changes(2, "core/src/main/java/A.java");
            contains(turn.stop().out, "block");
            turn.repo.git("add", "-A").git("commit", "-q", "-m", "fix: x");
            contains(turn.stop().out, "block");
        });
        test("finish: a file that git writes again is not a change", () -> {
            Turn merged = new Turn(maven()).edits(1, "core/src/main/java/A.java").runs(2, 3, "./mvnw test");
            merged.runs(4, 6, "git switch main && git merge --no-ff feat/x && ls");
            equal("", merged.changes(5, "core/src/main/java/A.java").stop().out);
            for (String command : List.of("git stash pop", "cd web && git pull --rebase", "git checkout A.java",
                    "GIT_EDITOR=true git rebase --continue", "git add A.java && git commit -m 'fix: x'",
                    "google-java-format -i A.java")) {
                Turn turn = new Turn(maven()).runs(1, 3, command);
                equal(command, command + turn.changes(2, "core/src/main/java/A.java").stop().out);
            }
        });
        test("finish: formatting after the last test is not a change", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java").runs(2, 3, "./mvnw test");
            turn.runs(4, 6, "./mvnw -q spotless:apply").changes(5, "core/src/main/java/A.java");
            equal("", turn.stop().out);
            contains(new Turn(maven()).edits(1, "core/src/main/java/A.java")
                    .runs(2, 3, "./gradlew spotlessApply").stop().out, "block");
        });
        test("finish: an agent that ran no test after the change does not count as a test", () -> {
            Turn turn = new Turn(maven());
            turn.starts(1, 2).runs(1, 2, "./mvnw test");
            turn.edits(3, "core/src/main/java/A.java");
            turn.starts(4, 6).uses(5, 5, "Read", "{\"file_path\":\"A.java\"}");
            contains(turn.stop().out, "block", "A.java");
        });
        test("finish: the last test of all agents counts", () -> {
            Turn turn = new Turn(maven());
            turn.starts(1, 2).runs(1, 2, "./mvnw test");
            turn.edits(3, "core/src/main/java/A.java");
            turn.starts(4, 7).runs(5, 6, "./mvnw test");
            turn.starts(1, 2).runs(1, 2, "./mvnw test");
            equal("", turn.stop().out);
        });
        test("finish: a test counts if an agent from an earlier turn ran it", () -> {
            Turn turn = new Turn(maven());
            Turn agent = turn.starts(-5, -4);
            turn.edits(1, "core/src/main/java/A.java").uses(2, 2, "SendMessage", "{}");
            contains(turn.stop().out, "block");
            agent.runs(3, 4, "./mvnw test");
            equal("", turn.stop().out);
        });
        test("finish: an agent whose transcript is missing counts as a test", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            equal("", turn.uses(2, 3, "Agent", "{\"prompt\":\"run the tests\"}").stop().out);
            turn.starts(4, 5);
            equal("", turn.stop().out);
            contains(turn.edits(6, "core/src/main/java/A.java").stop().out, "block");
        });
        test("finish: an agent whose transcript has an unknown format counts as a test", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            Turn agent = turn.starts(2, 3);
            contains(turn.stop().out, "block");
            agent.lines.replaceAll((minute, line) -> new StringBuilder("{\"version\":2}\n"));
            equal("", turn.stop().out);
        });
        test("finish: a workflow counts as a test, because its agents are not visible", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            equal("", turn.uses(2, 2, "Workflow", "{\"name\":\"x\"}").stop().out);
        });
        test("finish: an agent that did not start is not a test", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            contains(turn.fails(2, "Agent", "{\"prompt\":\"run the tests\"}").stop().out, "block");
        });
        test("finish: an agent that changed code without a test is sent back itself", () -> {
            Turn turn = new Turn(maven());
            Turn agent = turn.starts(1, 9).edits(2, "core/src/main/java/A.java");
            contains(turn.stop(agent).out, "block", "core/src/main/java/A.java");
            equal("", turn.stop().out);
            agent.runs(3, 4, "./mvnw test");
            equal("", turn.stop(agent).out);
        });
        test("finish: nobody is sent back for a file that another one edits meanwhile", () -> {
            Turn turn = new Turn(maven()).runs(1, 9, "find . -name '*.java' | xargs grep -n x");
            Turn reader = turn.starts(1, 9).runs(2, 8, "java Scope.java main..HEAD");
            Turn writer = turn.starts(1, 9).edits(4, "core/src/main/java/A.java");
            equal("", turn.stop(reader).out);
            equal("", turn.stop().out);
            contains(turn.stop(writer).out, "block", "A.java");
            Turn main = new Turn(maven());
            Turn agent = main.starts(1, 9).runs(2, 8, "cat A.java");
            equal("", main.edits(4, "core/src/main/java/A.java").stop(agent).out);
            contains(main.stop().out, "block", "A.java");
        });
        test("finish: a command that changes a file after the edit of another one counts", () -> {
            Turn turn = new Turn(maven());
            turn.starts(1, 2).edits(1, "core/src/main/java/A.java").runs(2, 2, "./mvnw test");
            turn.runs(3, 5, "sed -i s/a/b/ core/src/main/java/A.java");
            contains(turn.changes(4, "core/src/main/java/A.java").stop().out, "block", "A.java");
        });
        test("finish: an agent needs its own test, or one of an agent below it", () -> {
            Turn turn = new Turn(maven());
            Turn agent = turn.starts(1, 9).edits(2, "core/src/main/java/A.java");
            turn.starts(1, 9).runs(3, 4, "./mvnw -pl web test");
            Turn below = agent.starts(3, 8).starts(4, 7);
            contains(turn.stop(agent).out, "block");
            below.runs(5, 6, "./mvnw test");
            equal("", turn.stop(agent).out);
        });
        test("finish: an agent is not sent back while an agent below it works", () -> {
            Turn turn = new Turn(maven());
            Turn agent = turn.starts(1, 1).edits(2, "core/src/main/java/A.java");
            Turn sibling = turn.starts(1, 1);
            Turn below = agent.starts(3, 3);
            turn.working.addAll(List.of(agent, sibling, below));
            equal("", turn.stop(agent).out);
            turn.working.remove(below);
            contains(turn.stop(agent).out, "block");
        });
        test("finish: an agent is sent back twice at most, and only after a change", () -> {
            Turn turn = new Turn(maven());
            Turn agent = turn.starts(1, 9).edits(2, "core/src/main/java/A.java").reminder(3);
            equal("", turn.stop(agent).out);
            contains(turn.stop(agent.edits(4, "core/src/main/java/A.java")).out, "block");
            equal("", turn.stop(agent.reminder(5).edits(6, "core/src/main/java/A.java")).out);
        });
        test("finish: an agent that works in a worktree of its own", () -> {
            Repo repo = maven();
            Turn turn = new Turn(repo);
            Path folder = repo.folder.resolve(".claude/worktrees/one");
            repo.git("worktree", "add", "-q", folder.toString());
            Turn agent = turn.starts(1, 9).edits(2, ".claude/worktrees/one/core/src/main/java/A.java");
            Result result = script("Finish", folder, turn.input(".claude/worktrees/one", agent));
            contains(result.out, "block", " core/src/main/java/A.java");
        });
        test("finish: an agent without a transcript is not checked", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            String input = turn.input("").replace("\"Stop\"", "\"SubagentStop\"");
            equal("", script("Finish", turn.repo.folder, input).out);
        });
        test("finish: Claude is not sent back while an agent works in the background", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            Turn agent = turn.starts(2, 2).edits(3, "web/src/main/java/C.java");
            turn.working.add(agent);
            equal("", turn.stop().out);
            contains(turn.stop(agent).out, "block", "C.java");
        });
        test("finish: the report of an agent belongs to the turn that started the agent", () -> {
            for (boolean interactive : List.of(true, false)) {
                Turn turn = new Turn(maven()).edits(-3, "web/src/main/java/C.java");
                Turn agent = turn.edits(1, "core/src/main/java/A.java").starts(2, 2);
                turn.prompt(3, "What is left?").report(5, agent, interactive);
                String out = turn.stop().out;
                contains(out, "block", "A.java");
                lacks(out, "C.java");
                agent.runs(4, 5, "./mvnw test");
                equal("", turn.stop().out);
            }
        });
        test("finish: the report of an agent joins the same turn if another report started the agent", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            turn.report(4, turn.starts(2, 2), true);
            contains(turn.report(6, turn.starts(5, 5), true).stop().out, "block", "A.java");
        });
        test("finish: the report of a resumed agent belongs to the turn that resumed the agent", () -> {
            for (boolean interactive : List.of(true, false)) {
                Turn turn = new Turn(maven());
                Turn agent = turn.starts(1, 1);
                turn.report(2, agent, interactive).prompt(3, "Go on").edits(4, "core/src/main/java/A.java");
                turn.prompt(5, "What did it say?").resumes(6, agent);
                equal("", turn.report(7, agent, interactive).stop().out);
                turn.reminder(8).reminder(9).prompt(10, "Fix it").edits(11, "web/src/main/java/C.java");
                turn.resumes(12, agent).report(13, agent, interactive);
                contains(turn.stop().out, "block", "C.java");
            }
        });
        test("finish: a new prompt starts a new turn, also after the report of an agent", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            turn.report(3, turn.starts(2, 2), true).prompt(4, "Thanks");
            equal("", turn.uses(5, 5, "Read", "{}").stop().out);
            contains(turn.edits(6, "core/src/main/java/A.java").stop().out, "block");
        });
        test("finish: a report that arrives together with a prompt does not join two turns", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            turn.prompt(4, "What is left?").line(4, "user", "\"content\":\"" + reportOf("b1") + "\"", "");
            equal("", turn.stop().out);
            equal("", turn.report(5, "b2").stop().out);
            contains(turn.edits(6, "web/src/main/java/C.java").report(7, "b3").stop().out, "block", "C.java");
        });
        test("finish: a prompt that the transcript does not have prints nothing", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            equal("", script("Finish", turn.repo.folder, turn.input("").replace("\"now\"", "\"new\"")).out);
        });
        test("finish: a file that the user saves meanwhile does not count", () -> {
            Turn turn = new Turn(maven()).runs(1, 1, "git log").runs(2, 9, "gh run watch 12 --exit-status");
            equal("", turn.changes(5, "core/src/main/java/A.java").stop().out);
        });
        test("finish: a change that was undone does not count", () -> {
            Repo repo = maven();
            String old = repo.read("core/src/main/java/A.java");
            Turn turn = new Turn(repo).edits(1, "core/src/main/java/A.java");
            repo.write("core/src/main/java/A.java", old);
            equal("", turn.stop().out);
        });
        test("finish: an edit that failed is not a change", () -> {
            Turn turn = new Turn(maven());
            String file = turn.repo.folder.resolve("core/src/main/java/A.java").toString();
            equal("", turn.fails(1, "Edit", "{\"file_path\":" + json(file) + "}").stop().out);
        });
        test("finish: an edit outside of the project does not count", () -> {
            Path other = maven().folder.resolve("core/src/main/java/A.java");
            Turn turn = new Turn(maven()).uses(1, 1, "Edit", "{\"file_path\":" + json(other.toString()) + "}");
            equal("", turn.stop().out);
        });
        test("finish: a project without git", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            Files.move(turn.repo.folder.resolve(".git"), turn.repo.folder.resolve("no-git"));
            contains(turn.stop().out, "block", " core/src/main/java/A.java");
        });
        test("finish: tests that another tool runs count", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            equal("", turn.uses(2, 3, "mcp__ide__run_tests", "{\"name\":\"A\"}").stop().out);
            turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            contains(turn.uses(2, 3, "mcp__ide__run", "{\"name\":\"Main\"}").stop().out, "block");
            equal("", turn.uses(4, 5, "mcp__ide__run", "{\"name\":\"ATest\"}").stop().out);
        });
        test("finish: changes from before the prompt are not Claude's", () -> {
            Turn turn = new Turn(maven()).changes(-5, "core/src/main/java/A.java");
            equal("", turn.runs(1, 1, "git status").stop().out);
        });
        test("finish: a turn that only reads is not checked", () -> {
            Turn turn = new Turn(maven()).uses(1, 1, "Read", "{\"file_path\":\"A.java\"}");
            equal("", turn.changes(2, "core/src/main/java/A.java").stop().out);
        });
        test("finish: only Java files of a build are checked", () -> {
            equal("", new Turn(maven()).edits(1, "README.md").stop().out);
            Repo scripts = repo().commit("a.txt", "one");
            equal("", new Turn(scripts).edits(1, "scripts/A.java").stop().out);
        });
        test("finish: Claude is not sent back again if it changed nothing since", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java").reminder(2);
            equal("", turn.stop().out);
            contains(turn.edits(3, "core/src/main/java/A.java").stop().out, "block");
        });
        test("finish: Claude is sent back twice at most", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java").reminder(2);
            turn.edits(3, "core/src/main/java/A.java").reminder(4);
            equal("", turn.edits(5, "core/src/main/java/A.java").stop().out);
        });
        test("finish: it stays silent if Claude Code says that it was sent back, but the transcript does not", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            String input = turn.input("").replaceFirst("\\{", "{\"stop_hook_active\":true,");
            equal("", script("Finish", turn.repo.folder, input).out);
            turn.reminder(2).edits(3, "core/src/main/java/A.java");
            input = turn.input("").replaceFirst("\\{", "{\"stop_hook_active\":true,");
            contains(script("Finish", turn.repo.folder, input).out, "block");
        });
        test("finish: a transcript with an unknown format prints nothing", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/A.java");
            Path transcript = Files.writeString(Files.createTempFile(work, "session", ".jsonl"),
                    String.join("", turn.lines.values()).replace("\"timestamp\":\"", "\"timestamp\":\"at "));
            Result result = script("Finish", turn.repo.folder, "{\"transcript_path\":" + json(transcript.toString())
                    + ",\"cwd\":" + json(turn.repo.folder.toString()) + ",\"prompt_id\":\"now\"}");
            equal("0 ", result.exit + " " + result.out);
        });
        test("finish: an earlier turn does not count", () -> {
            Turn turn = new Turn(maven());
            turn.runs(-3, -2, "./mvnw test").reminder(-2).reminder(-1);
            contains(turn.edits(1, "core/src/main/java/A.java").stop().out, "block");
        });
        test("finish: names with spaces and accents, from a folder below", () -> {
            Turn turn = new Turn(maven()).edits(1, "core/src/main/java/a b/Été.java");
            Result result = script("Finish", turn.repo.folder.resolve("web"), turn.input("web"));
            contains(result.out, "a b/Été.java");
        });
        test("finish: many files are not all listed", () -> {
            Turn turn = new Turn(maven());
            for (int i = 0; i < 30; i++) {
                turn.edits(1, "core/src/main/java/Type" + i + ".java");
            }
            String out = turn.stop().out;
            contains(out, "more");
            isTrue(out.length() < 1_000, "the message has " + out.length() + " characters");
        });
        test("finish: an input that it cannot use prints nothing", () -> {
            Repo repo = maven();
            for (String input : List.of("", "{}", "{\"cwd\":\"x\",\"prompt_id\":\"p\"}",
                    "{\"transcript_path\":\"missing.jsonl\",\"prompt_id\":\"p\",\"cwd\":\"missing\"}")) {
                Result result = script("Finish", repo.folder, input);
                equal("0 ", result.exit + " " + result.out);
            }
        });
    }

    /** How the report of a background task starts, as a part of a JSON text. */
    private static String reportOf(String task) {
        return "<task-notification>\\n<task-id>" + task + "</task-id>";
    }

    /** A turn of a session. The prompt comes at minute 0, and the turn before it is negative. */
    private final class Turn {
        private final Instant start = Instant.now().minus(Duration.ofHours(1)).truncatedTo(ChronoUnit.MILLIS);
        private final TreeMap<Integer, StringBuilder> lines = new TreeMap<>();
        private final Repo repo;
        private String prompt = "now";
        private int calls;

        /** The turn of the session that this agent belongs to, or the turn itself. */
        private Turn session = this;
        private final List<Turn> agents = new ArrayList<>();
        private final List<Turn> working = new ArrayList<>();
        private String id = "";
        private String about = "";

        Turn(Repo repo) {
            this.repo = repo;
            makeOld();
            line(-10, "user", "\"content\":\"the prompt before\"", "");
            line(0, "user", "\"content\":\"Change it, then run ./mvnw test\"", "");
        }

        private Turn(Turn parent, int minute) {
            repo = parent.repo;
            session = parent.session;
            id = "a" + session.agents.size();
            about = "{\"toolUseId\":" + json(parent.nextCall())
                    + (parent == session ? "" : ",\"parentAgentId\":" + json(parent.id)) + "}";
            session.agents.add(this);
            line(minute, "user", "\"content\":\"Do a part of it\"", "");
        }

        /** Starts an agent. The call of a background agent ends at once. */
        Turn starts(int from, int to) {
            Turn agent = new Turn(this, from);
            uses(from, to, "Agent", "{}", "", from != to ? "" : ",\"toolUseResult\":{\"isAsync\":true,"
                    + "\"status\":\"async_launched\",\"agentId\":" + json(agent.id) + "}");
            return agent;
        }

        /** Sends a message to an agent that has ended, so that it works again in the background. */
        Turn resumes(int minute, Turn agent) {
            return uses(minute, minute, "SendMessage", "{}", "", ",\"toolUseResult\":{\"success\":true,"
                    + "\"message\":\"Resuming agent\",\"resumedAgentId\":" + json(agent.id) + "}");
        }

        private String nextCall() {
            return "toolu_" + id + "_" + calls;
        }

        Turn prompt(int minute, String text) {
            prompt = "prompt " + minute;
            line(minute, "user", "\"content\":" + json(text), "");
            return this;
        }

        /** A background agent ends. Claude Code gives its report to Claude as a new prompt. */
        Turn report(int minute, Turn agent, boolean interactive) {
            if (!interactive) {
                return report(minute, agent.id);
            }
            wakes(minute);
            line(minute, "user", "\"content\":\"Another Claude session sent a message:\\nDone\"",
                    ",\"isMeta\":true,\"origin\":{\"kind\":\"peer\",\"from\":" + json(agent.id)
                            + ",\"senderTaskId\":" + json(agent.id) + "}");
            return this;
        }

        /** An agent of a session without a terminal, or a background command, ends. */
        Turn report(int minute, String task) {
            wakes(minute);
            line(minute, "user", "\"content\":\"" + reportOf(task) + "\"", "");
            return this;
        }

        private void wakes(int minute) {
            prompt = "report " + minute;
            line(minute, "user", "\"content\":\"<system-reminder>\\nx\\n</system-reminder>\"", ",\"isMeta\":true");
        }

        /** The files of the sample are new, but the session must see them as older than itself. */
        private void makeOld() {
            try (Stream<Path> files = Files.walk(repo.folder)) {
                for (Path file : files.filter(one -> one.toString().endsWith(".java")).toList()) {
                    Files.setLastModifiedTime(file, FileTime.from(start.minus(Duration.ofDays(1))));
                }
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
            String yesterday = "@" + start.minus(Duration.ofDays(1)).getEpochSecond() + " +0000";
            Result amended = execute(repo.folder, "", Map.of("GIT_COMMITTER_DATE", yesterday),
                    "git", "commit", "-q", "--amend", "--no-edit");
            equal(0, amended.exit);
        }

        private void line(int minute, String type, String message, String more) {
            lines.computeIfAbsent(minute, any -> new StringBuilder())
                    .append("{\"parentUuid\":null,\"promptId\":" + json(minute < 0 ? "old" : prompt)
                            + ",\"type\":" + json(type)
                            + ",\"message\":{" + message + "}" + more + ",\"timestamp\":"
                            + json(start.plus(Duration.ofMinutes(minute)).toString()) + "}\n");
        }

        Turn uses(int from, int to, String tool, String input) {
            return uses(from, to, tool, input, "", "");
        }

        Turn fails(int minute, String tool, String input) {
            return uses(minute, minute, tool, input, ",\"is_error\":true", "");
        }

        private Turn uses(int from, int to, String tool, String input, String result, String more) {
            String call = nextCall();
            calls++;
            line(from, "assistant", "\"content\":[{\"type\":\"tool_use\",\"id\":" + json(call)
                    + ",\"name\":" + json(tool) + ",\"input\":" + input + "}]", "");
            line(to, "user", "\"content\":[{\"tool_use_id\":" + json(call)
                    + ",\"type\":\"tool_result\",\"content\":\"done\"" + result + "}]", more);
            return this;
        }

        Turn runs(int from, int to, String command) {
            return uses(from, to, "Bash", "{\"command\":" + json(command) + ",\"description\":\"x\"}");
        }

        Turn edits(int minute, String path) {
            changes(minute, path);
            String file = repo.folder.resolve(path).toString();
            uses(minute, minute, "Edit", "{\"replace_all\":false,\"file_path\":" + json(file) + "}");
            // Real transcripts also contain copies of the requests, which have no time.
            lines.get(minute).append("{\"type\":\"api-request-blob\",\"message\":{\"content\":[{\"type\":\"tool_use\","
                    + "\"id\":\"toolu_x\",\"name\":\"Edit\",\"input\":{\"file_path\":\"x\"}}]}}\n");
            return this;
        }

        Turn changes(int minute, String path) {
            try {
                repo.write(path, "// " + minute + "\n");
                Files.setLastModifiedTime(repo.folder.resolve(path),
                        FileTime.from(start.plus(Duration.ofMinutes(minute))));
                return this;
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }

        Turn reminder(int minute) {
            line(minute, "user", "\"content\":\"Stop hook feedback:\\nKevlar: no test ran\"",
                    ",\"isMeta\":true");
            return this;
        }

        String input(String folder) {
            return input(folder, null);
        }

        /** The input of the hook at the end of this agent, or at the end of the turn if it is null. */
        String input(String folder, Turn ending) {
            try {
                Path transcript = Files.createTempFile(work, "session", ".jsonl");
                Files.writeString(transcript, String.join("", lines.values()));
                String event = ",\"hook_event_name\":\"Stop\"";
                for (Turn agent : agents) {
                    Path all = work.resolve(transcript.getFileName().toString().replace(".jsonl", ""));
                    Path file = Files.createDirectories(all.resolve("subagents"))
                            .resolve("agent-" + agent.id + ".jsonl");
                    Files.writeString(file, String.join("", agent.lines.values()));
                    Files.writeString(file.resolveSibling("agent-" + agent.id + ".meta.json"), agent.about);
                    if (agent == ending) {
                        event = ",\"agent_id\":" + json(agent.id) + ",\"hook_event_name\":\"SubagentStop\""
                                + ",\"agent_transcript_path\":" + json(file.toString());
                    }
                }
                // A background command never keeps the script from checking the turn.
                StringBuilder tasks = new StringBuilder(
                        "[{\"id\":\"b1\",\"type\":\"shell\",\"status\":\"running\"}");
                for (Turn agent : working) {
                    tasks.append(",{\"id\":" + json(agent.id) + ",\"type\":\"subagent\",\"status\":\"running\"}");
                }
                return "{\"transcript_path\":" + json(transcript.toString()) + ",\"cwd\":"
                        + json(repo.folder.resolve(folder).toString()) + ",\"prompt_id\":" + json(prompt)
                        + event + ",\"background_tasks\":" + tasks + "]}";
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }

        Result stop() {
            return stop(null);
        }

        Result stop(Turn agent) {
            Result result = script("Finish", repo.folder, input("", agent));
            equal("0 ", result.exit + " " + result.err);
            return result;
        }
    }

    // The plugins themselves

    private void pluginTests() {
        for (String script : SCRIPTS) {
            test("source: " + script + ".java runs without being compiled first", () -> {
                Repo repo = maven();
                Path source = PLUGIN.resolve("scripts/" + script + ".java");
                String input = "{\"cwd\":\"x\",\"tool_name\":\"Bash\",\"tool_input\":{\"command\":\"ls\"}}";
                Result result = execute(repo.folder, input, java(), source.toString());
                equal(0, result.exit);
                equal("", result.err);
            });
        }
        test("plugins: each path that a page or a skill names exists", () -> {
            List<String> missing = new ArrayList<>();
            var reference = java.util.regex.Pattern.compile(
                    "\\$\\{CLAUDE_(PLUGIN_ROOT|SKILL_DIR)}/([\\w./-]*[\\w/])");
            var link = java.util.regex.Pattern.compile("]\\(([^)#:\\s]+)(#[^)\\s]*)?\\)");
            for (Path page : pages()) {
                String text = Files.readString(page);
                Path plugin = ROOT.resolve(ROOT.relativize(page).subpath(0, 2));
                for (var found = reference.matcher(text); found.find(); ) {
                    Path base = found.group(1).equals("PLUGIN_ROOT") ? plugin : page.getParent();
                    if (!Files.exists(base.resolve(found.group(2)))) {
                        missing.add(ROOT.relativize(page) + ": " + found.group());
                    }
                }
                for (var found = link.matcher(text); found.find(); ) {
                    if (!Files.exists(page.getParent().resolve(found.group(1)))) {
                        missing.add(ROOT.relativize(page) + ": " + found.group(1));
                    }
                }
            }
            equal(List.of(), missing);
        });
        test("plugins: each page that develop.md lists exists", () -> {
            Path standards = PLUGIN.resolve("standards");
            var listed = java.util.regex.Pattern.compile("(?m)^\\| `([^`]+\\.md)`")
                    .matcher(Files.readString(standards.resolve("develop.md")));
            List<String> missing = new ArrayList<>();
            int pages = 0;
            while (listed.find()) {
                pages++;
                if (!Files.exists(standards.resolve(listed.group(1)))) {
                    missing.add(listed.group(1));
                }
            }
            equal(List.of(), missing);
            isTrue(pages > 5, "develop.md lists only " + pages + " pages");
        });
        test("plugins: each link to a heading finds it", () -> {
            List<String> missing = new ArrayList<>();
            var link = java.util.regex.Pattern.compile("]\\(([^)#:\\s]*)#([^)\\s]+)\\)");
            for (Path page : pages()) {
                for (var found = link.matcher(Files.readString(page)); found.find(); ) {
                    Path target = found.group(1).isEmpty()
                            ? page : page.getParent().resolve(found.group(1));
                    if (Files.exists(target) && !anchors(target).contains(found.group(2))) {
                        missing.add(ROOT.relativize(page) + ": " + found.group());
                    }
                }
            }
            equal(List.of(), missing);
        });
        test("plugins: the reviewer cannot edit files or start other agents", () -> {
            String reviewer = Files.readString(PLUGIN.resolve("agents/reviewer.md"));
            String tools = reviewer.lines().filter(line -> line.startsWith("tools: ")).findFirst().orElseThrow();
            for (String tool : List.of("Edit", "Write", "Agent", "Task")) {
                lacks(tools, tool);
            }
        });
        test("plugins: the page for the start of a session names the reviewer", () -> {
            // Only this page is printed again after Claude Code has shortened a long session.
            contains(Files.readString(PLUGIN.resolve("standards/develop.md")), "estimated size", "`kevlar:reviewer`");
        });
        test("plugins: Claude asks for the reviewer in the step that shows the plan", () -> {
            String line = "- You may always start the agent `kevlar:reviewer` without asking.";
            String skill = Files.readString(PLUGIN.resolve("skills/implement/SKILL.md"));
            String plan = skill.substring(skill.indexOf("\n## 2. "), skill.indexOf("\n## 4. "));
            contains(plan, line);
            contains(Files.readString(ROOT.resolve("README.md")), line);
        });
        test("plugins: a builder has a worktree of its own and starts no other agents", () -> {
            List<String> builder = Files.readString(PLUGIN.resolve("agents/builder.md")).lines().toList();
            isTrue(builder.contains("isolation: worktree"), "two builders would edit the same folder");
            String refused = builder.stream().filter(line -> line.startsWith("disallowedTools: "))
                    .findFirst().orElseThrow();
            contains(refused, "Agent", "Task", "Workflow");
        });
        test("plugins: each skill and agent that a page names exists", () -> {
            List<String> missing = new ArrayList<>();
            var name = java.util.regex.Pattern.compile("\\bkevlar:([a-z][a-z-]*[a-z])");
            List<Path> pages = new ArrayList<>(pages());
            pages.add(ROOT.resolve("README.md"));
            for (Path page : pages) {
                for (var found = name.matcher(Files.readString(page)); found.find(); ) {
                    if (!Files.exists(PLUGIN.resolve("skills/" + found.group(1) + "/SKILL.md"))
                            && !Files.exists(PLUGIN.resolve("agents/" + found.group(1) + ".md"))) {
                        missing.add(ROOT.relativize(page) + ": " + found.group());
                    }
                }
            }
            equal(List.of(), missing);
        });
        test("plugins: no page refers to a step of another page by its number", () -> {
            List<String> numbers = new ArrayList<>();
            var step = java.util.regex.Pattern.compile("\\bsteps? \\d+ (of|in) (\\[|`|the skill|\\$)[^.\\n]*");
            for (Path page : pages()) {
                for (var found = step.matcher(Files.readString(page)); found.find(); ) {
                    numbers.add(ROOT.relativize(page) + ": " + found.group());
                }
            }
            equal(List.of(), numbers);
        });
        test("plugins: no skill is longer than 500 lines", () -> {
            for (Path page : pages()) {
                if (page.endsWith("SKILL.md")) {
                    long lines = Files.readString(page).lines().count();
                    isTrue(lines <= 500, ROOT.relativize(page) + " has " + lines + " lines");
                }
            }
        });
    }

    private static List<Path> pages() throws IOException {
        try (Stream<Path> files = Files.walk(ROOT.resolve("plugins"))) {
            return files.filter(file -> file.toString().endsWith(".md"))
                    .filter(file -> !file.toString().contains("evals"))
                    .sorted()
                    .toList();
        }
    }

    /** The anchors that GitHub gives to the headings of a page. */
    private static List<String> anchors(Path page) throws IOException {
        return Files.readString(page).lines()
                .filter(line -> line.startsWith("#"))
                .map(line -> line.replaceFirst("^#+ ", "").toLowerCase(java.util.Locale.ROOT)
                        .replaceAll("[^\\p{L}\\p{N} _-]", "").replace(' ', '-'))
                .toList();
    }

    // Sample projects

    private static final String SPRING_POM = """
            <?xml version="1.0" encoding="UTF-8"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <parent>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-starter-parent</artifactId>
                <version>4.1.4</version>
              </parent>
              <artifactId>shop</artifactId>
              <properties><java.version>21</java.version></properties>
            </project>
            """;

    private static String modulePom(String name, String... needs) {
        StringBuilder pom = new StringBuilder("<project><parent><groupId>g</groupId>"
                + "<artifactId>parent</artifactId><version>1</version></parent><artifactId>" + name
                + "</artifactId><dependencies>");
        for (String need : needs) {
            pom.append("<dependency><groupId>g</groupId><artifactId>").append(need)
                    .append("</artifactId></dependency>");
        }
        return pom.append("</dependencies></project>").toString();
    }

    /** The module `web` depends on `app`, which depends on `core`. */
    private Repo maven() {
        Repo repo = repo().write("pom.xml", """
                <project><groupId>g</groupId><artifactId>parent</artifactId><version>1</version>
                <packaging>pom</packaging>
                <modules><module>core</module><module>app</module><module>web</module></modules>
                </project>
                """);
        repo.write("core/pom.xml", modulePom("core")).write("app/pom.xml", modulePom("app", "core"));
        repo.write("web/pom.xml", modulePom("web", "app"));
        repo.write("core/src/main/java/A.java", "class A {}\n");
        return repo.commit("app/src/main/java/B.java", "class B {}\n");
    }

    private Repo game() {
        Repo repo = repo().write("settings.gradle", "include 'core',\n        'lwjgl3'\n");
        repo.write("gradle.properties", "gdxVersion=1.14.2\n");
        repo.write("build.gradle", "// the root\n");
        repo.write("core/build.gradle", """
                java.sourceCompatibility = 8
                dependencies { api "com.badlogicgames.gdx:gdx:$gdxVersion" }
                """);
        return repo.commit("lwjgl3/build.gradle", """
                java.sourceCompatibility = JavaVersion.VERSION_17
                dependencies { implementation project(':core') }
                """);
    }

    // Running things

    private Repo repo() {
        try {
            Path folder = Files.createTempDirectory(work, "a repo ");
            return new Repo(folder).git("init", "-q", "-b", "main");
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    /** A git repository in a temporary folder. Its path contains a space. */
    private final class Repo {
        private final Path folder;

        Repo(Path folder) {
            this.folder = folder;
        }

        Repo git(String... args) {
            Result result = tryGit(args);
            if (result.exit != 0) {
                throw new AssertionError("git " + String.join(" ", args) + ": " + result.err);
            }
            return this;
        }

        Result tryGit(String... args) {
            List<String> command = new ArrayList<>(List.of("git"));
            command.addAll(Arrays.asList(args));
            return execute(folder, "", command.toArray(String[]::new));
        }

        Repo write(String path, String text) {
            try {
                Path file = folder.resolve(path);
                Files.createDirectories(file.getParent());
                Files.writeString(file, text);
                return this;
            } catch (IOException error) {
                throw new UncheckedIOException(error);
            }
        }

        String read(String path) throws IOException {
            return Files.readString(folder.resolve(path));
        }

        Repo commit(String path, String text) {
            return write(path, text).git("add", "-A").git("commit", "-q", "-m", "Change " + path);
        }

        /** Gives the repository a remote that has the same commits. */
        Repo withOrigin(String branch) {
            Path remote = folder.resolveSibling(folder.getFileName() + ".git");
            git("init", "-q", "--bare", "-b", branch, remote.toString());
            git("remote", "add", "origin", remote.toString()).git("push", "-q", "origin", branch);
            return git("remote", "set-head", "origin", branch);
        }

        Result guard(String command) {
            return guardIn(folder, command, "Bash");
        }

        Result project() {
            return script("Project", folder, "");
        }

        Result session() {
            return script("Project", folder, "", "--session", PLUGIN.toString().replace('\\', '/'));
        }

        Result scope(String... target) {
            return script("Scope", folder, "", target);
        }
    }

    private Result guardIn(Path folder, String command, String tool) {
        return script("Guard", work, "{\"cwd\":" + json(folder.toString()) + ",\"tool_name\":"
                + json(tool) + ",\"tool_input\":{\"command\":" + json(command) + "}}");
    }

    private static String json(String text) {
        return '"' + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + '"';
    }

    private Result script(String name, Path folder, String input, String... args) {
        List<String> command =
                new ArrayList<>(List.of(java(), "-cp", classes.toString(), name));
        command.addAll(Arrays.asList(args));
        return execute(folder, input, command.toArray(String[]::new));
    }

    private static String java() {
        return Path.of(System.getProperty("java.home"), "bin", "java").toString();
    }

    private record Result(int exit, String out, String err) {}

    private Result execute(Path folder, String input, String... command) {
        return execute(folder, input, Map.of(), command);
    }

    private Result execute(Path folder, String input, Map<String, String> environment, String... command) {
        try {
            Path out = Files.createTempFile(work, "out", ".txt");
            Path err = Files.createTempFile(work, "err", ".txt");
            Path in = Files.writeString(Files.createTempFile(work, "in", ".txt"), input);
            ProcessBuilder builder = new ProcessBuilder(command).directory(folder.toFile())
                    .redirectInput(in.toFile()).redirectOutput(out.toFile()).redirectError(err.toFile());
            // The settings of the person who runs the tests must not change the results.
            Path settings = work.resolve("gitconfig");
            builder.environment().put("GIT_CONFIG_GLOBAL", settings.toString());
            builder.environment().put("GIT_CONFIG_NOSYSTEM", "1");
            builder.environment().putAll(environment);
            Process process = builder.start();
            if (!process.waitFor(PROCESS_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new AssertionError("too slow: " + String.join(" ", command));
            }
            return new Result(process.exitValue(), text(out), text(err));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(error);
        }
    }

    private static String text(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).replace("\r\n", "\n");
    }

    // Checks

    private static void passes(Result result) {
        equal("", result.err);
        equal(0, result.exit);
        equal("", result.out);
    }

    private static void asks(Result result, String... reasons) {
        decides(result, "ask", reasons);
    }

    private static void denies(Result result, String... reasons) {
        decides(result, "deny", reasons);
    }

    private static void decides(Result result, String decision, String... reasons) {
        equal("", result.err);
        equal(0, result.exit);
        contains(result.out, "\"hookEventName\":\"PreToolUse\"",
                "\"permissionDecision\":\"" + decision + "\"");
        contains(result.out, reasons);
    }

    private static void contains(String text, String... parts) {
        for (String part : parts) {
            isTrue(text.contains(part), "no \"" + part + "\" in:\n" + text);
        }
    }

    private static void lacks(String text, String... parts) {
        for (String part : parts) {
            isTrue(!text.contains(part), "unexpected \"" + part + "\" in:\n" + text);
        }
    }

    private static void equal(Object expected, Object actual) {
        isTrue(expected.equals(actual), "expected <" + expected + ">, got <" + actual + ">");
    }

    private static void isTrue(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    // The runner

    private interface Body {
        void run() throws Exception;
    }

    private void test(String name, Body body) {
        tests.put(name, () -> {
            body.run();
            return null;
        });
    }

    private void compile() throws IOException {
        Files.createDirectories(classes);
        Files.writeString(work.resolve("gitconfig"), """
                [user]
                    name = Tester
                    email = tester@example.com
                [core]
                    autocrlf = false
                    # In the background, git would add and remove files while a test reads the folder.
                    [maintenance]
                    auto = false
                """);
        List<String> args = new ArrayList<>(List.of("--release", "17", "-Xlint:all", "-Werror",
                "-encoding", "UTF-8", "-d", classes.toString()));
        for (String script : SCRIPTS) {
            args.add(PLUGIN.resolve("scripts/" + script + ".java").toString());
        }
        int exit = ToolProvider.getSystemJavaCompiler()
                .run(null, null, null, args.toArray(String[]::new));
        if (exit != 0) {
            throw new IllegalStateException("the scripts do not compile for Java 17");
        }
    }

    private boolean run(String filter) throws InterruptedException {
        ExecutorService threads = Executors.newFixedThreadPool(
                Math.max(2, Runtime.getRuntime().availableProcessors() / 2));
        Map<String, Future<Void>> running = new LinkedHashMap<>();
        tests.forEach((name, body) -> {
            if (name.contains(filter)) {
                running.put(name, threads.submit(body));
            }
        });
        int failed = 0;
        for (Map.Entry<String, Future<Void>> one : running.entrySet()) {
            try {
                one.getValue().get();
            } catch (ExecutionException error) {
                failed++;
                System.out.println("FAILED " + one.getKey() + "\n"
                        + String.valueOf(error.getCause()).indent(4));
            }
        }
        threads.shutdown();
        System.out.println(running.size() - failed + " of " + running.size() + " tests passed");
        return failed == 0 && !running.isEmpty();
    }

    private static void delete(Path folder) throws IOException {
        List<Path> files;
        try (Stream<Path> found = Files.walk(folder)) {
            files = new ArrayList<>(found.sorted(Comparator.reverseOrder()).toList());
        }
        Collections.sort(files, Comparator.reverseOrder());
        for (Path file : files) {
            // Git marks its objects as read-only, and Windows does not delete such files.
            file.toFile().setWritable(true);
            Files.deleteIfExists(file);
        }
    }
}
