package com.errorocc8.smartstudentbudgettracker.frontend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;

/**
 * WS-01 regression: the onboarding custom target must treat the user-entered
 * goal as the SavingsTarget achievement goal and the separately entered
 * opening allocation as actual money — the goal must never inflate the
 * opening balance, and the target must not be silently created with a
 * hardcoded RM1.00 goal (WIX1002 review finding, AppLauncher.finishSetup).
 */
@ExtendWith(TestAppRootExtension.class)
class AppLauncherOnboardingSemanticsTest {

    @TempDir
    Path dataDir;

    /** Builds a setupPending BootResult against the temp data directory. */
    private AppLauncher.BootResult pendingBoot() throws Exception {
        Path openingFile = dataDir.resolve("opening_balance.txt");
        Files.createDirectories(dataDir);
        assertTrue(Files.notExists(openingFile), "temp dir must start without an opening balance");

        Constructor<AppLauncher.BootResult> ctor =
                AppLauncher.BootResult.class.getDeclaredConstructor(
                        AppLauncher.Backend.class, boolean.class,
                        com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService.class);
        ctor.setAccessible(true);
        return ctor.newInstance(null, true, null);
    }

    /**
     * finishSetup must reject a BootResult that is not in the setupPending
     * state — the OpeningBalanceService is required to persist the opening.
     */
    @Test
    void finishSetupRequiresPendingBootResult() {
        try {
            AppLauncher.finishSetup(null, BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, "Laptop", new BigDecimal("500"),
                    new BigDecimal("100"), dataDir);
            fail("finishSetup without a pending BootResult must fail fast");
        } catch (NullPointerException | IOException expected) {
            // fail-fast contract; exact type depends on the service contract
        }
    }

    /**
     * The persisted opening balance must keep the goal out of Initial Actual
     * Savings: available + emergency + unallocated + allocation, with the
     * allocation (not the goal) inside initialActualSavings.
     *
     * Runs the full boot over the temp directory and inspects the resulting
     * opening balance and savings target.
     */
    @Test
    void goalAmountDoesNotInflateInitialActualSavings() throws Exception {
        // Arrange pending boot state through the real prepare() path by
        // launching boot() on a prepared directory: finishSetup persists the
        // opening through the OpeningBalanceService, so we drive the public
        // testable overload with a real pending BootResult.
        AppLauncher.BootResult pending = realPendingBoot();

        AppLauncher.Backend backend = AppLauncher.finishSetup(pending,
                new BigDecimal("250.00"),                      // available balance
                new BigDecimal("100.00"),                      // emergency
                new BigDecimal("50.00"),                       // unallocated
                "Laptop Fund",
                new BigDecimal("500.00"),                      // goal (achievement target)
                new BigDecimal("100.00"),                      // money already in target
                dataDir);

        OpeningBalance opening = backend.openingBalance.loadExisting();
        // initialActualSavings = 100 + 50 + 100 (allocation) — NOT + 500 goal
        assertEquals(0, new BigDecimal("250.00").compareTo(opening.getAvailableBalance()),
                "available balance must be the user-entered value");
        assertEquals(0, new BigDecimal("100.00").compareTo(opening.getEmergencySavings()));
        assertEquals(0, new BigDecimal("50.00").compareTo(opening.getUnallocatedSavings()));
        assertEquals(0, new BigDecimal("250.00").compareTo(opening.getInitialActualSavings()),
                "initial actual savings = emergency + unallocated + allocation "
                        + "(goal must not inflate it)");
        assertEquals(1, opening.getTargetAllocations().length,
                "the allocation (not the goal) becomes the opening allocation");
        assertEquals(0, new BigDecimal("100.00")
                .compareTo(opening.getTargetAllocations()[0].amount()));

        // The savings target's GOAL must be the user-entered 500, not RM1.00.
        var targets = backend.savings.getTargets();
        assertEquals(1, targets.length, "one custom target created");
        assertEquals("Laptop Fund", targets[0].name());
        assertEquals(0, new BigDecimal("500.00").compareTo(targets[0].targetAmount()),
                "target goal = user-entered goal (was hardcoded to 1.00)");
        assertEquals(0, new BigDecimal("100.00")
                .compareTo(backend.savings.getTargetBalance(targets[0].id())),
                "target balance = opening allocation");
        assertEquals(0, new BigDecimal("400.00")
                .compareTo(backend.savings.getTargetRemaining(targets[0].id())),
                "remaining = goal - balance");
    }

    /**
     * A goal without any opening allocation creates the target with a zero
     * balance (no allocation) — available balance and savings are untouched.
     */
    @Test
    void goalWithoutAllocationLeavesSavingsUntouched() throws Exception {
        AppLauncher.BootResult pending = realPendingBoot();

        AppLauncher.Backend backend = AppLauncher.finishSetup(pending,
                new BigDecimal("300.00"), new BigDecimal("120.00"),
                new BigDecimal("30.00"), "Trip",
                new BigDecimal("1000.00"), BigDecimal.ZERO, dataDir);

        OpeningBalance opening = backend.openingBalance.loadExisting();
        assertEquals(0, new BigDecimal("150.00").compareTo(opening.getInitialActualSavings()),
                "no allocation → initialActualSavings = emergency + unallocated only");
        assertEquals(0, opening.getTargetAllocations().length,
                "zero allocation → no opening allocation record");
        var targets = backend.savings.getTargets();
        assertEquals(1, targets.length);
        assertEquals(0, new BigDecimal("1000.00").compareTo(targets[0].targetAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(backend.savings.getTargetBalance(targets[0].id())),
                "target balance starts at genuine zero (a real zero, not unavailable)");
    }

    /** Builds a genuine setupPending BootResult via prepare() on the temp dir. */
    private AppLauncher.BootResult realPendingBoot() throws Exception {
        // prepare() uses the production data/ path; to keep this test
        // hermetic we construct the pending state the same way prepare() does
        // but over the temp directory, mirroring AppLauncher.prepare().
        Files.createDirectories(dataDir);
        var openingFile = new com.errorocc8.smartstudentbudgettracker.store.OpeningBalanceFileStore(
                dataDir.resolve("opening_balance.txt"));
        assertTrue(Files.notExists(dataDir.resolve("opening_balance.txt")));
        var service = new com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService(openingFile);
        Constructor<AppLauncher.BootResult> ctor =
                AppLauncher.BootResult.class.getDeclaredConstructor(
                        AppLauncher.Backend.class, boolean.class,
                        com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService.class);
        ctor.setAccessible(true);
        AppLauncher.BootResult pending =
                ctor.newInstance(null, true, service);
        assertNotNull(pending);
        return pending;
    }
}
