package tech.rsqn.useful.things.finance.ledger.api;

import tech.rsqn.useful.things.finance.ledger.model.FinanceLedgerRecord;
import tech.rsqn.useful.things.finance.ledger.model.LifecycleState;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Request view passed to {@link tech.rsqn.useful.things.finance.ledger.condition.AppendCondition}.
 */
public final class AppendRequest {
    public enum Kind {
        MOVEMENT,
        SETTLE,
        CANCEL,
        COMPENSATE,
        FEE,
        TAG,
        SNAPSHOT
    }

    private final Kind kind;
    private final String assetId;
    private final String accountRef;
    private final String correlationId;
    private final String directionType;
    private final BigDecimal quantity;
    private final LifecycleState initialLifecycle;
    private final String idempotencyKey;
    private final Map<String, String> tags;
    private final FinanceLedgerRecord proposed;

    public AppendRequest(Kind kind,
                         String assetId,
                         String accountRef,
                         String correlationId,
                         String directionType,
                         BigDecimal quantity,
                         LifecycleState initialLifecycle,
                         String idempotencyKey,
                         Map<String, String> tags,
                         FinanceLedgerRecord proposed) {
        this.kind = kind;
        this.assetId = assetId;
        this.accountRef = accountRef;
        this.correlationId = correlationId;
        this.directionType = directionType;
        this.quantity = quantity;
        this.initialLifecycle = initialLifecycle;
        this.idempotencyKey = idempotencyKey;
        this.tags = tags == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(tags));
        this.proposed = proposed;
    }

    public Kind getKind() {
        return kind;
    }

    public String getAssetId() {
        return assetId;
    }

    public String getAccountRef() {
        return accountRef;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public String getDirectionType() {
        return directionType;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public LifecycleState getInitialLifecycle() {
        return initialLifecycle;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public Map<String, String> getTags() {
        return tags;
    }

    public FinanceLedgerRecord getProposed() {
        return proposed;
    }
}
