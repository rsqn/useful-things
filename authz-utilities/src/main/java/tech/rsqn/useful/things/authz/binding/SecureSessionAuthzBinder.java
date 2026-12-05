package tech.rsqn.useful.things.authz.binding;

import tech.rsqn.useful.things.authz.context.AuthzContext;
import tech.rsqn.useful.things.authz.sessions.model.SecureSession;

import java.util.Objects;
import java.util.concurrent.Callable;

/**
 * Optional adapter that maps {@link SecureSession} → {@link AuthzContext} and binds ambient state.
 * Prefer {@link AuthzContext#wrap} / this binder’s {@code wrap} over raw {@code bind} when nesting.
 */
public class SecureSessionAuthzBinder {

    private SecureSessionAuthzAdapter adapter = new SecureSessionAuthzAdapter();

    public void setAdapter(SecureSessionAuthzAdapter adapter) {
        this.adapter = Objects.requireNonNull(adapter, "adapter");
    }

    public SecureSessionAuthzAdapter getAdapter() {
        return adapter;
    }

    public AuthzContext toAuthzContext(SecureSession session) {
        return adapter.toAuthzContext(session);
    }

    /** Bind the mapped context as ambient for this thread (replaces previous). */
    public void bind(SecureSession session) {
        AuthzContext.bind(adapter.toAuthzContext(session));
    }

    public void clear() {
        AuthzContext.clear();
    }

    public void wrap(SecureSession session, Runnable action) {
        AuthzContext.wrap(adapter.toAuthzContext(session), action);
    }

    public <T> T wrap(SecureSession session, Callable<T> action) throws Exception {
        return AuthzContext.wrap(adapter.toAuthzContext(session), action);
    }
}
