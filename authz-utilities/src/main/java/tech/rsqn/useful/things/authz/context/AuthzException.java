package tech.rsqn.useful.things.authz.context;

/**
 * Fail-fast authorization / ambient-context errors (anonymous escalate, depth cap, TTL, etc.).
 */
public class AuthzException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public AuthzException(String message) {
        super(message);
    }

    public AuthzException(String message, Throwable cause) {
        super(message, cause);
    }
}
