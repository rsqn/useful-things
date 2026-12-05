package tech.rsqn.useful.things.authz.binding;

import tech.rsqn.useful.things.authz.sessions.model.SecureSession;

import java.util.Optional;

/**
 * Loads a {@link SecureSession} entity by session id or remote id.
 * Keeps session persistence concerns out of AuthzContext.
 */
public interface SecureSessionLoader {

    Optional<SecureSession> findBySessionId(String sessionId);

    Optional<SecureSession> findByRemoteId(String remoteId);
}
