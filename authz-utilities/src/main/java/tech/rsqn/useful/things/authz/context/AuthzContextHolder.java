package tech.rsqn.useful.things.authz.context;

import tech.rsqn.useful.things.authz.models.Identity;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Objects;
import java.util.concurrent.Callable;

/**
 * ThreadLocal ambient holder for {@link AuthzContext}. Package-private; public surface is
 * {@link AuthzContext} static façades.
 */
final class AuthzContextHolder {

    /** Placeholder max chain depth (design §5). */
    static final int DEFAULT_MAX_CHAIN_DEPTH = 5;

    /** Placeholder max TTL for temporary privileges (design §5). */
    static final Duration MAX_TEMPORARY_PRIVILEGE_TTL = Duration.ofMinutes(5);

    /** Placeholder max TTL when an act-on-behalf child carries a wall-clock expiry. */
    static final Duration MAX_ACT_ON_BEHALF_TTL = Duration.ofMinutes(15);

    private static final ThreadLocal<AuthzContext> CURRENT = new ThreadLocal<>();

    private static final AuthzContext ANONYMOUS = DefaultAuthzContext.anonymous();

    private static volatile AuthzContextFactory factory = new DefaultAuthzContextFactory();
    private static volatile int maxChainDepth = DEFAULT_MAX_CHAIN_DEPTH;

    private AuthzContextHolder() {
    }

    static AuthzContext obtain() {
        AuthzContext bound = CURRENT.get();
        return bound == null ? ANONYMOUS : bound;
    }

    static void bind(AuthzContext context) {
        Objects.requireNonNull(context, "context");
        CURRENT.set(context);
    }

    static void clear() {
        CURRENT.remove();
    }

    static void wrap(AuthzContext context, Runnable action) {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(action, "action");
        AuthzContext previous = CURRENT.get();
        CURRENT.set(context);
        try {
            action.run();
        } finally {
            restore(previous);
        }
    }

    static <T> T wrap(AuthzContext context, Callable<T> action) throws Exception {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(action, "action");
        AuthzContext previous = CURRENT.get();
        CURRENT.set(context);
        try {
            return action.call();
        } finally {
            restore(previous);
        }
    }

    static void actOnBehalfOf(AuthzContext onBehalfOf, Runnable action) {
        Objects.requireNonNull(onBehalfOf, "onBehalfOf");
        Objects.requireNonNull(action, "action");
        AuthzContext child = prepareActOnBehalfChild(onBehalfOf);
        wrap(child, action);
    }

    static <T> T actOnBehalfOf(AuthzContext onBehalfOf, Callable<T> action) throws Exception {
        Objects.requireNonNull(onBehalfOf, "onBehalfOf");
        Objects.requireNonNull(action, "action");
        AuthzContext child = prepareActOnBehalfChild(onBehalfOf);
        return wrap(child, action);
    }

    static void actOnBehalfOf(Identity target, Runnable action) {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(action, "action");
        AuthzContext parent = requireAuthenticatedForDelegation();
        AuthzContext child = factory.resolveOnBehalfOf(parent, target);
        enforceDepth(child);
        wrap(child, action);
    }

    static <T> T actOnBehalfOf(Identity target, Callable<T> action) throws Exception {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(action, "action");
        AuthzContext parent = requireAuthenticatedForDelegation();
        AuthzContext child = factory.resolveOnBehalfOf(parent, target);
        enforceDepth(child);
        return wrap(child, action);
    }

    static void withTemporaryPrivileges(Collection<Entitlement> entitlements, Duration ttl, Runnable action) {
        Objects.requireNonNull(action, "action");
        AuthzContext child = prepareTemporaryChild(entitlements, ttl);
        wrap(child, action);
    }

    static <T> T withTemporaryPrivileges(Collection<Entitlement> entitlements, Duration ttl, Callable<T> action)
            throws Exception {
        Objects.requireNonNull(action, "action");
        AuthzContext child = prepareTemporaryChild(entitlements, ttl);
        return wrap(child, action);
    }

    static void setFactory(AuthzContextFactory authzContextFactory) {
        factory = Objects.requireNonNull(authzContextFactory, "authzContextFactory");
    }

    static AuthzContextFactory getFactory() {
        return factory;
    }

    static void setMaxChainDepth(int depth) {
        if (depth < 1) {
            throw new IllegalArgumentException("maxChainDepth must be >= 1");
        }
        maxChainDepth = depth;
    }

