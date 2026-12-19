import java.util.ArrayList;
import java.util.List;

/**
 * Демон-поток, раз в секунду пишущий снимок прогресса активных задач в лог.
 */
public class ProgressMonitor extends Thread {
    private final List<DownloadTask> tasks;
    private volatile boolean running = true;

    public ProgressMonitor(List<DownloadTask> tasks) {
        this.tasks = tasks;
        setDaemon(true);
        setName("ProgressMonitor");
    }

    @Override
    public void run() {
        while (running) {
            List<String> lines = new ArrayList<>();
            for (DownloadTask t : tasks) {
                if (t.getStatus() == DownloadStatus.IN_PROGRESS) {
                    lines.add(t.getProgressString());
                }
            }
            if (!lines.isEmpty()) {
                ProcessLogger.progress(lines);
            }
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                break;
            }
        }
    }

    public void stopMonitor() {
        running = false;
        interrupt();
    }
}