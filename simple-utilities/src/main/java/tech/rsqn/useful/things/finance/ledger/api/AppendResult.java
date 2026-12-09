package tech.rsqn.useful.things.finance.ledger.api;

import tech.rsqn.useful.things.finance.ledger.model.FinanceLedgerRecord;

/**
 * Outcome of a finance façade append.
 */
public final class AppendResult {
    private final long sequenceId;
    private final String correlationId;
    private final boolean duplicate;
    private final FinanceLedgerRecord record;

    public AppendResult(long sequenceId, String correlationId, boolean duplicate, FinanceLedgerRecord record) {
        this.sequenceId = sequenceId;
        this.correlationId = correlationId;
        this.duplicate = duplicate;
        this.record = record;
    }

    public long getSequenceId() {
        return sequenceId;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public boolean isDuplicate() {
        return duplicate;
    }

    public FinanceLedgerRecord getRecord() {
        return record;
    }
}
