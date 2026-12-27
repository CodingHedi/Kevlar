import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Says what a review covers: the files that changed, their Maven or Gradle modules, the modules that
 * depend on those, and the SQL migrations.
 *
 * <pre>
 * java Scope.java             the current branch, with uncommitted and new files
 * java Scope.java 42          a pull request, by its number or URL (needs gh)
 * java Scope.java core/src    a path, for all of its files
 * java Scope.java feat/x      a branch
 * java Scope.java a..b        a range
 * </pre>
 *
 * <p>It reads the build files as text, so it does not see a dependency that the build computes. It
 * runs on JDK 17 or later, and needs only git.
 */
public final class Scope {

    private static final Pattern PULL_REQUEST =
            Pattern.compile("(?:https?://\\S+/pull/)?#?(\\d+)(?:/\\S*)?");
    private static final Pattern MIGRATION =
            Pattern.compile("(?:.*/)?db/(?:migration|changelog)/(?:.*/)?([^/]+\\.(?:sql|java|ya?ml|xml))");
    /** Flyway runs these once, and refuses to start if one changes afterwards. */
    private static final Pattern VERSIONED = Pattern.compile("[VBU]\\d.*__.*");
    private static final Pattern SHARED_FILE = Pattern.compile(
            "((?:.*/)?)(?:pom\\.xml|(?:settings|build)\\.gradle(?:\\.kts)?|gradle\\.properties"
                    + "|gradle/.*|buildSrc/.*|build-logic/.*|\\.mvn/.*)");
    private static final int SHORT = 12;

    private final Path root;

    private Scope(Path root) {
        this.root = root;
    }

    private enum State { ADDED, CHANGED, DELETED, UNTRACKED, WHOLE, RENAMED, COPIED }

    /**
     * A file under review.
     *
     * @param old the path that a renamed or copied file had, or null
     * @param lines how many lines are new or changed
     */
    private record Item(String path, State state, String old, int lines) {}

    /**
     * What a review covers.
     *
     * @param base the branch that the changes are compared with, or null for a path
     * @param diff the command that shows the changes, or null for a path
     * @param head the commit under review, or null for the files as they are in this folder
     */
    private record Target(String title, String base, String diff, String head, List<Item> items) {}

    /** A reason to stop, for the person who runs the script. */
    private static final class Stop extends Exception {
        private static final long serialVersionUID = 1L;

        Stop(String reason) {
            super(reason);
        }
    }

    public static void main(String[] args) {
        if (args.length > 1) {
            System.err.println("scope: usage: java Scope.java [pull request, path, branch or range]");
            System.exit(2);
        }
        try {
            Path here = Path.of("").toAbsolutePath();
            Scope scope = new Scope(Path.of(new Scope(here).need("git", "rev-parse", "--show-toplevel")));
            Target target = scope.target(args.length == 0 ? null : args[0], here);
            new PrintStream(System.out, true, StandardCharsets.UTF_8).print(scope.describe(target));
        } catch (Stop | IOException error) {
            System.err.println("scope: " + error.getMessage());
            System.exit(1);
        }
    }

    // The files

    private Target target(String name, Path here) throws Stop, IOException {
        if (name == null) {
            String main = mainBranch();
            String base = need("git", "merge-base", "HEAD", main);
            List<Item> items = new ArrayList<>(changes(base));
            items.addAll(list(State.UNTRACKED, root, "--others", "--exclude-standard"));
            return new Target("The current branch since " + main, main, "git diff " + brief(base), null, items);
        }
        Path path = pathOf(name, here);
        if (path != null) {
            String place = root.toRealPath().relativize(path.toRealPath()).toString();
            List<Item> items = list(State.WHOLE, root, "--cached", "--others", "--exclude-standard",
                    "--", place.isEmpty() ? "." : place);
            return new Target("All of " + name, null, null, null, items);
        }
        Matcher pullRequest = PULL_REQUEST.matcher(name);
        if (pullRequest.matches()) {
            return pullRequest(pullRequest.group(1));
        }
        int dots = name.indexOf("..");
        if (dots >= 0) {
            boolean three = name.startsWith("...", dots);
            String base = commit(name.substring(0, dots));
            String head = commit(name.substring(dots + (three ? 3 : 2)));
            String from = three ? need("git", "merge-base", base, head) : base;
            return between(name, name.substring(0, dots), from, head);
        }
        String head = commit(name);
        String main = mainBranch();
        return between(name + " since " + main, main, need("git", "merge-base", main, head), head);
    }

