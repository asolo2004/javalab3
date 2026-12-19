import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Утилиты для получения имени файла из URL и разрешения коллизий.
 */
public final class FileNameUtil {
    private FileNameUtil() {}

    /** Достаёт имя файла из последнего сегмента пути URL; иначе — file_<id>.bin */
    public static String extractFileName(String url, int fallbackId) {
        try {
            URI uri = URI.create(url);
            String path = uri.getPath();
            if (path != null && !path.isEmpty() && !path.endsWith("/")) {
                String name = path.substring(path.lastIndexOf('/') + 1);
                if (!name.isEmpty()) {
                    return URLDecoder.decode(name, StandardCharsets.UTF_8);
                }
            }
        } catch (Exception ignored) {
            // fallback ниже
        }
        return "file_" + fallbackId + ".bin";
    }

    /**
     * Делает имя уникальным, добавляя суффикс _1, _2, ...
     */
    public static String makeUniqueName(String fileName, Set<String> used) {
        String base = fileName;
        String ext = "";
        int dot = fileName.lastIndexOf('.');
        if (dot > 0) {
            base = fileName.substring(0, dot);
            ext = fileName.substring(dot);
        }
        String candidate = fileName;
        int counter = 1;
        while (!used.add(candidate)) {
            candidate = base + "_" + counter + ext;
            counter++;
        }
        return candidate;
    }
}