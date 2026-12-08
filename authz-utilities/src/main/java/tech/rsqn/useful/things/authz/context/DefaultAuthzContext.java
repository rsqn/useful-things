package tech.rsqn.useful.things.authz.context;

import tech.rsqn.useful.things.authz.models.Credential;
import tech.rsqn.useful.things.authz.models.Identity;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Immutable snapshot {@link AuthzContext}. Parent links form act-on-behalf chains;
 * temporary privileges are additional entitlements on a child with the same Identity.
 */
public final class DefaultAuthzContext implements AuthzContext {

    private final Identity identity;
    private final boolean authenticated;
    private final List<Credential> credentialsUsedAtLogin;
    private final AuthenticationStrength authenticationStrength;
    private final SecurityAttributes securityAttributes;
    private final List<Entitlement> entitlements;
    private final AuthzContext parent;
    private final Instant validTo;
    private final Clock clock;

    private DefaultAuthzContext(Builder builder) {
        this.identity = builder.identity;
        this.authenticated = builder.authenticated;
        this.credentialsUsedAtLogin = List.copyOf(builder.credentialsUsedAtLogin);
        this.authenticationStrength = Objects.requireNonNull(
                builder.authenticationStrength, "authenticationStrength");
        this.securityAttributes = builder.securityAttributes == null
                ? SimpleSecurityAttributes.empty()
                : builder.securityAttributes;
        this.entitlements = List.copyOf(builder.entitlements);
        this.parent = builder.parent;
        this.validTo = builder.validTo;
        this.clock = builder.clock == null ? Clock.systemUTC() : builder.clock;
    }

    public static Builder builder() {
        return new Builder();
    }

    static DefaultAuthzContext anonymous() {
        return builder()
                .authenticated(false)
                .authenticationStrength(AuthenticationStrength.NONE)
                .build();
    }

    /**
     * Copy of this context with a different parent (used when binding act-on-behalf children).
     */
    DefaultAuthzContext withParent(AuthzContext newParent) {
        return builder()
                .identity(identity)
                .authenticated(authenticated)
                .credentialsUsedAtLogin(credentialsUsedAtLogin)
                .authenticationStrength(authenticationStrength)
                .securityAttributes(securityAttributes)
                .entitlements(entitlements)
                .parent(newParent)
                .validTo(validTo)
                .clock(clock)
                .build();
    }

    /**
     * Child context for temporary privileges: same identity, extra entitlements, optional TTL, parent = this.
     */
    DefaultAuthzContext withTemporaryEntitlements(Collection<Entitlement> extraEntitlements, Instant childValidTo) {
        List<Entitlement> combined = new ArrayList<>(entitlements);
        if (extraEntitlements != null) {
            combined.addAll(extraEntitlements);
        }
        return builder()
                .identity(identity)
                .authenticated(authenticated)
                .credentialsUsedAtLogin(credentialsUsedAtLogin)
                .authenticationStrength(authenticationStrength)
                .securityAttributes(securityAttributes)
                .entitlements(combined)
                .parent(this)
                .validTo(childValidTo)
                .clock(clock)
                .build();
    }

    int chainDepth() {
        int depth = 0;
        AuthzContext cursor = parent;
        while (cursor != null) {
            depth++;
            cursor = cursor.getParentContext().orElse(null);
        }
        return depth;
    }

    @Override
    public boolean isAuthenticated() {
        return authenticated && identity != null && !isExpired();
    }

    @Override
    public Optional<Identity> getIdentity() {
        return Optional.ofNullable(identity);
    }

    @Override
    public Collection<Credential> getCredentialsUsedAtLogin() {
        return credentialsUsedAtLogin;
    }

    @Override
    public AuthenticationStrength getAuthenticationStrength() {
        return authenticationStrength;
    }

    @Override
    public SecurityAttributes getSecurityAttributes() {
        return securityAttributes;
    }

    @Override
    public boolean isActingOnBehalfOf() {
        return parent != null;
    }

    @Override
    public Optional<AuthzContext> getParentContext() {
        return Optional.ofNullable(parent);
    }

    @Override
    public AuthzContext getRootContext() {
        AuthzContext cursor = this;
        while (true) {
            Optional<AuthzContext> p = cursor.getParentContext();
            if (p.isEmpty()) {
                return cursor;
            }
            cursor = p.get();
        }
    }

