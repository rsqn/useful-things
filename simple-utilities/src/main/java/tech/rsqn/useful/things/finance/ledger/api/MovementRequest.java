package tech.rsqn.useful.things.finance.ledger.api;

import tech.rsqn.useful.things.finance.ledger.model.LifecycleState;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Builder-style request to record a movement (pending or immediately settled).
 */
public final class MovementRequest {
    private String assetId;
    private String accountRef;
    private String correlationId;
    private String directionType;
    private BigDecimal quantity;
    private Integer quantityScale;
    private LifecycleState initialLifecycle = LifecycleState.PENDING;
    private String idempotencyKey;
    private String feeOfCorrelationId;
    private Map<String, String> tags = new LinkedHashMap<>();
    private Map<String, String> meta = new LinkedHashMap<>();

    public static MovementRequest create() {
        return new MovementRequest();
    }

    public MovementRequest assetId(String assetId) {
        this.assetId = assetId;
        return this;
    }

    public MovementRequest accountRef(String accountRef) {
        this.accountRef = accountRef;
        return this;
    }

    public MovementRequest correlationId(String correlationId) {
        this.correlationId = correlationId;
        return this;
    }

    public MovementRequest directionType(String directionType) {
        this.directionType = directionType;
        return this;
    }

    public MovementRequest quantity(BigDecimal quantity) {
        this.quantity = quantity;
        return this;
    }

    public MovementRequest quantityScale(Integer quantityScale) {
        this.quantityScale = quantityScale;
        return this;
    }

    public MovementRequest pending() {
        this.initialLifecycle = LifecycleState.PENDING;
        return this;
    }

    public MovementRequest settled() {
        this.initialLifecycle = LifecycleState.SETTLED;
        return this;
    }

    public MovementRequest initialLifecycle(LifecycleState state) {
        this.initialLifecycle = state;
        return this;
    }

    public MovementRequest idempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
        return this;
    }

    public MovementRequest feeOfCorrelationId(String feeOfCorrelationId) {
        this.feeOfCorrelationId = feeOfCorrelationId;
        return this;
    }

    public MovementRequest tags(Map<String, String> tags) {
        this.tags = tags == null ? new LinkedHashMap<>() : new LinkedHashMap<>(tags);
        return this;
    }

    public MovementRequest tag(String key, String value) {
        this.tags.put(key, value);
        return this;
    }

    public MovementRequest meta(Map<String, String> meta) {
        this.meta = meta == null ? new LinkedHashMap<>() : new LinkedHashMap<>(meta);
        return this;
    }

    public String getAssetId() {
        return assetId;
    }

    public String getAccountRef() {
        return accountRef;
    }

    public String getCorrelationId() {
        return correlationId != null ? correlationId : null;
    }

    String resolveCorrelationId() {
        return correlationId != null ? correlationId : UUID.randomUUID().toString();
    }

    public String getDirectionType() {
        return directionType;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public Integer getQuantityScale() {
        return quantityScale;
    }

    public LifecycleState getInitialLifecycle() {
        return initialLifecycle;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public String getFeeOfCorrelationId() {
        return feeOfCorrelationId;
    }

    public Map<String, String> getTags() {
        return Collections.unmodifiableMap(tags);
    }

    public Map<String, String> getMeta() {
        return Collections.unmodifiableMap(meta);
    }

    void validate() {
        Objects.requireNonNull(assetId, "assetId");
        Objects.requireNonNull(directionType, "directionType");
        Objects.requireNonNull(quantity, "quantity");
        Objects.requireNonNull(initialLifecycle, "initialLifecycle");
        if (initialLifecycle != LifecycleState.PENDING && initialLifecycle != LifecycleState.SETTLED) {
            throw new FinanceLedgerException("initialLifecycle must be PENDING or SETTLED");
        }
        if (quantity.signum() < 0) {
            throw new FinanceLedgerException("quantity must be non-negative magnitude");
        }
    }
}
