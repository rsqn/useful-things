package tech.rsqn.useful.things.finance.ledger;

import org.testng.Assert;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.finance.ledger.api.AppendResult;
import tech.rsqn.useful.things.finance.ledger.api.BalanceQuery;
import tech.rsqn.useful.things.finance.ledger.api.FinanceLedgerException;
import tech.rsqn.useful.things.finance.ledger.api.MovementRequest;
import tech.rsqn.useful.things.finance.ledger.model.BalanceView;
import tech.rsqn.useful.things.finance.ledger.model.LifecycleState;
import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;

import java.math.BigDecimal;

public class FinanceLedgerStateTransitionTest extends FinanceLedgerTestBase {

    @Test
    public void pendingThenSettleMovesFromPendingToSettled() {
        AppendResult open = finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .accountRef("acct-1")
                .correlationId("tx-1")
                .directionType("IN")
                .quantity(new BigDecimal("100.00"))
                .pending());

        Assert.assertEquals(finance.lifecycleOf("tx-1"), LifecycleState.PENDING);

        BalanceView pendingView = balance("USD", "acct-1");
        Assert.assertEquals(pendingView.get(MeasureKeys.PENDING).compareTo(new BigDecimal("100.00")), 0);
        Assert.assertEquals(pendingView.get(MeasureKeys.SETTLED).compareTo(BigDecimal.ZERO), 0);

        finance.settle("tx-1");
        Assert.assertEquals(finance.lifecycleOf("tx-1"), LifecycleState.SETTLED);

        BalanceView settledView = balance("USD", "acct-1");
        Assert.assertEquals(settledView.get(MeasureKeys.PENDING).compareTo(BigDecimal.ZERO), 0);
        Assert.assertEquals(settledView.get(MeasureKeys.SETTLED).compareTo(new BigDecimal("100.00")), 0);
        Assert.assertEquals(settledView.get(MeasureKeys.TOTAL).compareTo(new BigDecimal("100.00")), 0);
        Assert.assertTrue(open.getSequenceId() > 0);
    }

    @Test
    public void immediatelySettledCountsInSettled() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("tx-imm")
                .directionType("IN")
                .quantity(new BigDecimal("50"))
                .settled());

        Assert.assertEquals(finance.lifecycleOf("tx-imm"), LifecycleState.SETTLED);
        BalanceView view = balance("USD", null);
        Assert.assertEquals(view.get(MeasureKeys.SETTLED).compareTo(new BigDecimal("50")), 0);
        Assert.assertEquals(view.get(MeasureKeys.PENDING).compareTo(BigDecimal.ZERO), 0);
    }

    @Test
    public void cancelRemovesPendingContribution() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("tx-cancel")
                .directionType("OUT")
                .quantity(new BigDecimal("25"))
                .pending());
        finance.cancel("tx-cancel");
        Assert.assertEquals(finance.lifecycleOf("tx-cancel"), LifecycleState.CANCELLED);

        BalanceView view = balance("USD", null);
        Assert.assertEquals(view.get(MeasureKeys.PENDING).compareTo(BigDecimal.ZERO), 0);
        Assert.assertEquals(view.get(MeasureKeys.SETTLED).compareTo(BigDecimal.ZERO), 0);
        Assert.assertEquals(view.get(MeasureKeys.TOTAL).compareTo(BigDecimal.ZERO), 0);
    }

    @Test(expectedExceptions = FinanceLedgerException.class)
    public void settleIsAllOrNothing_rejectWhenNotPending() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("tx-done")
                .directionType("IN")
                .quantity(new BigDecimal("10"))
                .settled());
        finance.settle("tx-done");
    }

    @Test(expectedExceptions = FinanceLedgerException.class)
    public void cannotCancelSettled() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("tx-s")
                .directionType("IN")
                .quantity(new BigDecimal("10"))
                .settled());
        finance.cancel("tx-s");
    }

    @Test(expectedExceptions = FinanceLedgerException.class)
    public void cannotReviveCancelledViaSettle() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("tx-c")
                .directionType("IN")
                .quantity(new BigDecimal("10"))
                .pending());
        finance.cancel("tx-c");
        finance.settle("tx-c");
    }

    @Test(expectedExceptions = FinanceLedgerException.class)
    public void duplicateCorrelationRejected() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("dup")
                .directionType("IN")
                .quantity(new BigDecimal("1"))
                .settled());
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("dup")
                .directionType("IN")
                .quantity(new BigDecimal("2"))
                .settled());
    }

    private BalanceView balance(String assetId, String accountRef) {
        return finance.balance(BalanceQuery.builder()
                .assetId(assetId)
                .accountRef(accountRef)
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.TOTAL, MeasureKeys.SETTLED, MeasureKeys.PENDING)
                .build());
    }
}
