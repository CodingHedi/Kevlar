import java.io.File;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Prints the facts of the Java project in the current folder: the build tool, the Java and Spring
 * Boot versions, the modules and the check tools. Prints nothing if there is no Maven or Gradle
 * build.
 *
 * <pre>
 * java Project.java                          prints the facts
 * java Project.java --session PLUGIN_ROOT    prints the rules of develop.md first
 * </pre>
 *
 * <p>In a git repository, it looks in the root and two levels below. Elsewhere, it looks in the
 * current folder and one level below. It reads the build files as text and never runs the build, so
 * it does not see a value that the build computes.
 *
 * <p>It runs on JDK 17 or later, without any library.
 */
public final class Project {

    /** Stands for the folder of the plugin in its pages. */
    private static final String PLUGIN_ROOT = "${CLAUDE_PLUGIN_ROOT}";

    private static final int REPOSITORY_DEPTH = 2;
    private static final int FOLDER_DEPTH = 1;
    private static final int MAX_BUILDS = 5;
    private static final int MAX_NAMES = 12;
    private static final int MAX_PROPERTY_STEPS = 5;
    private static final int BUILD_LOGIC_DEPTH = 8;
    private static final Set<String> SKIPPED =
            Set.of("node_modules", "target", "build", "out", "dist", "bin", "src", "vendor");

    /** Each check tool, and the text that shows it in a build file. */
    private static final Map<String, Pattern> CHECKS = checks();

    private Project() {}

    /**
     * A Maven or Gradle build.
     *
     * @param javaVersions the modules that set each Java version
     * @param problem why the build could not be read, or null
     */
    private record Build(
            Path folder,
            Tool tool,
            Map<Integer, List<String>> javaVersions,
            Optional<String> springBoot,
            Optional<String> libgdx,
            List<String> modules,
            List<String> checks,
            String problem) {}

    private enum Tool {
        MAVEN("Maven", "mvnw", "mvn", "verify"),
        GRADLE("Gradle", "gradlew", "gradle", "check");

        private final String title;
        private final String wrapper;
        private final String program;
        private final String everyCheck;

        Tool(String title, String wrapper, String program, String everyCheck) {
            this.title = title;
            this.wrapper = wrapper;
            this.program = program;
            this.everyCheck = everyCheck;
        }
    }

    public static void main(String[] args) {
        PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        boolean session = args.length == 2 && args[0].equals("--session");
        if (args.length != 0 && !session) {
            System.err.println("project: usage: java Project.java [--session PLUGIN_ROOT]");
            System.exit(2);
        }
        try {
            Path here = Path.of("").toAbsolutePath();
            Path root = repository(here);
            List<Build> builds = root != null
                    ? find(root, REPOSITORY_DEPTH) : find(here, FOLDER_DEPTH);
            if (builds.isEmpty()) {
                return;
            }
            if (session) {
                Path rules = Path.of(args[1], "standards", "develop.md");
                out.println(Files.readString(rules).replace(PLUGIN_ROOT, args[1]));
            }
            String facts = describe(builds, root != null ? root : here);
            out.print(session ? facts.replace(PLUGIN_ROOT, args[1]) : facts.replace(PLUGIN_ROOT + "/", ""));
        } catch (IOException error) {
            System.err.println("project: " + error);
            System.exit(1);
        }
    }

    // The builds

    private static Path repository(Path from) {
        for (Path folder = from; folder != null; folder = folder.getParent()) {
            if (Files.exists(folder.resolve(".git"))) {
                return folder;
            }
        }
        return null;
    }

    private static List<Build> find(Path folder, int depth) throws IOException {
        if (Files.exists(folder.resolve("pom.xml"))) {
            return List.of(new MavenReader(folder).read());
        }
        if (gradleFile(folder, "settings").or(() -> gradleFile(folder, "build")).isPresent()) {
            return List.of(new GradleReader(folder).read());
        }
        if (depth == 0) {
            return List.of();
        }
        List<Path> below;
        try (Stream<Path> found = Files.list(folder)) {
            below = found.filter(Files::isDirectory).filter(Project::isSearched).sorted().toList();
        }
        List<Build> builds = new ArrayList<>();
        for (Path one : below) {
            if (Files.isReadable(one)) {
                builds.addAll(find(one, depth - 1));
            }
        }
        return builds;
    }

