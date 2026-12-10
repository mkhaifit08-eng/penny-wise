package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsMovement;
import com.errorocc8.smartstudentbudgettracker.model.SavingsMovementType;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.store.SavingsFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsStore;

/** Applies savings-owned rules and keeps actual balances derived from the locked opening allocation. */
public final class SavingsService {
    private final SavingsStore store;
    private final SavingsFileStore fileStore;
    private final Supplier<String> idSupplier;
    private OpeningBalance openingBalance;
    private BigDecimal emergencyBalance;
    private BigDecimal unallocatedBalance;
    private BigDecimal[] targetBalances = new BigDecimal[0];
    private boolean ready;

    public SavingsService(SavingsStore store, SavingsFileStore fileStore, Supplier<String> idSupplier) {
        this.store = Objects.requireNonNull(store);
        this.fileStore = Objects.requireNonNull(fileStore);
        this.idSupplier = Objects.requireNonNull(idSupplier);
    }

    /** Creates the initial savings history only after explicit user confirmation. */
    public void initialize(OpeningBalance opening, SavingsTarget[] initialTargets, boolean userConfirmed) throws IOException {
        Objects.requireNonNull(opening, "Opening balance is required.");
        if (!userConfirmed) throw new IllegalStateException("Creating a new savings file requires confirmation.");
        if (fileStore.exists()) throw new IllegalStateException("Savings file already exists; load it instead.");
        validateInitialTargets(opening, initialTargets);
        store.replaceAll(initialTargets, new SavingsMovement[0]);
        try {
            fileStore.save(store.getTargets(), store.getMovements());
            openingBalance = opening;
            ready = true;
            refreshBalances();
        } catch (IOException | RuntimeException ex) {
            store.replaceAll(new SavingsTarget[0], new SavingsMovement[0]);
            if (ex instanceof IOException io) throw io;
            throw ex;
        }
    }

    public void loadExisting(OpeningBalance opening) throws IOException {
        Objects.requireNonNull(opening, "Opening balance is required.");
        SavingsFileStore.Snapshot snapshot = fileStore.load();
        validateSnapshot(opening, snapshot.targets(), snapshot.movements());
        store.replaceAll(snapshot.targets(), snapshot.movements());
        openingBalance = opening;
        ready = true;
        refreshBalances();
    }

    public SavingsTarget createTarget(String name, BigDecimal targetAmount) throws IOException {
        requireReady();
        SavingsTarget[] beforeTargets = store.getTargets();
        SavingsMovement[] beforeMovements = store.getMovements();
        String id = Objects.requireNonNull(idSupplier.get(), "ID supplier returned no ID.");
        SavingsTarget target = new SavingsTarget(id, name, targetAmount);
        store.addTarget(target);
        persistOrRollback(beforeTargets, beforeMovements);
        refreshBalances();
        return target;
    }

    /** Changes only the target goal; it may be lowered below the actual balance. */
    public boolean updateTargetAmount(String targetId, BigDecimal newTargetAmount) throws IOException {
        requireReady();
        SavingsTarget existing = store.findTarget(targetId);
        if (existing == null) return false;
        SavingsTarget[] beforeTargets = store.getTargets();
        SavingsMovement[] beforeMovements = store.getMovements();
        requireActiveTarget(targetId);
        store.replaceTarget(new SavingsTarget(existing.id(), existing.name(), newTargetAmount, true));
        persistOrRollback(beforeTargets, beforeMovements);
        return true;
    }

    /** Allocates money from Unallocated Savings to a custom target. */
    public void transferUnallocatedToTarget(String targetId, BigDecimal amount, LocalDate date) throws IOException {
        requireReady();
        requireActiveTarget(targetId);
        BigDecimal value = positiveMoney(amount);
        refreshBalances();
        if (unallocatedBalance.compareTo(value) < 0) throw new IllegalArgumentException("Insufficient Unallocated Savings.");
        appendMovement(new SavingsMovement(date, SavingsMovementType.UNALLOCATED_TO_TARGET, null, targetId, value));
    }

    /** Moves money between two custom targets; Emergency Savings is not a transfer endpoint in Phase A. */
    public void transferBetweenTargets(String sourceTargetId, String destinationTargetId,
            BigDecimal amount, LocalDate date) throws IOException {
        requireReady();
        requireActiveTarget(sourceTargetId);
        requireActiveTarget(destinationTargetId);
        if (sourceTargetId.equals(destinationTargetId)) throw new IllegalArgumentException("Source and destination targets must differ.");
        BigDecimal value = positiveMoney(amount);
        refreshBalances();
        int sourceIndex = targetIndex(sourceTargetId);
        if (targetBalances[sourceIndex].compareTo(value) < 0) throw new IllegalArgumentException("Insufficient savings in source target.");
        appendMovement(new SavingsMovement(date, SavingsMovementType.TARGET_TO_TARGET,
                sourceTargetId, destinationTargetId, value));
    }

