package tech.rsqn.useful.things.finance.ledger.api;

import tech.rsqn.useful.things.finance.ledger.FinanceRecordTypes;
import tech.rsqn.useful.things.finance.ledger.condition.AppendCondition;
import tech.rsqn.useful.things.finance.ledger.filter.FinanceFilters;
import tech.rsqn.useful.things.finance.ledger.index.LifecycleProjection;
import tech.rsqn.useful.things.finance.ledger.model.BalanceSnapshotRecord;
import tech.rsqn.useful.things.finance.ledger.model.BalanceView;
import tech.rsqn.useful.things.finance.ledger.model.CompensationRecord;
import tech.rsqn.useful.things.finance.ledger.model.FinanceLedgerRecord;
import tech.rsqn.useful.things.finance.ledger.model.LifecycleState;
import tech.rsqn.useful.things.finance.ledger.model.MovementRecord;
import tech.rsqn.useful.things.finance.ledger.model.StateTransitionRecord;
import tech.rsqn.useful.things.finance.ledger.model.TagAttachmentRecord;
import tech.rsqn.useful.things.finance.ledger.snapshot.ScopeFingerprint;
import tech.rsqn.useful.things.finance.ledger.snapshot.SnapshotRequest;
import tech.rsqn.useful.things.finance.ledger.sum.FinanceFact;
import tech.rsqn.useful.things.finance.ledger.sum.SummingContext;
import tech.rsqn.useful.things.finance.ledger.sum.SummingLogic;
import tech.rsqn.useful.things.ledger.DiskPersistenceDriver;
import tech.rsqn.useful.things.ledger.Ledger;
import tech.rsqn.useful.things.ledger.LedgerRegistry;
import tech.rsqn.useful.things.ledger.MemoryLedger;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Finance façade over an append-only {@link Ledger}. Owns invariants for movements,
 * settle/cancel/compensate, fees, tags, idempotency, balance derivation, and snapshots.
 * <p>
 * <strong>Concurrency:</strong> Concurrent callers are supported (same expectation as the core
 * ledger write API). Operations take fine-grained {@link NamedResourceLocks} keyed by
 * {@code scope:asset|account}, {@code corr:correlationId}, and {@code idem:key} (acquired in
 * sorted name order) so check+append, settle races, idempotency, and sufficient-funds stay
 * correct without a single global domain lock.
 */
public class FinanceLedger implements AutoCloseable {

    private final Ledger<FinanceLedgerRecord> ledger;
    private final LifecycleProjection projection = new LifecycleProjection();
    private final NamedResourceLocks resourceLocks = new NamedResourceLocks();
    private volatile IdempotencyPolicy idempotencyPolicy = IdempotencyPolicy.REJECT_DUPLICATE;
    private final CopyOnWriteArrayList<AppendCondition> conditions = new CopyOnWriteArrayList<>();
    private volatile SummingLogic defaultConditionSumming;
    private volatile boolean flushAfterAppend = true;

    public FinanceLedger(Ledger<FinanceLedgerRecord> ledger) {
        this.ledger = Objects.requireNonNull(ledger, "ledger");
        rebuildProjection();
    }

    /**
     * Creates a disk-backed memory ledger for the finance book stream and wraps it.
     */
    public static FinanceLedger open(Path ledgerDir, LedgerRegistry registry) {
        Objects.requireNonNull(ledgerDir, "ledgerDir");
        Objects.requireNonNull(registry, "registry");
        FinanceRecordTypes.registerAll(registry);
        Path file = ledgerDir.resolve(FinanceRecordTypes.BOOK.getValue() + ".jsonl");
        DiskPersistenceDriver<FinanceLedgerRecord> driver = new DiskPersistenceDriver<>(file, registry);
        driver.setAutoFlush(true);
        driver.init();
        try {
            driver.start();
        } catch (IOException e) {
            throw new FinanceLedgerException("Failed to start finance ledger driver: " + e.getMessage());
        }
        MemoryLedger<FinanceLedgerRecord> memoryLedger =
                new MemoryLedger<>(FinanceRecordTypes.BOOK, driver, null);
        memoryLedger.setPreferredMaxSize(1_000_000);
        memoryLedger.setAlarmSize(5_000_000);
        memoryLedger.init();
        return new FinanceLedger(memoryLedger);
    }

