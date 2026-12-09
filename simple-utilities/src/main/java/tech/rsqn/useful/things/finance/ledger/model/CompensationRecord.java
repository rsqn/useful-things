package tech.rsqn.useful.things.finance.ledger.model;

import tech.rsqn.useful.things.finance.ledger.FinanceRecordTypes;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Compensating movement after a settled logical transaction. Partial and multiple allowed.
 */
public class CompensationRecord extends FinanceLedgerRecord {
    private String directionType;
    private BigDecimal quantity;
    private Integer quantityScale;
    private String reason;

    public CompensationRecord() {
        super();
        setType(FinanceRecordTypes.COMPENSATION);
    }

    public String getDirectionType() {
        return directionType;
    }

    public void setDirectionType(String directionType) {
        this.directionType = directionType;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(BigDecimal quantity) {
        this.quantity = quantity;
    }

    public Integer getQuantityScale() {
        return quantityScale;
    }

    public void setQuantityScale(Integer quantityScale) {
        this.quantityScale = quantityScale;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;
        CompensationRecord that = (CompensationRecord) o;
        return Objects.equals(directionType, that.directionType)
                && Objects.equals(quantity, that.quantity)
                && Objects.equals(quantityScale, that.quantityScale)
                && Objects.equals(reason, that.reason);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), directionType, quantity, quantityScale, reason);
    }
}
