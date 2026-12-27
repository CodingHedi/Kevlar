import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Checks a shell command before Claude Code runs it, as a PreToolUse hook. Reads the hook's JSON
 * from its input, and prints a decision only if there is something to say.
 *
 * <ul>
 *   <li>It asks the user before a commit on the default branch, before a force push, and before a
 *       commit that seems to contain a secret or a local settings file.
 *   <li>It refuses a commit or a pull request that names an agent as its author.
 * </ul>
 *
 * <p>It is a safety net. It reads the command as text, so a command that is built while it runs can
 * escape it. It never prints a secret, only where it is.
 *
 * <p>It runs with {@code java Guard.java} on JDK 17 or later, and needs only git.
 */
public final class Guard {

    private static final String ALLOW_SETTING = "kevlar.commitOnDefault";
    private static final int MAX_LINE = 5_000;
    private static final long MAX_FILE = 1_000_000;
    private static final int MAX_FINDINGS = 10;
    private static final long GIT_SECONDS = 10;

    /** Text that names an agent as the author. A person may be called Claude. */
    private static final Pattern ATTRIBUTION = Pattern.compile(
            "co-authored-by:[^\\n]*(@anthropic\\.com|@openai\\.com|\\bcopilot\\b|\\bcursoragent\\b"
                    + "|\\bcodex\\b|claude (code|opus|sonnet|haiku|fable|\\d))"
                    + "|generated (with|by) \\[?(claude|codex|copilot|cursor)\\b",
            Pattern.CASE_INSENSITIVE);

    /** Formats that nothing else uses, so that a match is almost always a real secret. */
    private static final List<Pattern> SECRETS = List.of(
            Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY"),
            Pattern.compile("\\b(AKIA|ASIA)[0-9A-Z]{16}\\b"),
            Pattern.compile("\\bgh[pousr]_[A-Za-z0-9]{36,}"),
            Pattern.compile("\\bgithub_pat_[A-Za-z0-9_]{22,}"),
            Pattern.compile("\\bglpat-[A-Za-z0-9_-]{20,}"),
            Pattern.compile("\\bxox[abprs]-[A-Za-z0-9-]{10,}"),
            Pattern.compile("\\bAIza[0-9A-Za-z_-]{35}"),
            Pattern.compile("\\bGOCSPX-[A-Za-z0-9_-]{20,}"),
            Pattern.compile("\\b[sr]k_live_[0-9a-zA-Z]{20,}"),
            Pattern.compile("\\bsk-(ant|proj)-[A-Za-z0-9_-]{20,}"));

    private static final Pattern SETTINGS_FILE =
            Pattern.compile("(^|/)[^/]*\\.(ya?ml|properties|toml|env|conf|ini)$|(^|/)\\.env[^/]*$");
    private static final Pattern EXAMPLE_FILE =
            Pattern.compile("\\.(example|sample|template|dist)$|(^|/)src/test/");
    private static final Pattern SECRET_SETTING = Pattern.compile(
            "(?:password|passwd|secret|api[-_]?key|access[-_]?key|private[-_]?key|token)"
                    + "[\"']?\\s*[:=]\\s*(.*)$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern NO_SECRET = Pattern.compile(
            "^[$<%@{*]|^ENC\\(|^[\\d.]+$|change-?me|example|placeholder|your[-_ ]|dummy|xxx",
            Pattern.CASE_INSENSITIVE);
    private static final int SHORTEST_SECRET = 8;

    private static final Pattern LOCAL_FILE = Pattern.compile(
            "(^|/)(\\.env(\\.[^/]*)?|application-local\\.(ya?ml|properties)"
                    + "|(local|secrets|keystore)\\.properties|id_(rsa|ed25519|ecdsa)"
                    + "|(?!debug\\.)[^/]*\\.(jks|p12|pfx|keystore))$");

    // What a git option takes as its next word.
    private static final Set<String> GIT_OPTIONS = Set.of("-c", "--git-dir", "--work-tree", "--namespace");
    private static final String COMMIT_FLAGS_WITH_VALUE = "mFCct";
    private static final Set<String> COMMIT_OPTIONS = Set.of("--message", "--author", "--date",
            "--template", "--reuse-message", "--reedit-message", "--fixup", "--squash", "--cleanup",
            "--trailer", "--pathspec-from-file");

