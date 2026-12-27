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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sends Claude back to work if it changed Java code and no test ran afterwards, as a Stop hook.
 * Reads the hook's JSON from its input, and prints a decision only if a test is missing.
 *
 * <p>It looks only at the current turn, which starts with the prompt of the user. The session's
 * transcript says which commands ran in it, and git and the times of the files say what changed.
 * Files that changed before the prompt, and files outside a Maven or Gradle build, do not count.
 *
 * <p>Claude is sent back twice at most in a turn, and the second time only if it changed code again.
 * If the transcript cannot be read, for example because its format changed, nothing happens.
 *
 * <p>It runs with {@code java Finish.java} on JDK 17 or later, and needs only git.
 */
public final class Finish {

    private static final int MAX_REMINDERS = 2;
    private static final int MAX_NAMES = 5;
    private static final long GIT_SECONDS = 10;

    /** What Claude Code writes into the transcript when this hook sends Claude back. */
    private static final String REMINDER = "Stop hook feedback";

    private static final Set<String> SHELLS = Set.of("Bash", "PowerShell");
    private static final Set<String> CHANGING_TOOLS =
            Set.of("Edit", "Write", "MultiEdit", "Bash", "PowerShell", "Agent", "Task");
    private static final Pattern TOOL_USE =
            Pattern.compile("\"type\":\"tool_use\",\"id\":\"([^\"]+)\",\"name\":\"([^\"]+)\"");

    /** A command of Maven or Gradle, after settings and programs such as `timeout 60`. */
    private static final Pattern BUILD = Pattern.compile(
            "\\s*(?:(?:\\w+=\\S*|time|timeout\\s+\\S+|env|exec|nohup|(?:ba)?sh|cmd\\s+//?c)\\s+)*"
                    + "[\"']?(?:[^\\s\"']*[/\\\\])?(?:mvnd?|mvnw|gradlew?)(?:\\.cmd|\\.bat)?[\"']?(\\s.*)");
    private static final Pattern TESTING = Pattern.compile(
            "[\\s:](?:test|verify|check|build|install|package|deploy|\\w+Tests?)(?=$|[\\s\"'])");
    private static final Pattern NOT_TESTING =
            Pattern.compile("-DskipTests(?!=false)|-Dmaven\\.test\\.skip(?!=false)|-x\\s+\\S*test\\b");

    private final Path root;
    private final Instant start;

    private Finish(Path root, Instant start) {
        this.root = root;
        this.start = start;
    }

