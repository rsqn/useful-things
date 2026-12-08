package tech.rsqn.useful.things.finance.ledger;

import org.testng.Assert;
import org.testng.annotations.Test;
import tech.rsqn.useful.things.finance.ledger.api.AppendResult;
import tech.rsqn.useful.things.finance.ledger.api.MovementRequest;
import tech.rsqn.useful.things.finance.ledger.model.TagAttachmentRecord;

import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

public class FinanceLedgerTagsTest extends FinanceLedgerTestBase {

    @Test
    public void lateTagsAppendAsNewFacts() {
        AppendResult open = finance.recordMovement(MovementRequest.create()
                .assetId("USD")
                .correlationId("tagged")
                .directionType("IN")
                .quantity(new BigDecimal("1"))
                .tag("invoice", "inv-1")
                .settled());

        AppendResult tagResult = finance.attachTags("tagged", open.getSequenceId(),
                Map.of("paymentId", "pay-99"));

        AtomicReference<TagAttachmentRecord> found = new AtomicReference<>();
        finance.rawLedger().read(-1, null, r -> {
            if (r instanceof TagAttachmentRecord t && t.getSequenceId() == tagResult.getSequenceId()) {
                found.set(t);
                return false;
            }
            return true;
        });

        Assert.assertNotNull(found.get());
        Assert.assertEquals(found.get().getTags().get("paymentId"), "pay-99");
        Assert.assertEquals(found.get().getTargetSequenceId(), Long.valueOf(open.getSequenceId()));
        // Original movement tags unchanged (immutability)
        Assert.assertEquals(open.getRecord().getTags().get("invoice"), "inv-1");
        Assert.assertFalse(open.getRecord().getTags().containsKey("paymentId"));
    }
}
