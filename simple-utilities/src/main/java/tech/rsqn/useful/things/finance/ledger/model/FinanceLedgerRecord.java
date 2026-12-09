package tech.rsqn.useful.things.finance.ledger.model;

import tech.rsqn.useful.things.ledger.Record;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Shared fields for all finance ledger rows.
 */
public abstract class FinanceLedgerRecord extends Record {
    private String assetId;
    private String accountRef;
    private String correlationId;
    private String idempotencyKey;
    private Map<String, String> tags = new LinkedHashMap<>();
    private Map<String, String> meta = new LinkedHashMap<>();

    protected FinanceLedgerRecord() {
        super();
    }

    public String getAssetId() {
        return assetId;
    }

    public void setAssetId(String assetId) {
        this.assetId = assetId;
    }

    public String getAccountRef() {
        return accountRef;
    }

    public void setAccountRef(String accountRef) {
        this.accountRef = accountRef;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public void setCorrelationId(String correlationId) {
        this.correlationId = correlationId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public Map<String, String> getTags() {
        return tags == null ? Collections.emptyMap() : Collections.unmodifiableMap(tags);
    }

    public void setTags(Map<String, String> tags) {
        this.tags = tags == null ? new LinkedHashMap<>() : new LinkedHashMap<>(tags);
    }

    public void putTag(String key, String value) {
        if (this.tags == null) {
            this.tags = new LinkedHashMap<>();
        }
        this.tags.put(key, value);
    }

    public Map<String, String> getMeta() {
        return meta == null ? Collections.emptyMap() : Collections.unmodifiableMap(meta);
    }

    public void setMeta(Map<String, String> meta) {
        this.meta = meta == null ? new LinkedHashMap<>() : new LinkedHashMap<>(meta);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;
        FinanceLedgerRecord that = (FinanceLedgerRecord) o;
        return Objects.equals(assetId, that.assetId)
                && Objects.equals(accountRef, that.accountRef)
                && Objects.equals(correlationId, that.correlationId)
                && Objects.equals(idempotencyKey, that.idempotencyKey)
                && Objects.equals(tags, that.tags)
                && Objects.equals(meta, that.meta);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), assetId, accountRef, correlationId, idempotencyKey, tags, meta);
    }
}
