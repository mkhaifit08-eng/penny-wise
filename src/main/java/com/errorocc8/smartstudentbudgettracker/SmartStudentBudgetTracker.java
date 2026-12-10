/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 */

package com.errorocc8.smartstudentbudgettracker;

import com.errorocc8.smartstudentbudgettracker.bootstrap.BootstrapRootSelector;
import com.errorocc8.smartstudentbudgettracker.frontend.AppLauncher;

/**
 * Application entry point. Delegates to the frontend bootstrap, which
 * constructs the Java backend and opens the GUI.
 *
 * <p>Phase 0 (PKG-04.2 Rev 3, B-01): the application root is elected and
 * frozen <em>here</em>, before {@code AppLauncher.main} is invoked, so the
 * root is fixed before the {@code AppLauncher} class loads or any other
 * path-dependent static initializer runs. A refused bootstrap (concurrent
 * first-run migration) exits non-zero without constructing any persistence
 * component; the refusal reason is written to stderr for the user.</p>
 */
public class SmartStudentBudgetTracker {

    public static void main(String[] args) {
        try {
            BootstrapRootSelector.Election election =
                    BootstrapRootSelector.electAndFreeze();
            if (election.startupWarning() != null) {
                System.err.println("[Penny Wise] " + election.startupWarning());
            }
        } catch (BootstrapRootSelector.BootstrapFailure refused) {
            System.err.println("[Penny Wise] Startup refused: "
                    + refused.getMessage());
            System.exit(2);
            return;
        }
        AppLauncher.main(args);
    }
}