    /** Moves money from a custom target into Unallocated Savings. */
    public void transferTargetToUnallocated(String sourceTargetId, BigDecimal amount, LocalDate date) throws IOException {
        requireReady();
        requireActiveTarget(sourceTargetId);
        BigDecimal value = positiveMoney(amount);
        refreshBalances();
        int sourceIndex = targetIndex(sourceTargetId);
        if (targetBalances[sourceIndex].compareTo(value) < 0) throw new IllegalArgumentException("Insufficient savings in source target.");
        appendMovement(new SavingsMovement(date, SavingsMovementType.TARGET_TO_UNALLOCATED,
                sourceTargetId, null, value));
    }

    /** Archives a target. Any remaining balance is moved to Unallocated Savings in the same file update. */
    public boolean deleteTarget(String targetId, LocalDate date, boolean userConfirmed) throws IOException {
        requireReady();
        SavingsTarget target = store.findTarget(targetId);
        if (target == null) return false;
        if (!target.active()) return false;
        if (!userConfirmed) throw new IllegalStateException("Deleting a savings target requires confirmation.");
        refreshBalances();
        BigDecimal balance = targetBalances[targetIndex(targetId)];
        SavingsTarget[] beforeTargets = store.getTargets();
        SavingsMovement[] beforeMovements = store.getMovements();
        try {
            if (balance.signum() > 0) store.addMovement(new SavingsMovement(date,
                    SavingsMovementType.TARGET_TO_UNALLOCATED, targetId, null, balance));
            store.replaceTarget(new SavingsTarget(target.id(), target.name(), target.targetAmount(), false));
            fileStore.save(store.getTargets(), store.getMovements());
        } catch (IOException | RuntimeException ex) {
            store.replaceAll(beforeTargets, beforeMovements);
            if (ex instanceof IOException io) throw io;
            throw ex;
        }
        refreshBalances();
        return true;
    }

    public BigDecimal getEmergencyBalance() { requireReady(); refreshBalances(); return emergencyBalance; }
    public BigDecimal getUnallocatedBalance() { requireReady(); refreshBalances(); return unallocatedBalance; }
    public BigDecimal getTargetBalance(String targetId) { requireReady(); requireTarget(targetId); refreshBalances(); return targetBalances[targetIndex(targetId)]; }
    public BigDecimal getTargetRemaining(String targetId) {
        SavingsTarget target = requireTargetAfterReady(targetId);
        return target.targetAmount().subtract(getTargetBalance(targetId));
    }
    public BigDecimal getTargetAchievementPercent(String targetId) {
        SavingsTarget target = requireTargetAfterReady(targetId);
        return getTargetBalance(targetId).multiply(new BigDecimal("100"))
                .divide(target.targetAmount(), 2, RoundingMode.HALF_UP);
    }
    public BigDecimal getTotalActualSavings() {
        requireReady(); refreshBalances();
        BigDecimal total = emergencyBalance.add(unallocatedBalance);
        for (BigDecimal balance : targetBalances) total = total.add(balance);
        return total;
    }
    public SavingsTarget[] getTargets() { requireReady(); return store.getTargets(); }
    public SavingsMovement[] getMovements() { requireReady(); return store.getMovements(); }

    private void appendMovement(SavingsMovement movement) throws IOException {
        SavingsTarget[] beforeTargets = store.getTargets();
        SavingsMovement[] beforeMovements = store.getMovements();
        store.addMovement(movement);
        persistOrRollback(beforeTargets, beforeMovements);
        refreshBalances();
    }

    private void persistOrRollback(SavingsTarget[] beforeTargets, SavingsMovement[] beforeMovements) throws IOException {
        try { fileStore.save(store.getTargets(), store.getMovements()); }
        catch (IOException | RuntimeException ex) {
            store.replaceAll(beforeTargets, beforeMovements);
            if (ex instanceof IOException io) throw io;
            throw ex;
        }
    }

    private void refreshBalances() {
        Balances balances = calculateBalances(openingBalance, store.getTargets(), store.getMovements());
        emergencyBalance = balances.emergency;
        unallocatedBalance = balances.unallocated;
        targetBalances = balances.targets;
    }

    private void validateInitialTargets(OpeningBalance opening, SavingsTarget[] targets) {
        if (targets == null) throw new IllegalArgumentException("Initial savings targets are required.");
        calculateBalances(opening, targets, new SavingsMovement[0]);
    }

    private void validateSnapshot(OpeningBalance opening, SavingsTarget[] targets, SavingsMovement[] movements) {
        calculateBalances(opening, targets, movements);
    }

