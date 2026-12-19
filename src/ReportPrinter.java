import java.util.List;
import java.util.Locale;

/**
 * Формирует итоговый отчёт в консоль.
 */
public final class ReportPrinter {
    private ReportPrinter() {}

    public static void print(List<DownloadTask> tasks, long totalTimeMs) {
        long success = tasks.stream().filter(t -> t.getStatus() == DownloadStatus.SUCCESS).count();
        long failed = tasks.stream().filter(t -> t.getStatus() == DownloadStatus.FAILED).count();
        long cancelled = tasks.stream().filter(t -> t.getStatus() == DownloadStatus.CANCELLED).count();

        System.out.println();
        System.out.println("ИТОГОВЫЙ ОТЧЁТ");
        System.out.printf("Всего задач: %d%n", tasks.size());
        System.out.printf("Успешно: %d%n", success);
        System.out.printf("Ошибок: %d%n", failed);
        System.out.printf("Отменено: %d%n", cancelled);
        System.out.printf("Общее время: %.2f с%n%n", totalTimeMs / 1000.0);

        System.out.printf("%-3s %-12s %-25s %-10s %-9s %-7s %s%n",
                "ID", "Статус", "Файл", "Размер", "Время, с", "Попытки", "Детали");
        System.out.println("-----------------------------------------------------------------------------------------------");

        for (DownloadTask t : tasks) {
            String fileName = t.getTargetFile().getFileName().toString();
            if (fileName.length() > 24) fileName = fileName.substring(0, 21) + "...";

            String size = (t.getTotalBytes() > 0 && t.getStatus() == DownloadStatus.SUCCESS)
                    ? SizeFormatter.human(t.getTotalBytes())
                    : SizeFormatter.human(t.getDownloadedBytes());

            double timeSec = (t.getStartTime() > 0 && t.getEndTime() > 0)
                    ? (t.getEndTime() - t.getStartTime()) / 1000.0
                    : 0.0;

            String details = t.getError() != null ? t.getError() : "";
            if (details.length() > 40) details = details.substring(0, 37) + "...";

            System.out.printf(Locale.ROOT, "%-3d %-12s %-25s %-10s %-9.2f %-7d %s%n",
                    t.getId(), t.getStatus(), fileName, size, timeSec, t.getAttempts(), details);
        }
    }
}