package tech.rsqn.useful.things.ledger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Disk-backed ledger that assigns a sequence id, enqueues the record for persistence,
 * notifies subscribers on the caller thread (before the record is durably written),
 * then returns. Gson serialization and file I/O run on a dedicated writer thread.
 * <p>
 * The write queue is bounded; {@link #write} uses {@link BlockingQueue#put} so producers
 * block when the queue is full until the writer makes space.
 * <p>
 * Call {@link #init()} after constructing the ledger and starting the persistence driver
 * (same pattern as {@link WriteBehindMemoryLedger}).
 *
 * @param <T> The type of record stored.
 */
public class WriteBehindDiskLedger<T extends Record> extends DiskLedger<T> {
    private static final Logger LOG = Logger.getLogger(WriteBehindDiskLedger.class.getName());

    /** Default capacity of the bounded queue between caller and the writer thread. */
    public static final int DEFAULT_WRITE_QUEUE_CAPACITY = 100_000;

    private final int persistBatchSize = LedgerPersistBatch.resolveBatchSize();

    private interface QueueItem {
    }

    /**
     * User record waiting for the writer thread (static holder so the queue type is not tied to the outer type parameter).
     */
    private static final class DataItem implements QueueItem {
        private final Record record;

        private DataItem(Record record) {
            this.record = record;
        }
    }

    /** Ordered records waiting for one persistence-driver batch append. */
    private static final class BatchItem implements QueueItem {
        private final List<Record> records;

        private BatchItem(List<Record> records) {
            this.records = records;
        }
    }

    /** Barrier: writer flushes the driver then releases {@code done}. */
    private static final class FlushItem implements QueueItem {
        private final CountDownLatch done;

        private FlushItem(CountDownLatch done) {
            this.done = done;
        }
    }

    /** Tells the writer thread to finish and drain any stragglers. */
    private enum ShutdownItem implements QueueItem {
        INSTANCE
    }

    private int writeQueueCapacity = DEFAULT_WRITE_QUEUE_CAPACITY;
    private volatile BlockingQueue<QueueItem> queue;
    private volatile Thread writerThread;
    private volatile LedgerPersistException terminalFailure;
    /**
     * When false, {@link #flush()} still drains/waits but does not rethrow an already-known
     * {@link #terminalFailure}. Used by {@link #close()} so cleanup can finish after a
     * persistence failure that was already surfaced to the caller.
     */
    private volatile boolean rethrowTerminalFailureOnFlush = true;
    private final Object initLock = new Object();

    /**
     * Optional latch counted down once when the writer thread enters its loop.
     * Same-package tests use this with {@link #writerStartGate} to enqueue work before
     * the writer observes the queue.
     */
    CountDownLatch writerLoopStarted;

    /**
     * Optional gate: when non-null, the writer awaits it before the first {@code queue.take()}.
     * Production leaves this null.
     */
    CountDownLatch writerStartGate;

    public WriteBehindDiskLedger(RecordType recordType, PersistenceDriver<T> driver) {
        super(recordType, driver);
    }

    /**
     * Sets the maximum number of records waiting for disk persistence. Must be called before {@link #init()}.
     */
    public void setWriteQueueCapacity(int writeQueueCapacity) {
        if (writeQueueCapacity <= 0) {
            throw new IllegalArgumentException("writeQueueCapacity must be positive");
        }
        synchronized (initLock) {
            if (queue != null) {
                throw new IllegalStateException("setWriteQueueCapacity must be called before init()");
            }
            this.writeQueueCapacity = writeQueueCapacity;
        }
    }

    public int getWriteQueueCapacity() {
        return writeQueueCapacity;
    }

    /**
     * Starts the background writer thread. Idempotent.
     */
    public void init() {
        synchronized (initLock) {
            if (writerThread != null) {
                return;
            }
            queue = new LinkedBlockingQueue<>(writeQueueCapacity);
            writerThread = new Thread(this::writerLoop, "LedgerWriteBehindDisk-" + recordType.getValue());
            writerThread.setDaemon(true);
            writerThread.start();
        }
    }

    private void ensureInitialised() {
        if (queue == null) {
            throw new IllegalStateException("WriteBehindDiskLedger.init() must be called before use");
        }
        ensureAcceptingWrites();
    }

    private void ensureAcceptingWrites() {
        LedgerPersistException failure = terminalFailure;
        if (failure != null) {
            throw failure;
        }
        if (!keepRunning.shouldKeepRunning()) {
            throw new IllegalStateException("Write-behind disk ledger is no longer accepting writes");
        }
    }

    private void reportPersistFailure(IOException cause) {
        LedgerPersistException failure = new LedgerPersistException(
                "Write-behind disk persistence failed for ledger " + recordType.getValue(),
                cause);
        if (terminalFailure == null) {
            terminalFailure = failure;
        }
        keepRunning.stopRunning();
        LOG.log(Level.SEVERE, failure.getMessage(), cause);
    }

    private void rethrowTerminalFailure() {
        LedgerPersistException failure = terminalFailure;
        if (failure != null) {
            throw failure;
        }
    }

    @Override
    public long write(T record) {
        if (!keepRunning.shouldKeepRunning()) {
            rethrowTerminalFailure();
            return -1;
        }

        long sequenceId = assignSequenceId(record);

        ensureInitialised();
        try {
            queue.put(new DataItem((Record) record));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            sequenceCounter.decrementAndGet();
            releaseReservedSequenceId(sequenceId);
            return -1;
        }
        releaseReservedSequenceId(sequenceId);

        incrementCachedSizeAfterLogicalWrite();
        notifySubscribers(record);
        return sequenceId;
    }

    /**
     * Accepts and notifies an ordered batch immediately, while persisting the
     * batch asynchronously through the driver's batch API.
     *
     * @param records records to enqueue; must not be null or contain null
     * @return assigned sequence IDs in record order
     */
    @Override
    public List<Long> writeBatch(List<T> records) {
        if (records == null) {
            throw new IllegalArgumentException("records must not be null");
        }
        if (records.isEmpty()) {
            return List.of();
        }
        if (!keepRunning.shouldKeepRunning()) {
            rethrowTerminalFailure();
            throw new IllegalStateException("Write-behind disk ledger is no longer accepting writes");
        }

        List<Long> sequenceIds = new ArrayList<>(records.size());
        for (T record : records) {
            if (record == null) {
                throw new IllegalArgumentException("records must not contain null");
            }
            if (record.getSequenceId() == null) {
                sequenceIds.add(assignSequenceId(record));
            } else {
                long sequenceId = record.getSequenceId();
                requireReservedSequenceId(sequenceId);
                sequenceIds.add(sequenceId);
            }
        }

        ensureInitialised();
        try {
            queue.put(new BatchItem(new ArrayList<>(records)));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while enqueueing disk ledger batch", e);
        }
        releaseReservedSequenceIds(sequenceIds);

        for (T record : records) {
            incrementCachedSizeAfterLogicalWrite();
            notifySubscribers(record);
        }
        return sequenceIds;
    }

    private void writerLoop() {
        try {
            CountDownLatch started = writerLoopStarted;
            if (started != null) {
                started.countDown();
            }
            CountDownLatch gate = writerStartGate;
            if (gate != null && !gate.await(30, TimeUnit.SECONDS)) {
                LOG.log(Level.SEVERE, "Timed out waiting for writer start gate");
            }
            while (true) {
                QueueItem item = queue.take();
                if (handleQueueItem(item)) {
                    return;
                }
                if (terminalFailure != null) {
                    releaseBlockedFlushWaiters();
                    return;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            releaseBlockedFlushWaiters();
            // If take() was interrupted, a FlushItem may still be queued — drain so flush() cannot hang.
            drainQueueFullyOnWriter();
        }
    }

    private void releaseBlockedFlushWaiters() {
        BlockingQueue<QueueItem> q = queue;
        if (q == null) {
            return;
        }
        QueueItem pending;
        while ((pending = q.poll()) != null) {
            if (pending instanceof FlushItem flushItem) {
                flushItem.done.countDown();
            }
        }
    }

    /**
     * @return true if the writer thread should exit
     */
    private boolean handleQueueItem(QueueItem item) {
        if (item instanceof ShutdownItem) {
            drainTailAfterShutdown();
            return true;
        }
        dispatchDataOrFlush(item);
        return false;
    }

    private void dispatchDataOrFlush(QueueItem item) {
        if (item instanceof FlushItem) {
            FlushItem flushItem = (FlushItem) item;
            flushDriverQuietly();
            flushItem.done.countDown();
            return;
        }
        if (item instanceof DataItem) {
            persistCoalescedDataItems((DataItem) item);
            return;
        }
        if (item instanceof BatchItem) {
            BatchItem batchItem = (BatchItem) item;
            try {
                @SuppressWarnings("unchecked")
                List<T> toWrite = (List<T>) (List<?>) batchItem.records;
                driver.writeBatch(toWrite);
            } catch (IOException e) {
                reportPersistFailure(e);
            }
        }
    }

    /**
     * Combines consecutive single-record queue items into one driver batch append.
     * Flush, shutdown, and explicit {@link BatchItem} entries remain ordered barriers.
     */
    private void persistCoalescedDataItems(DataItem first) {
        List<T> batch = new ArrayList<>(persistBatchSize);
        batch.add(castRecord(first.record));
        QueueItem peek;
        while (batch.size() < persistBatchSize && (peek = queue.peek()) instanceof DataItem) {
            queue.poll();
            batch.add(castRecord(((DataItem) peek).record));
        }
        try {
            driver.writeBatch(batch);
        } catch (IOException e) {
            reportPersistFailure(e);
        }
    }

    @SuppressWarnings("unchecked")
    private T castRecord(Record record) {
        return (T) record;
    }

    private void drainTailAfterShutdown() {
        QueueItem p;
        while ((p = queue.poll()) != null) {
            if (p instanceof ShutdownItem) {
                continue;
            }
            dispatchDataOrFlush(p);
        }
    }

    private void drainQueueFullyOnWriter() {
        QueueItem p;
        while ((p = queue.poll()) != null) {
            if (p instanceof ShutdownItem) {
                drainTailAfterShutdown();
                return;
            }
            dispatchDataOrFlush(p);
        }
    }

    private void flushDriverQuietly() {
        try {
            driver.flush();
        } catch (IOException e) {
            reportPersistFailure(e);
        }
    }

    @Override
    public void flush() {
        if (queue == null) {
            super.flush();
            return;
        }
        // Already-failed ledger: fail fast on normal flush, or no-op during close cleanup.
        if (terminalFailure != null) {
            if (rethrowTerminalFailureOnFlush) {
                rethrowTerminalFailure();
            }
            return;
        }
        // Second close() or flush() after the writer has exited would block on put(Flush) forever.
        if (writerThread != null && !writerThread.isAlive()) {
            drainQueueFullyOnWriter();
            super.flush();
            if (rethrowTerminalFailureOnFlush) {
                rethrowTerminalFailure();
            }
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        try {
            queue.put(new FlushItem(latch));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        try {
            if (!latch.await(5, TimeUnit.MINUTES)) {
                LOG.log(Level.SEVERE, "Timed out waiting for write-behind flush to complete");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        if (rethrowTerminalFailureOnFlush) {
            rethrowTerminalFailure();
        }
        super.flush();
    }

    /**
     * Shuts down the writer and driver. If persistence already failed and that failure was
     * surfaced earlier, close still completes cleanup instead of rethrowing the same exception.
     */
    @Override
    public void close() throws Exception {
        rethrowTerminalFailureOnFlush = false;
        try {
            super.close();
        } finally {
            rethrowTerminalFailureOnFlush = true;
        }
    }

    @Override
    protected void beforeDriverClose() throws Exception {
        if (writerThread == null) {
            super.beforeDriverClose();
            return;
        }
        try {
            queue.put(ShutdownItem.INSTANCE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            writerThread.interrupt();
        }
        writerThread.join(TimeUnit.MINUTES.toMillis(1));
        if (writerThread.isAlive()) {
            LOG.log(Level.WARNING, "Write-behind disk ledger writer thread did not finish within timeout; interrupting");
            writerThread.interrupt();
            writerThread.join(TimeUnit.SECONDS.toMillis(10));
        }
        if (writerThread.isAlive()) {
            LOG.log(Level.SEVERE, "Write-behind disk ledger writer thread still alive after interrupt");
        }
        super.beforeDriverClose();
    }

    @Override
    public void read(long fromSequence, Predicate<T> filter, ReadCallback<T> callback) {
        if (queue != null) {
            flush();
        }
        super.read(fromSequence, filter, callback);
    }

    @Override
    public void readReverse(long fromSequence, Predicate<T> filter, ReadCallback<T> callback) {
        if (queue != null) {
            flush();
        }
        super.readReverse(fromSequence, filter, callback);
    }

    @Override
    public long size() {
        if (queue != null) {
            flush();
        }
        return super.size();
    }

    @Override
    public Map<String, Object> healthCheck() {
        Map<String, Object> status = super.healthCheck();
        BlockingQueue<QueueItem> q = queue;
        if (q != null) {
            status.put("writeQueueSize", q.size());
            status.put("writeQueueRemainingCapacity", q.remainingCapacity());
            status.put("writeQueueCapacity", writeQueueCapacity);
            status.put("persistBatchSize", persistBatchSize);
            if (terminalFailure != null) {
                status.put("terminalFailure", terminalFailure.getMessage());
            }
        }
        return status;
    }
}
