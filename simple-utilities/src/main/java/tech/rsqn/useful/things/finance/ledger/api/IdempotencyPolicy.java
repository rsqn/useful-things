package tech.rsqn.useful.things.finance.ledger.api;

/**
 * Behaviour when an append carries an idempotency key already seen in the stream.
 */
public enum IdempotencyPolicy {
    /** Reject the duplicate and surface the existing sequence id. */
    REJECT_DUPLICATE,
    /** Treat as the same logical append and return the original sequence id. */
    RETURN_EXISTING
}
