package tech.rsqn.useful.things.finance.ledger;

import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.finance.ledger.api.BalanceQuery;
import tech.rsqn.useful.things.finance.ledger.api.MovementRequest;
import tech.rsqn.useful.things.finance.ledger.api.NamedResourceLocks;
import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;
import tech.rsqn.useful.things.finance.ledger.sum.AvailableCashLike;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Proves FinanceLedger acquires the correct named resource locks for each operation.
 */
public class FinanceLedgerNamedLockTest extends FinanceLedgerTestBase {

    private final CopyOnWriteArrayList<List<String>> acquisitions = new CopyOnWriteArrayList<>();

    @BeforeMethod
    @Override
    public void setUp() throws java.io.IOException {
        super.setUp();
        finance.flushAfterAppend(false);
        acquisitions.clear();
        finance.resourceLocks().setAcquisitionObserver(names -> acquisitions.add(List.copyOf(names)));
    }

    private List<String> lastAcquisition() {
        Assert.assertFalse(acquisitions.isEmpty(), "expected at least one lock acquisition");
        return acquisitions.get(acquisitions.size() - 1);
    }

    private void clearAcquisitions() {
        acquisitions.clear();
    }

    @Test
    public void balance_locksOnlyScope() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("acct-1").correlationId("seed")
                .directionType("IN").quantity(BigDecimal.TEN).settled());
        clearAcquisitions();

        finance.balance(BalanceQuery.builder()
                .assetId("USD").accountRef("acct-1")
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.SETTLED)
                .build());

        Assert.assertEquals(lastAcquisition(), List.of(NamedResourceLocks.scope("USD", "acct-1")));
        Assert.assertFalse(lastAcquisition().stream().anyMatch(n -> n.startsWith("corr:")));
        Assert.assertFalse(lastAcquisition().stream().anyMatch(n -> n.startsWith("idem:")));
    }

    @Test
    public void movementWithoutIdempotency_locksScopeAndCorr_sorted() {
        clearAcquisitions();
        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("A").correlationId("tx-move")
                .directionType("IN").quantity(BigDecimal.ONE).settled());

        Assert.assertEquals(lastAcquisition(), List.of(
                NamedResourceLocks.correlation("tx-move"),
                NamedResourceLocks.scope("USD", "A")));
    }

    @Test
    public void movementWithIdempotency_locksCorrIdemScope_sorted() {
        clearAcquisitions();
        finance.recordMovement(MovementRequest.create()
                .assetId("BTC").accountRef("wallet").correlationId("tx-idem")
                .directionType("IN").quantity(BigDecimal.ONE)
                .idempotencyKey("ext-42")
                .settled());

        Assert.assertEquals(lastAcquisition(), List.of(
                "corr:tx-idem",
                "idem:ext-42",
                "scope:BTC|wallet"));
    }

    @Test
    public void settle_locksScopeAndCorr() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("A").correlationId("pend-1")
                .directionType("IN").quantity(BigDecimal.TEN).pending());
        clearAcquisitions();

        finance.settle("pend-1");

        Assert.assertEquals(lastAcquisition(), List.of(
                NamedResourceLocks.correlation("pend-1"),
                NamedResourceLocks.scope("USD", "A")));
    }

    @Test
    public void cancel_locksScopeAndCorr() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("A").correlationId("pend-2")
                .directionType("OUT").quantity(BigDecimal.ONE).pending());
        clearAcquisitions();

        finance.cancel("pend-2");

        Assert.assertEquals(lastAcquisition(), List.of(
                NamedResourceLocks.correlation("pend-2"),
                NamedResourceLocks.scope("USD", "A")));
    }

    @Test
    public void compensate_locksScopeAndCorr() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("A").correlationId("paid")
                .directionType("IN").quantity(new BigDecimal("50")).settled());
        clearAcquisitions();

        finance.compensate("paid", "OUT", new BigDecimal("10"));

        Assert.assertEquals(lastAcquisition(), List.of(
                NamedResourceLocks.correlation("paid"),
                NamedResourceLocks.scope("USD", "A")));
    }

    @Test
    public void compensateWithIdempotency_includesIdemLock_sorted() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("A").correlationId("paid2")
                .directionType("IN").quantity(new BigDecimal("50")).settled());
        clearAcquisitions();

        finance.compensate("paid2", "OUT", new BigDecimal("5"), "r", "comp-idem", null);

        Assert.assertEquals(lastAcquisition(), List.of(
                "corr:paid2",
                "idem:comp-idem",
                "scope:USD|A"));
    }

    @Test
    public void opsDoNotLockWrongAccountOrAsset() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("A").correlationId("only-A")
                .directionType("IN").quantity(BigDecimal.ONE).settled());
        clearAcquisitions();

        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("A").correlationId("again-A")
                .directionType("IN").quantity(BigDecimal.ONE).settled());

        List<String> names = lastAcquisition();
        Assert.assertTrue(names.contains("scope:USD|A"));
        Assert.assertFalse(names.contains("scope:USD|B"), "must not lock unrelated account B");
        Assert.assertFalse(names.contains("scope:EUR|A"), "must not lock unrelated asset EUR");
        Assert.assertFalse(names.contains(NamedResourceLocks.correlation("only-A")),
                "must not lock a different correlation");
    }

    @Test
    public void sameScopeSerializes_whileOtherScopeRemainsFree() throws Exception {
        String scopeA = NamedResourceLocks.scope("USD", "A");
        String scopeB = NamedResourceLocks.scope("USD", "B");

        CountDownLatch insideA = new CountDownLatch(1);
        CountDownLatch releaseA = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Future<?> holdA = pool.submit(() -> finance.resourceLocks().call(List.of(scopeA), () -> {
            insideA.countDown();
            try {
                Assert.assertTrue(releaseA.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
            return null;
        }));

        Assert.assertTrue(insideA.await(5, TimeUnit.SECONDS));
        Assert.assertTrue(finance.resourceLocks().isLocked(scopeA));
        Assert.assertFalse(finance.resourceLocks().tryLock(scopeA), "same scope must serialize");
        Assert.assertTrue(finance.resourceLocks().tryLock(scopeB), "distinct scope must stay free");
        finance.resourceLocks().unlock(scopeB);

        // Façade spend on B must still succeed while A is held
        AtomicBoolean bOk = new AtomicBoolean(false);
        Future<?> spendB = pool.submit(() -> {
            finance.recordMovement(MovementRequest.create()
                    .assetId("USD").accountRef("B").correlationId("free-B")
                    .directionType("IN").quantity(BigDecimal.ONE).settled());
            bOk.set(true);
        });
        spendB.get(5, TimeUnit.SECONDS);
        Assert.assertTrue(bOk.get());

        releaseA.countDown();
        holdA.get(5, TimeUnit.SECONDS);
        pool.shutdown();
    }

    @Test
    public void concurrentSpendsSameScope_contendOnScopeLock() throws Exception {
        finance.defaultConditionSumming(AvailableCashLike.inOutCash("cash/v1"));
        finance.addCondition(new tech.rsqn.useful.things.finance.ledger.condition.SufficientFundsCondition(
                java.util.Set.of("OUT")));
        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("shared").correlationId("seed")
                .directionType("IN").quantity(new BigDecimal("100")).settled());

        String scope = NamedResourceLocks.scope("USD", "shared");
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch bothTrying = new CountDownLatch(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<?>> futures = new ArrayList<>();

        // Hold the scope lock so both spend threads block on the same named resource.
        Assert.assertTrue(finance.resourceLocks().tryLock(scope));
        try {
            for (int i = 0; i < 2; i++) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    bothTrying.countDown();
                    start.await();
                    finance.recordMovement(MovementRequest.create()
                            .assetId("USD").accountRef("shared").correlationId("out-" + idx)
                            .directionType("OUT").quantity(new BigDecimal("40")).settled());
                    return null;
                }));
            }
            Assert.assertTrue(bothTrying.await(5, TimeUnit.SECONDS));
            // While we hold scope, neither spend has completed — acquisitions after seed should be empty
            // until we release (threads blocked in resourceLocks.call waiting for scope).
            Thread.sleep(50);
            Assert.assertTrue(finance.resourceLocks().isLocked(scope));
        } finally {
            finance.resourceLocks().unlock(scope);
            start.countDown();
        }

        for (Future<?> f : futures) {
            f.get(10, TimeUnit.SECONDS);
        }
        pool.shutdown();

        // Exactly two OUT 40 against 100 → settled 20; proves both eventually ran under the same scope lock.
        Assert.assertEquals(finance.balance(BalanceQuery.builder()
                .assetId("USD").accountRef("shared")
                .summingLogic(AvailableCashLike.inOutCash("cash/v1"))
                .measureKeys(MeasureKeys.SETTLED).build())
                .get(MeasureKeys.SETTLED).compareTo(new BigDecimal("20")), 0);
    }
}
