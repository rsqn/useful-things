package tech.rsqn.useful.things.authz.context;

import tech.rsqn.useful.things.authz.models.Credential;
import tech.rsqn.useful.things.authz.models.Identity;

import java.util.Collection;

/**
 * Factory / builder used by filters, workers, and tests to construct a bindable context.
 * Not obtained via {@link AuthzContext#obtain()} — callers bind the result
 * (or pass into {@link AuthzContext#actOnBehalfOf}).
 */
public interface AuthzContextFactory {

    AuthzContext anonymous();

    AuthzContext authenticated(
            Identity identity,
            Collection<Credential> credentialsUsedAtLogin,
            AuthenticationStrength strength,
            SecurityAttributes attributes,
            Collection<Entitlement> entitlements);

    /**
     * Child context for act-on-behalf-of: full new instance with {@code parent} linked.
     * Does not bind; {@link AuthzContext#actOnBehalfOf} binds.
     */
    AuthzContext onBehalfOf(AuthzContext parent, Identity target, Collection<Entitlement> targetEntitlements);

    /**
     * Resolve / load entitlements for {@code target} and build a child context.
     * Default policy: parent must hold {@code act-on-behalf/<uid>} or {@code act-on-behalf/*}.
     */
    AuthzContext resolveOnBehalfOf(AuthzContext parent, Identity target);
}
