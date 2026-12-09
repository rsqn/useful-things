package tech.rsqn.useful.things.finance.ledger;

import org.testng.Assert;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.finance.ledger.api.BalanceQuery;
import tech.rsqn.useful.things.finance.ledger.api.FinanceLedgerException;
import tech.rsqn.useful.things.finance.ledger.api.MovementRequest;
import tech.rsqn.useful.things.finance.ledger.model.BalanceView;
import tech.rsqn.useful.things.finance.ledger.model.LifecycleState;
import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;

import java.math.BigDecimal;

public class FinanceLedgerCompensationTest extends FinanceLedgerTestBase {

    @Test
    public void partialAndMultipleCompensationsAllowed() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("pay-1")
                .directionType("IN")
                .quantity(new BigDecimal("100"))
                .settled());

        finance.compensate("pay-1", "OUT", new BigDecimal("30"), "refund-1", null, null);
        finance.compensate("pay-1", "OUT", new BigDecimal("20"), "refund-2", null, null);

        Assert.assertEquals(finance.lifecycleOf("pay-1"), LifecycleState.SETTLED);

        BalanceView view = finance.balance(BalanceQuery.builder()
                .assetId("USD")
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.TOTAL, MeasureKeys.SETTLED, MeasureKeys.PENDING)
                .build());

        Assert.assertEquals(view.get(MeasureKeys.SETTLED).compareTo(new BigDecimal("50")), 0);
        Assert.assertEquals(view.get(MeasureKeys.TOTAL).compareTo(new BigDecimal("50")), 0);
        Assert.assertEquals(view.get(MeasureKeys.PENDING).compareTo(BigDecimal.ZERO), 0);
    }

    @Test(expectedExceptions = FinanceLedgerException.class)
    public void cannotCompensatePending() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("pend")
                .directionType("IN")
                .quantity(new BigDecimal("10"))
                .pending());
        finance.compensate("pend", "OUT", new BigDecimal("5"));
    }

    @Test
    public void feeIsIndependentMovement() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("parent")
                .directionType("IN")
                .quantity(new BigDecimal("100"))
                .settled());
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("fee-1")
                .directionType("OUT")
                .quantity(new BigDecimal("2.50"))
                .feeOfCorrelationId("parent")
                .settled());

        // Parent compensated fully; fee remains (independent).
        finance.compensate("parent", "OUT", new BigDecimal("100"));

        BalanceView view = finance.balance(BalanceQuery.builder()
                .assetId("USD")
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.SETTLED)
                .build());
        // 100 IN - 100 OUT compensate - 2.50 fee OUT = -2.50
        Assert.assertEquals(view.get(MeasureKeys.SETTLED).compareTo(new BigDecimal("-2.50")), 0);
    }
}
