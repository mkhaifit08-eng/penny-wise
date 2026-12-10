package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import java.nio.file.Path;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.F2SharedCounterAdapter;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.SharedCounterRegistry;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.IdCounterUnavailableException;

/**
 * Feature 2's counter boundary over the shared C-4 counter manager
 * (C4-WP02 §8.1). Since the C-4 integration, the authoritative writer for
 * {@code id_counters.txt} is the shared {@link IdCounterManager} in the
 * approved shared schema ({@code #ID_COUNTERS|schemaVersion=1},
 * {@code counterName|lastUsedValue}); this class no longer writes any file
 * itself. The former legacy writer format
 * ({@code #FORMAT=budgetplanner-txt}, {@code key|value|timestamp}) is
 * retired; existing legacy counter state is migrated explicitly by
 * {@code SharedCounterMigrator} before allocation (C4-WP02 Ruling 2).
 *
 * <p>The historical constructor shape and {@code nextId(entityKey, prefix)}
 * signature are preserved so the seven {@code BudgetPlannerService} call
 * sites keep their call sites and all service-level tests keep their
 * fixtures. The path argument selects the shared counter file location
 * (tests use temp directories; production resolves {@code data/}).</p>
 *
 * <p>Concurrency, atomic persistence and fail-closed behaviour are
 * inherited from the shared manager (dual locking, reload-before-increment,
 * unique-tmp atomic replace, no ID on persistence failure).</p>
 */
public class IdCounterRepository {

    private final F2SharedCounterAdapter adapter;

    /**
     * Creates the F2 counter boundary over the shared counter file at the
     * given path. The shared manager is constructed with the 12 canonical
     * counters registered (C4-WP02 Ruling 7) — duplicate construction is
     * safe because the manager's registrations are per-instance and the
     * file state is shared.
     *
     * @param file the shared counter file path (its {@code .lock} sibling
     *        carries the OS lock, per the shared manager's convention)
     */
    public IdCounterRepository(Path file) {
        if (file == null) {
            throw new IdCounterUnavailableException("Counter file path is required.", null);
        }
        Path lockFile = file.resolveSibling(file.getFileName() + ".lock");
        IdCounterManager manager = new IdCounterManager(file, lockFile);
        SharedCounterRegistry.registerAll(manager);
        this.adapter = new F2SharedCounterAdapter(manager);
    }

    /** Creates the F2 counter boundary over an existing shared manager. */
    public IdCounterRepository(F2SharedCounterAdapter adapter) {
        if (adapter == null) {
            throw new IdCounterUnavailableException(
                    "Shared adapter is required (C-4).", null);
        }
        this.adapter = adapter;
    }

    /**
     * Allocates the next formatted F2 ID through the shared manager
     * (numeric allocation) with F2-side six-digit formatting. Fail-closed
     * behaviour is inherited from the shared manager.
     */
    public String nextId(String entityKey, String prefix) {
        return adapter.nextId(entityKey, prefix);
    }

    /** @return the shared manager backing this boundary */
    public IdCounterManager getSharedManager() {
        return adapter.getSharedManager();
    }
}
