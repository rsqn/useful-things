package tech.rsqn.useful.things.finance.ledger.sum;

import tech.rsqn.useful.things.finance.ledger.model.CompensationRecord;
import tech.rsqn.useful.things.finance.ledger.model.FinanceLedgerRecord;
import tech.rsqn.useful.things.finance.ledger.model.LifecycleState;
import tech.rsqn.useful.things.finance.ledger.model.MovementRecord;

import java.math.BigDecimal;

/**
 * A quantity-bearing fact presented to {@link SummingLogic} with resolved lifecycle context.
 */
public final class FinanceFact {
    public enum Kind {
        MOVEMENT,
        COMPENSATION
    }

    private final Kind kind;
    private final FinanceLedgerRecord record;
    private final LifecycleState effectiveLifecycle;
    private final String directionType;
    private final BigDecimal magnitude;
    private final String feeOfCorrelationId;

    private FinanceFact(Kind kind,
                        FinanceLedgerRecord record,
                        LifecycleState effectiveLifecycle,
                        String directionType,
                        BigDecimal magnitude,
                        String feeOfCorrelationId) {
        this.kind = kind;
        this.record = record;
        this.effectiveLifecycle = effectiveLifecycle;
        this.directionType = directionType;
        this.magnitude = magnitude;
        this.feeOfCorrelationId = feeOfCorrelationId;
    }

    public static FinanceFact fromMovement(MovementRecord movement, LifecycleState effectiveLifecycle) {
        return new FinanceFact(
                Kind.MOVEMENT,
                movement,
                effectiveLifecycle,
                movement.getDirectionType(),
                movement.getQuantity(),
                movement.getFeeOfCorrelationId());
    }

    public static FinanceFact fromCompensation(CompensationRecord compensation, LifecycleState parentLifecycle) {
        return new FinanceFact(
                Kind.COMPENSATION,
                compensation,
                parentLifecycle,
                compensation.getDirectionType(),
                compensation.getQuantity(),
                null);
    }

    public Kind getKind() {
        return kind;
    }

    public FinanceLedgerRecord getRecord() {
        return record;
    }

    public LifecycleState getEffectiveLifecycle() {
        return effectiveLifecycle;
    }

    public String getDirectionType() {
        return directionType;
    }

    public BigDecimal getMagnitude() {
        return magnitude;
    }

    public String getAssetId() {
        return record.getAssetId();
    }

    public String getCorrelationId() {
        return record.getCorrelationId();
    }

    public String getAccountRef() {
        return record.getAccountRef();
    }

    public String getFeeOfCorrelationId() {
        return feeOfCorrelationId;
    }

    public boolean isCancelled() {
        return effectiveLifecycle == LifecycleState.CANCELLED;
    }

    public boolean isPending() {
        return kind == Kind.MOVEMENT && effectiveLifecycle == LifecycleState.PENDING;
    }

    public boolean isSettledSide() {
        if (kind == Kind.COMPENSATION) {
            return parentSettled();
        }
        return effectiveLifecycle == LifecycleState.SETTLED;
    }

    private boolean parentSettled() {
        return effectiveLifecycle == LifecycleState.SETTLED;
    }
}
