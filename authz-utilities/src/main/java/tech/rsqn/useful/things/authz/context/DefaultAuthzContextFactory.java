package tech.rsqn.useful.things.authz.context;

import tech.rsqn.useful.things.authz.models.Credential;
import tech.rsqn.useful.things.authz.models.Identity;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Default {@link AuthzContextFactory}. Optional grant resolver supplies target grants
 * for {@link #resolveOnBehalfOf}; otherwise an empty grant set is used after policy check.
 *
 * <p>Default resolver returns empty grants — callers that need delegate permissions must
 * configure a real resolver (or pass grants on a pre-built child). Empty grants plus the
 * default {@link ParentPermissionLookup#EFFECTIVE_ONLY} check means the delegate does
 * <em>not</em> silently inherit parent privileges.
 */
public final class DefaultAuthzContextFactory implements AuthzContextFactory {

    public static final String ACT_ON_BEHALF_SCOPE = "act-on-behalf";
    public static final String ESCALATE_PERMISSION = "privilege:escalate";

    private final Function<Identity, Collection<Grant>> grantResolver;

    public DefaultAuthzContextFactory() {
        this(id -> Collections.emptyList());
    }

    public DefaultAuthzContextFactory(Function<Identity, Collection<Grant>> grantResolver) {
        this.grantResolver = Objects.requireNonNull(grantResolver, "grantResolver");
    }

    /**
     * Convenience factory with a fixed uid → grants map for tests.
     */
    public static DefaultAuthzContextFactory withGrantsByUid(Map<String, Collection<Grant>> byUid) {
        Map<String, Collection<Grant>> copy = new HashMap<>(byUid);
        return new DefaultAuthzContextFactory(identity -> {
            if (identity == null || identity.getUid() == null) {
                return Collections.emptyList();
            }
            Collection<Grant> grants = copy.get(identity.getUid());
            return grants == null ? Collections.emptyList() : grants;
        });
    }

    /**
     * Shared act-on-behalf gate used by both Identity and AuthzContext overloads.
     * Parent must hold {@code act-on-behalf/<uid>} or {@code act-on-behalf/*}
     * (parent-chain walk allowed explicitly for this policy check).
     */
    public static void requireActOnBehalfPermission(AuthzContext parent, Identity target) {
        Objects.requireNonNull(parent, "parent");
        Objects.requireNonNull(target, "target");
        if (target.getUid() == null || target.getUid().isBlank()) {
            throw new AuthzException("actOnBehalfOf target Identity.uid is required");
        }
        String exact = ACT_ON_BEHALF_SCOPE + "/" + target.getUid();
        String wildcard = ACT_ON_BEHALF_SCOPE + "/*";
        // Policy itself may consult the parent chain so nested actors can still escalate
        // when only the root holds act-on-behalf/*.
        if (!parent.hasPermission(exact, ParentPermissionLookup.EFFECTIVE_THEN_PARENT)
                && !parent.hasPermission(wildcard, ParentPermissionLookup.EFFECTIVE_THEN_PARENT)) {
            throw new AuthzException(
                    "current context lacks act-on-behalf permission for uid=" + target.getUid());
        }
    }

    @Override
    public AuthzContext anonymous() {
        return DefaultAuthzContext.anonymous();
    }

    @Override
    public AuthzContext authenticated(
            Identity identity,
            Collection<Credential> credentialsUsedAtLogin,
            AuthenticationStrength strength,
            SecurityAttributes attributes,
            Collection<Grant> grants) {
        Objects.requireNonNull(identity, "identity");
        Objects.requireNonNull(strength, "strength");
        return DefaultAuthzContext.builder()
                .identity(identity)
                .authenticated(true)
                .credentialsUsedAtLogin(credentialsUsedAtLogin)
                .authenticationStrength(strength)
                .securityAttributes(attributes)
                .grants(grants)
                .build();
    }

    @Override
    public AuthzContext onBehalfOf(AuthzContext parent, Identity target, Collection<Grant> targetGrants) {
        Objects.requireNonNull(parent, "parent");
        Objects.requireNonNull(target, "target");
        return DefaultAuthzContext.builder()
                .identity(target)
                .authenticated(true)
                .authenticationStrength(AuthenticationStrength.NONE)
                .securityAttributes(SimpleSecurityAttributes.empty())
                .grants(targetGrants)
                .parent(parent)
                .build();
    }

    @Override
    public AuthzContext resolveOnBehalfOf(AuthzContext parent, Identity target) {
        requireActOnBehalfPermission(parent, target);
        Collection<Grant> grants = grantResolver.apply(target);
        return onBehalfOf(parent, target, grants);
    }
}
