package tech.rsqn.useful.things.finance.ledger.sum;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;

/**
 * Context passed to {@link SummingLogic} during a balance derivation.
 */
public final class SummingContext {
    private final String assetId;
    private final String scopeId;
    private final Map<String, String> attributes;

    public SummingContext(String assetId, String scopeId, Map<String, String> attributes) {
        this.assetId = assetId;
        this.scopeId = scopeId;
        this.attributes = attributes == null
                ? Collections.emptyMap()
                : Collections.unmodifiableMap(attributes);
    }

    public String getAssetId() {
        return assetId;
    }

    public String getScopeId() {
        return scopeId;
    }

    public Map<String, String> getAttributes() {
        return attributes;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SummingContext that = (SummingContext) o;
        return Objects.equals(assetId, that.assetId)
                && Objects.equals(scopeId, that.scopeId)
                && Objects.equals(attributes, that.attributes);
    }

    @Override
    public int hashCode() {
        return Objects.hash(assetId, scopeId, attributes);
    }
}