    public FinanceLedger idempotencyPolicy(IdempotencyPolicy policy) {
        this.idempotencyPolicy = Objects.requireNonNull(policy);
        return this;
    }

    public FinanceLedger flushAfterAppend(boolean flushAfterAppend) {
        this.flushAfterAppend = flushAfterAppend;
        return this;
    }

    public FinanceLedger addCondition(AppendCondition condition) {
        this.conditions.add(Objects.requireNonNull(condition));
        return this;
    }

    /**
     * Summing logic used when evaluating {@link AppendCondition} derived balances.
     */
    public FinanceLedger defaultConditionSumming(SummingLogic summingLogic) {
        this.defaultConditionSumming = summingLogic;
        return this;
    }

    public Ledger<FinanceLedgerRecord> rawLedger() {
        return ledger;
    }

    /**
     * Named per-resource locks used by this façade. Exposed for tests and diagnostics.
     */
    public NamedResourceLocks resourceLocks() {
        return resourceLocks;
    }

    public LifecycleState lifecycleOf(String correlationId) {
        return projection.lifecycleOf(correlationId);
    }

    public long headSequenceId() {
        return projection.getHeadSequenceId();
    }

    public AppendResult recordMovement(MovementRequest request) {
        request.validate();
        String correlationId = request.resolveCorrelationId();
        MovementRecord record = new MovementRecord();
        record.setAssetId(request.getAssetId());
        record.setAccountRef(request.getAccountRef());
        record.setCorrelationId(correlationId);
        record.setDirectionType(request.getDirectionType());
        record.setQuantity(request.getQuantity());
        record.setQuantityScale(request.getQuantityScale());
        record.setLifecycle(request.getInitialLifecycle());
        record.setIdempotencyKey(request.getIdempotencyKey());
        record.setFeeOfCorrelationId(request.getFeeOfCorrelationId());
        record.setTags(request.getTags());
        record.setMeta(request.getMeta());

        AppendRequest appendRequest = new AppendRequest(
                request.getFeeOfCorrelationId() != null ? AppendRequest.Kind.FEE : AppendRequest.Kind.MOVEMENT,
                request.getAssetId(),
                request.getAccountRef(),
                correlationId,
                request.getDirectionType(),
                request.getQuantity(),
                request.getInitialLifecycle(),
                request.getIdempotencyKey(),
                request.getTags(),
                record);

        return resourceLocks.call(
                lockNames(request.getAssetId(), request.getAccountRef(), correlationId, request.getIdempotencyKey()),
                () -> appendLocked(appendRequest, record, request.getAssetId(), request.getAccountRef()));
    }

    public AppendResult settle(String correlationId) {
        return settle(correlationId, null, null);
    }

    public AppendResult settle(String correlationId, String idempotencyKey, Map<String, String> tags) {
        Objects.requireNonNull(correlationId, "correlationId");
        MovementRecord peek = requireOpening(correlationId);
        return resourceLocks.call(
                lockNames(peek.getAssetId(), peek.getAccountRef(), correlationId, idempotencyKey),
                () -> {
                    MovementRecord opening = requireOpening(correlationId);
                    LifecycleState current = projection.lifecycleOf(correlationId);
                    if (current != LifecycleState.PENDING) {
                        throw new FinanceLedgerException(
                                "settle requires PENDING lifecycle, was " + current + " for " + correlationId);
                    }
                    StateTransitionRecord record = new StateTransitionRecord();
                    record.setCorrelationId(correlationId);
                    record.setToState(LifecycleState.SETTLED);
                    record.setAssetId(opening.getAssetId());
                    record.setAccountRef(opening.getAccountRef());
                    record.setIdempotencyKey(idempotencyKey);
                    if (tags != null) {
                        record.setTags(tags);
                    }
                    AppendRequest appendRequest = new AppendRequest(
                            AppendRequest.Kind.SETTLE,
                            opening.getAssetId(),
                            opening.getAccountRef(),
                            correlationId,
                            opening.getDirectionType(),
                            opening.getQuantity(),
                            LifecycleState.SETTLED,
                            idempotencyKey,
                            tags,
                            record);
                    return appendLocked(appendRequest, record, opening.getAssetId(), opening.getAccountRef());
                });
    }

