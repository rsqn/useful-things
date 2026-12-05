package tech.rsqn.useful.things.authz.context;

/**
 * How {@link AuthzContext#hasPermission(String)} consults the act-on-behalf parent chain.
 */
public enum ParentPermissionLookup {
    /** Check this context first; on miss, walk parents until hit or root exhausted. Default. */
    EFFECTIVE_THEN_PARENT,
    /** This context only — no parent walk. */
    EFFECTIVE_ONLY,
    /** Skip this context; check parents only. */
    PARENT_ONLY
}
