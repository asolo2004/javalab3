import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Открывает отдельное окно терминала и запускает в нём LogWatcher.
 * Поддерживаются Windows, macOS и Linux.
 */
public final class TerminalLauncher {
    private TerminalLauncher() {}

    public static void openWatcher(Path logFile) {
        String os = System.getProperty("os.name").toLowerCase();
        String classpath = System.getProperty("java.class.path");
        String logPath = logFile.toAbsolutePath().toString();

        try {
            if (os.contains("win")) {
                // cmd /c start "" java -cp <cp> LogWatcher <log>
                List<String> cmd = new ArrayList<>();
                cmd.add("cmd");
                cmd.add("/c");
                cmd.add("start");
                cmd.add(""); // пустой заголовок окна
                cmd.add("java");
                cmd.add("-cp");
                cmd.add(classpath);
                cmd.add("LogWatcher");
                cmd.add(logPath);
                new ProcessBuilder(cmd).start();
                System.out.println("Открыто окно терминала для просмотра логов.");
                return;
            }

            if (os.contains("mac")) {
                String script = "java -cp \"" + classpath + "\" LogWatcher \"" + logPath + "\"";
                String escaped = script.replace("\\", "\\\\").replace("\"", "\\\"");
                String appleScript = "tell application \"Terminal\" to do script \"" + escaped + "\"";
                new ProcessBuilder("osascript", "-e", appleScript).start();
                System.out.println("Открыто окно Terminal для просмотра логов.");
                return;
            }

            // Linux / Unix: пробуем несколько терминалов
            List<String> base = List.of("java", "-cp", classpath, "LogWatcher", logPath);
            List<List<String>> candidates = List.of(
                    combine(List.of("xterm", "-e"), base),
                    combine(List.of("gnome-terminal", "--"), base),
                    combine(List.of("konsole", "-e"), base),
                    combine(List.of("xfce4-terminal", "-e"), base)
            );

            for (List<String> cmd : candidates) {
                try {
                    new ProcessBuilder(cmd).start();
                    System.out.println("Открыто окно терминала для просмотра логов ("
                            + cmd.get(0) + ").");
                    return;
                } catch (IOException ignored) {
                    // пробуем следующий терминал
                }
            }

        } catch (IOException e) {
            // падаем в ручную инструкцию ниже
        }

        System.out.println("Не удалось автоматически открыть второе окно терминала.");
        System.out.println("Запустите вручную в другом окне:");
        System.out.println("  java -cp \"" + classpath + "\" LogWatcher \"" + logPath + "\"");
    }

    private static List<String> combine(List<String> prefix, List<String> base) {
        List<String> res = new ArrayList<>(prefix);
        res.addAll(base);
        return res;
    }
}