    public AppendResult cancel(String correlationId) {
        return cancel(correlationId, null, null);
    }

    public AppendResult cancel(String correlationId, String idempotencyKey, Map<String, String> tags) {
        Objects.requireNonNull(correlationId, "correlationId");
        MovementRecord peek = requireOpening(correlationId);
        return resourceLocks.call(
                lockNames(peek.getAssetId(), peek.getAccountRef(), correlationId, idempotencyKey),
                () -> {
                    MovementRecord opening = requireOpening(correlationId);
                    LifecycleState current = projection.lifecycleOf(correlationId);
                    if (current != LifecycleState.PENDING) {
                        throw new FinanceLedgerException(
                                "cancel requires PENDING lifecycle, was " + current + " for " + correlationId);
                    }
                    StateTransitionRecord record = new StateTransitionRecord();
                    record.setCorrelationId(correlationId);
                    record.setToState(LifecycleState.CANCELLED);
                    record.setAssetId(opening.getAssetId());
                    record.setAccountRef(opening.getAccountRef());
                    record.setIdempotencyKey(idempotencyKey);
                    if (tags != null) {
                        record.setTags(tags);
                    }
                    AppendRequest appendRequest = new AppendRequest(
                            AppendRequest.Kind.CANCEL,
                            opening.getAssetId(),
                            opening.getAccountRef(),
                            correlationId,
                            opening.getDirectionType(),
                            opening.getQuantity(),
                            LifecycleState.CANCELLED,
                            idempotencyKey,
                            tags,
                            record);
                    return appendLocked(appendRequest, record, opening.getAssetId(), opening.getAccountRef());
                });
    }

    public AppendResult compensate(String correlationId,
                                   String directionType,
                                   BigDecimal quantity) {
        return compensate(correlationId, directionType, quantity, null, null, null);
    }

    public AppendResult compensate(String correlationId,
                                   String directionType,
                                   BigDecimal quantity,
                                   String reason,
                                   String idempotencyKey,
                                   Map<String, String> tags) {
        Objects.requireNonNull(correlationId, "correlationId");
        Objects.requireNonNull(directionType, "directionType");
        Objects.requireNonNull(quantity, "quantity");
        if (quantity.signum() < 0) {
            throw new FinanceLedgerException("compensation quantity must be non-negative magnitude");
        }
        MovementRecord peek = requireOpening(correlationId);
        return resourceLocks.call(
                lockNames(peek.getAssetId(), peek.getAccountRef(), correlationId, idempotencyKey),
                () -> {
                    MovementRecord opening = requireOpening(correlationId);
                    LifecycleState current = projection.lifecycleOf(correlationId);
                    if (current != LifecycleState.SETTLED) {
                        throw new FinanceLedgerException(
                                "compensate requires SETTLED lifecycle, was " + current + " for " + correlationId);
                    }
                    CompensationRecord record = new CompensationRecord();
                    record.setCorrelationId(correlationId);
                    record.setAssetId(opening.getAssetId());
                    record.setAccountRef(opening.getAccountRef());
                    record.setDirectionType(directionType);
                    record.setQuantity(quantity);
                    record.setReason(reason);
                    record.setIdempotencyKey(idempotencyKey);
                    if (tags != null) {
                        record.setTags(tags);
                    }
                    AppendRequest appendRequest = new AppendRequest(
                            AppendRequest.Kind.COMPENSATE,
                            opening.getAssetId(),
                            opening.getAccountRef(),
                            correlationId,
                            directionType,
                            quantity,
                            LifecycleState.SETTLED,
                            idempotencyKey,
                            tags,
                            record);
                    return appendLocked(appendRequest, record, opening.getAssetId(), opening.getAccountRef());
                });
    }

