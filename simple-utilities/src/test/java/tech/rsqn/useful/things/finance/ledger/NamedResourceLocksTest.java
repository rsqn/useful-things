package tech.rsqn.useful.things.finance.ledger;

import org.testng.Assert;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.finance.ledger.api.NamedResourceLocks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class NamedResourceLocksTest {

    @Test
    public void namingHelpers_matchConventions() {
        Assert.assertEquals(NamedResourceLocks.scope("USD", "acct-1"), "scope:USD|acct-1");
        Assert.assertEquals(NamedResourceLocks.scope("USD", null), "scope:USD|");
        Assert.assertEquals(NamedResourceLocks.correlation("tx-9"), "corr:tx-9");
        Assert.assertEquals(NamedResourceLocks.idempotency("idem-1"), "idem:idem-1");
    }

    @Test
    public void orderNames_sortsLexicographically_corrThenIdemThenScope() {
        List<String> ordered = NamedResourceLocks.orderNames(Arrays.asList(
                NamedResourceLocks.scope("USD", "A"),
                NamedResourceLocks.idempotency("k1"),
                NamedResourceLocks.correlation("c1")));
        Assert.assertEquals(ordered, List.of(
                "corr:c1",
                "idem:k1",
                "scope:USD|A"));
    }

    @Test
    public void call_notifiesObserverWithSortedNames_beforeAcquire() {
        NamedResourceLocks locks = new NamedResourceLocks();
        List<List<String>> seen = new ArrayList<>();
        locks.setAcquisitionObserver(seen::add);

        locks.call(List.of(
                NamedResourceLocks.scope("EUR", "x"),
                NamedResourceLocks.correlation("z"),
                NamedResourceLocks.idempotency("y")), () -> {
            Assert.assertEquals(seen.size(), 1);
            Assert.assertEquals(seen.get(0), List.of("corr:z", "idem:y", "scope:EUR|x"));
            Assert.assertTrue(locks.isLocked("corr:z"));
            Assert.assertTrue(locks.isLocked("idem:y"));
            Assert.assertTrue(locks.isLocked("scope:EUR|x"));
            return null;
        });

        Assert.assertFalse(locks.isLocked("corr:z"));
    }

    @Test
    public void sameNameSerializes_distinctNamesDoNotBlock() throws Exception {
        NamedResourceLocks locks = new NamedResourceLocks();
        String a = NamedResourceLocks.scope("USD", "A");
        String b = NamedResourceLocks.scope("USD", "B");

        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);
        Future<?> holder = pool.submit(() -> {
            locks.call(List.of(a), () -> {
                held.countDown();
                try {
                    Assert.assertTrue(release.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException(e);
                }
                return null;
            });
        });
        Assert.assertTrue(held.await(5, TimeUnit.SECONDS));

        // Different thread: same scope blocked; distinct scope free (ReentrantLock is reentrant on same thread).
        AtomicBoolean otherScopeOk = new AtomicBoolean(false);
        Future<?> other = pool.submit(() -> {
            Assert.assertFalse(locks.tryLock(a), "same scope must serialize across threads");
            Assert.assertTrue(locks.tryLock(b), "distinct scope must not be blocked");
            otherScopeOk.set(true);
            locks.unlock(b);
        });
        other.get(5, TimeUnit.SECONDS);
        Assert.assertTrue(otherScopeOk.get());
        release.countDown();
        holder.get(5, TimeUnit.SECONDS);
        pool.shutdown();
    }
}
