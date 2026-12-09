package tech.rsqn.useful.things.finance.ledger.snapshot;

/**
 * Canonical scope identity string for snapshot matching.
 */
public final class ScopeFingerprint {

    private ScopeFingerprint() {
    }

    public static String of(String assetId, String accountRef, String summingLogicId) {
        String a = assetId == null ? "" : assetId;
        String ar = accountRef == null ? "" : accountRef;
        String s = summingLogicId == null ? "" : summingLogicId;
        return "asset=" + a + "|account=" + ar + "|sum=" + s;
    }
}
