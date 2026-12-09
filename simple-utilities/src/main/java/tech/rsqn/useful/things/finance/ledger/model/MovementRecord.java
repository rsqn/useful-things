package tech.rsqn.useful.things.finance.ledger.model;

import tech.rsqn.useful.things.finance.ledger.FinanceRecordTypes;

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Opening movement: non-negative magnitude + opaque directionType.
 */
public class MovementRecord extends FinanceLedgerRecord {
    private String directionType;
    private BigDecimal quantity;
    private Integer quantityScale;
    private LifecycleState lifecycle;
    private String feeOfCorrelationId;

    public MovementRecord() {
        super();
        setType(FinanceRecordTypes.MOVEMENT);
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

    public LifecycleState getLifecycle() {
        return lifecycle;
    }

    public void setLifecycle(LifecycleState lifecycle) {
        this.lifecycle = lifecycle;
    }

    public String getFeeOfCorrelationId() {
        return feeOfCorrelationId;
    }

    public void setFeeOfCorrelationId(String feeOfCorrelationId) {
        this.feeOfCorrelationId = feeOfCorrelationId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;
        MovementRecord that = (MovementRecord) o;
        return Objects.equals(directionType, that.directionType)
                && Objects.equals(quantity, that.quantity)
                && Objects.equals(quantityScale, that.quantityScale)
                && lifecycle == that.lifecycle
                && Objects.equals(feeOfCorrelationId, that.feeOfCorrelationId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), directionType, quantity, quantityScale, lifecycle, feeOfCorrelationId);
    }
}
