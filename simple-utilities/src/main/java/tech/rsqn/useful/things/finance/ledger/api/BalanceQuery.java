package tech.rsqn.useful.things.finance.ledger.api;

import tech.rsqn.useful.things.finance.ledger.model.FinanceLedgerRecord;
import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;
import tech.rsqn.useful.things.finance.ledger.snapshot.ScopeFingerprint;
import tech.rsqn.useful.things.finance.ledger.sum.SummingLogic;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Parameters for derived balance calculation.
 */
public final class BalanceQuery {
    private final String assetId;
    private final String accountRef;
    private final String scopeId;
    private final SummingLogic summingLogic;
    private final Set<String> measureKeys;
    private final boolean useSnapshots;
    private final Long asOfSequenceId;
    private final Predicate<FinanceLedgerRecord> extraFilter;

    private BalanceQuery(Builder b) {
        this.assetId = Objects.requireNonNull(b.assetId, "assetId");
        this.accountRef = b.accountRef;
        this.summingLogic = Objects.requireNonNull(b.summingLogic, "summingLogic");
        this.scopeId = b.scopeId != null
                ? b.scopeId
                : ScopeFingerprint.of(b.assetId, b.accountRef, b.summingLogic.id());
        this.measureKeys = Collections.unmodifiableSet(new LinkedHashSet<>(b.measureKeys));
        this.useSnapshots = b.useSnapshots;
        this.asOfSequenceId = b.asOfSequenceId;
        this.extraFilter = b.extraFilter;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String getAssetId() {
        return assetId;
    }

    public String getAccountRef() {
        return accountRef;
    }

    public String getScopeId() {
        return scopeId;
    }

    public SummingLogic getSummingLogic() {
        return summingLogic;
    }

    public Set<String> getMeasureKeys() {
        return measureKeys;
    }

    public boolean isUseSnapshots() {
        return useSnapshots;
    }

    public Long getAsOfSequenceId() {
        return asOfSequenceId;
    }

    public Predicate<FinanceLedgerRecord> getExtraFilter() {
        return extraFilter;
    }

    public static final class Builder {
        private String assetId;
        private String accountRef;
        private String scopeId;
        private SummingLogic summingLogic;
        private Set<String> measureKeys = new LinkedHashSet<>(Arrays.asList(
                MeasureKeys.TOTAL, MeasureKeys.SETTLED, MeasureKeys.PENDING, MeasureKeys.AVAILABLE));
        private boolean useSnapshots = false;
        private Long asOfSequenceId;
        private Predicate<FinanceLedgerRecord> extraFilter;

        public Builder assetId(String assetId) {
            this.assetId = assetId;
            return this;
        }

        public Builder accountRef(String accountRef) {
            this.accountRef = accountRef;
            return this;
        }

        public Builder scopeId(String scopeId) {
            this.scopeId = scopeId;
            return this;
        }

        public Builder summingLogic(SummingLogic summingLogic) {
            this.summingLogic = summingLogic;
            return this;
        }

        public Builder measureKeys(String... keys) {
            this.measureKeys = new LinkedHashSet<>(Arrays.asList(keys));
            return this;
        }

        public Builder useSnapshots(boolean useSnapshots) {
            this.useSnapshots = useSnapshots;
            return this;
        }

        public Builder asOfSequenceId(Long asOfSequenceId) {
            this.asOfSequenceId = asOfSequenceId;
            return this;
        }

        public Builder extraFilter(Predicate<FinanceLedgerRecord> extraFilter) {
            this.extraFilter = extraFilter;
            return this;
        }

        public BalanceQuery build() {
            return new BalanceQuery(this);
        }
    }
}
