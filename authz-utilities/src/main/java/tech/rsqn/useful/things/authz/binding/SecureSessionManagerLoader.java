package tech.rsqn.useful.things.authz.binding;

import tech.rsqn.useful.things.authz.sessions.SecureSessionManager;
import tech.rsqn.useful.things.authz.sessions.model.SecureSession;

import java.util.Optional;

/**
 * {@link SecureSessionLoader} backed by {@link SecureSessionManager}.
 * Field-injection style setters for Spring wiring.
 */
public class SecureSessionManagerLoader implements SecureSessionLoader {

    private SecureSessionManager sessionManager;

    public void setSessionManager(SecureSessionManager sessionManager) {
        this.sessionManager = sessionManager;
    }

    public SecureSessionManager getSessionManager() {
        return sessionManager;
    }

    @Override
    public Optional<SecureSession> findBySessionId(String sessionId) {
        if (sessionManager == null || sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(sessionManager.findSessionById(sessionId));
    }

    @Override
    public Optional<SecureSession> findByRemoteId(String remoteId) {
        if (sessionManager == null || remoteId == null || remoteId.isBlank()) {
            return Optional.empty();
        }
        String sessionId = sessionManager.resolveSessionIdForRemote(remoteId);
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        return findBySessionId(sessionId);
    }
}
