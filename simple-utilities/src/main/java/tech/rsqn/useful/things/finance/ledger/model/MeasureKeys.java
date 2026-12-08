package tech.rsqn.useful.things.finance.ledger.model;

/**
 * Common measure key names. Products may use additional keys; these are conventions only.
 */
public final class MeasureKeys {
    public static final String TOTAL = "total";
    public static final String SETTLED = "settled";
    public static final String PENDING = "pending";
    public static final String AVAILABLE = "available";

    public static String direction(String directionType) {
        return "direction:" + directionType;
    }

    private MeasureKeys() {
    }
}
