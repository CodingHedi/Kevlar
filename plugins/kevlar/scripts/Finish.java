import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sends Claude back to work if it changed Java code and no test ran afterwards, as a Stop hook.
 * Reads the hook's JSON from its input, and prints a decision only if a test is missing.
 *
 * <p>It looks only at the current turn, which starts with the prompt of the user. The session's
 * transcript has the time of each edit, command and test. A file that a command changed counts if the
 * command names a Java file, and if the time of the file is within the time of the command. Files
 * outside of a Maven or Gradle build do not count, and neither do files that are as they were before.
 *
 * <p>A needless reminder is worse than a missing one, because it costs the user time in each turn.
 * So it stays silent if it is not sure: for files that git or a formatter writes, for the work of an
 * agent, whose tests are in another transcript, and if it cannot read the transcript, for example
 * because its format changed.
 *
 * <p>Claude is sent back twice at most in a turn, and the second time only if it changed code again.
 *
 * <p>It runs with {@code java Finish.java} on JDK 17 or later, and needs only git.
 */
public final class Finish {

    private static final int MAX_REMINDERS = 2;
    private static final int MAX_NAMES = 5;

    public static void main(String[] args) {
        try {
            String hook = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
            String transcript = text(hook, "transcript_path");
            String prompt = text(hook, "prompt_id");
            String folder = text(hook, "cwd");
            if (transcript == null || prompt == null || folder == null
                    || !Files.isRegularFile(Path.of(transcript)) || !Files.isDirectory(Path.of(folder))) {
                return;
            }
            Turn turn = Turn.read(Path.of(transcript), prompt);
            boolean sentBack = hook.contains("\"stop_hook_active\":true");
            if (turn.reminders >= MAX_REMINDERS || (sentBack && turn.reminders == 0)
                    || !turn.isOpen(turn.lastPossibleChange())) {
                return;
            }
            Map<String, Instant> changes = changes(turn, Path.of(folder));
            if (!changes.isEmpty() && turn.isOpen(Collections.max(changes.values()))) {
                sendBack(List.copyOf(changes.keySet()));
            }
        } catch (IOException | IllegalArgumentException | DateTimeException error) {
            // An exit code other than 0 would show an error to the user after each answer.
            System.err.println("finish: the end of the turn was not checked: " + error);
        }
    }

    private Finish() {}

    private static void sendBack(List<String> changed) {
        List<String> shown = changed.subList(0, Math.min(MAX_NAMES, changed.size()));
        int more = changed.size() - shown.size();
        String reason = "Kevlar: Java code changed, and no test ran afterwards: " + String.join(", ", shown)
                + (more > 0 ? ", and " + more + " more" : "") + ". Run the tests that cover it, and fix what "
                + "fails. If they cannot run here, if the project is tested in another way, or if the user "
                + "does not want it, say so. Then give your complete answer again, with the result.";
        new PrintStream(System.out, true, StandardCharsets.UTF_8)
                .println("{\"decision\":\"block\",\"reason\":\"" + escape(reason) + "\"}");
    }

    // The files

    /** The Java files of a build that the turn changed, with the time of their last change. */
    private static Map<String, Instant> changes(Turn turn, Path folder) throws IOException {
        String top = git(folder, "rev-parse", "--show-toplevel");
        // The real path, because git and the tools can write the same folder in different ways.
        Path root = (top == null ? folder : Path.of(top.strip())).toRealPath();
        Set<String> candidates = top == null ? Set.of() : candidates(root, turn);
        Map<String, Instant> changes = new TreeMap<>();
        for (Map.Entry<Path, Instant> edit : turn.edits.entrySet()) {
            Path file = edit.getKey();
            if (file.toString().endsWith(".java") && Files.isRegularFile(file)
                    && isInBuild(file.toRealPath(), root)) {
                String name = name(root, file.toRealPath());
                if (top == null || candidates.contains(name)) {
                    changes.put(name, edit.getValue());
                }
            }
        }
        for (String candidate : candidates) {
            Path file = root.resolve(candidate);
            if (Files.isRegularFile(file) && isInBuild(file, root)) {
                Instant time = Files.getLastModifiedTime(file).toInstant();
                if (turn.commands.stream().anyMatch(command -> command.contains(time))) {
                    changes.merge(candidate, time, (a, b) -> a.isAfter(b) ? a : b);
                }
            }
        }
        return changes;
    }

