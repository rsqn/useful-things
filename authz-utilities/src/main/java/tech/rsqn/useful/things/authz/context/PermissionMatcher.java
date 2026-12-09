package tech.rsqn.useful.things.authz.context;

import java.time.Instant;
import java.util.Collection;

/**
 * Permission string normalization and matching for {@code scope/resource} entitlements (v1).
 */
final class PermissionMatcher {

    private PermissionMatcher() {
    }

    /**
     * Normalize a permission check argument.
     * Trims; rejects null/blank; rejects more than one {@code /} in v1.
     */
    static String normalize(String permission) {
        if (permission == null) {
            throw new AuthzException("permission must not be null");
        }
        String trimmed = permission.trim();
        if (trimmed.isEmpty()) {
            throw new AuthzException("permission must not be blank");
        }
        int first = trimmed.indexOf('/');
        if (first >= 0 && trimmed.indexOf('/', first + 1) >= 0) {
            throw new AuthzException(
                    "permission must contain at most one '/' separator in v1: " + trimmed);
        }
        return trimmed;
    }

    /**
     * True when any currently valid entitlement on this context satisfies {@code permission}.
     * Held {@code scope/*} matches requested {@code scope/id}; bare scope never implies children.
     */
    static boolean matchesLocal(Collection<Entitlement> entitlements, String permission, Instant now) {
        String normalized = normalize(permission);
        for (Entitlement entitlement : entitlements) {
            if (entitlement == null || entitlement.getName() == null) {
                continue;
            }
            if (!isEntitlementCurrentlyValid(entitlement, now)) {
                continue;
            }
            String held = entitlement.getName().trim();
            if (held.isEmpty()) {
                continue;
            }
            if (held.equals(normalized)) {
                return true;
            }
            if (isInScopeWildcard(held, normalized)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Held {@code scope/*} matches requested {@code scope/<resource>} when resource is not {@code *}.
     * Asking for {@code scope/*} itself requires an exact held wildcard entitlement (see interface design §2.1).
     */
    static boolean isInScopeWildcard(String held, String requested) {
        int slash = held.indexOf('/');
        if (slash < 0) {
            return false;
        }
        String heldScope = held.substring(0, slash);
        String heldResource = held.substring(slash + 1);
        if (!"*".equals(heldResource)) {
            return false;
        }
        int reqSlash = requested.indexOf('/');
        if (reqSlash < 0) {
            return false;
        }
        String reqScope = requested.substring(0, reqSlash);
        String reqResource = requested.substring(reqSlash + 1);
        if ("*".equals(reqResource)) {
            return false;
        }
        return heldScope.equals(reqScope);
    }

    static boolean isEntitlementCurrentlyValid(Entitlement entitlement, Instant now) {
        Instant from = entitlement.getValidFrom().orElse(null);
        Instant to = entitlement.getValidTo().orElse(null);
        if (from != null && now.isBefore(from)) {
            return false;
        }
        if (to != null && !now.isBefore(to)) {
            return false;
        }
        return true;
    }
}
