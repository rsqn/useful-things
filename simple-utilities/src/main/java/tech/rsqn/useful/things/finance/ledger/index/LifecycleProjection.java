package tech.rsqn.useful.things.finance.ledger.index;

import tech.rsqn.useful.things.finance.ledger.model.CompensationRecord;
import tech.rsqn.useful.things.finance.ledger.model.FinanceLedgerRecord;
import tech.rsqn.useful.things.finance.ledger.model.LifecycleState;
import tech.rsqn.useful.things.finance.ledger.model.MovementRecord;
import tech.rsqn.useful.things.finance.ledger.model.StateTransitionRecord;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Rebuildable projection of correlationId → effective lifecycle and opening movement.
 * Not thread-safe on its own — {@link tech.rsqn.useful.things.finance.ledger.api.FinanceLedger}
 * accesses it only under the façade domain lock so concurrent callers remain correct.
 */
public final class LifecycleProjection {
    private final Map<String, LifecycleState> lifecycleByCorrelation = new HashMap<>();
    private final Map<String, MovementRecord> openingByCorrelation = new HashMap<>();
    private final Map<String, Long> idempotencyIndex = new HashMap<>();
    private final Map<Long, FinanceLedgerRecord> bySequence = new HashMap<>();
    private long headSequenceId = -1L;

    public void apply(FinanceLedgerRecord record) {
        if (record.getSequenceId() != null) {
            bySequence.put(record.getSequenceId(), record);
            if (record.getSequenceId() > headSequenceId) {
                headSequenceId = record.getSequenceId();
            }
        }
        if (record.getIdempotencyKey() != null && !record.getIdempotencyKey().isBlank()) {
            idempotencyIndex.putIfAbsent(record.getIdempotencyKey(), record.getSequenceId());
        }
        if (record instanceof MovementRecord movement) {
            String cid = movement.getCorrelationId();
            openingByCorrelation.put(cid, movement);
            lifecycleByCorrelation.put(cid, movement.getLifecycle());
        } else if (record instanceof StateTransitionRecord state) {
            lifecycleByCorrelation.put(state.getCorrelationId(), state.getToState());
        } else if (record instanceof CompensationRecord) {
            // Compensations do not change parent lifecycle; parent stays SETTLED.
        }
    }

    public LifecycleState lifecycleOf(String correlationId) {
        return lifecycleByCorrelation.get(correlationId);
    }

    public MovementRecord openingOf(String correlationId) {
        return openingByCorrelation.get(correlationId);
    }

    public Long idempotencyLookup(String key) {
        return idempotencyIndex.get(key);
    }

    public void rememberIdempotency(String key, long sequenceId) {
        idempotencyIndex.putIfAbsent(key, sequenceId);
    }

    public FinanceLedgerRecord getBySequence(long sequenceId) {
        return bySequence.get(sequenceId);
    }

    public long getHeadSequenceId() {
        return headSequenceId;
    }

    public Map<String, LifecycleState> snapshotLifecycles() {
        return Collections.unmodifiableMap(new HashMap<>(lifecycleByCorrelation));
    }

    public boolean hasCorrelation(String correlationId) {
        return openingByCorrelation.containsKey(correlationId);
    }
}