    /**
     * What the transcript says about the current turn.
     *
     * @param start when the user sent the prompt, or null if the transcript does not have it
     * @param canChange whether a tool ran that can change files
     * @param tested when the last test ended, or null
     * @param reminders how often this hook sent Claude back
     * @param reminded when it did so last, or null
     */
    private record Turn(
            Instant start, boolean canChange, Instant tested, int reminders, Instant reminded) {}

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
            Turn turn = read(Path.of(transcript), prompt);
            if (turn.start == null || !turn.canChange || turn.reminders >= MAX_REMINDERS) {
                return;
            }
            String top = git(Path.of(folder), "rev-parse", "--show-toplevel");
            if (top != null) {
                new Finish(Path.of(top.strip()), turn.start).check(turn);
            }
        } catch (IOException | IllegalArgumentException | DateTimeException error) {
            System.err.println("finish: the end of the turn was not checked: " + error.getMessage());
            System.exit(1);
        }
    }

    private void check(Turn turn) throws IOException {
        Instant last = null;
        List<String> changed = new ArrayList<>();
        for (String name : candidates()) {
            Path file = root.resolve(name);
            if (!Files.isRegularFile(file) || !isInBuild(file)) {
                continue;
            }
            Instant time = Files.getLastModifiedTime(file).toInstant();
            if (!time.isBefore(start)) {
                changed.add(name);
                last = last == null || time.isAfter(last) ? time : last;
            }
        }
        if (last == null || isAfter(turn.tested, last) || isAfter(turn.reminded, last)) {
            return;
        }
        List<String> shown = changed.subList(0, Math.min(MAX_NAMES, changed.size()));
        int more = changed.size() - shown.size();
        String reason = "Kevlar: Java code changed, and no test ran afterwards: " + String.join(", ", shown)
                + (more > 0 ? ", and " + more + " more" : "") + ". Run the tests that cover it, and fix what "
                + "fails. If they cannot run here, or if the project is tested in another way, say so. Then "
                + "give your complete answer again, with the result of the tests.";
        new PrintStream(System.out, true, StandardCharsets.UTF_8)
                .println("{\"decision\":\"block\",\"reason\":\"" + escape(reason) + "\"}");
    }

    private static boolean isAfter(Instant event, Instant change) {
        return event != null && !event.isBefore(change);
    }

    // The files

    /** The Java files that differ from the last commit, or that a commit of this turn changed. */
    private Set<String> candidates() throws IOException {
        Set<String> names = new TreeSet<>();
        String status = git(root, "status", "--porcelain", "-z", "--no-renames", "--untracked-files=all",
                "--", "*.java");
        for (String entry : split(status)) {
            // Each entry starts with two letters for the state, and a space.
            names.add(entry.substring(Math.min(3, entry.length())));
        }
        // Git counts whole seconds.
        String commits = git(root, "log", "--since=" + start.minusSeconds(1), "--name-only", "--no-renames",
                "--pretty=format:", "-z", "--", "*.java");
        for (String entry : split(commits)) {
            names.add(entry.strip());
        }
        return names;
    }

    private static List<String> split(String names) {
        return names == null ? List.of()
                : Arrays.stream(names.split("\0")).filter(name -> !name.isBlank()).toList();
    }

    private boolean isInBuild(Path file) {
        for (Path folder = file.getParent(); folder != null && folder.startsWith(root);
                folder = folder.getParent()) {
            if (Files.exists(folder.resolve("pom.xml")) || Files.exists(folder.resolve("build.gradle"))
                    || Files.exists(folder.resolve("build.gradle.kts"))) {
                return true;
            }
        }
        return false;
    }

    /** What git prints, or null if it fails. */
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
            if (!process.waitFor(GIT_SECONDS, TimeUnit.SECONDS)) {
                throw new IOException("git did not end: " + String.join(" ", command));
            }
            return process.exitValue() == 0 ? said : null;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", error);
        } finally {
            process.destroy();
        }
    }

    // The transcript

    /** Reads the transcript, which has one JSON object in each line. */
    private static Turn read(Path transcript, String prompt) throws IOException {
        Instant start = null;
        boolean canChange = false;
        Instant tested = null;
        int reminders = 0;
        Instant reminded = null;
        Set<String> tests = new HashSet<>();
        // This reader accepts text that is not valid UTF-8.
        try (BufferedReader lines = new BufferedReader(
                new InputStreamReader(Files.newInputStream(transcript), StandardCharsets.UTF_8))) {
            for (String line = lines.readLine(); line != null; line = lines.readLine()) {
                if (start == null) {
                    if (line.contains("\"type\":\"user\"") && prompt.equals(text(line, "promptId"))) {
                        start = time(line);
                    }
                    continue;
                }
                for (Matcher use = TOOL_USE.matcher(line); use.find(); ) {
                    canChange |= CHANGING_TOOLS.contains(use.group(2));
                    String command = SHELLS.contains(use.group(2))
                            ? text(line.substring(use.end()), "command") : null;
                    if (command != null && runsTests(command)) {
                        tests.add(use.group(1));
                        tested = time(line);
                    }
                }
                String result = tests.isEmpty() ? null : text(line, "tool_use_id");
                if (result != null && tests.contains(result)) {
                    // The end counts, because the build can format the files before it tests them.
                    tested = time(line);
                }
                if (line.contains(REMINDER) && line.contains("Kevlar: ") && line.contains("\"isMeta\":true")) {
                    reminders++;
                    reminded = time(line);
                }
            }
        }
        return new Turn(start, canChange, tested, reminders, reminded);
    }

    private static boolean runsTests(String commands) {
        return Arrays.stream(commands.split("[;&|()\\n]+")).anyMatch(command -> {
            Matcher build = BUILD.matcher(command);
            return build.matches() && TESTING.matcher(build.group(1)).find()
                    && !NOT_TESTING.matcher(build.group(1)).find();
        });
    }

    private static Instant time(String line) {
        String time = text(line.substring(Math.max(0, line.lastIndexOf("\"timestamp\":"))), "timestamp");
        return time == null ? null : Instant.parse(time);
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
                } else if (next == 'n') {
                    next = '\n';
                } else if (next == 't') {
                    next = '\t';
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
