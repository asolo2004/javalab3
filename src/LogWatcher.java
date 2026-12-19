import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Простой "tail -f" на Java: следит за файлом и печатает новые строки в свою консоль.
 */
public class LogWatcher {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.out.println("Использование: java LogWatcher <logfile>");
            return;
        }
        Path file = Path.of(args[0]);

        System.out.println("В файле " + file.toAbsolutePath());
        System.out.println("Ctrl+C — выход.");
        System.out.println();

        int printed = 0;
        while (true) {
            if (Files.exists(file)) {
                try {
                    List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);

                    if (lines.size() < printed) {
                        printed = 0;
                    }

                    for (int i = printed; i < lines.size(); i++) {
                        System.out.println(lines.get(i));
                    }
                    printed = lines.size();
                } catch (Exception ignored) {
                    // файл могут пересоздавать прямо сейчас
                }
            }
            Thread.sleep(500);
        }
    }
}