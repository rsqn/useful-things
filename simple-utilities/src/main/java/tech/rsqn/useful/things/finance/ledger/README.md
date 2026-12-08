# Finance ledger façade

Append-only finance layer on `tech.rsqn.useful.things.ledger`. Balances are derived via filters + caller-supplied `SummingLogic`; snapshots are on-demand and must match a full sum for the same scope.

## Concurrency (explicit non-goal)

This façade is **not** designed for concurrent writers. Callers must serialize access externally. Missing concurrency soak tests and the absence of additional concurrent locking are **intentional**, not gaps.
