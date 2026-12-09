package tech.rsqn.useful.things.finance.ledger.condition;

import tech.rsqn.useful.things.finance.ledger.api.AppendRequest;
import tech.rsqn.useful.things.finance.ledger.model.BalanceView;

import java.util.Optional;

/**
 * Optional pre-append validation hook. Empty = allow; present = reject with message.
 */
@FunctionalInterface
public interface AppendCondition {
    Optional<String> validate(AppendRequest request, BalanceView derived);
}
