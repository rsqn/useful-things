package tech.rsqn.useful.things.finance.ledger.filter;

import tech.rsqn.useful.things.finance.ledger.FinanceRecordTypes;
import tech.rsqn.useful.things.finance.ledger.model.BalanceSnapshotRecord;
import tech.rsqn.useful.things.finance.ledger.model.CompensationRecord;
import tech.rsqn.useful.things.finance.ledger.model.FinanceLedgerRecord;
import tech.rsqn.useful.things.finance.ledger.model.MovementRecord;
import tech.rsqn.useful.things.ledger.RecordType;

import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Predicate factories for finance ledger rows.
 */
public final class FinanceFilters {

    private FinanceFilters() {
    }

    public static Predicate<FinanceLedgerRecord> assetEquals(String assetId) {
        return r -> Objects.equals(assetId, r.getAssetId());
    }

    public static Predicate<FinanceLedgerRecord> accountRefEquals(String accountRef) {
        return r -> Objects.equals(accountRef, r.getAccountRef());
    }

    public static Predicate<FinanceLedgerRecord> correlationEquals(String correlationId) {
        return r -> Objects.equals(correlationId, r.getCorrelationId());
    }

    public static Predicate<FinanceLedgerRecord> afterSequence(long exclusiveLowerBound) {
        return r -> r.getSequenceId() != null && r.getSequenceId() > exclusiveLowerBound;
    }

    public static Predicate<FinanceLedgerRecord> upToSequence(long inclusiveUpperBound) {
        return r -> r.getSequenceId() != null && r.getSequenceId() <= inclusiveUpperBound;
    }

    public static Predicate<FinanceLedgerRecord> isQuantityBearing() {
        return r -> r instanceof MovementRecord || r instanceof CompensationRecord;
    }

    public static Predicate<FinanceLedgerRecord> directionTypeIn(Set<String> directions) {
        Objects.requireNonNull(directions, "directions");
        return r -> {
            if (r instanceof MovementRecord m) {
                return directions.contains(m.getDirectionType());
            }
            if (r instanceof CompensationRecord c) {
                return directions.contains(c.getDirectionType());
            }
            return false;
        };
    }

    public static Predicate<FinanceLedgerRecord> hasTag(String key, String value) {
        return r -> r.getTags() != null && Objects.equals(value, r.getTags().get(key));
    }

    public static Predicate<FinanceLedgerRecord> typeIs(RecordType type) {
        return r -> r.getType() != null && Objects.equals(type.getValue(), r.getType().getValue());
    }

    public static Predicate<FinanceLedgerRecord> isSnapshotFor(String assetId, String scopeId, String summingLogicId) {
        return r -> {
            if (!(r instanceof BalanceSnapshotRecord snap)) {
                return false;
            }
            return Objects.equals(assetId, snap.getAssetId())
                    && Objects.equals(scopeId, snap.getScopeId())
                    && Objects.equals(summingLogicId, snap.getSummingLogicId());
        };
    }

    public static Predicate<FinanceLedgerRecord> and(Predicate<FinanceLedgerRecord> a,
                                                     Predicate<FinanceLedgerRecord> b) {
        return a.and(b);
    }

    public static Predicate<FinanceLedgerRecord> financeRows() {
        return r -> {
            if (r.getType() == null) {
                return false;
            }
            String v = r.getType().getValue();
            return FinanceRecordTypes.MOVEMENT.getValue().equals(v)
                    || FinanceRecordTypes.STATE.getValue().equals(v)
                    || FinanceRecordTypes.COMPENSATION.getValue().equals(v)
                    || FinanceRecordTypes.TAG.getValue().equals(v)
                    || FinanceRecordTypes.SNAPSHOT.getValue().equals(v);
        };
    }
}
