package tech.rsqn.useful.things.finance.ledger.index;

import tech.rsqn.useful.things.finance.ledger.model.CompensationRecord;
import tech.rsqn.useful.things.finance.ledger.model.FinanceLedgerRecord;
import tech.rsqn.useful.things.finance.ledger.model.LifecycleState;
import tech.rsqn.useful.things.finance.ledger.model.MovementRecord;
import tech.rsqn.useful.things.finance.ledger.model.StateTransitionRecord;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Rebuildable projection of correlationId → effective lifecycle and opening movement.
 * Backed by concurrent maps so reads are safe while {@link tech.rsqn.useful.things.finance.ledger.api.FinanceLedger}
 * mutates under named per-resource locks.
 */
public final class LifecycleProjection {
    private final ConcurrentHashMap<String, LifecycleState> lifecycleByCorrelation = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, MovementRecord> openingByCorrelation = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Long> idempotencyIndex = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, FinanceLedgerRecord> bySequence = new ConcurrentHashMap<>();
    private final AtomicLong headSequenceId = new AtomicLong(-1L);

    public void apply(FinanceLedgerRecord record) {
        if (record.getSequenceId() != null) {
            bySequence.put(record.getSequenceId(), record);
            headSequenceId.updateAndGet(prev -> Math.max(prev, record.getSequenceId()));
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
        return headSequenceId.get();
    }

    public Map<String, LifecycleState> snapshotLifecycles() {
        return Collections.unmodifiableMap(new HashMap<>(lifecycleByCorrelation));
    }

    public boolean hasCorrelation(String correlationId) {
        return openingByCorrelation.containsKey(correlationId);
    }
}