    private static String name(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    /** The Java files that differ from the last commit, or that a commit of this turn changed. */
    private static Set<String> candidates(Path root, Turn turn) throws IOException {
        Set<String> names = new TreeSet<>();
        for (String entry : split(git(root, "status", "--porcelain", "-z", "--no-renames",
                "--untracked-files=all", "--", "*.java"))) {
            // Each entry starts with two letters for the state, and a space.
            names.add(entry.substring(Math.min(3, entry.length())));
        }
        // Git counts whole seconds.
        for (String entry : split(git(root, "log", "--since=" + turn.start.minusSeconds(1), "--name-only",
                "--no-renames", "--pretty=format:", "-z", "--", "*.java"))) {
            names.add(entry.strip());
        }
        return names;
    }

    private static List<String> split(String names) {
        return names == null ? List.of()
                : Arrays.stream(names.split("\0")).filter(name -> !name.isBlank()).toList();
    }

    private static boolean isInBuild(Path file, Path root) {
        for (Path folder = file.getParent(); folder != null && folder.startsWith(root);
                folder = folder.getParent()) {
            if (Files.exists(folder.resolve("pom.xml")) || Files.exists(folder.resolve("build.gradle"))
                    || Files.exists(folder.resolve("build.gradle.kts"))) {
                return true;
            }
        }
        return false;
    }

    /** What git prints, or null if it fails. The time limit of the hook also ends git. */
    private static String git(Path folder, String... args) throws IOException {
        List<String> command = new ArrayList<>(List.of("git", "-c", "core.quotepath=false"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
                .directory(folder.toFile())
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
        try {
            process.getOutputStream().close();
            String said = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return process.waitFor() == 0 ? said : null;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", error);
        } finally {
            process.destroy();
        }
    }

    /** What the transcript says about the current turn. */
    private static final class Turn {
        private static final Pattern TOOL_USE =
                Pattern.compile("\"type\":\"tool_use\",\"id\":\"([^\"]+)\",\"name\":\"([^\"]+)\"");

        /** What Claude Code writes into the transcript when a hook sends Claude back. */
        private static final String REMINDER = "Stop hook feedback";

        private final Map<Path, Instant> edits = new HashMap<>();
        private final List<Span> commands = new ArrayList<>();
        private final Map<String, Call> running = new HashMap<>();
        private Instant start;
        private Instant tested;
        private int reminders;
        private Instant reminded;

        private enum Kind { EDIT, COMMAND, TEST }

        private record Call(Kind kind, Path file, Instant from) {}

        private record Span(Instant from, Instant to) {
            boolean contains(Instant time) {
                return !time.isBefore(from) && !time.isAfter(to);
            }
        }

        /** Reads the transcript, which has one JSON object in each line. */
        static Turn read(Path transcript, String prompt) throws IOException {
            Turn turn = new Turn();
            // This reader accepts text that is not valid UTF-8.
            try (BufferedReader lines = new BufferedReader(
                    new InputStreamReader(Files.newInputStream(transcript), StandardCharsets.UTF_8))) {
                for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                    if (!line.contains("\"timestamp\":\"")) {
                        // For example a copy of a request, which repeats earlier entries.
                        continue;
                    }
                    if (turn.start != null) {
                        turn.add(line);
                    } else if (line.contains("\"type\":\"user\"") && prompt.equals(text(line, "promptId"))) {
                        turn.start = time(line);
                    }
                }
            }
            return turn;
        }

        private void add(String line) {
            for (Matcher use = TOOL_USE.matcher(line); use.find(); ) {
                // The working folder comes after the time. Its name must not look like an input.
                int end = Math.max(use.end(), line.lastIndexOf("\"timestamp\":\""));
                String input = line.substring(use.end(), end);
                Call call = call(use.group(2), input, time(line));
                if (call != null) {
                    running.put(use.group(1), call);
                }
            }
            String result = running.isEmpty() ? null : text(line, "tool_use_id");
            Call ended = result == null ? null : running.remove(result);
            if (ended != null) {
                end(ended, time(line), line.contains("\"is_error\":true"));
            }
            if (line.contains(REMINDER) && line.contains("Kevlar: ") && line.contains("\"isMeta\":true")) {
                reminders++;
                reminded = time(line);
            }
        }

        private static Call call(String tool, String input, Instant from) {
            switch (tool) {
                case "Edit", "Write", "MultiEdit" -> {
                    String file = text(input, "file_path");
                    return file == null ? null : new Call(Kind.EDIT, Path.of(file), from);
                }
                case "Bash", "PowerShell" -> {
                    String command = text(input, "command");
                    if (command == null) {
                        return null;
                    }
                    Shell shell = new Shell(command, tool.equals("PowerShell"));
                    if (shell.runsTests()) {
                        return new Call(Kind.TEST, null, from);
                    }
                    return shell.changesJava() ? new Call(Kind.COMMAND, null, from) : null;
                }
                case "Agent", "Task" -> {
                    // It can have run the tests. Its commands are in another transcript.
                    return new Call(Kind.TEST, null, from);
                }
                default -> {
                    // For example an IDE that runs a configuration with the name of a test.
                    boolean test = tool.startsWith("mcp__")
                            && (tool + input).toLowerCase(Locale.ROOT).contains("test");
                    return test ? new Call(Kind.TEST, null, from) : null;
                }
            }
        }

        private void end(Call call, Instant time, boolean failed) {
            switch (call.kind) {
                case EDIT -> {
                    if (!failed) {
                        edits.put(call.file, time);
                    }
                }
                case COMMAND -> commands.add(new Span(call.from, time));
                // The end counts, because the build can format the files before it tests them. A test
                // that failed or that the user refused also counts, because Claude reports that.
                case TEST -> tested = time;
            }
        }

        private Instant lastPossibleChange() {
            List<Instant> times = new ArrayList<>(edits.values());
            commands.forEach(command -> times.add(command.to));
            return times.isEmpty() ? null : Collections.max(times);
        }

        /** Whether neither a test nor a reminder came after this change. */
        private boolean isOpen(Instant change) {
            return change != null && isBefore(tested, change) && isBefore(reminded, change);
        }

        private static boolean isBefore(Instant event, Instant change) {
            return event == null || event.isBefore(change);
        }

        private static Instant time(String line) {
            return Instant.parse(text(line.substring(line.lastIndexOf("\"timestamp\":\"")), "timestamp"));
        }
    }

    /** The simple commands of a command line, each as words without their quotes. */
    private static final class Shell {
        /**
         * The text of a file or a message inside of a command, for Bash and for PowerShell. Group 2 is
         * the rest of the first line, which can have another command.
         */
        private static final Pattern TEXT_BLOCK = Pattern.compile(
                "<<-?\\s*['\"]?(\\w+)['\"]?([^\\n]*)(?s:.*?)\\n\\s*\\1(?=\\s|$)"
                        + "|@(['\"])\\r?\\n(?s:.*?)\\n\\3@");
        private static final Set<String> BUILD_TOOLS = Set.of("mvn", "mvnw", "mvnd", "gradle", "gradlew");
        private static final Pattern BUILD_GOAL = Pattern.compile(
                "(?:.*:)?(?:test|verify|check|build|install|package|deploy|integration-test|\\w+Tests?)");
        private static final Set<String> RUNNERS = Set.of("make", "just", "task", "ant", "bazel");
        private static final Pattern RUNNER_GOAL = Pattern.compile("tests?(?:[-_:].*)?|check|verify");
        private static final Pattern TEST_SCRIPT =
                Pattern.compile("(?i).*(?:test|check|verify)[^/\\\\]*\\.(?:sh|ps1|cmd|bat)");
        private static final Set<String> SHELLS = Set.of("bash", "sh", "zsh", "cmd", "pwsh", "powershell");
        private static final Pattern RUN_TEXT = Pattern.compile("-\\w*c|//?c|(?i:-command)");

        /** Commands of git that write files which somebody changed before. A commit can format them. */
        private static final Set<String> GIT_WRITES = Set.of("switch", "checkout", "merge", "rebase", "pull",
                "stash", "reset", "restore", "cherry-pick", "revert", "am", "apply", "commit");
        private static final Pattern SETTING = Pattern.compile("\\w+=.*");

        private final String text;

        private final boolean powershell;
        private final List<List<String>> commands = new ArrayList<>();
        private List<String> words = new ArrayList<>();
        private StringBuilder word;

        Shell(String text, boolean powershell) {
            this.text = text;
            this.powershell = powershell;
            split(TEXT_BLOCK.matcher(text).replaceAll(" $2"));
        }

        private void split(String text) {
            char quote = 0;
            boolean comment = false;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                char next = i + 1 < text.length() ? text.charAt(i + 1) : 0;
                if (comment) {
                    comment = next != '\n';
                } else if (quote != 0) {
                    if (c == quote) {
                        quote = 0;
                    } else if (c == '\\' && quote == '"' && !powershell && (next == '"' || next == '\\')) {
                        word.append(next);
                        i++;
                    } else {
                        word.append(c);
                    }
                } else if (c == (powershell ? '`' : '\\') && next == '\n') {
                    i++;
                } else if (c == '\\' && !powershell && "'\" ".indexOf(next) >= 0) {
                    word = word == null ? new StringBuilder() : word;
                    word.append(next);
                    i++;
                } else if (c == '#' && word == null) {
                    comment = next != '\n';
                } else if (c == '"' || c == '\'') {
                    quote = c;
                    word = word == null ? new StringBuilder() : word;
                } else if (Character.isWhitespace(c) || ";&|(){}!".indexOf(c) >= 0) {
                    endWord();
                    if (c == '\n' || ";&|()".indexOf(c) >= 0) {
                        endCommand();
                    }
                } else {
                    word = word == null ? new StringBuilder() : word;
                    word.append(c);
                }
            }
            endWord();
            endCommand();
        }

        private void endWord() {
            if (word != null) {
                words.add(word.toString());
                word = null;
            }
        }

        private void endCommand() {
            if (!words.isEmpty()) {
                commands.add(words);
                words = new ArrayList<>();
            }
        }

        boolean runsTests() {
            return commands.stream().anyMatch(this::runsTests);
        }

        private boolean runsTests(List<String> command) {
            if (first(command).equals("git")) {
                return false;
            }
            boolean shell = false;
            for (int i = 0; i < command.size(); i++) {
                String word = command.get(i);
                List<String> rest = command.subList(i + 1, command.size());
                boolean isCommand = shell && RUN_TEXT.matcher(command.get(i - 1)).matches();
                if (isCommand && new Shell(word, powershell).runsTests()
                        // A variable can contain the path of a build tool.
                        || (word.startsWith("$") || BUILD_TOOLS.contains(program(word))) && buildsWithTests(rest)
                        || RUNNERS.contains(program(word))
                                && rest.stream().anyMatch(goal -> RUNNER_GOAL.matcher(goal).matches())
                        || TEST_SCRIPT.matcher(word).matches()) {
                    return true;
                }
                shell |= SHELLS.contains(program(word));
            }
            return false;
        }

        private static boolean buildsWithTests(List<String> args) {
            boolean tests = false;
            for (int i = 0; i < args.size(); i++) {
                String arg = args.get(i);
                boolean skips = arg.startsWith("-DskipTests") || arg.startsWith("-Dmaven.test.skip")
                        || i > 0 && args.get(i - 1).equals("-x") && arg.endsWith("test");
                if (skips && !arg.endsWith("=false")) {
                    return false;
                }
                tests |= BUILD_GOAL.matcher(arg).matches();
            }
            return tests;
        }

        /** Whether the command can have changed Java code, and did more than to format it. */
        boolean changesJava() {
            return text.contains(".java") && commands.stream().noneMatch(command -> first(command).equals("git")
                    ? command.stream().anyMatch(GIT_WRITES::contains)
                    : command.stream().map(Shell::program)
                            .anyMatch(name -> BUILD_TOOLS.contains(name) || name.contains("format")));
        }

        /** The program of a command, after settings such as `JAVA_HOME=/jdk`. */
        private static String first(List<String> command) {
            return command.stream().filter(word -> !SETTING.matcher(word).matches())
                    .findFirst().map(Shell::program).orElse("");
        }

        /** The name of a program without its folder and its ending. A variable such as $MVN also has one. */
        private static String program(String word) {
            return word.substring(Math.max(word.lastIndexOf('/'), word.lastIndexOf('\\')) + 1)
                    .toLowerCase(Locale.ROOT)
                    .replaceAll("[${}]|\\.(cmd|bat|exe)$", "");
        }
    }

    // JSON

    /**
     * The first text with this name, or null. A quote inside of a text is escaped in JSON, so a text
     * that contains the same name does not match.
     */
    private static String text(String json, String name) {
        String key = "\"" + name + "\":\"";
        int at = json.indexOf(key);
        if (at < 0) {
            return null;
        }
        StringBuilder text = new StringBuilder();
        for (int i = at + key.length(); i < json.length() && json.charAt(i) != '"'; i++) {
            char next = json.charAt(i);
            if (next == '\\' && i + 1 < json.length()) {
                next = json.charAt(++i);
                if (next == 'u' && i + 4 < json.length()) {
                    next = (char) Integer.parseInt(json.substring(i + 1, i + 5), 16);
                    i += 4;
                } else {
                    int known = "nrt".indexOf(next);
                    next = known < 0 ? next : "\n\r\t".charAt(known);
                }
            }
            text.append(next);
        }
        return text.toString();
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("\"", "\\\"").replaceAll("\\p{Cntrl}", " ");
    }
}
