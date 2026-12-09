package tech.rsqn.useful.things.finance.ledger;

import org.testng.Assert;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.finance.ledger.api.AppendResult;
import tech.rsqn.useful.things.finance.ledger.api.FinanceLedgerException;
import tech.rsqn.useful.things.finance.ledger.api.IdempotencyPolicy;
import tech.rsqn.useful.things.finance.ledger.api.MovementRequest;

import java.math.BigDecimal;

public class FinanceLedgerIdempotencyTest extends FinanceLedgerTestBase {

    @Test
    public void duplicateIdempotencyKeyRejectedByDefault() {
        AppendResult first = finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("a")
                .directionType("IN")
                .quantity(new BigDecimal("10"))
                .idempotencyKey("idem-1")
                .settled());

        try {
            finance.recordMovement(MovementRequest.create()
                    .assetId("USD")
                    .correlationId("b")
                    .directionType("IN")
                    .quantity(new BigDecimal("10"))
                    .idempotencyKey("idem-1")
                    .settled());
            Assert.fail("expected duplicate rejection");
        } catch (FinanceLedgerException ex) {
            Assert.assertEquals(ex.getExistingSequenceId(), Long.valueOf(first.getSequenceId()));
        }
    }

    @Test
    public void returnExistingPolicyReturnsOriginal() {
        finance.idempotencyPolicy(IdempotencyPolicy.RETURN_EXISTING);
        AppendResult first = finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("a")
                .directionType("IN")
                .quantity(new BigDecimal("10"))
                .idempotencyKey("idem-2")
                .settled());

        AppendResult second = finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("b")
                .directionType("IN")
                .quantity(new BigDecimal("10"))
                .idempotencyKey("idem-2")
                .settled());

        Assert.assertTrue(second.isDuplicate());
        Assert.assertEquals(second.getSequenceId(), first.getSequenceId());
        Assert.assertEquals(second.getCorrelationId(), "a");
    }
}