    private static Balances calculateBalances(OpeningBalance opening, SavingsTarget[] targets, SavingsMovement[] movements) {
        Objects.requireNonNull(opening);
        SavingsTarget[] safeTargets = Objects.requireNonNull(targets);
        SavingsMovement[] safeMovements = Objects.requireNonNull(movements);
        BigDecimal emergency = opening.getEmergencySavings();
        BigDecimal unallocated = opening.getUnallocatedSavings();
        BigDecimal[] values = new BigDecimal[safeTargets.length];
        for (int i = 0; i < safeTargets.length; i++) {
            if (safeTargets[i] == null) throw new IllegalArgumentException("Target cannot be null.");
            for (int j = 0; j < i; j++) if (safeTargets[j].id().equals(safeTargets[i].id()))
                throw new IllegalArgumentException("Duplicate savings target ID.");
            values[i] = BigDecimal.ZERO.setScale(2);
        }
        SavingsTargetOpeningAllocation[] allocations = opening.getTargetAllocations();
        for (SavingsTargetOpeningAllocation allocation : allocations) {
            int index = indexOf(safeTargets, allocation.targetId());
            if (index < 0) throw new IllegalArgumentException("Opening allocation has no matching savings target: " + allocation.targetId());
            values[index] = values[index].add(allocation.amount());
        }
        for (SavingsMovement movement : safeMovements) {
            if (movement == null) throw new IllegalArgumentException("Movement cannot be null.");
            if (movement.type() == SavingsMovementType.UNALLOCATED_TO_TARGET) {
                int destination = indexOf(safeTargets, movement.destinationTargetId());
                if (destination < 0) throw new IllegalArgumentException("Movement references an unknown destination target.");
                if (movement.sourceTargetId() != null) throw new IllegalArgumentException("Invalid Unallocated Savings movement source.");
                if (unallocated.compareTo(movement.amount()) < 0) throw new IllegalArgumentException("Savings history overdraws Unallocated Savings.");
                unallocated = unallocated.subtract(movement.amount());
                values[destination] = values[destination].add(movement.amount());
            } else if (movement.type() == SavingsMovementType.TARGET_TO_UNALLOCATED) {
                int source = indexOf(safeTargets, movement.sourceTargetId());
                if (source < 0 || movement.destinationTargetId() != null) throw new IllegalArgumentException("Movement references an invalid source target.");
                if (values[source].compareTo(movement.amount()) < 0) throw new IllegalArgumentException("Savings history overdraws a custom target.");
                values[source] = values[source].subtract(movement.amount());
                unallocated = unallocated.add(movement.amount());
            } else {
                int destination = indexOf(safeTargets, movement.destinationTargetId());
                int source = indexOf(safeTargets, movement.sourceTargetId());
                if (source < 0 || destination < 0 || source == destination)
                    throw new IllegalArgumentException("Movement references an invalid source or destination target.");
                if (values[source].compareTo(movement.amount()) < 0) throw new IllegalArgumentException("Savings history overdraws a custom target.");
                values[source] = values[source].subtract(movement.amount());
                values[destination] = values[destination].add(movement.amount());
            }
        }
        for (int i = 0; i < safeTargets.length; i++)
            if (!safeTargets[i].active() && values[i].signum() != 0)
                throw new IllegalArgumentException("Archived savings targets must have no remaining balance.");
        return new Balances(emergency, unallocated, values);
    }

    private static int indexOf(SavingsTarget[] targets, String id) {
        if (id == null) return -1;
        for (int i = 0; i < targets.length; i++) if (targets[i] != null && targets[i].id().equals(id)) return i;
        return -1;
    }
    private int targetIndex(String id) { return indexOf(store.getTargets(), id); }
    private void requireTarget(String id) { if (store.findTarget(id) == null) throw new IllegalArgumentException("Savings target does not exist."); }
    private void requireActiveTarget(String id) {
        SavingsTarget target = store.findTarget(id);
        if (target == null || !target.active()) throw new IllegalArgumentException("Active savings target does not exist.");
    }
    private SavingsTarget requireTargetAfterReady(String id) { requireReady(); requireTarget(id); return store.findTarget(id); }
    private static BigDecimal positiveMoney(BigDecimal amount) {
        BigDecimal rounded = Objects.requireNonNull(amount, "Amount is required.").setScale(2, RoundingMode.HALF_UP);
        if (rounded.signum() <= 0) throw new IllegalArgumentException("Amount must be positive.");
        return rounded;
    }
    private void requireReady() { if (!ready) throw new IllegalStateException("Load existing savings or confirm initial savings setup first."); }
    private record Balances(BigDecimal emergency, BigDecimal unallocated, BigDecimal[] targets) { }
}
