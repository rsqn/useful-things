package tech.rsqn.useful.things.finance.ledger.condition;

import tech.rsqn.useful.things.finance.ledger.api.AppendRequest;
import tech.rsqn.useful.things.finance.ledger.model.BalanceView;
import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Rejects outbound movements when derived {@code available} would go below zero.
 * Does not apply to settle/cancel/tag/snapshot.
 */
public final class SufficientFundsCondition implements AppendCondition {
    private final Set<String> outflowDirections;
    private final String measureKey;

    public SufficientFundsCondition(Set<String> outflowDirections) {
        this(outflowDirections, MeasureKeys.AVAILABLE);
    }

    public SufficientFundsCondition(Set<String> outflowDirections, String measureKey) {
        this.outflowDirections = Objects.requireNonNull(outflowDirections);
        this.measureKey = Objects.requireNonNull(measureKey);
    }

    @Override
    public Optional<String> validate(AppendRequest request, BalanceView derived) {
        if (request.getKind() != AppendRequest.Kind.MOVEMENT
                && request.getKind() != AppendRequest.Kind.FEE
                && request.getKind() != AppendRequest.Kind.COMPENSATE) {
            return Optional.empty();
        }
        if (request.getDirectionType() == null || !outflowDirections.contains(request.getDirectionType())) {
            return Optional.empty();
        }
        BigDecimal available = derived.get(measureKey);
        BigDecimal qty = request.getQuantity() == null ? BigDecimal.ZERO : request.getQuantity();
        if (available.compareTo(qty) < 0) {
            return Optional.of("insufficient funds: available=" + available + ", required=" + qty);
        }
        return Optional.empty();
    }
}
