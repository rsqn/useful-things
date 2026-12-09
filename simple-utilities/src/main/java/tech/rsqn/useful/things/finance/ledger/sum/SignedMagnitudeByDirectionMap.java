package tech.rsqn.useful.things.finance.ledger.sum;

import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Reference strategy: maps opaque directionType → +1 / −1 signed contribution.
 * <ul>
 *   <li>{@code total} — pending + settled (exclude cancelled)</li>
 *   <li>{@code settled} — settled openings and compensations</li>
 *   <li>{@code pending} — still-pending openings only</li>
 *   <li>{@code direction:X} — signed magnitude for that direction under total inclusion</li>
 * </ul>
 */
public final class SignedMagnitudeByDirectionMap implements SummingLogic {
    private final String logicId;
    private final Map<String, Integer> directionSign;

    public SignedMagnitudeByDirectionMap(String logicId, Map<String, Integer> directionSign) {
        this.logicId = Objects.requireNonNull(logicId, "logicId");
        this.directionSign = Collections.unmodifiableMap(new LinkedHashMap<>(
                Objects.requireNonNull(directionSign, "directionSign")));
    }

    public static SignedMagnitudeByDirectionMap inOut(String logicId) {
        Map<String, Integer> map = new LinkedHashMap<>();
        map.put("IN", 1);
        map.put("OUT", -1);
        return new SignedMagnitudeByDirectionMap(logicId, map);
    }

    @Override
    public String id() {
        return logicId;
    }

    @Override
    public BigDecimal contribute(String measureKey, FinanceFact fact, SummingContext ctx) {
        if (fact.isCancelled() || fact.getMagnitude() == null) {
            return BigDecimal.ZERO;
        }
        Integer sign = directionSign.get(fact.getDirectionType());
        if (sign == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal signed = fact.getMagnitude().multiply(BigDecimal.valueOf(sign.longValue()));

        if (measureKey != null && measureKey.startsWith("direction:")) {
            String wanted = measureKey.substring("direction:".length());
            if (!Objects.equals(wanted, fact.getDirectionType())) {
                return BigDecimal.ZERO;
            }
            if (fact.isCancelled()) {
                return BigDecimal.ZERO;
            }
            // Direction aggregates use total inclusion (pending + settled).
            if (fact.getKind() == FinanceFact.Kind.COMPENSATION || !fact.isCancelled()) {
                if (fact.getKind() == FinanceFact.Kind.MOVEMENT && fact.isPending()) {
                    return signed;
                }
                if (fact.isSettledSide()) {
                    return signed;
                }
            }
            return BigDecimal.ZERO;
        }

        if (MeasureKeys.TOTAL.equals(measureKey)) {
            if (fact.getKind() == FinanceFact.Kind.COMPENSATION) {
                return fact.isSettledSide() ? signed : BigDecimal.ZERO;
            }
            return fact.isPending() || fact.isSettledSide() ? signed : BigDecimal.ZERO;
        }
        if (MeasureKeys.SETTLED.equals(measureKey)) {
            return fact.isSettledSide() ? signed : BigDecimal.ZERO;
        }
        if (MeasureKeys.PENDING.equals(measureKey)) {
            return fact.isPending() ? signed : BigDecimal.ZERO;
        }
        return BigDecimal.ZERO;
    }
}
