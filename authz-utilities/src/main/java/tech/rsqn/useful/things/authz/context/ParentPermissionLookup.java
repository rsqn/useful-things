package tech.rsqn.useful.things.authz.context;

/**
 * How {@link AuthzContext#hasPermission(String, ParentPermissionLookup)} consults the
 * act-on-behalf parent chain.
 *
 * <p>Safe default for {@link AuthzContext#hasPermission(String)} is {@link #EFFECTIVE_ONLY}
 * so delegate actions do not silently inherit parent privileges. Pass
 * {@link #EFFECTIVE_THEN_PARENT} or {@link #PARENT_ONLY} explicitly when parent lookup is
 * intentional (e.g. “may the actor still authorize this?”).
 */
public enum ParentPermissionLookup {
    /**
     * Check this context first; on miss, walk parents until hit or root exhausted.
     * Opt-in — not the single-arg {@code hasPermission} default.
     */
    EFFECTIVE_THEN_PARENT,
    /** This context only — no parent walk. Default for {@link AuthzContext#hasPermission(String)}. */
    EFFECTIVE_ONLY,
    /** Skip this context; check parents only. */
    PARENT_ONLY
}
