package tech.rsqn.useful.things.finance.ledger;

import org.testng.Assert;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.finance.ledger.api.AppendResult;
import tech.rsqn.useful.things.finance.ledger.api.BalanceQuery;
import tech.rsqn.useful.things.finance.ledger.api.MovementRequest;
import tech.rsqn.useful.things.finance.ledger.model.BalanceView;
import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;
import tech.rsqn.useful.things.finance.ledger.snapshot.ScopeFingerprint;
import tech.rsqn.useful.things.finance.ledger.snapshot.SnapshotRequest;

import java.math.BigDecimal;

public class FinanceLedgerSnapshotTest extends FinanceLedgerTestBase {

    @Test
    public void snapshotParityWithFullSum() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .accountRef("a1")
                .correlationId("s1")
                .directionType("IN")
                .quantity(new BigDecimal("100"))
                .settled());
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .accountRef("a1")
                .correlationId("s2")
                .directionType("OUT")
                .quantity(new BigDecimal("40"))
                .pending());

        String scopeId = ScopeFingerprint.of("USD", "a1", inOut.id());
        AppendResult snap = finance.requestSnapshot(SnapshotRequest.builder()
                .assetId("USD")
                .accountRef("a1")
                .scopeId(scopeId)
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.TOTAL, MeasureKeys.SETTLED, MeasureKeys.PENDING)
                .build());
        Assert.assertTrue(snap.getSequenceId() > 0);

        // Post-snapshot activity
        finance.settle("s2");
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .accountRef("a1")
                .correlationId("s3")
                .directionType("IN")
                .quantity(new BigDecimal("5"))
                .settled());

        BalanceView full = finance.balance(BalanceQuery.builder()
                .assetId("USD")
                .accountRef("a1")
                .scopeId(scopeId)
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.TOTAL, MeasureKeys.SETTLED, MeasureKeys.PENDING)
                .useSnapshots(false)
                .build());

        BalanceView accelerated = finance.balance(BalanceQuery.builder()
                .assetId("USD")
                .accountRef("a1")
                .scopeId(scopeId)
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.TOTAL, MeasureKeys.SETTLED, MeasureKeys.PENDING)
                .useSnapshots(true)
                .build());

        Assert.assertTrue(accelerated.isAcceleratedFromSnapshot());
        Assert.assertEquals(accelerated.get(MeasureKeys.TOTAL).compareTo(full.get(MeasureKeys.TOTAL)), 0);
        Assert.assertEquals(accelerated.get(MeasureKeys.SETTLED).compareTo(full.get(MeasureKeys.SETTLED)), 0);
        Assert.assertEquals(accelerated.get(MeasureKeys.PENDING).compareTo(full.get(MeasureKeys.PENDING)), 0);
        // 100 IN settled - 40 OUT settled + 5 IN settled = 65
        Assert.assertEquals(full.get(MeasureKeys.SETTLED).compareTo(new BigDecimal("65")), 0);
        Assert.assertEquals(full.get(MeasureKeys.PENDING).compareTo(BigDecimal.ZERO), 0);
    }

    @Test
    public void snapshotMatchesFullSumAtCaptureTime() {
        finance.recordMovement(MovementRequest.create()
                .assetId("BTC")
                .correlationId("b1")
                .directionType("IN")
                .quantity(new BigDecimal("1.5"))
                .settled());

        String scopeId = ScopeFingerprint.of("BTC", null, inOut.id());
        finance.requestSnapshot(SnapshotRequest.builder()
                .assetId("BTC")
                .scopeId(scopeId)
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.TOTAL, MeasureKeys.SETTLED, MeasureKeys.PENDING)
                .build());

        BalanceView full = finance.balance(BalanceQuery.builder()
                .assetId("BTC")
                .scopeId(scopeId)
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.TOTAL, MeasureKeys.SETTLED, MeasureKeys.PENDING)
                .useSnapshots(false)
                .build());
        BalanceView accel = finance.balance(BalanceQuery.builder()
                .assetId("BTC")
                .scopeId(scopeId)
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.TOTAL, MeasureKeys.SETTLED, MeasureKeys.PENDING)
                .useSnapshots(true)
                .build());

        Assert.assertEquals(accel.get(MeasureKeys.SETTLED).compareTo(full.get(MeasureKeys.SETTLED)), 0);
        Assert.assertEquals(full.get(MeasureKeys.SETTLED).compareTo(new BigDecimal("1.5")), 0);
    }
}
