/**
 * Постоянная ошибка: 404, 403, неверный URL и т.п.
 * Повторять бессмысленно — задача сразу помечается FAILED.
 */
public class PermanentException extends Exception {
    public PermanentException(String message) {
        super(message);
    }

    public PermanentException(String message, Throwable cause) {
        super(message, cause);
    }
}