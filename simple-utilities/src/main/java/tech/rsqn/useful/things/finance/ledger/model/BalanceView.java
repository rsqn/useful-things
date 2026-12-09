package tech.rsqn.useful.things.finance.ledger.model;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Derived balance measures for a scope. Never a mutable stored balance.
 */
public final class BalanceView {
    private final String assetId;
    private final String scopeId;
    private final String summingLogicId;
    private final long asOfSequenceId;
    private final Map<String, BigDecimal> measures;
    private final boolean acceleratedFromSnapshot;

    public BalanceView(String assetId,
                       String scopeId,
                       String summingLogicId,
                       long asOfSequenceId,
                       Map<String, BigDecimal> measures,
                       boolean acceleratedFromSnapshot) {
        this.assetId = assetId;
        this.scopeId = scopeId;
        this.summingLogicId = summingLogicId;
        this.asOfSequenceId = asOfSequenceId;
        this.measures = measures == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(measures));
        this.acceleratedFromSnapshot = acceleratedFromSnapshot;
    }

    public String getAssetId() {
        return assetId;
    }

    public String getScopeId() {
        return scopeId;
    }

    public String getSummingLogicId() {
        return summingLogicId;
    }

    public long getAsOfSequenceId() {
        return asOfSequenceId;
    }

    public Map<String, BigDecimal> getMeasures() {
        return measures;
    }

    public BigDecimal get(String measureKey) {
        return measures.getOrDefault(measureKey, BigDecimal.ZERO);
    }

    public boolean isAcceleratedFromSnapshot() {
        return acceleratedFromSnapshot;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        BalanceView that = (BalanceView) o;
        return asOfSequenceId == that.asOfSequenceId
                && acceleratedFromSnapshot == that.acceleratedFromSnapshot
                && Objects.equals(assetId, that.assetId)
                && Objects.equals(scopeId, that.scopeId)
                && Objects.equals(summingLogicId, that.summingLogicId)
                && Objects.equals(measures, that.measures);
    }

    @Override
    public int hashCode() {
        return Objects.hash(assetId, scopeId, summingLogicId, asOfSequenceId, measures, acceleratedFromSnapshot);
    }

    @Override
    public String toString() {
        return "BalanceView{assetId='" + assetId + "', scopeId='" + scopeId
                + "', summingLogicId='" + summingLogicId + "', asOfSequenceId=" + asOfSequenceId
                + ", measures=" + measures + ", acceleratedFromSnapshot=" + acceleratedFromSnapshot + '}';
    }
}