    public AppendResult attachTags(String correlationId, Long targetSequenceId, Map<String, String> tags) {
        Objects.requireNonNull(tags, "tags");
        if (tags.isEmpty()) {
            throw new FinanceLedgerException("tags must not be empty");
        }
        String assetId = null;
        String accountRef = null;
        String resolvedCorrelation = correlationId;
        if (resolvedCorrelation != null) {
            MovementRecord opening = projection.openingOf(resolvedCorrelation);
            if (opening != null) {
                assetId = opening.getAssetId();
                accountRef = opening.getAccountRef();
            }
        }
        if (targetSequenceId != null) {
            FinanceLedgerRecord existing = projection.getBySequence(targetSequenceId);
            if (existing != null) {
                assetId = existing.getAssetId();
                accountRef = existing.getAccountRef();
                if (resolvedCorrelation == null) {
                    resolvedCorrelation = existing.getCorrelationId();
                }
            }
        }
        final String finalAsset = assetId;
        final String finalAccount = accountRef;
        final String finalCorr = resolvedCorrelation;
        return resourceLocks.call(
                lockNames(finalAsset, finalAccount, finalCorr, null),
                () -> {
                    TagAttachmentRecord record = new TagAttachmentRecord();
                    record.setCorrelationId(finalCorr);
                    record.setTargetSequenceId(targetSequenceId);
                    record.setAssetId(finalAsset);
                    record.setAccountRef(finalAccount);
                    record.setTags(tags);
                    AppendRequest appendRequest = new AppendRequest(
                            AppendRequest.Kind.TAG,
                            finalAsset,
                            finalAccount,
                            finalCorr,
                            null,
                            null,
                            null,
                            null,
                            tags,
                            record);
                    return appendLocked(appendRequest, record, finalAsset, finalAccount);
                });
    }

    public AppendResult requestSnapshot(SnapshotRequest request) {
        Objects.requireNonNull(request, "request");
        return resourceLocks.call(
                List.of(NamedResourceLocks.scope(request.getAssetId(), request.getAccountRef())),
                () -> {
                    long head = projection.getHeadSequenceId();
                    long asOf = request.getAsOfSequenceId() == null ? head : request.getAsOfSequenceId();
                    if (asOf > head) {
                        throw new FinanceLedgerException("asOfSequenceId " + asOf + " is beyond head " + head);
                    }
                    BalanceQuery query = BalanceQuery.builder()
                            .assetId(request.getAssetId())
                            .accountRef(request.getAccountRef())
                            .scopeId(request.getScopeId())
                            .summingLogic(request.getSummingLogic())
                            .measureKeys(request.getMeasureKeys().toArray(new String[0]))
                            .useSnapshots(false)
                            .asOfSequenceId(asOf)
                            .extraFilter(request.getExtraFilter())
                            .build();
                    BalanceView view = deriveBalanceLocked(query);

                    BalanceSnapshotRecord record = new BalanceSnapshotRecord();
                    record.setAssetId(request.getAssetId());
                    record.setAccountRef(request.getAccountRef());
                    record.setScopeId(request.getScopeId());
                    record.setSummingLogicId(request.getSummingLogic().id());
                    record.setAsOfSequenceId(asOf);
                    record.setMeasures(view.getMeasures());
                    record.setCorrelationId("snapshot:" + request.getScopeId() + ":" + asOf);

                    // Snapshots skip condition hooks (they do not change positions).
                    long seq = ledger.write(record);
                    if (seq < 0) {
                        throw new FinanceLedgerException("ledger write rejected (stopped)");
                    }
                    projection.apply(record);
                    if (flushAfterAppend) {
                        ledger.flush();
                    }
                    return new AppendResult(seq, record.getCorrelationId(), false, record);
                });
    }

