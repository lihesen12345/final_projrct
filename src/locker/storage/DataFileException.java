package locker.storage;

public class DataFileException extends Exception {

    private static final long serialVersionUID = 1L;
    public DataFileException(String message) {
        super(message);
    }

    public DataFileException(String message, Throwable cause) {
        super(message, cause);
    }
}
