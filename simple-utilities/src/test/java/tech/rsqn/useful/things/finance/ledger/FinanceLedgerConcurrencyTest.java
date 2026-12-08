package tech.rsqn.useful.things.finance.ledger;

import org.testng.Assert;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.finance.ledger.api.AppendResult;
import tech.rsqn.useful.things.finance.ledger.api.BalanceQuery;
import tech.rsqn.useful.things.finance.ledger.api.FinanceLedgerException;
import tech.rsqn.useful.things.finance.ledger.api.IdempotencyPolicy;
import tech.rsqn.useful.things.finance.ledger.api.MovementRequest;
import tech.rsqn.useful.things.finance.ledger.condition.SufficientFundsCondition;
import tech.rsqn.useful.things.finance.ledger.model.LifecycleState;
import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;
import tech.rsqn.useful.things.finance.ledger.sum.AvailableCashLike;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Analogous to {@link tech.rsqn.useful.things.ledger.LedgerConcurrencyTest}:
 * multi-threaded finance façade writers must remain correct.
 */
public class FinanceLedgerConcurrencyTest extends FinanceLedgerTestBase {

    @Test
    public void concurrentSettledMovementsProduceUniqueSequencesAndBalance() throws Exception {
        finance.flushAfterAppend(false);
        int threadCount = 10;
        int eventsPerThread = 10;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threadCount);
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        List<Future<List<Long>>> futures = new ArrayList<>();

        for (int t = 0; t < threadCount; t++) {
            final int threadId = t;
            futures.add(pool.submit(() -> {
                List<Long> seqs = new ArrayList<>();
                start.await();
                try {
                    for (int j = 0; j < eventsPerThread; j++) {
                        AppendResult r = finance.recordMovement(MovementRequest.create()
                                .assetId("USD")
                                .accountRef("acct")
                                .correlationId("c-" + threadId + "-" + j)
                                .directionType("IN")
                                .quantity(BigDecimal.ONE)
                                .settled());
                        seqs.add(r.getSequenceId());
                    }
                } finally {
                    done.countDown();
                }
                return seqs;
            }));
        }

        start.countDown();
        Assert.assertTrue(done.await(30, TimeUnit.SECONDS));
        Set<Long> allSeqs = new HashSet<>();
        for (Future<List<Long>> f : futures) {
            try {
                allSeqs.addAll(f.get());
            } catch (ExecutionException e) {
                Assert.fail("writer failed", e.getCause());
            }
        }
        pool.shutdown();
        finance.rawLedger().flush();

        Assert.assertEquals(allSeqs.size(), threadCount * eventsPerThread);

