package tech.rsqn.useful.things.authz.binding;

import tech.rsqn.useful.things.authz.context.AuthzContext;
import tech.rsqn.useful.things.authz.sessions.model.SecureSession;

import java.util.Objects;
import java.util.Optional;

/**
 * Light optional request binder: cookie value → {@link SecureSessionLoader} →
 * {@link SecureSessionAuthzBinder#bind}.
 *
 * <p>No servlet Filter is provided — applications register their own filter that
 * calls {@link #bind()} / {@link #clear()} explicitly.
 */
public class CookieSessionAuthzRequestBinder implements AuthzRequestBinder {

    public enum CookieValueKind {
        /** Cookie holds {@link SecureSession#getId()}. */
        SESSION_ID,
        /** Cookie holds {@link SecureSession#getRemoteId()}. */
        REMOTE_ID
    }

    private AuthzCookieStore cookieStore;
    private SecureSessionLoader sessionLoader;
    private SecureSessionAuthzBinder sessionBinder = new SecureSessionAuthzBinder();
    private String cookieName = "SSN";
    private CookieValueKind cookieValueKind = CookieValueKind.SESSION_ID;

    public void setCookieStore(AuthzCookieStore cookieStore) {
        this.cookieStore = cookieStore;
    }

    public AuthzCookieStore getCookieStore() {
        return cookieStore;
    }

    public void setSessionLoader(SecureSessionLoader sessionLoader) {
        this.sessionLoader = sessionLoader;
    }

    public SecureSessionLoader getSessionLoader() {
        return sessionLoader;
    }

    public void setSessionBinder(SecureSessionAuthzBinder sessionBinder) {
        this.sessionBinder = Objects.requireNonNull(sessionBinder, "sessionBinder");
    }

    public SecureSessionAuthzBinder getSessionBinder() {
        return sessionBinder;
    }

    public void setCookieName(String cookieName) {
        this.cookieName = Objects.requireNonNull(cookieName, "cookieName");
    }

    public String getCookieName() {
        return cookieName;
    }

    public void setCookieValueKind(CookieValueKind cookieValueKind) {
        this.cookieValueKind = Objects.requireNonNull(cookieValueKind, "cookieValueKind");
    }

    public CookieValueKind getCookieValueKind() {
        return cookieValueKind;
    }

    /**
     * Write the session identifier into the cookie store (login / establish flows).
     */
    public void writeSessionCookie(SecureSession session) {
        Objects.requireNonNull(session, "session");
        requireCookieStore();
        String value = cookieValueKind == CookieValueKind.REMOTE_ID
                ? session.getRemoteId()
                : session.getId();
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                    "SecureSession has no value for cookie kind " + cookieValueKind);
        }
        cookieStore.put(AuthzCookie.sessionCookie(cookieName, value));
    }

    public void clearSessionCookie() {
        requireCookieStore();
        cookieStore.clear(cookieName);
    }

    @Override
    public AuthzContext bind() {
        requireCookieStore();
        requireSessionLoader();
        Optional<String> raw = cookieStore.get(cookieName);
        if (raw.isEmpty() || raw.get().isBlank()) {
            AuthzContext.bind(sessionBinder.getAdapter().getAuthzContextFactory().anonymous());
            return AuthzContext.obtain();
        }
        Optional<SecureSession> session = cookieValueKind == CookieValueKind.REMOTE_ID
                ? sessionLoader.findByRemoteId(raw.get())
                : sessionLoader.findBySessionId(raw.get());
        if (session.isEmpty()) {
            AuthzContext.bind(sessionBinder.getAdapter().getAuthzContextFactory().anonymous());
            return AuthzContext.obtain();
        }
        sessionBinder.bind(session.get());
        return AuthzContext.obtain();
    }

    @Override
    public void clear() {
        sessionBinder.clear();
    }

    private void requireCookieStore() {
        if (cookieStore == null) {
            throw new IllegalStateException("cookieStore is required");
        }
    }

    private void requireSessionLoader() {
        if (sessionLoader == null) {
            throw new IllegalStateException("sessionLoader is required");
        }
    }
}