    private static Path pathOf(String name, Path here) {
        try {
            Path path = here.resolve(name);
            return Files.exists(path) ? path : null;
        } catch (InvalidPathException error) {
            // Such as `HEAD~1:x` on Windows, which can still be the name of a commit.
            return null;
        }
    }

    private Target pullRequest(String number) throws Stop, IOException {
        String[] about = need("gh", "pr", "view", number, "--json", "baseRefName,title",
                "--jq", ".baseRefName, .title").split("\n", 2);
        need("git", "fetch", "-q", "origin", about[0]);
        String main = need("git", "rev-parse", "FETCH_HEAD");
        need("git", "fetch", "-q", "origin", "pull/" + number + "/head");
        String head = need("git", "rev-parse", "FETCH_HEAD");
        String title = "Pull request " + number + (about.length > 1 ? ", " + about[1].strip() : "");
        return between(title, about[0], need("git", "merge-base", main, head), head);
    }

    private Target between(String title, String base, String from, String head) throws Stop, IOException {
        String diff = "git diff " + brief(from) + " " + brief(head);
        return new Target(title, base.isEmpty() ? "HEAD" : base, diff, head, changes(from, head));
    }

    private List<Item> changes(String... commits) throws Stop, IOException {
        List<String> diff = new ArrayList<>(List.of("git", "diff", "--no-ext-diff", "-M", "-z"));
        diff.addAll(Arrays.asList(commits));
        List<Item> items = new ArrayList<>();
        // Both lists have the same files, in the same order. Only a line with counts has tabs.
        List<String> counts = parts(with(diff, "--numstat")).stream()
                .filter(part -> part.matches("(?s)(\\d+|-)\t(\\d+|-)\t.*"))
                .map(part -> part.substring(0, part.indexOf('\t')))
                .toList();
        List<String> names = parts(with(diff, "--name-status"));
        for (int i = 0; i < names.size(); ) {
            char state = names.get(i++).charAt(0);
            String count = counts.get(items.size());
            // A binary file has no lines.
            int lines = count.equals("-") ? 0 : Integer.parseInt(count);
            if (state == 'R' || state == 'C') {
                String old = names.get(i++);
                items.add(new Item(names.get(i++), state == 'R' ? State.RENAMED : State.COPIED, old, lines));
            } else {
                State known = state == 'A' ? State.ADDED : state == 'D' ? State.DELETED : State.CHANGED;
                items.add(new Item(names.get(i++), known, null, lines));
            }
        }
        return items;
    }

    private static String[] with(List<String> diff, String option) {
        List<String> command = new ArrayList<>(diff);
        command.add(2, option);
        return command.toArray(String[]::new);
    }

    private List<Item> list(State state, Path folder, String... which) throws Stop, IOException {
        List<String> command = new ArrayList<>(List.of("git", "ls-files", "-z"));
        command.addAll(Arrays.asList(which));
        return parts(command.toArray(String[]::new)).stream()
                .distinct()
                .filter(path -> Files.exists(folder.resolve(path)))
                .sorted()
                .map(path -> new Item(path, state, null, 0))
                .toList();
    }

    private String mainBranch() throws Stop, IOException {
        String remote = ask("git", "symbolic-ref", "-q", "--short", "refs/remotes/origin/HEAD");
        if (remote != null) {
            return remote;
        }
        for (String name : List.of("origin/main", "origin/master", "main", "master")) {
            if (ask("git", "rev-parse", "-q", "--verify", name + "^{commit}") != null) {
                return name;
            }
        }
        throw new Stop("there is no default branch to compare with: name a range, such as a..b");
    }

