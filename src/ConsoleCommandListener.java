import java.util.Scanner;

/**
 * Демон-поток, читающий команды из консоли и делегирующий их менеджеру.
 */
public class ConsoleCommandListener extends Thread {
    private final DownloadManager manager;
    private final Scanner scanner;

    public ConsoleCommandListener(DownloadManager manager, Scanner scanner) {
        this.manager = manager;
        this.scanner = scanner;
        setDaemon(true);
        setName("ConsoleCommandListener");
    }

    @Override
    public void run() {
        while (scanner.hasNextLine()) {
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) continue;

            if (line.startsWith("cancel ")) {
                try {
                    int id = Integer.parseInt(line.substring(7).trim());
                    manager.cancelTask(id);
                } catch (NumberFormatException e) {
                    System.out.println("Неверный id");
                }
            } else if (line.equals("list")) {
                manager.printStatuses();
            } else if (line.equals("exit")) {
                manager.cancelAll();
                break;
            } else {
                System.out.println("Неизвестная команда. Доступно: cancel <id>, list, exit");
            }
        }
    }
}