    public BalanceView balance(BalanceQuery query) {
        Objects.requireNonNull(query, "query");
        return resourceLocks.call(
                List.of(NamedResourceLocks.scope(query.getAssetId(), query.getAccountRef())),
                () -> deriveBalanceLocked(query));
    }

    /** Lock names for a finance mutation: scope always; correlation/idem when present. */
    private static List<String> lockNames(String assetId,
                                          String accountRef,
                                          String correlationId,
                                          String idempotencyKey) {
        List<String> names = new ArrayList<>(3);
        names.add(NamedResourceLocks.scope(assetId, accountRef));
        if (correlationId != null && !correlationId.isBlank()) {
            names.add(NamedResourceLocks.correlation(correlationId));
        }
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            names.add(NamedResourceLocks.idempotency(idempotencyKey));
        }
        return names;
    }

    private AppendResult appendLocked(AppendRequest appendRequest,
                                      FinanceLedgerRecord record,
                                      String assetId,
                                      String accountRef) {
        if (record.getCorrelationId() != null
                && record instanceof MovementRecord
                && projection.hasCorrelation(record.getCorrelationId())) {
            throw new FinanceLedgerException("correlationId already exists: " + record.getCorrelationId());
        }

        String idem = record.getIdempotencyKey();
        if (idem != null && !idem.isBlank()) {
            Long existing = projection.idempotencyLookup(idem);
            if (existing != null) {
                if (idempotencyPolicy == IdempotencyPolicy.RETURN_EXISTING) {
                    FinanceLedgerRecord prior = projection.getBySequence(existing);
                    return new AppendResult(existing,
                            prior != null ? prior.getCorrelationId() : record.getCorrelationId(),
                            true,
                            prior);
                }
                throw new FinanceLedgerException("duplicate idempotencyKey: " + idem, existing);
            }
        }

        runConditions(appendRequest, assetId, accountRef);

        long seq = ledger.write(record);
        if (seq < 0) {
            throw new FinanceLedgerException("ledger write rejected (stopped)");
        }
        projection.apply(record);
        if (idem != null && !idem.isBlank()) {
            projection.rememberIdempotency(idem, seq);
        }
        if (flushAfterAppend) {
            ledger.flush();
        }
        return new AppendResult(seq, record.getCorrelationId(), false, record);
    }

    private void runConditions(AppendRequest appendRequest, String assetId, String accountRef) {
        if (conditions.isEmpty()) {
            return;
        }
        BalanceView derived = null;
        if (defaultConditionSumming != null && assetId != null) {
            BalanceQuery q = BalanceQuery.builder()
                    .assetId(assetId)
                    .accountRef(accountRef)
                    .summingLogic(defaultConditionSumming)
                    .useSnapshots(false)
                    .build();
            derived = deriveBalanceLocked(q);
        } else {
            derived = new BalanceView(assetId,
                    ScopeFingerprint.of(assetId, accountRef, "none"),
                    "none",
                    projection.getHeadSequenceId(),
                    Map.of(),
                    false);
        }
        for (AppendCondition condition : conditions) {
            Optional<String> err = condition.validate(appendRequest, derived);
            if (err != null && err.isPresent()) {
                throw new FinanceLedgerException(err.get());
            }
        }
    }

    private MovementRecord requireOpening(String correlationId) {
        MovementRecord opening = projection.openingOf(correlationId);
        if (opening == null) {
            throw new FinanceLedgerException("unknown correlationId: " + correlationId);
        }
        return opening;
    }

    private void rebuildProjection() {
        ledger.read(-1, null, record -> {
            if (record instanceof FinanceLedgerRecord financeRecord) {
                projection.apply(financeRecord);
            }
            return true;
        });
    }

    private BalanceView deriveBalanceLocked(BalanceQuery query) {
        long head = projection.getHeadSequenceId();
        long asOf = query.getAsOfSequenceId() == null ? head : query.getAsOfSequenceId();
        if (asOf > head) {
            throw new FinanceLedgerException("asOfSequenceId beyond head");
        }

        Map<String, BigDecimal> measures = zeroMeasures(query.getMeasureKeys());
        long seedAfter = -1L;
        boolean accelerated = false;

        if (query.isUseSnapshots()) {
            BalanceSnapshotRecord snap = findLatestSnapshot(
                    query.getAssetId(), query.getScopeId(), query.getSummingLogic().id(), asOf);
            if (snap != null) {
                for (String key : query.getMeasureKeys()) {
                    BigDecimal v = snap.getMeasures().get(key);
                    measures.put(key, v == null ? BigDecimal.ZERO : v);
                }
                seedAfter = snap.getAsOfSequenceId();
                accelerated = true;
            }
        }

        final long startAfter = seedAfter;
        final boolean fromSnapshot = accelerated;

        Predicate<FinanceLedgerRecord> scopeFilter = buildScopeFilter(query);
        SummingContext ctx = new SummingContext(query.getAssetId(), query.getScopeId(), Map.of());

        // Lifecycle must reflect the full history up to asOf (not only post-snapshot deltas),
        // otherwise pending→settled transitions before the snapshot would be invisible when
        // classifying post-snapshot quantity rows.
        Map<String, LifecycleState> lifecycleAtAsOf = buildLifecycleUpTo(asOf, scopeFilter);

        // Lifecycle as of the snapshot seed point (used to reclassify openings when
        // a post-snapshot settle/cancel changes inclusion without rewriting the opening row).
        Map<String, LifecycleState> lifecycleAtSeed = startAfter < 0
                ? Map.of()
                : buildLifecycleUpTo(startAfter, scopeFilter);
        Set<String> reclassified = new HashSet<>();

        ledger.read(-1, scopeFilter, record -> {
            if (record.getSequenceId() == null) {
                return true;
            }
            if (record.getSequenceId() > asOf) {
                return false;
            }
            if (record.getSequenceId() <= startAfter) {
                return true;
            }
            if (record instanceof StateTransitionRecord state && startAfter >= 0) {
                if (reclassified.add(state.getCorrelationId())) {
                    reclassifyAfterStateChange(state, lifecycleAtSeed, lifecycleAtAsOf,
                            query.getSummingLogic(), ctx, measures);
                }
                return true;
            }
            if (record instanceof MovementRecord || record instanceof CompensationRecord) {
                accumulate(record, lifecycleAtAsOf, query.getSummingLogic(), ctx, measures);
            }
            return true;
        });

        return new BalanceView(
                query.getAssetId(),
                query.getScopeId(),
                query.getSummingLogic().id(),
                asOf,
                measures,
                fromSnapshot);
    }

    private Map<String, LifecycleState> buildLifecycleUpTo(long asOf, Predicate<FinanceLedgerRecord> scopeFilter) {
        Map<String, LifecycleState> map = new LinkedHashMap<>();
        ledger.read(-1, scopeFilter, record -> {
            if (record.getSequenceId() == null) {
                return true;
            }
            if (record.getSequenceId() > asOf) {
                return false;
            }
            if (record instanceof MovementRecord movement) {
                map.put(movement.getCorrelationId(), movement.getLifecycle());
            } else if (record instanceof StateTransitionRecord state) {
                map.put(state.getCorrelationId(), state.getToState());
            }
            return true;
        });
        return map;
    }

    private void accumulate(FinanceLedgerRecord row,
                            Map<String, LifecycleState> lifecycleAtAsOf,
                            SummingLogic summingLogic,
                            SummingContext ctx,
                            Map<String, BigDecimal> measures) {
        FinanceFact fact;
        if (row instanceof MovementRecord movement) {
            LifecycleState life = lifecycleAtAsOf.getOrDefault(
                    movement.getCorrelationId(), movement.getLifecycle());
            fact = FinanceFact.fromMovement(movement, life);
        } else if (row instanceof CompensationRecord compensation) {
            LifecycleState life = lifecycleAtAsOf.getOrDefault(
                    compensation.getCorrelationId(), LifecycleState.SETTLED);
            fact = FinanceFact.fromCompensation(compensation, life);
        } else {
            return;
        }
        addContributions(fact, summingLogic, ctx, measures);
    }

    /**
     * When an opening was already counted in a snapshot under a prior lifecycle, a later
     * settle/cancel must move its contribution (subtract old, add new) so accelerated
     * balances match a full sum.
     */
    private void reclassifyAfterStateChange(StateTransitionRecord state,
                                            Map<String, LifecycleState> lifecycleAtSeed,
                                            Map<String, LifecycleState> lifecycleAtAsOf,
                                            SummingLogic summingLogic,
                                            SummingContext ctx,
                                            Map<String, BigDecimal> measures) {
        MovementRecord opening = projection.openingOf(state.getCorrelationId());
        if (opening == null) {
            return;
        }
        LifecycleState oldLife = lifecycleAtSeed.getOrDefault(
                state.getCorrelationId(), opening.getLifecycle());
        LifecycleState newLife = lifecycleAtAsOf.getOrDefault(
                state.getCorrelationId(), state.getToState());
        if (oldLife == newLife) {
            return;
        }
        FinanceFact oldFact = FinanceFact.fromMovement(opening, oldLife);
        FinanceFact newFact = FinanceFact.fromMovement(opening, newLife);
        for (String key : measures.keySet()) {
            BigDecimal oldC = nullToZero(summingLogic.contribute(key, oldFact, ctx));
            BigDecimal newC = nullToZero(summingLogic.contribute(key, newFact, ctx));
            measures.put(key, measures.get(key).subtract(oldC).add(newC));
        }
    }

    private void addContributions(FinanceFact fact,
                                  SummingLogic summingLogic,
                                  SummingContext ctx,
                                  Map<String, BigDecimal> measures) {
        for (String key : measures.keySet()) {
            BigDecimal contrib = nullToZero(summingLogic.contribute(key, fact, ctx));
            measures.put(key, measures.get(key).add(contrib));
        }
    }

    private static BigDecimal nullToZero(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private BalanceSnapshotRecord findLatestSnapshot(String assetId,
                                                     String scopeId,
                                                     String summingLogicId,
                                                     long asOf) {
        BalanceSnapshotRecord[] found = new BalanceSnapshotRecord[1];
        Predicate<FinanceLedgerRecord> filter = FinanceFilters.isSnapshotFor(assetId, scopeId, summingLogicId);
        ledger.readReverse(-1, filter, record -> {
            if (record instanceof BalanceSnapshotRecord snap
                    && snap.getAsOfSequenceId() <= asOf) {
                found[0] = snap;
                return false;
            }
            return true;
        });
        return found[0];
    }

    private Predicate<FinanceLedgerRecord> buildScopeFilter(BalanceQuery query) {
        Predicate<FinanceLedgerRecord> filter = FinanceFilters.assetEquals(query.getAssetId());
        if (query.getAccountRef() != null) {
            filter = filter.and(FinanceFilters.accountRefEquals(query.getAccountRef()));
        }
        // Include state/compensation/tag/snapshot rows that share asset (and account when set).
        // State rows always carry assetId from opening.
        if (query.getExtraFilter() != null) {
            filter = filter.and(query.getExtraFilter());
        }
        return filter;
    }

    private static Map<String, BigDecimal> zeroMeasures(Iterable<String> keys) {
        Map<String, BigDecimal> map = new LinkedHashMap<>();
        for (String key : keys) {
            map.put(key, BigDecimal.ZERO);
        }
        return map;
    }

    @Override
    public void close() throws Exception {
        ledger.close();
    }
}