    private final String command;
    private final Set<String> refusals = new LinkedHashSet<>();
    private final Set<String> questions = new LinkedHashSet<>();

    // What the commands before the commit change.
    private Path folder;
    private String branch;
    private final List<Added> added = new ArrayList<>();

    /** The files that a `git add` in the same command stages. No path means every file. */
    private record Added(Path folder, List<String> paths) {}

    private Guard(String command, Path folder) {
        this.command = command;
        this.folder = folder;
    }

    public static void main(String[] args) {
        try {
            String input = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            Map<?, ?> hook = map(new Json(input).read());
            Object command = map(hook.get("tool_input")).get("command");
            if (command instanceof String text) {
                Object folder = hook.get("cwd");
                Path start = Path.of(folder instanceof String path ? path : "").toAbsolutePath();
                boolean powershell = "PowerShell".equals(hook.get("tool_name"));
                Guard guard = new Guard(text, start);
                guard.check(new Shell(text, powershell).commands());
                guard.answer();
            }
        } catch (IOException | IllegalArgumentException error) {
            System.err.println("guard: the command was not checked: " + error.getMessage());
            System.exit(1);
        }
    }

    private static Map<?, ?> map(Object value) {
        return value instanceof Map<?, ?> found ? found : Map.of();
    }

    // The commands

    private void check(List<List<String>> commands) throws IOException {
        for (List<String> words : commands) {
            int start = 0;
            while (start < words.size() && words.get(start).matches("[A-Za-z_]\\w*=.*")) {
                start++;
            }
            if (start == words.size()) {
                continue;
            }
            List<String> args = words.subList(start + 1, words.size());
            switch (program(words.get(start))) {
                case "cd", "pushd", "set-location" -> args.stream()
                        .filter(arg -> !arg.startsWith("-"))
                        .findFirst()
                        .ifPresent(path -> folder = resolve(path));
                case "git" -> git(args);
                case "gh" -> pullRequest(args);
                default -> {
                    // Nothing to check.
                }
            }
        }
    }

    private static String program(String word) {
        String name = word.substring(Math.max(word.lastIndexOf('/'), word.lastIndexOf('\\')) + 1);
        return name.toLowerCase(java.util.Locale.ROOT).replaceFirst("\\.exe$", "");
    }

    private void git(List<String> args) throws IOException {
        Path before = folder;
        int at = 0;
        while (at < args.size() && args.get(at).startsWith("-")) {
            if (args.get(at).equals("-C") && at + 1 < args.size()) {
                folder = resolve(args.get(++at));
            } else if (GIT_OPTIONS.contains(args.get(at))) {
                at++;
            }
            at++;
        }
        if (at < args.size() && Files.isDirectory(folder)) {
            List<String> rest = args.subList(at + 1, args.size());
            switch (args.get(at)) {
                case "switch", "checkout" -> changeBranch(rest);
                case "add", "stage" -> added.add(new Added(folder, pathsOf(rest)));
                case "commit" -> commit(rest);
                case "push" -> push(rest);
                default -> {
                    // Nothing to check.
                }
            }
        }
        folder = before;
    }

    private void changeBranch(List<String> args) throws IOException {
        for (int i = 0; i + 1 < args.size(); i++) {
            if (List.of("-c", "-C", "-b", "-B", "--create", "--orphan").contains(args.get(i))) {
                branch = args.get(i + 1);
                return;
            }
        }
        List<String> names = args.stream().filter(arg -> !arg.startsWith("-")).toList();
        if (names.size() == 1 && !args.contains("--")
                && ask("rev-parse", "-q", "--verify", "refs/heads/" + names.get(0)) != null) {
            branch = names.get(0);
        }
    }

    /** The paths that `git add` names, or none if it stages everything. */
    private static List<String> pathsOf(List<String> args) {
        return args.stream().filter(arg -> !arg.startsWith("-")).toList();
    }

