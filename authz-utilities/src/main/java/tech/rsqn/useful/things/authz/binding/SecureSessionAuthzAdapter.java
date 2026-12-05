package tech.rsqn.useful.things.authz.binding;

import tech.rsqn.useful.things.authz.context.AuthzContext;
import tech.rsqn.useful.things.authz.context.AuthzContextFactory;
import tech.rsqn.useful.things.authz.context.AuthenticationStrength;
import tech.rsqn.useful.things.authz.context.DefaultAuthzContextFactory;
import tech.rsqn.useful.things.authz.context.Grant;
import tech.rsqn.useful.things.authz.context.SecurityAttributes;
import tech.rsqn.useful.things.authz.context.SimpleSecurityAttributes;
import tech.rsqn.useful.things.authz.models.Identity;
import tech.rsqn.useful.things.authz.sessions.model.SecureSession;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Maps a {@link SecureSession} <em>entity</em> to an {@link AuthzContext} snapshot.
 * Does not bind ambient state — use {@link SecureSessionAuthzBinder} for bind/clear/wrap.
 * SecureSession remains a login-session entity; this adapter never merges the types.
 */
public class SecureSessionAuthzAdapter {

    private AuthzContextFactory authzContextFactory = new DefaultAuthzContextFactory();
    private Function<Identity, Collection<Grant>> grantResolver = id -> Collections.emptyList();
    private AuthenticationStrength authenticatedStrength = AuthenticationStrength.SESSION_RESUME;

    public void setAuthzContextFactory(AuthzContextFactory authzContextFactory) {
        this.authzContextFactory = Objects.requireNonNull(authzContextFactory, "authzContextFactory");
    }

    public AuthzContextFactory getAuthzContextFactory() {
        return authzContextFactory;
    }

    public void setGrantResolver(Function<Identity, Collection<Grant>> grantResolver) {
        this.grantResolver = grantResolver == null ? id -> Collections.emptyList() : grantResolver;
    }

    public Function<Identity, Collection<Grant>> getGrantResolver() {
        return grantResolver;
    }

    public void setAuthenticatedStrength(AuthenticationStrength authenticatedStrength) {
        this.authenticatedStrength = Objects.requireNonNull(
                authenticatedStrength, "authenticatedStrength");
    }

    public AuthenticationStrength getAuthenticatedStrength() {
        return authenticatedStrength;
    }

    /**
     * Build an AuthzContext view from a SecureSession.
     * Unauthenticated, expired, invalidated, or identity-less sessions map to anonymous.
     */
    public AuthzContext toAuthzContext(SecureSession session) {
        if (session == null
                || session.isExpired()
                || SecureSession.SessionState.INVALIDATED.equals(session.getSessionState())
                || SecureSession.SessionState.EXPIRED.equals(session.getSessionState())) {
            return authzContextFactory.anonymous();
        }
        if (!SecureSession.AuthenticationState.AUTHENTICATED.equals(session.getAuthenticationState())) {
            return authzContextFactory.anonymous();
        }
        Identity identity = session.getIdentity();
        if (identity == null || identity.getUid() == null || identity.getUid().isBlank()) {
            return authzContextFactory.anonymous();
        }
        Collection<Grant> grants = grantResolver.apply(identity);
        if (grants == null) {
            grants = List.of();
        }
        return authzContextFactory.authenticated(
                identity,
                List.of(),
                authenticatedStrength,
                toSecurityAttributes(session),
                grants);
    }

    private static SecurityAttributes toSecurityAttributes(SecureSession session) {
        Map<String, String> attrs = session.getAttributes();
        SimpleSecurityAttributes.Builder builder = SimpleSecurityAttributes.builder();
        if (attrs != null) {
            String issuer = attrs.get("issuer");
            String audience = attrs.get("audience");
            String subject = attrs.get("subject");
            if (issuer != null) {
                builder.issuer(issuer);
            }
            if (audience != null) {
                builder.audience(audience);
            }
            if (subject != null) {
                builder.subject(subject);
            }
            for (Map.Entry<String, String> entry : attrs.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    builder.attribute(entry.getKey(), entry.getValue());
                }
            }
        }
        if (session.getId() != null) {
            builder.attribute("sessionId", session.getId());
        }
        if (session.getRemoteId() != null) {
            builder.attribute("remoteId", session.getRemoteId());
        }
        return builder.build();
    }
}