        var view = finance.balance(BalanceQuery.builder()
                .assetId("USD")
                .accountRef("acct")
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.SETTLED, MeasureKeys.TOTAL)
                .build());
        Assert.assertEquals(view.get(MeasureKeys.SETTLED).compareTo(new BigDecimal(threadCount * eventsPerThread)), 0);
    }

    @Test
    public void concurrentPendingThenSettle() throws Exception {
        finance.flushAfterAppend(false);
        int n = 40;
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> opens = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            final int idx = i;
            opens.add(pool.submit(() -> {
                start.await();
                finance.recordMovement(MovementRequest.create()
                        .assetId("USD")
                        .correlationId("pend-" + idx)
                        .directionType("IN")
                        .quantity(new BigDecimal("2"))
                        .pending());
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : opens) {
            f.get(30, TimeUnit.SECONDS);
        }

        CountDownLatch settleStart = new CountDownLatch(1);
        List<Future<?>> settles = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            final int idx = i;
            settles.add(pool.submit(() -> {
                settleStart.await();
                finance.settle("pend-" + idx);
                return null;
            }));
        }
        settleStart.countDown();
        for (Future<?> f : settles) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        for (int i = 0; i < n; i++) {
            Assert.assertEquals(finance.lifecycleOf("pend-" + i), LifecycleState.SETTLED);
        }
        var view = finance.balance(BalanceQuery.builder()
                .assetId("USD")
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.SETTLED, MeasureKeys.PENDING)
                .build());
        Assert.assertEquals(view.get(MeasureKeys.SETTLED).compareTo(new BigDecimal(n * 2L)), 0);
        Assert.assertEquals(view.get(MeasureKeys.PENDING).compareTo(BigDecimal.ZERO), 0);
    }

    @Test
    public void concurrentDuplicateIdempotencyKey_oneWins() throws Exception {
        finance.flushAfterAppend(false);
        int threads = 16;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger duplicates = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    finance.recordMovement(MovementRequest.create()
                            .assetId("USD")
                            .correlationId("idem-c-" + idx)
                            .directionType("IN")
                            .quantity(new BigDecimal("5"))
                            .idempotencyKey("shared-idem")
                            .settled());
                    successes.incrementAndGet();
                } catch (FinanceLedgerException ex) {
                    if (ex.getExistingSequenceId() != null) {
                        duplicates.incrementAndGet();
                    } else {
                        throw ex;
                    }
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        Assert.assertEquals(successes.get(), 1);
        Assert.assertEquals(duplicates.get(), threads - 1);
        Assert.assertEquals(finance.balance(BalanceQuery.builder()
                .assetId("USD")
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.SETTLED)
                .build()).get(MeasureKeys.SETTLED).compareTo(new BigDecimal("5")), 0);
    }

    @Test
    public void concurrentSettleSameCorrelation_oneWins() throws Exception {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("race-settle")
                .directionType("IN")
                .quantity(new BigDecimal("10"))
                .pending());

        int threads = 12;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    finance.settle("race-settle");
                    ok.incrementAndGet();
                } catch (FinanceLedgerException ex) {
                    rejected.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        Assert.assertEquals(ok.get(), 1);
        Assert.assertEquals(rejected.get(), threads - 1);
        Assert.assertEquals(finance.lifecycleOf("race-settle"), LifecycleState.SETTLED);
    }

    @Test
    public void concurrentSufficientFunds_noDoubleSpend() throws Exception {
        finance.flushAfterAppend(false);
        finance.defaultConditionSumming(AvailableCashLike.inOutCash("cash/v1"));
        finance.addCondition(new SufficientFundsCondition(Set.of("OUT")));
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("seed")
                .directionType("IN")
                .quantity(new BigDecimal("100"))
                .settled());

        int threads = 20;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger accepted = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    finance.recordMovement(MovementRequest.create()
                            .assetId("USD")
                            .correlationId("spend-" + idx)
                            .directionType("OUT")
                            .quantity(new BigDecimal("40"))
                            .settled());
                    accepted.incrementAndGet();
                } catch (FinanceLedgerException ex) {
                    rejected.incrementAndGet();
                }
                return null;
            }));
        }
        start.countDown();
        for (Future<?> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdown();

        // 100 available → at most two OUT 40 (80); third+ must fail
        Assert.assertEquals(accepted.get(), 2);
        Assert.assertEquals(rejected.get(), threads - 2);
        Assert.assertEquals(finance.balance(BalanceQuery.builder()
                .assetId("USD")
                .summingLogic(AvailableCashLike.inOutCash("cash/v1"))
                .measureKeys(MeasureKeys.SETTLED, MeasureKeys.AVAILABLE)
                .build()).get(MeasureKeys.SETTLED).compareTo(new BigDecimal("20")), 0);
    }

    @Test
    public void concurrentReturnExistingIdempotency() throws Exception {
        finance.idempotencyPolicy(IdempotencyPolicy.RETURN_EXISTING);
        finance.flushAfterAppend(false);
        int threads = 10;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<AppendResult>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            futures.add(pool.submit(() -> {
                start.await();
                return finance.recordMovement(MovementRequest.create()
                        .assetId("USD")
                        .correlationId("ret-" + idx)
                        .directionType("IN")
                        .quantity(new BigDecimal("7"))
                        .idempotencyKey("ret-key")
                        .settled());
            }));
        }
        start.countDown();
        Set<Long> seqs = new HashSet<>();
        int dupFlags = 0;
        for (Future<AppendResult> f : futures) {
            AppendResult r = f.get(30, TimeUnit.SECONDS);
            seqs.add(r.getSequenceId());
            if (r.isDuplicate()) {
                dupFlags++;
            }
        }
        pool.shutdown();
        Assert.assertEquals(seqs.size(), 1);
        Assert.assertEquals(dupFlags, threads - 1);
    }

    @Test
    public void concurrentWritesOnDistinctAccounts_bothSucceed() throws Exception {
        // Fine-grained scope locks: distinct account×asset scopes must not block each other incorrectly.
        finance.flushAfterAppend(false);
        finance.defaultConditionSumming(AvailableCashLike.inOutCash("cash/v1"));
        finance.addCondition(new SufficientFundsCondition(Set.of("OUT")));

        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("A").correlationId("seed-A")
                .directionType("IN").quantity(new BigDecimal("100")).settled());
        finance.recordMovement(MovementRequest.create()
                .assetId("USD").accountRef("B").correlationId("seed-B")
                .directionType("IN").quantity(new BigDecimal("100")).settled());

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Future<AppendResult> a = pool.submit(() -> {
            start.await();
            return finance.recordMovement(MovementRequest.create()
                    .assetId("USD").accountRef("A").correlationId("spend-A")
                    .directionType("OUT").quantity(new BigDecimal("60")).settled());
        });
        Future<AppendResult> b = pool.submit(() -> {
            start.await();
            return finance.recordMovement(MovementRequest.create()
                    .assetId("USD").accountRef("B").correlationId("spend-B")
                    .directionType("OUT").quantity(new BigDecimal("60")).settled());
        });
        start.countDown();
        Assert.assertTrue(a.get(30, TimeUnit.SECONDS).getSequenceId() > 0);
        Assert.assertTrue(b.get(30, TimeUnit.SECONDS).getSequenceId() > 0);
        pool.shutdown();

        Assert.assertEquals(finance.balance(BalanceQuery.builder()
                .assetId("USD").accountRef("A")
                .summingLogic(AvailableCashLike.inOutCash("cash/v1"))
                .measureKeys(MeasureKeys.SETTLED).build())
                .get(MeasureKeys.SETTLED).compareTo(new BigDecimal("40")), 0);
        Assert.assertEquals(finance.balance(BalanceQuery.builder()
                .assetId("USD").accountRef("B")
                .summingLogic(AvailableCashLike.inOutCash("cash/v1"))
                .measureKeys(MeasureKeys.SETTLED).build())
                .get(MeasureKeys.SETTLED).compareTo(new BigDecimal("40")), 0);
    }
}
