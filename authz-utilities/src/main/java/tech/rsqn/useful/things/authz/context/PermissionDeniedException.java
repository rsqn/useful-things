package tech.rsqn.useful.things.authz.context;

/**
 * A permission annotation failed. The method does not run.
 * {@link #status()} is empty when the annotation did not set one. The HTTP handler chooses the status.
 */
public final class PermissionDeniedException extends AuthzException {

    private static final long serialVersionUID = 1L;

    private final String errorCode;
    private final Integer status;

    public PermissionDeniedException(String errorCode, Integer status, String message) {
        super(message);
        if (errorCode == null || errorCode.isBlank()) {
            throw new IllegalArgumentException("error code is required");
        }
        this.errorCode = errorCode;
        this.status = status;
    }

    public String errorCode() {
        return errorCode;
    }

    /** Empty when the annotation did not set an HTTP status. */
    public java.util.Optional<Integer> status() {
        return java.util.Optional.ofNullable(status);
    }
}
