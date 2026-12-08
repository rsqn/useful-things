# Finance ledger façade

Append-only finance layer on `tech.rsqn.useful.things.ledger`. Balances are derived via filters + caller-supplied `SummingLogic`; snapshots are on-demand and must match a full sum for the same scope.

## Concurrency

Concurrent callers are **in scope**, consistent with the core ledger write API.

Locking uses **named per-resource locks** (`NamedResourceLocks`), not a single global domain lock:

| Key pattern | Resource |
|-------------|----------|
| `scope:{assetId}\|{accountRef}` | account × asset bookkeeping scope |
| `corr:{correlationId}` | logical transaction |
| `idem:{idempotencyKey}` | stream-wide idempotency key |

Locks for an operation are acquired in **lexicographic name order**.

Tests: `NamedResourceLocksTest`, `FinanceLedgerNamedLockTest` (assert exact keys / order via acquisition observer), and `FinanceLedgerConcurrencyTest`.
