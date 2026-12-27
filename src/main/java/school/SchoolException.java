package school;

/** A problem the user can fix. The message is shown as it is. */
public class SchoolException extends RuntimeException {
    public SchoolException(String message) {
        super(message);
    }
}