    @Override
    public boolean hasPermission(String permission) {
        // Safe default: do not inherit parent privileges into delegate actions.
        return hasPermission(permission, ParentPermissionLookup.EFFECTIVE_ONLY);
    }

    /** Clock used for entitlement/context expiry (shared with ambient TTL helpers). */
    Clock getClock() {
        return clock;
    }

    @Override
    public boolean hasPermission(String permission, ParentPermissionLookup parentLookup) {
        Objects.requireNonNull(parentLookup, "parentLookup");
        Instant now = clock.instant();
        if (isExpired(now)) {
            return false;
        }
        return switch (parentLookup) {
            case EFFECTIVE_ONLY -> matchesHere(permission, now);
            case PARENT_ONLY -> matchParents(permission, now);
            case EFFECTIVE_THEN_PARENT -> matchesHere(permission, now) || matchParents(permission, now);
        };
    }

    @Override
    public boolean hasAllPermissions(String... permissions) {
        if (permissions == null || permissions.length == 0) {
            return true;
        }
        for (String permission : permissions) {
            if (!hasPermission(permission)) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean hasAnyPermission(String... permissions) {
        if (permissions == null || permissions.length == 0) {
            return false;
        }
        for (String permission : permissions) {
            if (hasPermission(permission)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Collection<Entitlement> getEntitlements() {
        return entitlements;
    }

    @Override
    public boolean hasEntitlement(String entitlementName) {
        if (entitlementName == null) {
            return false;
        }
        String needle = entitlementName.trim();
        if (needle.isEmpty()) {
            return false;
        }
        Instant now = clock.instant();
        if (isExpired(now)) {
            return false;
        }
        for (Entitlement entitlement : entitlements) {
            if (entitlement != null
                    && entitlement.getName() != null
                    && needle.equals(entitlement.getName().trim())
                    && PermissionMatcher.isEntitlementCurrentlyValid(entitlement, now)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesHere(String permission, Instant now) {
        return PermissionMatcher.matchesLocal(entitlements, permission, now);
    }

    private boolean matchParents(String permission, Instant now) {
        AuthzContext cursor = parent;
        while (cursor != null) {
            if (cursor.hasPermission(permission, ParentPermissionLookup.EFFECTIVE_ONLY)) {
                return true;
            }
            cursor = cursor.getParentContext().orElse(null);
        }
        return false;
    }

    private boolean isExpired() {
        return isExpired(clock.instant());
    }

    private boolean isExpired(Instant now) {
        return validTo != null && !now.isBefore(validTo);
    }

    public Optional<Instant> getValidTo() {
        return Optional.ofNullable(validTo);
    }

    public static final class Builder {
        private Identity identity;
        private boolean authenticated;
        private Collection<Credential> credentialsUsedAtLogin = List.of();
        private AuthenticationStrength authenticationStrength = AuthenticationStrength.NONE;
        private SecurityAttributes securityAttributes;
        private Collection<Entitlement> entitlements = List.of();
        private AuthzContext parent;
        private Instant validTo;
        private Clock clock;

        public Builder identity(Identity identity) {
            this.identity = identity;
            return this;
        }

        public Builder authenticated(boolean authenticated) {
            this.authenticated = authenticated;
            return this;
        }

        public Builder credentialsUsedAtLogin(Collection<Credential> credentials) {
            this.credentialsUsedAtLogin = credentials == null
                    ? List.of()
                    : credentials;
            return this;
        }

        public Builder authenticationStrength(AuthenticationStrength strength) {
            this.authenticationStrength = strength;
            return this;
        }

        public Builder securityAttributes(SecurityAttributes securityAttributes) {
            this.securityAttributes = securityAttributes;
            return this;
        }

        public Builder entitlements(Collection<Entitlement> entitlements) {
            this.entitlements = entitlements == null ? List.of() : entitlements;
            return this;
        }

        public Builder parent(AuthzContext parent) {
            this.parent = parent;
            return this;
        }

        public Builder validTo(Instant validTo) {
            this.validTo = validTo;
            return this;
        }

        public Builder clock(Clock clock) {
            this.clock = clock;
            return this;
        }

        public DefaultAuthzContext build() {
            return new DefaultAuthzContext(this);
        }
    }
}