    private void push(List<String> args) {
        for (String arg : args) {
            boolean flag = arg.startsWith("--force") || arg.equals("--mirror")
                    || arg.matches("-[a-zA-Z]*f[a-zA-Z]*");
            if (flag || arg.matches("\\+\\S+")) {
                questions.add("This is a force push (" + arg
                        + "). It can delete commits of other people on the remote.");
                return;
            }
        }
    }

    private void pullRequest(List<String> args) {
        if (args.size() < 2 || !args.get(0).equals("pr")
                || !List.of("create", "edit", "comment").contains(args.get(1))) {
            return;
        }
        checkAttribution(command);
        for (int i = 2; i < args.size(); i++) {
            valueOf(args, i, "-F", "--body-file").ifPresent(this::checkMessageFile);
        }
    }

    private void commit(List<String> args) throws IOException {
        if (args.contains("--dry-run") || ask("rev-parse", "--git-dir") == null) {
            return;
        }
        checkAttribution(command);
        boolean all = false;
        List<String> paths = new ArrayList<>();
        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            valueOf(args, i, "-F", "--file").ifPresent(this::checkMessageFile);
            if (arg.equals("--")) {
                paths.addAll(args.subList(i + 1, args.size()));
                break;
            } else if (arg.equals("--all")) {
                all = true;
            } else if (arg.equals("--file") || COMMIT_OPTIONS.contains(arg)) {
                i++;
            } else if (arg.matches("-[a-zA-Z].*")) {
                int value = firstOf(arg, COMMIT_FLAGS_WITH_VALUE);
                all |= arg.substring(0, value).indexOf('a') > 0;
                if (value == arg.length() - 1) {
                    i++;
                }
            } else if (!arg.startsWith("-")) {
                paths.add(arg);
            }
        }
        checkBranch();
        checkContent(all, paths);
    }

    /** Where the first of these letters is in a group of flags such as `-am`, or its length. */
    private static int firstOf(String flags, String letters) {
        for (int i = 1; i < flags.length(); i++) {
            if (letters.indexOf(flags.charAt(i)) >= 0) {
                return i;
            }
        }
        return flags.length();
    }

    private static java.util.Optional<String> valueOf(List<String> args, int at, String flag, String option) {
        String arg = args.get(at);
        if ((arg.equals(flag) || arg.equals(option)) && at + 1 < args.size()) {
            return java.util.Optional.of(args.get(at + 1));
        }
        if (arg.startsWith(option + "=")) {
            return java.util.Optional.of(arg.substring(option.length() + 1));
        }
        return java.util.Optional.empty();
    }

    // The checks

    private void checkAttribution(String text) {
        if (ATTRIBUTION.matcher(text).find()) {
            refusals.add("The message has an agent attribution (a Co-Authored-By or \"Generated "
                    + "with\" line). Remove that line and run the command again.");
        }
    }

    private void checkMessageFile(String path) {
        Path file = resolve(path);
        try {
            if (Files.isRegularFile(file) && Files.size(file) < MAX_FILE) {
                checkAttribution(read(file));
            }
        } catch (IOException error) {
            // Git reads the file next, and reports the same problem to the agent.
            return;
        }
    }

    private void checkBranch() throws IOException {
        String current = branch != null ? branch : ask("symbolic-ref", "-q", "--short", "HEAD");
        if (current == null || !current.equals(defaultBranch())) {
            return;
        }
        boolean first = ask("rev-parse", "-q", "--verify", "HEAD") == null;
        boolean merging = ask("rev-parse", "-q", "--verify", "MERGE_HEAD") != null;
        if (first || merging || "true".equals(ask("config", "--type=bool", ALLOW_SETTING))) {
            return;
        }
        questions.add("This commits directly on " + current + ", the default branch, instead of on "
                + "a branch of its own. If this project always works that way, run `git config "
                + ALLOW_SETTING + " true` in it.");
    }

    private String defaultBranch() throws IOException {
        String remote = ask("symbolic-ref", "-q", "--short", "refs/remotes/origin/HEAD");
        if (remote != null) {
            return remote.substring(remote.indexOf('/') + 1);
        }
        for (String name : List.of("main", "master")) {
            if (ask("rev-parse", "-q", "--verify", "refs/heads/" + name) != null) {
                return name;
            }
        }
        return ask("config", "init.defaultBranch");
    }

    private void checkContent(boolean all, List<String> paths) throws IOException {
        Set<String> found = new LinkedHashSet<>();
        String head = ask("rev-parse", "-q", "--verify", "HEAD");
        // Without a commit yet, compare with git's empty tree.
        String base = head != null ? head : ask("hash-object", "-t", "tree", "--stdin");

        checkDiff(found, "--cached", base);
        if (all) {
            checkDiff(found, base);
        }
        if (!paths.isEmpty()) {
            checkDiff(found, with(base, paths));
        }
        Path here = folder;
        for (Added one : added) {
            folder = one.folder;
            checkDiff(found, with(base, one.paths));
            checkUntracked(found, one.paths);
        }
        folder = here;
        if (!found.isEmpty()) {
            List<String> shown = found.stream().limit(MAX_FINDINGS).toList();
            int more = found.size() - shown.size();
            questions.add("This commit seems to contain a secret or a local settings file: "
                    + String.join(", ", shown) + (more > 0 ? ", and " + more + " more" : "") + ".");
        }
    }

    private static String[] with(String base, List<String> paths) {
        List<String> args = new ArrayList<>(List.of(base, "--"));
        args.addAll(paths);
        return args.toArray(String[]::new);
    }

    private void checkDiff(Set<String> found, String... which) throws IOException {
        // A file that is already tracked was accepted before, so only new ones are named.
        List<String> names = command("diff", "--name-only", "-z", "--no-ext-diff", "--diff-filter=ACR");
        names.addAll(Arrays.asList(which));
        for (String file : names(names)) {
            checkName(found, file);
        }
        List<String> diff = command("diff", "-U0", "--no-ext-diff", "--no-color", "--diff-filter=ACMR",
                "--src-prefix=a/", "--dst-prefix=b/");
        diff.addAll(Arrays.asList(which));
        DiffReader reader = new DiffReader(found);
        run(diff, reader::line);
    }

    /** Reads a diff without context lines, and checks each new line. */
    private static final class DiffReader {
        private static final Pattern HUNK = Pattern.compile("@@ -\\d+(?:,\\d+)? \\+(\\d+)(?:,(\\d+))? @@.*");

        private final Set<String> found;
        private String file = "";
        private int number;
        private int left;

        DiffReader(Set<String> found) {
            this.found = found;
        }

        void line(String line) {
            if (left > 0 && line.startsWith("+")) {
                checkLine(found, file, number++, line.substring(1));
                left--;
            } else if (left == 0 && line.startsWith("+++ ")) {
                file = line.replaceFirst("^\\+\\+\\+ \"?(b/)?", "").replaceFirst("[\"\\t]+$", "");
            } else {
                Matcher hunk = HUNK.matcher(line);
                if (hunk.matches()) {
                    number = Integer.parseInt(hunk.group(1));
                    left = hunk.group(2) == null ? 1 : Integer.parseInt(hunk.group(2));
                }
            }
        }
    }

    private void checkUntracked(Set<String> found, List<String> paths) throws IOException {
        List<String> list = command("ls-files", "--others", "--exclude-standard", "-z", "--full-name", "--");
        list.addAll(paths);
        String root = ask("rev-parse", "--show-toplevel");
        for (String name : names(list)) {
            Path file = Path.of(root, name);
            if (!Files.isRegularFile(file)) {
                continue;
            }
            checkName(found, name);
            if (Files.size(file) < MAX_FILE) {
                int number = 1;
                for (String line : read(file).split("\n")) {
                    checkLine(found, name, number++, line);
                }
            }
        }
    }

    private static void checkName(Set<String> found, String file) {
        if (LOCAL_FILE.matcher(file).find() && !EXAMPLE_FILE.matcher(file).find()) {
            found.add(file);
        }
    }

    private static void checkLine(Set<String> found, String file, int number, String line) {
        if (line.length() > MAX_LINE) {
            return;
        }
        boolean secret = SECRETS.stream().anyMatch(pattern -> pattern.matcher(line).find());
        if (secret || isSecretSetting(file, line)) {
            found.add(file + ":" + number);
        }
    }

    private static boolean isSecretSetting(String file, String line) {
        if (!SETTINGS_FILE.matcher(file).find() || EXAMPLE_FILE.matcher(file).find()
                || line.strip().startsWith("#")) {
            return false;
        }
        Matcher setting = SECRET_SETTING.matcher(line);
        if (!setting.find()) {
            return false;
        }
        String value = setting.group(1).replaceFirst("(^|\\s)#.*$", "").strip()
                .replaceAll("^[\"']|[\"',;]+$", "");
        return value.length() >= SHORTEST_SECRET && !NO_SECRET.matcher(value).find();
    }

    // The answer

    private void answer() {
        if (refusals.isEmpty() && questions.isEmpty()) {
            return;
        }
        boolean refused = !refusals.isEmpty();
        String reason = "Kevlar: " + String.join(" ", refused ? refusals : questions);
        String answer = "{\"hookSpecificOutput\":{\"hookEventName\":\"PreToolUse\","
                + "\"permissionDecision\":\"" + (refused ? "deny" : "ask") + "\","
                + "\"permissionDecisionReason\":\"" + Json.escape(reason) + "\"}}";
        new PrintStream(System.out, true, StandardCharsets.UTF_8).println(answer);
    }

    // Files and git

    private Path resolve(String path) {
        String clean = path.replaceFirst("^~(?=$|[/\\\\])",
                Matcher.quoteReplacement(System.getProperty("user.home")));
        if (System.getProperty("os.name").startsWith("Windows")) {
            // Git Bash writes C:\ as /c/.
            clean = clean.replaceFirst("^/([a-zA-Z])(?=$|/)", "$1:");
            clean = clean.matches("[a-zA-Z]:") ? clean + "/" : clean;
        }
        try {
            return folder.resolve(clean).normalize();
        } catch (InvalidPathException error) {
            // The shell still has to fill in the path, as in `cd "$HOME"`.
            return folder;
        }
    }

    private static String read(Path file) throws IOException {
        // Unlike Files.readString, this accepts a file that is not UTF-8.
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }

    private static List<String> command(String... args) {
        List<String> command = new ArrayList<>(List.of("git", "-c", "core.quotepath=false"));
        command.addAll(Arrays.asList(args));
        return command;
    }

    /** What git prints, or null if it fails. */
    private String ask(String... args) throws IOException {
        String said = run(command(args));
        return said == null ? null : said.strip();
    }

    /** The file names that a git command with `-z` prints. */
    private List<String> names(List<String> command) throws IOException {
        String said = run(command);
        return said == null ? List.of()
                : Arrays.stream(said.split("\0")).filter(name -> !name.equals("\n")).toList();
    }

    private String run(List<String> command) throws IOException {
        StringBuilder text = new StringBuilder();
        return run(command, line -> text.append(line).append('\n')) ? text.toString() : null;
    }

    private boolean run(List<String> command, Consumer<String> line) throws IOException {
        Process process = new ProcessBuilder(command)
                .directory(folder.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        process.getOutputStream().close();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            reader.lines().forEach(line);
            if (!process.waitFor(GIT_SECONDS, TimeUnit.SECONDS)) {
                throw new IOException("git did not end: " + String.join(" ", command));
            }
            return process.exitValue() == 0;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", error);
        } finally {
            process.destroy();
        }
    }

    /** Splits a command line into commands, and each command into words without their quotes. */
    private static final class Shell {
        private final String text;
        private final boolean powershell;
        private final List<List<String>> commands = new ArrayList<>();
        private List<String> words = new ArrayList<>();
        private StringBuilder word;
        private int at;

        Shell(String text, boolean powershell) {
            this.text = text.replace("\r\n", "\n");
            this.powershell = powershell;
        }

        List<List<String>> commands() {
            char escape = powershell ? '`' : '\\';
            while (at < text.length()) {
                char next = text.charAt(at);
                if (next == escape && at + 1 < text.length()) {
                    // An escaped end of line continues the command.
                    if (text.charAt(at + 1) != '\n') {
                        append(text.charAt(at + 1));
                    }
                    at += 2;
                } else if (powershell && word == null && isHereString()) {
                    hereString();
                } else if (next == '\'') {
                    int end = indexOr(text.indexOf('\'', at + 1));
                    append(text.substring(at + 1, end));
                    at = end + 1;
                } else if (next == '"') {
                    at++;
                    doubleQuoted(escape);
                } else if (!powershell && text.startsWith("$(", at)) {
                    int start = at;
                    at = afterSubstitution(at + 2);
                    append(text.substring(start, at));
                } else if (!powershell && text.startsWith("<<", at) && !text.startsWith("<<<", at)) {
                    endWord();
                    int line = indexOr(text.indexOf('\n', at));
                    int end = afterHereDocument(at);
                    // The rest of the line still belongs to the command.
                    String rest = text.substring(at, line)
                            .replaceFirst("^<<-?\\s*(\"[^\"]*\"|'[^']*'|\\S+)", "");
                    commands.addAll(continued(rest));
                    at = end;
                } else if (next == '#' && word == null) {
                    at = indexOr(text.indexOf('\n', at));
                } else if (next == '&' && at > 0 && text.charAt(at - 1) == '>') {
                    append(next);
                    at++;
                } else if (";|&\n()".indexOf(next) >= 0) {
                    endCommand();
                    at++;
                } else if (Character.isWhitespace(next)) {
                    endWord();
                    at++;
                } else {
                    append(next);
                    at++;
                }
            }
            endCommand();
            return commands;
        }

        /** The words after a here-document's name join the command that it feeds. */
        private List<List<String>> continued(String rest) {
            List<List<String>> after = new ArrayList<>(new Shell(rest, false).commands());
            if (!after.isEmpty() && !rest.strip().matches("(?s)[;|&].*")) {
                words.addAll(after.remove(0));
            }
            endCommand();
            return after;
        }

        private void doubleQuoted(char escape) {
            append("");
            while (at < text.length() && text.charAt(at) != '"') {
                if (text.charAt(at) == escape && at + 1 < text.length()
                        && (powershell || "\"\\$`\n".indexOf(text.charAt(at + 1)) >= 0)) {
                    append(text.charAt(at + 1));
                    at += 2;
                } else if (text.startsWith("$(", at)) {
                    int start = at;
                    at = afterSubstitution(at + 2);
                    append(text.substring(start, at));
                } else {
                    append(text.charAt(at));
                    at++;
                }
            }
            at++;
        }

        /** The place after the `)` that ends a `$(`. */
        private int afterSubstitution(int from) {
            int depth = 1;
            int i = from;
            while (i < text.length() && depth > 0) {
                char next = text.charAt(i);
                if (next == '\\' && !powershell) {
                    i += 2;
                } else if (next == '\'' || next == '"') {
                    i = indexOr(text.indexOf(next, i + 1)) + 1;
                } else if (!powershell && text.startsWith("<<", i) && !text.startsWith("<<<", i)) {
                    i = afterHereDocument(i);
                } else {
                    depth += next == '(' ? 1 : next == ')' ? -1 : 0;
                    i++;
                }
            }
            return Math.min(i, text.length());
        }

        /** The place after the last line of a here-document. */
        private int afterHereDocument(int from) {
            Matcher start = Pattern.compile("<<-?\\s*(?:\"([^\"]*)\"|'([^']*)'|\\\\?([^\\s;|&<>()]+))")
                    .matcher(text).region(from, text.length());
            if (!start.lookingAt()) {
                return from + 2;
            }
            String name = start.group(1) != null ? start.group(1)
                    : start.group(2) != null ? start.group(2) : start.group(3);
            Matcher end = Pattern.compile("^\\t*" + Pattern.quote(name) + "[ \\t]*$", Pattern.MULTILINE)
                    .matcher(text);
            int body = text.indexOf('\n', start.end());
            return body >= 0 && end.find(body + 1) ? end.end() : text.length();
        }

        private boolean isHereString() {
            return text.startsWith("@'\n", at) || text.startsWith("@\"\n", at);
        }

        private void hereString() {
            String end = "\n" + text.charAt(at + 1) + "@";
            int stop = indexOr(text.indexOf(end, at + 2));
            append(text.substring(Math.min(at + 3, stop), stop));
            at = Math.min(stop + end.length(), text.length());
        }

        private int indexOr(int found) {
            return found < 0 ? text.length() : found;
        }

        private void append(Object more) {
            word = (word == null ? new StringBuilder() : word).append(more);
        }

        private void endWord() {
            if (word != null) {
                words.add(word.toString());
                word = null;
            }
        }

        private void endCommand() {
            endWord();
            if (!words.isEmpty()) {
                commands.add(words);
                words = new ArrayList<>();
            }
        }
    }

    /** Reads JSON into maps, lists, strings, numbers, booleans and nulls. */
    private static final class Json {
        private final String text;
        private int at;

        Json(String text) {
            this.text = text;
        }

        Object read() {
            Object value = value();
            space();
            if (at < text.length()) {
                throw problem();
            }
            return value;
        }

        private Object value() {
            space();
            if (at >= text.length()) {
                throw problem();
            }
            return switch (text.charAt(at)) {
                case '{' -> object();
                case '[' -> array();
                case '"' -> string();
                default -> literal();
            };
        }

        private Map<String, Object> object() {
            Map<String, Object> object = new LinkedHashMap<>();
            at++;
            while (!ends('}')) {
                space();
                String key = string();
                space();
                expect(':');
                object.put(key, value());
            }
            return object;
        }

        private List<Object> array() {
            List<Object> array = new ArrayList<>();
            at++;
            while (!ends(']')) {
                array.add(value());
            }
            return array;
        }

        /** Goes past the comma before the next item, or past the end. */
        private boolean ends(char end) {
            space();
            if (at < text.length() && text.charAt(at) == end) {
                at++;
                return true;
            }
            if (at < text.length() && text.charAt(at) == ',') {
                at++;
            }
            return false;
        }

        private String string() {
            expect('"');
            StringBuilder string = new StringBuilder();
            while (at < text.length() && text.charAt(at) != '"') {
                char next = text.charAt(at++);
                if (next == '\\' && at < text.length()) {
                    char escaped = text.charAt(at++);
                    int known = "nrtbf".indexOf(escaped);
                    if (escaped == 'u' && at + 4 <= text.length()) {
                        next = (char) Integer.parseInt(text.substring(at, at + 4), 16);
                        at += 4;
                    } else {
                        next = known < 0 ? escaped : "\n\r\t\b\f".charAt(known);
                    }
                }
                string.append(next);
            }
            expect('"');
            return string.toString();
        }

        private Object literal() {
            Matcher found = Pattern.compile("true|false|null|-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?")
                    .matcher(text).region(at, text.length());
            if (!found.lookingAt()) {
                throw problem();
            }
            at = found.end();
            return switch (found.group()) {
                case "true" -> true;
                case "false" -> false;
                case "null" -> null;
                default -> Double.valueOf(found.group());
            };
        }

        private void space() {
            while (at < text.length() && Character.isWhitespace(text.charAt(at))) {
                at++;
            }
        }

        private void expect(char wanted) {
            if (at >= text.length() || text.charAt(at) != wanted) {
                throw problem();
            }
            at++;
        }

        private IllegalArgumentException problem() {
            return new IllegalArgumentException("its input is not JSON, at character " + at);
        }

        static String escape(String text) {
            StringBuilder escaped = new StringBuilder();
            for (char next : text.toCharArray()) {
                if (next == '"' || next == '\\') {
                    escaped.append('\\').append(next);
                } else if (next < ' ') {
                    escaped.append(String.format("\\u%04x", (int) next));
                } else {
                    escaped.append(next);
                }
            }
            return escaped.toString();
        }
    }
}
