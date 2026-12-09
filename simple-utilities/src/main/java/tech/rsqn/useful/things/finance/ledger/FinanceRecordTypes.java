package tech.rsqn.useful.things.finance.ledger;

import tech.rsqn.useful.things.finance.ledger.model.BalanceSnapshotRecord;
import tech.rsqn.useful.things.finance.ledger.model.CompensationRecord;
import tech.rsqn.useful.things.finance.ledger.model.MovementRecord;
import tech.rsqn.useful.things.finance.ledger.model.StateTransitionRecord;
import tech.rsqn.useful.things.finance.ledger.model.TagAttachmentRecord;
import tech.rsqn.useful.things.ledger.LedgerRegistry;
import tech.rsqn.useful.things.ledger.RecordType;

/**
 * RecordType constants and registry wiring for the finance ledger stream.
 */
public final class FinanceRecordTypes {

    /** Synthetic type used when constructing the bookkeeping {@link tech.rsqn.useful.things.ledger.Ledger} file. */
    public static final RecordType BOOK = RecordType.of("finance.book");

    public static final RecordType MOVEMENT = RecordType.of("finance.movement");
    public static final RecordType STATE = RecordType.of("finance.state");
    public static final RecordType COMPENSATION = RecordType.of("finance.compensation");
    public static final RecordType TAG = RecordType.of("finance.tag");
    public static final RecordType SNAPSHOT = RecordType.of("finance.snapshot");

    private FinanceRecordTypes() {
    }

    /**
     * Registers all finance record classes so a shared JSONL stream can deserialize each row.
     */
    public static void registerAll(LedgerRegistry registry) {
        registry.registerRecordType(MOVEMENT, MovementRecord.class);
        registry.registerRecordType(STATE, StateTransitionRecord.class);
        registry.registerRecordType(COMPENSATION, CompensationRecord.class);
        registry.registerRecordType(TAG, TagAttachmentRecord.class);
        registry.registerRecordType(SNAPSHOT, BalanceSnapshotRecord.class);
    }
}
