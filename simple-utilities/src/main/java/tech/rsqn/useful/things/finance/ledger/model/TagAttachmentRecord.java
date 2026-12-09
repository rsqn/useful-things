package tech.rsqn.useful.things.finance.ledger.model;

import tech.rsqn.useful.things.finance.ledger.FinanceRecordTypes;

import java.util.Objects;

/**
 * Late tags as a new append-only fact (never mutates the original row).
 */
public class TagAttachmentRecord extends FinanceLedgerRecord {
    private Long targetSequenceId;

    public TagAttachmentRecord() {
        super();
        setType(FinanceRecordTypes.TAG);
    }

    public Long getTargetSequenceId() {
        return targetSequenceId;
    }

    public void setTargetSequenceId(Long targetSequenceId) {
        this.targetSequenceId = targetSequenceId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;
        TagAttachmentRecord that = (TagAttachmentRecord) o;
        return Objects.equals(targetSequenceId, that.targetSequenceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), targetSequenceId);
    }
}