    private static boolean isSearched(Path folder) {
        String name = folder.getFileName().toString();
        return !name.startsWith(".") && !SKIPPED.contains(name);
    }

    private static Optional<Path> gradleFile(Path folder, String name) {
        return Stream.of(name + ".gradle.kts", name + ".gradle")
                .map(folder::resolve)
                .filter(Files::isRegularFile)
                .findFirst();
    }

    private static Map<String, Pattern> checks() {
        Map<String, Pattern> checks = new LinkedHashMap<>();
        checks.put("Spotless", Pattern.compile("spotless"));
        checks.put("Error Prone", Pattern.compile("error_?prone"));
        checks.put("NullAway", Pattern.compile("nullaway"));
        checks.put("ArchUnit", Pattern.compile("archunit"));
        checks.put("Checkstyle", Pattern.compile("checkstyle"));
        checks.put("PMD", Pattern.compile("\\bpmd\\b|maven-pmd"));
        checks.put("SpotBugs", Pattern.compile("spotbugs"));
        checks.put("JaCoCo", Pattern.compile("jacoco"));
        checks.put("Sonar", Pattern.compile("sonar"));
        return checks;
    }

    private static List<String> checksIn(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return CHECKS.entrySet().stream()
                .filter(check -> check.getValue().matcher(lower).find())
                .map(Map.Entry::getKey)
                .toList();
    }

    private static void addVersion(Map<Integer, List<String>> versions, String version, String module) {
        // Java 8 can be written 1.8 or 1_8.
        String number = version.strip().replaceFirst("^1[._]", "");
        if (number.matches("\\d{1,2}")) {
            versions.computeIfAbsent(Integer.valueOf(number), any -> new ArrayList<>()).add(module);
        }
    }

    /** Reads a pom and its modules. */
    private static final class MavenReader {
        private final Path folder;
        private final Map<Integer, List<String>> versions = new TreeMap<>();
        private final Map<String, String> properties = new LinkedHashMap<>();
        private final List<String> modules = new ArrayList<>();
        private final Set<Path> seen = new LinkedHashSet<>();
        private final StringBuilder text = new StringBuilder();
        private Optional<String> springBoot = Optional.empty();

        MavenReader(Path folder) {
            this.folder = folder;
        }

        Build read() throws IOException {
            String problem = null;
            try {
                readPom(folder.resolve("pom.xml"), "");
            } catch (SAXException error) {
                problem = error.getMessage();
            }
            String all = text.toString();
            Optional<String> libgdx = all.contains("com.badlogicgames.gdx")
                    ? Optional.of(properties.getOrDefault("gdx.version", "")) : Optional.empty();
            return new Build(folder, Tool.MAVEN, versions, springBoot, libgdx, modules,
                    checksIn(all), problem);
        }

        private void readPom(Path pom, String module) throws IOException, SAXException {
            if (!Files.isRegularFile(pom) || !seen.add(pom.normalize())) {
                return;
            }
            Element project = parse(pom);
            text.append(project.getTextContent()).append('\n');
            child(project, "properties").ifPresent(found -> children(found)
                    .forEach(one -> properties.put(one.getLocalName(), one.getTextContent().strip())));
            readJava(project, module);
            readSpringBoot(project);
            for (String list : List.of("modules", "subprojects")) {
                for (Element one : child(project, list).map(MavenReader::children).orElse(List.of())) {
                    String name = one.getTextContent().strip();
                    String path = module.isEmpty() ? name : module + "/" + name;
                    modules.add(path);
                    Path below = pom.resolveSibling(name);
                    readPom(name.endsWith(".xml") ? below : below.resolve("pom.xml"), path);
                }
            }
        }

