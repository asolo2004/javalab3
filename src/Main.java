import java.nio.file.Path;
import java.util.Scanner;

/**
 * Точка входа.
 *  - Сразу выводит список доступных консольных команд.
 *  - Позволяет выбрать файл со списком URL, папку сохранения,
 *    настроить скорость и число одновременных загрузок.
 *  - Открывает второе окно терминала с LogWatcher для просмотра логов.
 */
public class Main {
    public static void main(String[] args) throws Exception {
        // Режим наблюдателя за логом: java Main --watch download.log
        if (args.length >= 2 && args[0].equals("--watch")) {
            LogWatcher.main(new String[]{args[1]});
            return;
        }

        printCommands();

        Scanner scanner = new Scanner(System.in);

        // 1. Файл со списком URL
        Path urlsFile;
        if (args.length > 0) {
            urlsFile = Path.of(args[0]);
        } else {
            System.out.print("Введите путь к файлу со списком URL (по умолчанию urls.txt): ");
            String input = scanner.nextLine().trim();
            urlsFile = Path.of(input.isEmpty() ? "urls.txt" : input);
        }

        // 2. Папка для сохранения файлов
        System.out.print("Введите путь к папке для сохранения файлов (по умолчанию downloads): ");
        String dirInput = scanner.nextLine().trim();
        Path downloadDir = Path.of(dirInput.isEmpty() ? "downloads" : dirInput);

        // 3. Ограничение скорости
        long throttleBytesPerSec = 0; // 0 = без ограничения
        System.out.print("Ограничить скорость загрузки? (y/n, по умолчанию n): ");
        String answer = scanner.nextLine().trim().toLowerCase();
        if (answer.equals("y") || answer.equals("yes") || answer.equals("д") || answer.equals("да")) {
            System.out.print("Введите максимальную скорость в КБ/с (можно дробное, например 0.5): ");
            try {
                String raw = scanner.nextLine().trim().replace(',', '.');
                double kbPerSec = Double.parseDouble(raw);
                if (kbPerSec > 0) {
                    throttleBytesPerSec = Math.max(1L, Math.round(kbPerSec * 1024.0));
                    System.out.printf("Скорость ограничена: %.3f КБ/с (%d Б/с)%n",
                            kbPerSec, throttleBytesPerSec);
                } else {
                    System.out.println("Некорректное значение, ограничение отключено.");
                }
            } catch (NumberFormatException e) {
                System.out.println("Некорректное значение, ограничение отключено.");
            }
        }

        // 4. Максимальное количество одновременных загрузок
        int maxConcurrent = 3;
        System.out.print("Введите максимальное количество одновременных загрузок (по умолчанию 3): ");
        String concInput = scanner.nextLine().trim();
        if (!concInput.isEmpty()) {
            try {
                int v = Integer.parseInt(concInput);
                if (v > 0) maxConcurrent = v;
                else System.out.println("Некорректное значение, используется 3.");
            } catch (NumberFormatException e) {
                System.out.println("Некорректное значение, используется 3.");
            }
        }

        Path logFile = Path.of("download.log");

        // 5. Инициализируем логгер
        ProcessLogger.init(logFile);
        System.out.println("Файлы будут сохранены в: " + downloadDir.toAbsolutePath());
        System.out.println("Подробный вывод пишется в " + logFile.toAbsolutePath());

        // 6. Открываем второе окно терминала с LogWatcher
        TerminalLauncher.openWatcher(logFile);
        System.out.println();

        try {
            new DownloadManager(maxConcurrent, throttleBytesPerSec)
                    .execute(urlsFile, downloadDir, scanner);
        } finally {
            ProcessLogger.close();
        }
    }

    private static void printCommands() {
        System.out.println("Доступные команды во время работы:");
        System.out.println("  cancel <id>  — отменить загрузку с указанным ID");
        System.out.println("  list         — показать текущие статусы задач");
        System.out.println("  exit         — отменить все загрузки и перестать слушать команды");
        System.out.println();
    }
}