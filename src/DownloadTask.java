import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Одна задача загрузки файла.
 * Инкапсулирует: HTTP-запрос, повторы, отмену, ограничение скорости,
 * запись в .part и финальное переименование.
 */
public class DownloadTask implements Runnable {

    public static final int MAX_ATTEMPTS = 3;
    public static final long BASE_RETRY_DELAY_MS = 1000;
    public static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final int id;
    private final String url;
    private final Path targetFile;
    private final Path partFile;
    private final HttpClient client;
    private final long throttleBytesPerSec;

    private volatile DownloadStatus status = DownloadStatus.PENDING;
    private volatile String error;
    private volatile int attempts;
    private volatile long totalBytes = -1;
    private final AtomicLong downloadedBytes = new AtomicLong(0);
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
    private volatile InputStream currentStream;
    private volatile long startTime;
    private volatile long endTime;

    public DownloadTask(int id, String url, Path targetFile,
                        HttpClient client, long throttleBytesPerSec) {
        this.id = id;
        this.url = url;
        this.targetFile = targetFile;
        this.partFile = targetFile.resolveSibling(targetFile.getFileName().toString() + ".part");
        this.client = client;
        this.throttleBytesPerSec = throttleBytesPerSec;
    }

    public int getId() { return id; }
    public String getUrl() { return url; }
    public DownloadStatus getStatus() { return status; }
    public String getError() { return error; }
    public int getAttempts() { return attempts; }
    public long getTotalBytes() { return totalBytes; }
    public long getDownloadedBytes() { return downloadedBytes.get(); }
    public long getStartTime() { return startTime; }
    public long getEndTime() { return endTime; }
    public Path getTargetFile() { return targetFile; }

    /** Запросить отмену: ставим флаг и закрываем текущий InputStream */
    public void cancel() {
        cancelled.set(true);
        InputStream s = currentStream;
        if (s != null) {
            try { s.close(); } catch (IOException ignored) {}
        }
    }

    /** Если задача ещё не стартовала — сразу помечаем CANCELLED */
    public synchronized void markCancelledIfPending() {
        if (status == DownloadStatus.PENDING) {
            status = DownloadStatus.CANCELLED;
            startTime = endTime = System.currentTimeMillis();
        }
    }

    @Override
    public void run() {
        synchronized (this) {
            if (cancelled.get()) {
                status = DownloadStatus.CANCELLED;
                startTime = endTime = System.currentTimeMillis();
                return;
            }
            status = DownloadStatus.IN_PROGRESS;
            startTime = System.currentTimeMillis();
        }

        ProcessLogger.log("[LOG] Задача " + id + " старт: " + url);

        int attempt = 0;
        while (true) {
            if (cancelled.get()) {
                status = DownloadStatus.CANCELLED;
                break;
            }

            attempt++;
            attempts = attempt;
            downloadedBytes.set(0);
            totalBytes = -1;

            try {
                downloadOnce();
                status = cancelled.get() ? DownloadStatus.CANCELLED : DownloadStatus.SUCCESS;
                break;

            } catch (PermanentException e) {
                status = DownloadStatus.FAILED;
                error = e.getMessage();
                break;

            } catch (CancellationException e) {
                status = DownloadStatus.CANCELLED;
                break;

            } catch (RetryableException e) {
                if (cancelled.get()) {
                    status = DownloadStatus.CANCELLED;
                    break;
                }
                if (attempt >= MAX_ATTEMPTS) {
                    status = DownloadStatus.FAILED;
                    error = "После " + attempt + " попыток: " + e.getMessage();
                    break;
                }
                long delay = BASE_RETRY_DELAY_MS * (1L << (attempt - 1));
                ProcessLogger.log("[LOG] Задача " + id + " попытка " + attempt
                        + " не удалась: " + e.getMessage()
                        + ". Повтор через " + delay + " мс");
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    status = DownloadStatus.CANCELLED;
                    break;
                }

            } catch (Exception e) {
                status = DownloadStatus.FAILED;
                error = "Неожиданная ошибка: " + e.getMessage();
                break;
            }
        }

        endTime = System.currentTimeMillis();

        if (status != DownloadStatus.SUCCESS) {
            try { Files.deleteIfExists(partFile); } catch (IOException ignored) {}
        }

        ProcessLogger.log("[LOG] Задача " + id + " завершена: " + status
                + (error != null ? " (" + error + ")" : ""));
    }

    private int chooseBufferSize() {
        if (throttleBytesPerSec <= 0) return 8192;
        if (throttleBytesPerSec < 1024) return 128;
        if (throttleBytesPerSec < 4096) return 512;
        return 8192;
    }

    private void downloadOnce() throws RetryableException, PermanentException {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new PermanentException("Неверный URL: " + url);
        }
        if (!uri.isAbsolute()) {
            throw new PermanentException("URL не абсолютный: " + url);
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(REQUEST_TIMEOUT)
                .GET()
                .build();

        HttpResponse<InputStream> response;
        try {
            response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IOException e) {
            if (cancelled.get()) throw new CancellationException();
            throw new RetryableException("Сетевая ошибка: " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        }

        int code = response.statusCode();
        if (code != 200) {
            try (InputStream ignored = response.body()) {} catch (IOException ignored) {}
            if (code == 408 || code == 429 || code >= 500) {
                throw new RetryableException("HTTP " + code);
            } else {
                throw new PermanentException("HTTP " + code);
            }
        }

        totalBytes = response.headers().firstValueAsLong("Content-Length").orElse(-1L);

        try (InputStream in = response.body();
             OutputStream out = Files.newOutputStream(partFile)) {

            currentStream = in;
            byte[] buf = new byte[chooseBufferSize()];
            int read;

            long downloadStartNanos = System.nanoTime();

            while ((read = in.read(buf)) != -1) {
                if (cancelled.get() || Thread.currentThread().isInterrupted()) {
                    throw new CancellationException();
                }
                out.write(buf, 0, read);
                long total = downloadedBytes.addAndGet(read);

                if (throttleBytesPerSec > 0) {
                    long targetNanos =
                            (long) ((double) total * 1_000_000_000.0 / throttleBytesPerSec);
                    long elapsedNanos = System.nanoTime() - downloadStartNanos;
                    long sleepNanos = targetNanos - elapsedNanos;

                    if (sleepNanos > 0) {
                        try {
                            TimeUnit.NANOSECONDS.sleep(sleepNanos);
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            throw new CancellationException();
                        }
                        if (cancelled.get()) {
                            throw new CancellationException();
                        }
                    }
                }
            }
        } catch (IOException e) {
            if (cancelled.get()) throw new CancellationException();
            throw new RetryableException("Ошибка ввода-вывода: " + e.getMessage(), e);
        } finally {
            currentStream = null;
        }

        try {
            Files.move(partFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new PermanentException("Не удалось сохранить файл: " + e.getMessage(), e);
        }
    }

    /** Строка прогресса для ProgressMonitor */
    public String getProgressString() {
        String name = targetFile.getFileName().toString();
        long dl = downloadedBytes.get();
        long total = totalBytes;

        if (total > 0) {
            double pct = (double) dl / total * 100.0;
            return String.format(Locale.ROOT, "[%d] %s: %.1f%% (%s / %s)",
                    id, name, pct, SizeFormatter.human(dl), SizeFormatter.human(total));
        }
        return String.format(Locale.ROOT, "[%d] %s: скачано %s",
                id, name, SizeFormatter.human(dl));
    }
}