        private void readJava(Element project, String module) {
            Optional<Element> own = child(project, "properties");
            Stream<Optional<Element>> places = Stream.concat(
                    Stream.of("maven.compiler.release", "java.version", "maven.compiler.source")
                            .map(name -> own.flatMap(found -> child(found, name))),
                    Stream.of("release", "source").map(name -> compiler(project)
                            .flatMap(found -> child(found, "configuration"))
                            .flatMap(found -> child(found, name))));
            places.flatMap(Optional::stream)
                    .findFirst()
                    .ifPresent(found -> addVersion(versions, value(found), module));
        }

        private static Optional<Element> compiler(Element project) {
            return child(project, "build")
                    .flatMap(build -> child(build, "plugins"))
                    .flatMap(plugins -> children(plugins).stream()
                            .filter(plugin -> has(plugin, "artifactId", "maven-compiler-plugin"))
                            .findFirst());
        }

        private void readSpringBoot(Element project) {
            Stream<Element> parent = child(project, "parent").stream()
                    .filter(found -> has(found, "artifactId", "spring-boot-starter-parent"));
            Stream<Element> imported = child(project, "dependencyManagement")
                    .flatMap(found -> child(found, "dependencies"))
                    .map(MavenReader::children).orElse(List.of()).stream()
                    .filter(found -> has(found, "artifactId", "spring-boot-dependencies"));
            if (springBoot.isEmpty()) {
                springBoot = Stream.concat(parent, imported)
                        .flatMap(found -> child(found, "version").stream())
                        .map(this::value)
                        .findFirst();
            }
        }

        /** The text of an element, with its properties filled in. */
        private String value(Element element) {
            String value = element.getTextContent().strip();
            Pattern property = Pattern.compile("\\$\\{([^}]+)}");
            for (int step = 0; step < MAX_PROPERTY_STEPS && value.contains("${"); step++) {
                value = property.matcher(value).replaceAll(found -> Matcher.quoteReplacement(
                        properties.getOrDefault(found.group(1), found.group())));
            }
            return value;
        }

        private static Element parse(Path pom) throws IOException, SAXException {
            try {
                DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(true);
                // A pom has no DOCTYPE. Refusing it keeps the parser away from other files.
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
                var builder = factory.newDocumentBuilder();
                builder.setErrorHandler(new DefaultHandler());
                String text = new String(Files.readAllBytes(pom), StandardCharsets.UTF_8);
                return builder.parse(new InputSource(new StringReader(text.replace("\uFEFF", ""))))
                        .getDocumentElement();
            } catch (ParserConfigurationException error) {
                throw new IllegalStateException(error);
            }
        }

        private static List<Element> children(Element parent) {
            List<Element> children = new ArrayList<>();
            for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
                if (node instanceof Element element) {
                    children.add(element);
                }
            }
            return children;
        }

        private static Optional<Element> child(Element parent, String name) {
            return children(parent).stream()
                    .filter(one -> name.equals(one.getLocalName()))
                    .findFirst();
        }

