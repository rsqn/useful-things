package tech.rsqn.useful.things.finance.ledger;

import org.testng.Assert;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.finance.ledger.api.FinanceLedgerException;
import tech.rsqn.useful.things.finance.ledger.api.MovementRequest;
import tech.rsqn.useful.things.finance.ledger.condition.SufficientFundsCondition;
import tech.rsqn.useful.things.finance.ledger.model.MeasureKeys;

import java.math.BigDecimal;
import java.util.Set;

public class FinanceLedgerConditionTest extends FinanceLedgerTestBase {

    @Test
    public void negativesAllowedByDefault() {
        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("out-1")
                .directionType("OUT")
                .quantity(new BigDecimal("100"))
                .settled());

        var view = finance.balance(tech.rsqn.useful.things.finance.ledger.api.BalanceQuery.builder()
                .assetId("USD")
                .summingLogic(inOut)
                .measureKeys(MeasureKeys.SETTLED)
                .build());
        Assert.assertEquals(view.get(MeasureKeys.SETTLED).compareTo(new BigDecimal("-100")), 0);
    }

    @Test(expectedExceptions = FinanceLedgerException.class)
    public void sufficientFundsRejectsOverdraft() {
        finance.defaultConditionSumming(cashLike);
        finance.addCondition(new SufficientFundsCondition(Set.of("OUT")));

        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("dep")
                .directionType("IN")
                .quantity(new BigDecimal("50"))
                .settled());

        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("spend")
                .directionType("OUT")
                .quantity(new BigDecimal("80"))
                .settled());
    }

    @Test
    public void sufficientFundsAllowsWithinAvailable() {
        finance.defaultConditionSumming(cashLike);
        finance.addCondition(new SufficientFundsCondition(Set.of("OUT")));

        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("dep")
                .directionType("IN")
                .quantity(new BigDecimal("50"))
                .settled());

        finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("spend")
                .directionType("OUT")
                .quantity(new BigDecimal("40"))
                .settled());
    }
}
