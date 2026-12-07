package tech.rsqn.useful.things.authz.binding;

import tech.rsqn.useful.things.authz.context.AuthzContext;

/**
 * Optional request-edge binder. Authz is ambient and <em>not</em> HTTP-only —
 * use this only at web entrypoints; workers/tests should bind via
 * {@link SecureSessionAuthzBinder} or {@link AuthzContext#wrap} directly.
 *
 * <p>This interface is servlet-free. Service {@code FilterRegistrationBean} /
 * {@code SecurityFilterChain} wiring belongs in the application, not here.
 */
public interface AuthzRequestBinder {

    /**
     * Resolve credentials from the cookie store (and optionally headers in future),
     * load session, and {@link AuthzContext#bind} the resulting context.
     *
     * @return the bound ambient context (never null; may be anonymous)
     */
    AuthzContext bind();

    /** Clear ambient AuthzContext (typically in a filter {@code finally}). */
    void clear();
}
