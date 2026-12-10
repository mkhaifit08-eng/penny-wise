package com.errorocc8.smartstudentbudgettracker.bootstrap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import com.errorocc8.smartstudentbudgettracker.service.AppPaths;

/**
 * Test-scope bootstrap (WP04.3-E). The production entry point freezes the
 * application root in {@code SmartStudentBudgetTracker.main} before anything
 * else runs; JUnit classes do not go through that entry point, so this
 * extension freezes a per-test-class temporary root before each class
 * initialises. Production code never calls this; the freeze/reset pair is
 * the approved test hook on {@code AppPaths}.
 *
 * <p>Auto-detected via {@code junit-platform.properties} so every legacy
 * test class gets the same behaviour without individual edits.</p>
 */
public class TestAppRootExtension implements BeforeAllCallback {

    @Override
    public void beforeAll(ExtensionContext context) throws IOException {
        AppPaths.resetForTest();
        Path root = Files.createTempDirectory("ssbt-test-root-");
        AppPaths.freezeRoot(root, "test-extension");
        context.getStore(ExtensionContext.Namespace.GLOBAL)
                .put("ssbtTestRoot", root);
    }
}
