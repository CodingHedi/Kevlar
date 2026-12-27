import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;

/**
 * Allows Claude to read the pages of this plugin without asking the user, as a PermissionRequest
 * hook. Claude Code runs it only when it is about to ask.
 *
 * <p>The argument is the folder of the plugin. It allows only the Read tool, and only files in
 * {@code standards} and {@code skills}. For everything else it prints nothing, so Claude Code asks
 * as usual.
 *
 * <p>It runs with {@code java Allow.java} on JDK 17 or later.
 */
public final class Allow {

    private static final List<String> FOLDERS = List.of("standards", "skills");

    public static void main(String[] args) throws IOException {
        String hook = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);
        int input = hook.indexOf("\"tool_input\":{");
        if (args.length == 0 || input < 0 || !"Read".equals(text(hook, "tool_name"))) {
            return;
        }
        String file = text(hook.substring(input), "file_path");
        if (file != null && isPage(file, Path.of(args[0]))) {
            System.out.println("{\"hookSpecificOutput\":{\"hookEventName\":\"PermissionRequest\","
                    + "\"decision\":{\"behavior\":\"allow\"}}}");
        }
    }

    private Allow() {}

    private static boolean isPage(String name, Path plugin) {
        try {
            Path file = Path.of(name).normalize();
            // First only the name. On Windows, opening a name such as \\host\share would send the
            // user's sign-in to that host, before the user has answered.
            if (!isInFolders(file, plugin.normalize()) || !Files.isRegularFile(file)) {
                return false;
            }
            // Then the real path, because a link can lead out of the plugin.
            return isInFolders(file.toRealPath(), plugin.toRealPath());
        } catch (InvalidPathException | IOException error) {
            return false;
        }
    }

    private static boolean isInFolders(Path file, Path plugin) {
        return FOLDERS.stream().anyMatch(folder -> file.startsWith(plugin.resolve(folder)));
    }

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
}
