package tech.rsqn.useful.things.authz.context;

import tech.rsqn.useful.things.authz.models.Credential;
import tech.rsqn.useful.things.authz.models.Identity;

import java.time.Duration;
import java.util.Collection;
import java.util.Optional;
import java.util.concurrent.Callable;

/**
 * Ambient authorization view for the current execution.
 * Obtain via {@link #obtain()}; never pass as a method parameter.
 *
 * <p>Act-on-behalf-of creates a <em>new</em> AuthzContext with a parent link;
 * enter only via {@link #actOnBehalfOf} lambda scopes so exit cannot be forgotten.
 */
public interface AuthzContext {

    // ---- ambient lifecycle (static façade; ThreadLocal) ----

    /** Current context for this thread; never null — may be anonymous. */
    static AuthzContext obtain() {
        return AuthzContextHolder.obtain();
    }

    /**
     * Bind {@code context} as current for this thread.
     * Replaces any previous binding (callers that nest should prefer {@link #wrap}).
     */
    static void bind(AuthzContext context) {
        AuthzContextHolder.bind(context);
    }

    /** Clear the current binding (typically in a filter/worker {@code finally}). */
    static void clear() {
        AuthzContextHolder.clear();
    }

    /**
     * Run {@code action} with {@code context} bound; restore previous binding on exit
     * (including on exception). Preferred for nested scopes, tests, and async hand-off.
     */
    static void wrap(AuthzContext context, Runnable action) {
        AuthzContextHolder.wrap(context, action);
    }

    /** Same as {@link #wrap(AuthzContext, Runnable)} for callables. */
    static <T> T wrap(AuthzContext context, Callable<T> action) throws Exception {
        return AuthzContextHolder.wrap(context, action);
    }

    /**
     * Primary act-on-behalf-of entry: bind a child AuthzContext whose parent is the
     * current {@link #obtain()} context for the duration of {@code action}, then restore.
     * Chain depth may be N (child of child of …).
     *
     * <p>Enforces the same act-on-behalf policy as the Identity overload: the current
     * (parent) context must hold {@code act-on-behalf/<uid>} or {@code act-on-behalf/*}
     * for the child’s Identity. Constructing a child context alone is not sufficient.
     */
    static void actOnBehalfOf(AuthzContext onBehalfOf, Runnable action) {
        AuthzContextHolder.actOnBehalfOf(onBehalfOf, action);
    }

    /** Callable form of {@link #actOnBehalfOf(AuthzContext, Runnable)}. */
    static <T> T actOnBehalfOf(AuthzContext onBehalfOf, Callable<T> action) throws Exception {
        return AuthzContextHolder.actOnBehalfOf(onBehalfOf, action);
    }

    /**
     * Convenience: resolve / load a context for {@code target} Identity, then
     * act on behalf of that child. Factory/policy enforces that the current (parent)
     * context holds {@code act-on-behalf/<uid>} or {@code act-on-behalf/*}.
     */
    static void actOnBehalfOf(Identity target, Runnable action) {
        AuthzContextHolder.actOnBehalfOf(target, action);
    }

    static <T> T actOnBehalfOf(Identity target, Callable<T> action) throws Exception {
        return AuthzContextHolder.actOnBehalfOf(target, action);
    }

    /**
     * Inject short-lived entitlements onto a <em>new</em> child context (same Identity,
     * parent = current), bind it for {@code action}, restore on exit.
     * Requires escalate privilege on the current context; TTL required.
     */
    static void withTemporaryPrivileges(Collection<Entitlement> entitlements, Duration ttl, Runnable action) {
        AuthzContextHolder.withTemporaryPrivileges(entitlements, ttl, action);
    }

    static <T> T withTemporaryPrivileges(Collection<Entitlement> entitlements, Duration ttl, Callable<T> action)
            throws Exception {
        return AuthzContextHolder.withTemporaryPrivileges(entitlements, ttl, action);
    }

    // ---- identity / authentication ----

    /** True when this context’s Identity is present and authentication succeeded. */
    boolean isAuthenticated();

    /**
     * Identity for <em>this</em> context. While acting on behalf of someone,
     * {@link #obtain()} returns the child context, so this is the on-behalf-of user —
     * not the original login Identity (use {@link #getParentContext()} to walk up).
     */
    Optional<Identity> getIdentity();

    /** Credentials presented / consumed when <em>this</em> context was authenticated. */
    Collection<Credential> getCredentialsUsedAtLogin();

    /** Authentication strength for this context. */
    AuthenticationStrength getAuthenticationStrength();

    /** Typed security attributes (issuer, amr, client id, device, …). */
    SecurityAttributes getSecurityAttributes();

    // ---- parent chain (act-on-behalf-of) ----

    /** True when this context was created via act-on-behalf-of (has a parent). */
    boolean isActingOnBehalfOf();

    /** Immediate parent context; empty at the root (real login / filter-bound) context. */
    Optional<AuthzContext> getParentContext();

    /**
     * Walk parents to the root context (the original bound login).
     * Returns {@code this} when not acting on behalf of anyone.
     */
    AuthzContext getRootContext();

    // ---- permissions / entitlements (CHECK) ----

    /**
     * Primary check API. {@code permission} is typically {@code "scope/id"}
     * (e.g. {@code "accounts/1234"}).
     *
     * <p>Default parent-chain behaviour is {@link ParentPermissionLookup#EFFECTIVE_ONLY}
     * so delegate / act-on-behalf actions do not silently inherit parent privileges.
     * Pass {@link ParentPermissionLookup#EFFECTIVE_THEN_PARENT} (or {@code PARENT_ONLY})
     * explicitly when parent lookup is intentional.
     */
    boolean hasPermission(String permission);

    /**
     * Same as {@link #hasPermission(String)} with explicit parent-chain policy.
     * Use this when the safe {@link ParentPermissionLookup#EFFECTIVE_ONLY} default is wrong
     * for the call site.
     */
    boolean hasPermission(String permission, ParentPermissionLookup parentLookup);

    /** True when every listed permission passes {@link #hasPermission(String)}. */
    boolean hasAllPermissions(String... permissions);

    /** True when any listed permission passes {@link #hasPermission(String)}. */
    boolean hasAnyPermission(String... permissions);

    /**
     * Effective entitlements held by <em>this</em> context’s Identity
     * (persistent + claims + short-term on this context). Does not flatten parents.
     */
    Collection<Entitlement> getEntitlements();

    /**
     * Lower-level entitlement name check on <em>this</em> context only (no parent walk,
     * no scope wildcard expansion beyond Entitlement metadata). Prefer {@link #hasPermission}.
     */
    boolean hasEntitlement(String entitlementName);
}
