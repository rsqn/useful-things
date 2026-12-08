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

    /**
     * Optional observer invoked with the ordered lock names immediately before acquire.
     * Intended for tests asserting correct resource locking.
     */
    @FunctionalInterface
    public interface AcquisitionObserver {
        void onAcquire(List<String> orderedNames);
    }

    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();
    private volatile AcquisitionObserver acquisitionObserver;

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

    public void setAcquisitionObserver(AcquisitionObserver acquisitionObserver) {
        this.acquisitionObserver = acquisitionObserver;
    }

    public AcquisitionObserver getAcquisitionObserver() {
        return acquisitionObserver;
    }

    /**
     * Ordered lock names that would be acquired for the given resource set (same sort/filter as {@link #call}).
     */
    public static List<String> orderNames(Collection<String> resourceNames) {
        return resourceNames.stream()
                .filter(Objects::nonNull)
                .filter(s -> !s.isBlank())
                .distinct()
                .sorted()
                .collect(Collectors.toList());
    }

    public <T> T call(Collection<String> resourceNames, Supplier<T> action) {
        List<String> ordered = orderNames(resourceNames);
        AcquisitionObserver observer = acquisitionObserver;
        if (observer != null) {
            observer.onAcquire(List.copyOf(ordered));
        }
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

    /** Test helper: whether a named lock currently exists and is held by any thread. */
    public boolean isLocked(String resourceName) {
        ReentrantLock lock = locks.get(resourceName);
        return lock != null && lock.isLocked();
    }

    /** Test helper: non-blocking try-lock of a named resource. Caller must {@link #unlock(String)}. */
    public boolean tryLock(String resourceName) {
        Objects.requireNonNull(resourceName, "resourceName");
        return locks.computeIfAbsent(resourceName, n -> new ReentrantLock()).tryLock();
    }

    /** Test helper: unlock a lock previously taken via {@link #tryLock(String)}. */
    public void unlock(String resourceName) {
        ReentrantLock lock = locks.get(resourceName);
        if (lock == null) {
            throw new IllegalStateException("no lock for " + resourceName);
        }
        lock.unlock();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
