/**
 * Временная ошибка: сеть оборвалась, таймаут, HTTP 408/429/5xx.
 * Имеет смысл повторить попытку.
 */
public class RetryableException extends Exception {
    public RetryableException(String message) {
        super(message);
    }

    public RetryableException(String message, Throwable cause) {
        super(message, cause);
    }
}