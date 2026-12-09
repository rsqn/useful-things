package tech.rsqn.useful.things.authz.context;

/**
 * Kind of a {@link Entitlement}. RBAC roles are one kind — not the only kind.
 */
public enum EntitlementKind {
    ROLE,
    PERMISSION,
    CLAIM,
    TEMPORARY,
    ACT_ON_BEHALF
}