    private String commit(String name) throws Stop, IOException {
        String commit = ask("git", "rev-parse", "-q", "--verify",
                (name.isEmpty() ? "HEAD" : name) + "^{commit}");
        if (commit == null) {
            throw new Stop(name + " is no path, pull request, branch or commit");
        }
        return commit;
    }

    private static String brief(String commit) {
        return commit.substring(0, Math.min(SHORT, commit.length()));
    }

    // The modules

    /** The modules of the repository, by folder, and the folders that each one depends on. */
    private Map<String, Set<String>> modules() throws Stop, IOException {
        List<String> builds = parts("git", "ls-files", "-z", "--cached", "--others",
                "--exclude-standard", "--", "*pom.xml", "*.gradle", "*.gradle.kts").stream()
                .distinct()
                .filter(path -> Files.exists(root.resolve(path)))
                .toList();
        Map<String, Set<String>> modules = new TreeMap<>();
        addMaven(modules, builds.stream().filter(path -> path.matches("(.*/)?pom\\.xml")).toList());
        addGradle(modules, builds);
        // A folder that only groups modules has no code of its own.
        Set<String> folders = Set.copyOf(modules.keySet());
        modules.keySet().removeIf(folder -> !Files.exists(root.resolve(folder).resolve("src"))
                && folders.stream().anyMatch(other -> isBelow(other, folder)));
        return modules;
    }

    private void addMaven(Map<String, Set<String>> modules, List<String> poms) throws IOException {
        Map<String, String> folderOf = new TreeMap<>();
        Map<String, Set<String>> needs = new TreeMap<>();
        for (String pom : poms) {
            Element project = parse(root.resolve(pom));
            if (project != null) {
                String folder = parent(pom);
                folderOf.put(text(project, "artifactId"), folder);
                Set<String> artifacts = new HashSet<>();
                NodeList dependencies = project.getElementsByTagNameNS("*", "dependency");
                for (int i = 0; i < dependencies.getLength(); i++) {
                    artifacts.add(text((Element) dependencies.item(i), "artifactId"));
                }
                needs.put(folder, artifacts);
            }
        }
        needs.forEach((folder, artifacts) -> modules.put(folder, artifacts.stream()
                .filter(folderOf::containsKey)
                .map(folderOf::get)
                .filter(other -> !other.equals(folder))
                .collect(Collectors.toSet())));
    }

    private void addGradle(Map<String, Set<String>> modules, List<String> builds) throws IOException {
        // Group 1 is a text in quotes. It is kept, because it can contain the signs of a comment.
        Pattern comment = Pattern.compile(
                "(\"[^\"\\\\\r\n]*+(?:\\\\.[^\"\\\\\r\n]*+)*+\"|'[^'\\\\\r\n]*+(?:\\\\.[^'\\\\\r\n]*+)*+')"
                        + "|/\\*(?s:.*?)\\*/|(?<!:)//[^\r\n]*");
        Pattern named = Pattern.compile("\\bproject\\s*\\(\\s*(?:path\\s*[:=]\\s*)?[\"']:?([^\"']+)[\"']");
        Pattern accessor = Pattern.compile("\\bprojects\\.([\\w.]+)");
        List<String> scripts = builds.stream()
                .filter(path -> path.matches("(.*/)?build\\.gradle(\\.kts)?"))
                .filter(path -> !path.matches("(.*/)?(buildSrc|build-logic)/.*"))
                .toList();
        List<String> settings = builds.stream()
                .filter(path -> path.matches("(.*/)?settings\\.gradle(\\.kts)?"))
                .map(Scope::parent)
                .toList();
        Set<String> folders = scripts.stream().map(Scope::parent).collect(Collectors.toSet());
        for (String script : scripts) {
            String folder = parent(script);
            // Gradle's paths start at the folder of the settings.
            String start = settings.stream()
                    .filter(one -> one.equals(folder) || isBelow(folder, one))
                    .max((a, b) -> Integer.compare(a.length(), b.length()))
                    .orElse("");
            String code = comment.matcher(read(root.resolve(script))).replaceAll("$1");
            Set<String> needs = modules.computeIfAbsent(folder, any -> new TreeSet<>());
            for (Matcher found = named.matcher(code); found.find(); ) {
                needs.add(join(start, found.group(1).replace(':', '/')));
            }
            for (Matcher found = accessor.matcher(code); found.find(); ) {
                String wanted = found.group(1) + ".";
                folders.stream()
                        .filter(other -> !other.equals(start))
                        .filter(other -> wanted.startsWith(accessorOf(other, start) + "."))
                        .max((a, b) -> Integer.compare(a.length(), b.length()))
                        .ifPresent(needs::add);
            }
            needs.remove(folder);
        }
    }

