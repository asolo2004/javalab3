import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Оркестратор загрузки:
 *  - читает список URL из выбранного файла,
 *  - создаёт задачи и отправляет в пул потоков,
 *  - запускает монитор прогресса и консольный слушатель,
 *  - ждёт завершения и печатает отчёт.
 */
public class DownloadManager {
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private final int maxConcurrent;
    private final HttpClient client;
    private final ExecutorService executor;
    private final List<DownloadTask> tasks = new ArrayList<>();
    private final Map<Integer, DownloadTask> tasksById = new ConcurrentHashMap<>();
    private final Map<Integer, Future<?>> futuresById = new ConcurrentHashMap<>();
    private final long throttleBytesPerSec;
    private ProgressMonitor monitor;

    public DownloadManager(int maxConcurrent, long throttleBytesPerSec) {
        this.maxConcurrent = maxConcurrent;
        this.throttleBytesPerSec = throttleBytesPerSec;
        this.client = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(CONNECT_TIMEOUT)
                .build();
        this.executor = Executors.newFixedThreadPool(maxConcurrent);
    }

    /** Запускает загрузку всех URL из файла в указанную папку. Блокирующий вызов. */
    public void execute(Path urlsFile, Path downloadDir, Scanner scanner)
            throws IOException, InterruptedException {
        long startAll = System.currentTimeMillis();

        if (!Files.exists(urlsFile)) {
            System.out.println("Файл " + urlsFile + " не найден.");
            return;
        }

        List<String> urls = Files.readAllLines(urlsFile, StandardCharsets.UTF_8).stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toList());

        if (urls.isEmpty()) {
            System.out.println("Файл " + urlsFile + " не содержит URL.");
            return;
        }

        Files.createDirectories(downloadDir);

        Set<String> usedNames = ConcurrentHashMap.newKeySet();
        List<DownloadTask> created = new ArrayList<>();
        int id = 1;
        for (String url : urls) {
            String fileName = FileNameUtil.extractFileName(url, id);
            String uniqueName = FileNameUtil.makeUniqueName(fileName, usedNames);
            Path target = downloadDir.resolve(uniqueName);

            DownloadTask task = new DownloadTask(id, url, target, client, throttleBytesPerSec);
            created.add(task);
            tasks.add(task);
            tasksById.put(id, task);

            ProcessLogger.log("[LOG] Задача " + id + " поставлена в очередь: " + url);
            id++;
        }

        // Запускаем задачи
        for (DownloadTask task : created) {
            Future<?> future = executor.submit(task);
            futuresById.put(task.getId(), future);
        }

        monitor = new ProgressMonitor(tasks);
        monitor.start();

        new ConsoleCommandListener(this, scanner).start();

        executor.shutdown();
        executor.awaitTermination(1, TimeUnit.HOURS);

        monitor.stopMonitor();
        monitor.join(1000);

        long totalTime = System.currentTimeMillis() - startAll;
        ReportPrinter.print(tasks, totalTime);
    }

    /** Вызывается из ConsoleCommandListener */
    public void cancelTask(int id) {
        DownloadTask task = tasksById.get(id);
        if (task == null) {
            System.out.println("Задача " + id + " не найдена");
            return;
        }
        task.cancel();
        Future<?> f = futuresById.get(id);
        if (f != null) f.cancel(true);
        task.markCancelledIfPending();
        System.out.println("Запрошена отмена задачи " + id);
    }

    /** Вызывается из ConsoleCommandListener (cancelall / killall / exit) */
    public void cancelAll() {
        System.out.println("Отмена всех задач...");
        for (DownloadTask task : tasks) {
            task.cancel();
            task.markCancelledIfPending();
        }
        for (Future<?> f : futuresById.values()) f.cancel(true);
    }

    /** Вызывается из ConsoleCommandListener */
    public void printStatuses() {
        for (DownloadTask task : tasks) {
            System.out.println("  " + task.getId() + ": " + task.getStatus()
                    + " — " + task.getProgressString());
        }
    }
}