    static int getMaxChainDepth() {
        return maxChainDepth;
    }

    /** Reset holder configuration and clear binding (tests). */
    static void resetForTests() {
        CURRENT.remove();
        factory = new DefaultAuthzContextFactory();
        maxChainDepth = DEFAULT_MAX_CHAIN_DEPTH;
    }

    private static AuthzContext prepareActOnBehalfChild(AuthzContext onBehalfOf) {
        AuthzContext parent = requireAuthenticatedForDelegation();
        Identity target = onBehalfOf.getIdentity().orElseThrow(
                () -> new AuthzException("actOnBehalfOf child requires Identity"));
        // Same policy gate as Identity overload — constructing a child is not enough.
        DefaultAuthzContextFactory.requireActOnBehalfPermission(parent, target);
        AuthzContext child;
        if (onBehalfOf instanceof DefaultAuthzContext defaultChild) {
            child = defaultChild.withParent(parent);
        } else if (onBehalfOf.isActingOnBehalfOf()
                && onBehalfOf.getParentContext().filter(p -> p == parent).isPresent()) {
            child = onBehalfOf;
        } else {
            child = factory.onBehalfOf(parent, target, onBehalfOf.getEntitlements());
        }
        enforceDepth(child);
        enforceOptionalActOnBehalfTtl(child);
        return child;
    }

    private static AuthzContext prepareTemporaryChild(Collection<Entitlement> entitlements, Duration ttl) {
        Objects.requireNonNull(entitlements, "entitlements");
        Objects.requireNonNull(ttl, "ttl");
        if (ttl.isZero() || ttl.isNegative()) {
            throw new AuthzException("temporary privilege TTL must be positive");
        }
        if (ttl.compareTo(MAX_TEMPORARY_PRIVILEGE_TTL) > 0) {
            throw new AuthzException(
                    "temporary privilege TTL exceeds max of " + MAX_TEMPORARY_PRIVILEGE_TTL);
        }
        AuthzContext current = requireAuthenticatedForDelegation();
        if (!current.hasPermission(
                DefaultAuthzContextFactory.ESCALATE_PERMISSION,
                ParentPermissionLookup.EFFECTIVE_ONLY)) {
            throw new AuthzException("current context lacks " + DefaultAuthzContextFactory.ESCALATE_PERMISSION);
        }
        if (!(current instanceof DefaultAuthzContext defaultCurrent)) {
            throw new AuthzException("withTemporaryPrivileges requires DefaultAuthzContext");
        }
        Instant validTo = defaultCurrent.getClock().instant().plus(ttl);
        DefaultAuthzContext child = defaultCurrent.withTemporaryEntitlements(entitlements, validTo);
        enforceDepth(child);
        return child;
    }

    private static AuthzContext requireAuthenticatedForDelegation() {
        AuthzContext current = obtain();
        if (!current.isAuthenticated()) {
            throw new AuthzException(
                    "actOnBehalfOf / withTemporaryPrivileges require an authenticated context");
        }
        return current;
    }

    private static void enforceDepth(AuthzContext child) {
        int depth;
        if (child instanceof DefaultAuthzContext defaultChild) {
            depth = defaultChild.chainDepth();
        } else {
            depth = 0;
            AuthzContext cursor = child.getParentContext().orElse(null);
            while (cursor != null) {
                depth++;
                cursor = cursor.getParentContext().orElse(null);
            }
        }
        if (depth > maxChainDepth) {
            throw new AuthzException(
                    "act-on-behalf chain depth " + depth + " exceeds max " + maxChainDepth);
        }
    }

    private static void enforceOptionalActOnBehalfTtl(AuthzContext child) {
        if (!(child instanceof DefaultAuthzContext defaultChild)) {
            return;
        }
        defaultChild.getValidTo().ifPresent(validTo -> {
            Instant now = defaultChild.getClock().instant();
            Duration remaining = Duration.between(now, validTo);
            if (remaining.isNegative() || remaining.isZero()) {
                throw new AuthzException("act-on-behalf context already expired");
            }
            if (remaining.compareTo(MAX_ACT_ON_BEHALF_TTL) > 0) {
                throw new AuthzException(
                        "act-on-behalf TTL exceeds max of " + MAX_ACT_ON_BEHALF_TTL);
            }
        });
    }

    private static void restore(AuthzContext previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }
}
