package tech.rsqn.useful.things.finance.ledger.api;

/**
 * Domain error from the finance ledger façade (illegal transition, validation, condition fail).
 */
public class FinanceLedgerException extends RuntimeException {
    private final Long existingSequenceId;

    public FinanceLedgerException(String message) {
        super(message);
        this.existingSequenceId = null;
    }

    public FinanceLedgerException(String message, Long existingSequenceId) {
        super(message);
        this.existingSequenceId = existingSequenceId;
    }

    public Long getExistingSequenceId() {
        return existingSequenceId;
    }
}
