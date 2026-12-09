package tech.rsqn.useful.things.finance.ledger;

import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import tech.rsqn.useful.things.finance.ledger.api.FinanceLedger;
import tech.rsqn.useful.things.finance.ledger.sum.AvailableCashLike;
import tech.rsqn.useful.things.finance.ledger.sum.SignedMagnitudeByDirectionMap;
import tech.rsqn.useful.things.finance.ledger.sum.SummingLogic;
import tech.rsqn.useful.things.ledger.LedgerRegistry;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;

public abstract class FinanceLedgerTestBase {
    protected Path tempDir;
    protected LedgerRegistry registry;
    protected FinanceLedger finance;
    protected SummingLogic inOut;
    protected SummingLogic cashLike;

    @BeforeMethod
    public void setUp() throws IOException {
        tempDir = Files.createTempDirectory("finance-ledger-test");
        registry = new LedgerRegistry();
        registry.setLedgerDir(tempDir);
        FinanceRecordTypes.registerAll(registry);
        finance = FinanceLedger.open(tempDir, registry);
        inOut = SignedMagnitudeByDirectionMap.inOut("test.inOut/v1");
        cashLike = AvailableCashLike.inOutCash("test.cash/v1");
    }

    @AfterMethod
    public void tearDown() throws Exception {
        if (finance != null) {
            finance.close();
            finance = null;
        }
        if (tempDir != null && Files.exists(tempDir)) {
            Files.walk(tempDir)
                    .sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (IOException e) {
                            e.printStackTrace();
                        }
                    });
        }
    }
}
