package tech.rsqn.useful.things.finance.ledger.sum;

import java.math.BigDecimal;

/**
 * Caller-supplied contribution rules for named balance measures.
 * Never mutates the fact or record.
 */
@FunctionalInterface
public interface SummingLogic {

    /**
     * Contribution of one visible fact toward a named measure.
     * Return zero (or null treated as zero) to ignore.
     */
    BigDecimal contribute(String measureKey, FinanceFact fact, SummingContext ctx);

    /**
     * Stable identity for snapshot matching (name + version recommended).
     */
    default String id() {
        return getClass().getName();
    }
}