        private static boolean has(Element parent, String name, String value) {
            return child(parent, name)
                    .filter(found -> found.getTextContent().strip().equals(value))
                    .isPresent();
        }
    }

    /** Reads the scripts of a Gradle build as text. */
    private static final class GradleReader {
        /** A comment, or a text in quotes, which is group 1 and can contain the signs of a comment. */
        private static final Pattern COMMENT = Pattern.compile(
                "(\"[^\"\\\\\r\n]*+(?:\\\\.[^\"\\\\\r\n]*+)*+\"|'[^'\\\\\r\n]*+(?:\\\\.[^'\\\\\r\n]*+)*+')"
                        + "|/\\*(?s:.*?)\\*/|(?<!:)//[^\r\n]*");
        private static final Pattern INCLUDE = Pattern.compile(
                "\\binclude\\s*\\(?\\s*((?:[\"'][^\"']+[\"']\\s*,?\\s*)+)");
        private static final Pattern QUOTED = Pattern.compile("[\"']([^\"']+)[\"']");
        private static final List<Pattern> JAVA = List.of(
                Pattern.compile("\\brelease\\s*(?:=|\\.set\\()\\s*[\"']?(\\d+)"),
                Pattern.compile("JavaLanguageVersion\\.of\\(\\s*[\"']?(\\d+)"),
                Pattern.compile("sourceCompatibility\\s*=?\\s*(?:JavaVersion\\.VERSION_|JavaVersion"
                        + "\\.toVersion\\()?[\"']?((?:1[._])?\\d+)"));
        private static final Pattern CATALOG_JAVA =
                Pattern.compile("(?m)^(?:java|jdk|jvm)[\\w-]*\\s*=\\s*\"(\\d+)\"");
        private static final Pattern BOOT = Pattern.compile(
                "org\\.springframework\\.boot[\"')]+\\s*version\\s*\\(?[\"']([\\w.-]+)"
                        + "|spring-boot-gradle-plugin:([\\w.-]+)");
        private static final Pattern CATALOG_BOOT = Pattern.compile(
                "org\\.springframework\\.boot(?::([\\w.-]+)\"|\"\\s*,\\s*version(\\.ref)?\\s*=\\s*\"([\\w.-]+)\")");
        private static final Pattern GDX = Pattern.compile(
                "gdxVersion\\s*=\\s*[\"']?([\\w.-]+)|com\\.badlogicgames\\.gdx:gdx:([\\d][\\w.-]*)");

        private final Path folder;
        private final Map<Integer, List<String>> versions = new TreeMap<>();
        private final StringBuilder text = new StringBuilder();

        GradleReader(Path folder) {
            this.folder = folder;
        }

        Build read() throws IOException {
            String settings = script(gradleFile(folder, "settings"));
            List<String> modules = new ArrayList<>();
            for (Matcher include = INCLUDE.matcher(settings); include.find(); ) {
                for (Matcher name = QUOTED.matcher(include.group(1)); name.find(); ) {
                    modules.add(name.group(1).replaceFirst("^:", "").replace(':', '/'));
                }
            }
            readJava(script(gradleFile(folder, "build")), "");
            for (String module : modules) {
                readJava(script(gradleFile(folder.resolve(module), "build")), module);
            }
            readBuildLogic();
            script(Optional.of(folder.resolve("gradle.properties")));
            String catalog = script(Optional.of(folder.resolve("gradle/libs.versions.toml")));
            if (versions.isEmpty()) {
                first(CATALOG_JAVA, catalog).ifPresent(found -> addVersion(versions, found, ""));
            }
            String all = text.toString();
            Optional<String> libgdx = all.contains("com.badlogicgames.gdx")
                    ? first(GDX, all).or(() -> Optional.of("")) : Optional.empty();
            Optional<String> boot = first(BOOT, all).or(() -> catalogBoot(catalog));
            return new Build(folder, Tool.GRADLE, versions, boot, libgdx, modules, checksIn(all), null);
        }

        private String script(Optional<Path> file) throws IOException {
            if (file.isEmpty() || !Files.isRegularFile(file.get())) {
                return "";
            }
            String read = new String(Files.readAllBytes(file.get()), StandardCharsets.UTF_8);
            String code = COMMENT.matcher(read).replaceAll("$1");
            text.append(code).append('\n');
            return code;
        }

        /** Convention plugins often hold the settings that all modules share. */
        private void readBuildLogic() throws IOException {
            for (String name : List.of("buildSrc", "build-logic", "gradle")) {
                Path logic = folder.resolve(name);
                if (!Files.isDirectory(logic)) {
                    continue;
                }
                List<Path> scripts;
                try (Stream<Path> found = Files.walk(logic, BUILD_LOGIC_DEPTH)) {
                    scripts = found.filter(file -> file.toString().matches(".*\\.(gradle|kts|kt|java)"))
                            .sorted()
                            .toList();
                }
                for (Path script : scripts) {
                    readJava(script(Optional.of(script)), "");
                }
            }
        }

        private void readJava(String script, String module) {
            JAVA.stream()
                    .flatMap(pattern -> first(pattern, script).stream())
                    .findFirst()
                    .ifPresent(found -> addVersion(versions, found, module));
        }

        private static Optional<String> catalogBoot(String catalog) {
            Matcher found = CATALOG_BOOT.matcher(catalog);
            if (!found.find()) {
                return Optional.empty();
            }
            if (found.group(1) != null) {
                return Optional.of(found.group(1));
            }
            if (found.group(2) == null) {
                return Optional.of(found.group(3));
            }
            return first(Pattern.compile("(?m)^" + Pattern.quote(found.group(3))
                    + "\\s*=\\s*\"([^\"]+)\""), catalog);
        }

        /** The first group that matched, in the first match. */
        private static Optional<String> first(Pattern pattern, String text) {
            Matcher found = pattern.matcher(text);
            if (!found.find()) {
                return Optional.empty();
            }
            return Stream.iterate(1, group -> group <= found.groupCount(), group -> group + 1)
                    .map(found::group)
                    .filter(group -> group != null)
                    .findFirst();
        }
    }

    // The text

    private static String describe(List<Build> builds, Path root) {
        StringJoiner text = new StringJoiner("\n", "## This project\n\n", "\n");
        for (Build build : builds.subList(0, Math.min(MAX_BUILDS, builds.size()))) {
            String folder = root.relativize(build.folder).toString().replace(File.separatorChar, '/');
            text.add("- " + (folder.isEmpty() ? "The root" : folder) + ": " + title(build));
            if (build.problem != null) {
                text.add("  - Its build cannot be read: " + build.problem);
            }
            text.add("  - Every check: " + everyCheck(build, folder));
            if (!build.modules.isEmpty()) {
                text.add("  - Modules: " + names(build.modules));
            }
            text.add("  - Check tools in the build: "
                    + (build.checks.isEmpty() ? "none" : String.join(", ", build.checks)));
            if (build.libgdx.isPresent()) {
                text.add("  - This is a libGDX game. Before you change or review its code, also read `"
                        + PLUGIN_ROOT + "/standards/gdx/README.md` and the page that it names for the "
                        + "change. For a review, also follow `/kevlar:review-game`.");
            }
        }
        if (builds.size() > MAX_BUILDS) {
            text.add("- " + (builds.size() - MAX_BUILDS) + " more builds are not listed.");
        }
        return text.toString();
    }

    private static String title(Build build) {
        List<String> facts = new ArrayList<>(List.of(build.tool.title));
        if (build.javaVersions.size() == 1) {
            facts.add("Java " + build.javaVersions.keySet().iterator().next());
        } else {
            build.javaVersions.forEach((version, modules) -> facts.add("Java " + version + " in "
                    + names(modules.stream().map(name -> name.isEmpty() ? "the root" : name).toList())));
        }
        build.springBoot.ifPresent(version -> facts.add("Spring Boot " + version));
        build.libgdx.ifPresent(version -> facts.add(("libGDX " + version).strip()));
        return String.join(", ", facts);
    }

    private static String everyCheck(Build build, String folder) {
        Tool tool = build.tool;
        String where = folder.isEmpty() ? "" : " in `" + folder + "`";
        if (!Files.exists(build.folder.resolve(tool.wrapper))) {
            return "`" + tool.program + " " + tool.everyCheck + "`" + where + " (there is no wrapper)";
        }
        String windows = System.getProperty("os.name").startsWith("Windows")
                ? ", or `.\\" + tool.wrapper + (tool == Tool.MAVEN ? ".cmd " : ".bat ") + tool.everyCheck
                        + "` in PowerShell"
                : "";
        return "`./" + tool.wrapper + " " + tool.everyCheck + "`" + where + windows;
    }

    private static String names(List<String> all) {
        String shown = all.stream().distinct().limit(MAX_NAMES).collect(Collectors.joining(", "));
        long count = all.stream().distinct().count();
        return count <= MAX_NAMES ? shown : shown + " and " + (count - MAX_NAMES) + " more";
    }
}
