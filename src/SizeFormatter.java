import java.util.Locale;

/**
 * Форматирует байты в человекочитаемый вид (B, KB, MB).
 */
public final class SizeFormatter {
    private SizeFormatter() {}

    public static String human(long bytes) {
        if (bytes < 0) return "-";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}