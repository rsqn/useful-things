# Finance ledger façade

Append-only finance layer on `tech.rsqn.useful.things.ledger`. Balances are derived via filters + caller-supplied `SummingLogic`; snapshots are on-demand and must match a full sum for the same scope.

## Concurrency

Concurrent callers are **in scope**, consistent with the core ledger write API. The façade serializes domain operations (append + lifecycle/idempotency projection + optional condition check) so concurrent movements, settles, cancels, compensations, and balance reads stay correct. See `FinanceLedgerConcurrencyTest`.
