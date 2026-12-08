package tech.rsqn.useful.things.finance.ledger.model;

/**
 * Effective lifecycle of a logical finance transaction (correlation id).
 */
public enum LifecycleState {
    PENDING,
    SETTLED,
    CANCELLED
}
