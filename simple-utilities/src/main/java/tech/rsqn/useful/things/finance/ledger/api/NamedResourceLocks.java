package tech.rsqn.useful.things.finance.ledger.api;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Fine-grained locks keyed by stable resource names. Callers pass the set of names needed for
 * an operation; locks are acquired in lexicographic order to avoid deadlock.
 * <p>
 * Naming conventions used by {@link FinanceLedger}:
 * <ul>
 *   <li>{@code scope:{assetId}|{accountRef}} — account × asset bookkeeping scope</li>
 *   <li>{@code corr:{correlationId}} — logical transaction</li>
 *   <li>{@code idem:{idempotencyKey}} — stream-wide idempotency key</li>
 * </ul>
 */
public final class NamedResourceLocks {

    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public static String scope(String assetId, String accountRef) {
        return "scope:" + nullToEmpty(assetId) + "|" + nullToEmpty(accountRef);
    }

    public static String correlation(String correlationId) {
        Objects.requireNonNull(correlationId, "correlationId");
        return "corr:" + correlationId;
    }

    public static String idempotency(String idempotencyKey) {
        Objects.requireNonNull(idempotencyKey, "idempotencyKey");
        return "idem:" + idempotencyKey;
    }

    public <T> T call(Collection<String> resourceNames, Supplier<T> action) {
        List<String> ordered = resourceNames.stream()
                .filter(Objects::nonNull)
                .filter(s -> !s.isBlank())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
        List<ReentrantLock> held = new ArrayList<>(ordered.size());
        try {
            for (String name : ordered) {
                ReentrantLock lock = locks.computeIfAbsent(name, n -> new ReentrantLock());
                lock.lock();
                held.add(lock);
            }
            return action.get();
        } finally {
            for (int i = held.size() - 1; i >= 0; i--) {
                held.get(i).unlock();
            }
        }
    }

    public void run(Collection<String> resourceNames, Runnable action) {
        call(resourceNames, () -> {
            action.run();
            return null;
        });
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
