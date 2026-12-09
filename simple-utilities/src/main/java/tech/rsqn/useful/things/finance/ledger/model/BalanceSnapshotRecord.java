package tech.rsqn.useful.things.finance.ledger.model;

import tech.rsqn.useful.things.finance.ledger.FinanceRecordTypes;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Materialised balance measures for a scope at an inclusive as-of sequence.
 */
public class BalanceSnapshotRecord extends FinanceLedgerRecord {
    private String scopeId;
    private String summingLogicId;
    private long asOfSequenceId;
    private Map<String, BigDecimal> measures = new LinkedHashMap<>();

    public BalanceSnapshotRecord() {
        super();
        setType(FinanceRecordTypes.SNAPSHOT);
    }

    public String getScopeId() {
        return scopeId;
    }

    public void setScopeId(String scopeId) {
        this.scopeId = scopeId;
    }

    public String getSummingLogicId() {
        return summingLogicId;
    }

    public void setSummingLogicId(String summingLogicId) {
        this.summingLogicId = summingLogicId;
    }

    public long getAsOfSequenceId() {
        return asOfSequenceId;
    }

    public void setAsOfSequenceId(long asOfSequenceId) {
        this.asOfSequenceId = asOfSequenceId;
    }

    public Map<String, BigDecimal> getMeasures() {
        return measures == null ? Collections.emptyMap() : Collections.unmodifiableMap(measures);
    }

    public void setMeasures(Map<String, BigDecimal> measures) {
        this.measures = measures == null ? new LinkedHashMap<>() : new LinkedHashMap<>(measures);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        if (!super.equals(o)) return false;
        BalanceSnapshotRecord that = (BalanceSnapshotRecord) o;
        return asOfSequenceId == that.asOfSequenceId
                && Objects.equals(scopeId, that.scopeId)
                && Objects.equals(summingLogicId, that.summingLogicId)
                && Objects.equals(measures, that.measures);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), scopeId, summingLogicId, asOfSequenceId, measures);
    }
}
