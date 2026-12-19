import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Пишет "шумный" вывод (логи задач, прогресс) в отдельный файл.
 * Основная консоль остаётся чистой: там только ввод, подсказки и итоговый отчёт.
 */
public final class ProcessLogger {
    private static final Object LOCK = new Object();
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static BufferedWriter writer;

    private ProcessLogger() {}

    /** Открывает (пересоздаёт) файл лога. */
    public static void init(Path logFile) throws IOException {
        synchronized (LOCK) {
            if (logFile.getParent() != null) {
                Files.createDirectories(logFile.getParent());
            }
            writer = Files.newBufferedWriter(
                    logFile,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
            );
        }
    }

    /** Одно событие процесса: старт, финиш, ретрай и т.п. */
    public static void log(String text) {
        synchronized (LOCK) {
            writeLocked(LocalTime.now().format(TIME) + " " + text);
        }
    }

    /** Снимок прогресса всех активных задач одной строкой. */
    public static void progress(List<String> activeLines) {
        if (activeLines.isEmpty()) return;
        synchronized (LOCK) {
            writeLocked(LocalTime.now().format(TIME) + " [PROGRESS] "
                    + String.join(" | ", activeLines));
        }
    }

    public static void close() {
        synchronized (LOCK) {
            if (writer != null) {
                try {
                    writer.flush();
                    writer.close();
                } catch (IOException ignored) {}
                writer = null;
            }
        }
    }

    private static void writeLocked(String line) {
        if (writer == null) return;
        try {
            writer.write(line);
            writer.newLine();
            writer.flush(); // чтобы --watch видел строки сразу
        } catch (IOException ignored) {}
    }
}