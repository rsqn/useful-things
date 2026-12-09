package tech.rsqn.useful.things.finance.ledger.model;

import tech.rsqn.useful.things.finance.ledger.FinanceRecordTypes;

import java.util.Objects;

/**
 * Pending → Settled or Pending → Cancelled state fact (all-or-nothing; no quantity).
 */
public class StateTransitionRecord extends FinanceLedgerRecord {
    private LifecycleState toState;

    public StateTransitionRecord() {
        super();
        setType(FinanceRecordTypes.STATE);
    }

    public LifecycleState getToState() {
        return toState;
    }

    public void setToState(LifecycleState toState) {
        this.toState = toState;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;
        StateTransitionRecord that = (StateTransitionRecord) o;
        return toState == that.toState;
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), toState);
    }
}