    /** The name that Gradle gives to a module in `projects`: `my-lib/core` is `myLib.core`. */
    private static String accessorOf(String folder, String start) {
        String path = start.isEmpty() ? folder : folder.substring(Math.min(folder.length(), start.length() + 1));
        Matcher word = Pattern.compile("[-_](\\w)").matcher(path);
        return word.replaceAll(found -> found.group(1).toUpperCase(Locale.ROOT)).replace('/', '.');
    }

    private static Element parse(Path pom) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            // A pom has no DOCTYPE. Refusing it keeps the parser away from other files.
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            var builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler());
            return builder.parse(new InputSource(new StringReader(read(pom)))).getDocumentElement();
        } catch (SAXException error) {
            System.err.println("scope: " + pom + " cannot be read, look for its module by hand: "
                    + error.getMessage());
            return null;
        } catch (ParserConfigurationException error) {
            throw new IllegalStateException(error);
        }
    }

    /** The text of a direct child, or an empty text. */
    private static String text(Element parent, String name) {
        for (var node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (name.equals(node.getLocalName())) {
                return node.getTextContent().strip();
            }
        }
        return "";
    }

    private static Set<String> dependents(Map<String, Set<String>> modules, Set<String> touched) {
        Set<String> reached = new TreeSet<>(touched);
        boolean grew = true;
        while (grew) {
            grew = false;
            for (Map.Entry<String, Set<String>> one : modules.entrySet()) {
                if (one.getValue().stream().anyMatch(reached::contains)) {
                    grew |= reached.add(one.getKey());
                }
            }
        }
        reached.removeAll(touched);
        return reached;
    }

    private static String moduleOf(String path, Collection<String> modules) {
        return modules.stream()
                .filter(folder -> isBelow(path, folder))
                .max((a, b) -> Integer.compare(a.length(), b.length()))
                .orElse(null);
    }

    private static boolean isBelow(String path, String folder) {
        return !path.equals(folder) && (folder.isEmpty() || path.startsWith(folder + "/"));
    }

    private static String parent(String path) {
        return path.contains("/") ? path.substring(0, path.lastIndexOf('/')) : "";
    }

    private static String join(String start, String path) {
        return start.isEmpty() ? path : start + "/" + path;
    }

    // The text

    private String describe(Target target) throws Stop, IOException {
        List<Item> items = target.items;
        StringJoiner text = new StringJoiner("\n", "", "\n");
        text.add(target.title + ": " + count(items.size(), "file"));
        if (target.diff != null) {
            text.add("The changes: " + target.diff);
        }
        if (target.head != null && !target.head.equals(ask("git", "rev-parse", "HEAD"))) {
            text.add("This folder has other files: check out " + brief(target.head) + " to build it. "
                    + "The modules below are read from this folder.");
        }
        text.add("").add("Files:");
        for (Item item : items) {
            String how = item.old == null ? "" : " from " + item.old;
            String lines = item.lines == 0 ? "" : ", " + count(item.lines, "new or changed line");
            text.add("- " + item.path + " (" + item.state.name().toLowerCase(Locale.ROOT) + how + lines + ")");
        }
        describeModules(text, items);
        describeMigrations(text, target);
        return text.toString();
    }

    private void describeModules(StringJoiner text, List<Item> items) throws Stop, IOException {
        Map<String, Set<String>> modules = modules();
        Set<String> paths = new TreeSet<>();
        for (Item item : items) {
            paths.add(item.path);
            if (item.state == State.RENAMED) {
                paths.add(item.old);
            }
        }
        Set<String> touched = new TreeSet<>();
        List<String> shared = new ArrayList<>();
        for (String path : paths) {
            String module = moduleOf(path, modules.keySet());
            if (module != null) {
                touched.add(module);
            }
            Matcher found = SHARED_FILE.matcher(path);
            if (found.matches()) {
                String folder = found.group(1).replaceFirst("/$", "");
                if (modules.keySet().stream().anyMatch(other -> isBelow(other, folder))) {
                    shared.add(path);
                }
            }
        }
        if (!touched.isEmpty()) {
            text.add("").add("Modules: " + names(touched));
        }
        Set<String> dependents = dependents(modules, touched);
        if (!dependents.isEmpty()) {
            text.add("Depend on them: " + names(dependents));
        }
        if (!shared.isEmpty()) {
            text.add("Every module below it builds with " + String.join(", ", shared));
        }
    }

    private static String names(Set<String> folders) {
        return folders.stream()
                .map(folder -> folder.isEmpty() ? "the root" : folder)
                .collect(Collectors.joining(", "));
    }

    private static void describeMigrations(StringJoiner text, Target target) {
        List<String> all = new ArrayList<>();
        List<String> released = new ArrayList<>();
        for (Item item : target.items) {
            Matcher now = MIGRATION.matcher(item.path);
            Matcher before = MIGRATION.matcher(item.state == State.RENAMED ? item.old : item.path);
            if (now.matches()) {
                all.add(now.group(1));
            }
            boolean existed = Set.of(State.CHANGED, State.DELETED, State.RENAMED).contains(item.state);
            if (existed && before.matches() && VERSIONED.matcher(before.group(1)).matches()) {
                released.add(before.group(1));
            }
        }
        if (!all.isEmpty()) {
            text.add("").add("SQL migrations: " + String.join(", ", all));
        }
        if (!released.isEmpty()) {
            text.add("Migrations already on " + target.base + ", and changed here: "
                    + String.join(", ", released));
        }
    }

    private static String count(int number, String what) {
        return number + " " + what + (number == 1 ? "" : "s");
    }

    // Files and commands

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).replace("\uFEFF", "");
    }

    /** The parts of an output that is separated by null characters. */
    private List<String> parts(String... command) throws Stop, IOException {
        return Arrays.stream(need(command).split("\0")).filter(part -> !part.isEmpty()).toList();
    }

    private String need(String... command) throws Stop, IOException {
        String said = run(true, command);
        if (said == null) {
            throw new Stop("this failed: " + String.join(" ", command));
        }
        return said;
    }

    private String ask(String... command) throws IOException {
        return run(false, command);
    }

    /** What the command prints, or null if it fails. */
    private String run(boolean showErrors, String... command) throws IOException {
        ProcessBuilder builder = new ProcessBuilder(command).directory(root.toFile())
                .redirectError(showErrors ? ProcessBuilder.Redirect.INHERIT : ProcessBuilder.Redirect.DISCARD);
        builder.environment().put("GIT_TERMINAL_PROMPT", "0");
        Process process = builder.start();
        process.getOutputStream().close();
        try (InputStream out = process.getInputStream()) {
            String said = new String(out.readAllBytes(), StandardCharsets.UTF_8);
            return process.waitFor() == 0 ? said.strip() : null;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", error);
        } finally {
            process.destroy();
        }
    }
}
