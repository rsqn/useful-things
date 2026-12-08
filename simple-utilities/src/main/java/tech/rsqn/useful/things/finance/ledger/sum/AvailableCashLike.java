package tech.rsqn.useful.things.finance.ledger.sum;

import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Reference available/spendable view: settled net minus pending outflows.
 * Delegates total/settled/pending/direction to an inner signed strategy.
 */
public final class AvailableCashLike implements SummingLogic {
    private final String logicId;
    private final SummingLogic inner;
    private final Set<String> outflowDirections;

    public AvailableCashLike(String logicId, SummingLogic inner, Set<String> outflowDirections) {
        this.logicId = Objects.requireNonNull(logicId, "logicId");
        this.inner = Objects.requireNonNull(inner, "inner");
        this.outflowDirections = Collections.unmodifiableSet(new LinkedHashSet<>(
                Objects.requireNonNull(outflowDirections, "outflowDirections")));
    }

    public static AvailableCashLike inOutCash(String logicId) {
        return new AvailableCashLike(logicId, SignedMagnitudeByDirectionMap.inOut(logicId + ".signed"),
                Set.of("OUT"));
    }

    @Override
    public String id() {
        return logicId;
    }

    @Override
    public BigDecimal contribute(String measureKey, FinanceFact fact, SummingContext ctx) {
        if (MeasureKeys.AVAILABLE.equals(measureKey)) {
            if (fact.isCancelled() || fact.getMagnitude() == null) {
                return BigDecimal.ZERO;
            }
            BigDecimal settled = inner.contribute(MeasureKeys.SETTLED, fact, ctx);
            if (settled == null) {
                settled = BigDecimal.ZERO;
            }
            BigDecimal pendingOut = BigDecimal.ZERO;
            if (fact.isPending() && outflowDirections.contains(fact.getDirectionType())) {
                // Pending outflow reduces available by its magnitude (absolute spendable impact).
                pendingOut = fact.getMagnitude();
            }
            return settled.subtract(pendingOut);
        }
        return inner.contribute(measureKey, fact, ctx);
    }
}
